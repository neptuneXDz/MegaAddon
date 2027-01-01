package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import orbiter.compat.EntityCompat;
import orbiter.systems.combat.CombatEngine;
import orbiter.systems.combat.CombatRequest;

public class ElytraTarget extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> targetFriends = sgGeneral.add(new BoolSetting.Builder()
        .name("target-friends").description("Allow targeting friends.").defaultValue(false).build());
    private final Setting<Double> radius = sgGeneral.add(new DoubleSetting.Builder()
        .name("radius").description("Maximum target distance.").defaultValue(64).range(1, 256).sliderMax(256).build());
    private final Setting<Integer> interval = sgGeneral.add(new IntSetting.Builder()
        .name("fireworks-interval").description("Ticks between firework uses while pursuing.").defaultValue(10).range(1, 40).sliderRange(1, 40).build());
    private final Setting<Boolean> useRaycast = sgGeneral.add(new BoolSetting.Builder()
        .name("require-line-of-sight").description("Require line of sight before using pursuit fireworks.").defaultValue(true).build());
    private final Setting<Integer> leadTicks = sgGeneral.add(new IntSetting.Builder()
        .name("target-prediction").description("Aim ahead of moving targets by this many ticks.").defaultValue(5).range(0, 20).sliderRange(0, 20).build());

    private final Setting<Double> steeringStrength = sgGeneral.add(new DoubleSetting.Builder()
        .name("steering-strength").description("How strongly ElytraTarget bends your flight velocity toward the target.").defaultValue(0.22).range(0.05, 0.60).sliderRange(0.05, 0.60).build());

    private final Setting<Boolean> maceOnApproach = sgGeneral.add(new BoolSetting.Builder()
        .name("mace-on-approach").description("Switch to a hotbar mace and attack when close to the pursued player.").defaultValue(true).build());
    private final Setting<Double> maceRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("mace-range").description("Distance at which ElytraTarget starts its mace attack.").defaultValue(4.5).range(2, 8).sliderRange(2, 8).visible(maceOnApproach::get).build());
    private final Setting<Integer> maceDelay = sgGeneral.add(new IntSetting.Builder()
        .name("mace-attack-delay").description("Minimum ticks between mace attacks.").defaultValue(10).range(1, 40).sliderRange(1, 40).visible(maceOnApproach::get).build());

    private int ticks;
    private UUID currentTargetId;
    private int originalSlot = -1;
    private long lastMaceAttackTick = -1000;

    public ElytraTarget() {
        super(AddonTemplate.CATEGORY, "elytra-target", "Automatically pursues the nearest player while gliding, uses fireworks, and can engage with a mace at close range.");
    }

    @Override
    public void onDeactivate() {
        ticks = 0;
        currentTargetId = null;
        restoreSelectedSlot();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null
            || !mc.player.isFallFlying()
            || mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() != Items.ELYTRA) {
            ticks = 0;
            restoreSelectedSlot();
            return;
        }

        Player target = findTarget();
        if (target == null) {
            ticks = 0;
            restoreSelectedSlot();
            return;
        }

        double distanceSq = mc.player.distanceToSqr(target);
        boolean closeForMace = maceOnApproach.get() && distanceSq <= maceRange.get() * maceRange.get();
        if (closeForMace) {
            int maceSlot = findMaceSlot();
            if (maceSlot != -1) {
                equipMace(maceSlot);
                submitMaceAttack(target);
                return;
            }
        }

        restoreSelectedSlot();
        steerTowardTarget(target);
        aimTowardPredictedTarget(target);

        if ((!useRaycast.get() || PlayerUtils.canSeeEntity(target)) && ++ticks >= interval.get()) {
            var rocket = InvUtils.findInHotbar(Items.FIREWORK_ROCKET);
            if (rocket.found()) {
                if (rocket.getHand() != null) {
                    mc.gameMode.useItem(mc.player, rocket.getHand());
                } else if (InvUtils.swap(rocket.slot(), true)) {
                    mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                    InvUtils.swapBack();
                }
            }
            ticks = 0;
        }
    }

    private Player findTarget() {
        double radiusSq = radius.get() * radius.get();

        // Keep the current target while it remains valid and in range. This
        // prevents rapid target switching when two players are similarly close.
        if (currentTargetId != null) {
            for (Player player : mc.level.players()) {
                if (!player.getUUID().equals(currentTargetId)) continue;
                if (isValidTarget(player) && mc.player.distanceToSqr(player) <= radiusSq) return player;
                currentTargetId = null;
                break;
            }
        }

        Player bestTarget = null;
        double best = radiusSq;
        for (Player player : mc.level.players()) {
            if (!isValidTarget(player)) continue;
            double distance = mc.player.distanceToSqr(player);
            if (distance < best) {
                best = distance;
                bestTarget = player;
            }
        }

        currentTargetId = bestTarget == null ? null : bestTarget.getUUID();
        return bestTarget;
    }

    private boolean isValidTarget(Player player) {
        if (player == null || player == mc.player || !player.isAlive() || player.isSpectator()) return false;
        return targetFriends.get() || Friends.get().shouldAttack(player);
    }

    private Vec3 predictedTargetPosition(Player target) {
        return target.getBoundingBox().getCenter()
            .add(target.getDeltaMovement().scale(leadTicks.get()));
    }

    private void steerTowardTarget(Player target) {
        if (mc.player == null || !mc.player.isFallFlying()) return;

        Vec3 toTarget = predictedTargetPosition(target).subtract(mc.player.position());
        if (toTarget.lengthSqr() < 1.0e-6) return;

        Vec3 currentVelocity = mc.player.getDeltaMovement();
        double speed = Math.max(currentVelocity.length(), 1.0);
        Vec3 desiredVelocity = toTarget.normalize().scale(speed);
        Vec3 steeredVelocity = currentVelocity.lerp(desiredVelocity, steeringStrength.get());

        // Apply a gradual course correction rather than teleporting the player or
        // merely changing the camera direction. Preserve current flight speed.
        mc.player.setDeltaMovement(steeredVelocity);
    }

    private void aimTowardPredictedTarget(Player target) {
        Vec3 predicted = predictedTargetPosition(target);
        Vec3 eyes = mc.player.getEyePosition();
        Vec3 delta = predicted.subtract(eyes);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        Rotations.rotate(yaw, pitch);
    }

    private void equipMace(int slot) {
        if (mc.player == null) return;
        if (originalSlot == -1) originalSlot = mc.player.getInventory().getSelectedSlot();
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            InvUtils.swap(slot, false);
        }
    }

    private void submitMaceAttack(Player target) {
        Vec3 aimPoint = target.getBoundingBox().getCenter();
        CombatRequest.Profile profile = new CombatRequest.Profile(1.0, 0.75, 0, 0, 0, 90);
        CombatEngine.get().submit(CombatRequest.rotation(
            this,
            75,
            aimPoint,
            CombatRequest.Mode.Visible,
            profile,
            () -> {
                if (!isActive() || mc.player == null || mc.gameMode == null
                    || target == null || !target.isAlive()
                    || !mc.player.getMainHandItem().is(Items.MACE)) return;

                double reachSq = maceRange.get() * maceRange.get();
                if (mc.player.getEyePosition().distanceToSqr(target.getBoundingBox().getCenter()) > reachSq) return;
                if (mc.level == null || mc.level.getGameTime() - lastMaceAttackTick < maceDelay.get()) return;

                mc.gameMode.attack(mc.player, target);
                EntityCompat.swingWithAttackAnimation(mc.player, InteractionHand.MAIN_HAND);
                lastMaceAttackTick = mc.level.getGameTime();
            }
        ));
    }

    private int findMaceSlot() {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.MACE)) return slot;
        }
        return -1;
    }

    private void restoreSelectedSlot() {
        if (originalSlot == -1 || mc.player == null) return;
        mc.player.getInventory().setSelectedSlot(originalSlot);
        originalSlot = -1;
    }
}
