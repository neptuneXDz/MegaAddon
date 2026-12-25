package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import orbiter.compat.EntityCompat;
import orbiter.systems.combat.CombatEngine;
import orbiter.systems.combat.CombatRequest;

import java.util.Set;

public class ElytraTarget extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Set<EntityType<?>>> entities = sgGeneral.add(new EntityTypeListSetting.Builder()
        .name("entities")
        .description("Entity types ElytraTarget is allowed to pursue.")
        .defaultValue()
        .onlyAttackable()
        .build());
    private final Setting<Boolean> targetPlayers = sgGeneral.add(new BoolSetting.Builder()\n        .name("players").description("Allow targeting players in addition to the selected entity types.").defaultValue(true).build());\n    private final Setting<Boolean> targetFriends = sgGeneral.add(new BoolSetting.Builder()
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
        .name("mace-on-approach").description("Switch to a hotbar mace and attack when close to the pursued entity.").defaultValue(true).build());
    private final Setting<Double> maceRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("mace-range").description("Distance at which ElytraTarget starts its mace attack.").defaultValue(4.5).range(2, 8).sliderRange(2, 8).visible(maceOnApproach::get).build());
    private final Setting<Integer> maceDelay = sgGeneral.add(new IntSetting.Builder()
        .name("mace-attack-delay").description("Minimum ticks between mace attacks.").defaultValue(10).range(1, 40).sliderRange(1, 40).visible(maceOnApproach::get).build());

    private int ticks;
    private int originalSlot = -1;
    private long lastMaceAttackTick = -1000;

    public ElytraTarget() {
        super(AddonTemplate.CATEGORY, "elytra-target", "Automatically pursues selected entity types while gliding, uses fireworks, and can engage with a mace at close range.");
    }

    @Override
    public void onDeactivate() {
        ticks = 0;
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

        LivingEntity target = findTarget();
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

    private LivingEntity findTarget() {
        LivingEntity bestTarget = null;
        double best = radius.get() * radius.get();

        for (LivingEntity entity : mc.level.getEntitiesOfClass(
            LivingEntity.class, mc.player.getBoundingBox().inflate(radius.get())
        )) {
            if (entity == mc.player || !entity.isAlive() || !entities.get().contains(entity.getType())) continue;
            if (entity instanceof Player player) {
                if (player.isSpectator()) continue;
                if (!targetFriends.get() && !Friends.get().shouldAttack(player)) continue;
            }

            double distance = mc.player.distanceToSqr(entity);
            if (distance < best) {
                best = distance;
                bestTarget = entity;
            }
        }

        return bestTarget;
    }

    private Vec3 predictedTargetPosition(LivingEntity target) {
        return target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(leadTicks.get()));
    }

    private void steerTowardTarget(LivingEntity target) {
        if (mc.player == null || !mc.player.isFallFlying()) return;
        Vec3 toTarget = predictedTargetPosition(target).subtract(mc.player.position());
        if (toTarget.lengthSqr() < 1.0e-6) return;
        Vec3 currentVelocity = mc.player.getDeltaMovement();
        double speed = Math.max(currentVelocity.length(), 1.0);
        Vec3 desiredVelocity = toTarget.normalize().scale(speed);
        mc.player.setDeltaMovement(currentVelocity.lerp(desiredVelocity, steeringStrength.get()));
    }

    private void aimTowardPredictedTarget(LivingEntity target) {
        Vec3 delta = predictedTargetPosition(target).subtract(mc.player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        Rotations.rotate(yaw, pitch);
    }

    private void equipMace(int slot) {
        if (mc.player == null) return;
        if (originalSlot == -1) originalSlot = mc.player.getInventory().getSelectedSlot();
        if (mc.player.getInventory().getSelectedSlot() != slot) InvUtils.swap(slot, false);
    }

    private void submitMaceAttack(LivingEntity target) {
        Vec3 aimPoint = target.getBoundingBox().getCenter();
        CombatRequest.Profile profile = new CombatRequest.Profile(1.0, 0.75, 0, 0, 0, 90);
        CombatEngine.get().submit(CombatRequest.rotation(
            this, 75, aimPoint, CombatRequest.Mode.Visible, profile,
            () -> {
                if (!isActive() || mc.player == null || mc.gameMode == null || !target.isAlive()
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
