package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.entity.SortPriority;
import meteordevelopment.meteorclient.utils.entity.TargetUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class GrimAura extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgTargeting = settings.createGroup("Targeting");
    private final SettingGroup sgRotation = settings.createGroup("Rotation");

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("attack-range")
        .description("Maximum distance for a normal vanilla entity attack.")
        .defaultValue(3.0)
        .min(1.0)
        .max(4.5)
        .sliderRange(1.0, 4.5)
        .build()
    );

    private final Setting<Double> rotationRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("rotation-range")
        .description("Maximum distance at which the module may turn toward a target.")
        .defaultValue(4.0)
        .min(1.0)
        .max(6.0)
        .sliderRange(1.0, 6.0)
        .build()
    );

    private final Setting<Boolean> targetPlayers = sgTargeting.add(new BoolSetting.Builder()
        .name("players").description("Target other players.").defaultValue(true).build()
    );
    private final Setting<Boolean> targetMonsters = sgTargeting.add(new BoolSetting.Builder()
        .name("monsters").description("Target hostile mobs.").defaultValue(false).build()
    );
    private final Setting<Boolean> targetAnimals = sgTargeting.add(new BoolSetting.Builder()
        .name("animals").description("Target passive mobs.").defaultValue(false).build()
    );
    private final Setting<Boolean> ignoreFriends = sgTargeting.add(new BoolSetting.Builder()
        .name("ignore-friends").description("Never attack Meteor friends.").defaultValue(true).build()
    );
    private final Setting<Boolean> ignoreInvisibles = sgTargeting.add(new BoolSetting.Builder()
        .name("ignore-invisible").description("Ignore invisible entities.").defaultValue(true).build()
    );
    private final Setting<Boolean> requireLineOfSight = sgTargeting.add(new BoolSetting.Builder()
        .name("line-of-sight").description("Only attack targets visible through normal block ray tracing.").defaultValue(true).build()
    );

    private final Setting<Double> turnSpeed = sgRotation.add(new DoubleSetting.Builder()
        .name("turn-speed")
        .description("Maximum visible yaw and pitch change per client tick, in degrees.")
        .defaultValue(25.0)
        .min(1.0)
        .max(180.0)
        .sliderRange(1.0, 90.0)
        .build()
    );
    private final Setting<Double> aimTolerance = sgRotation.add(new DoubleSetting.Builder()
        .name("aim-tolerance")
        .description("Maximum angular error allowed before a normal attack is sent.")
        .defaultValue(3.0)
        .min(0.5)
        .max(15.0)
        .sliderRange(0.5, 10.0)
        .build()
    );
    private final Setting<Integer> switchDelay = sgRotation.add(new IntSetting.Builder()
        .name("switch-delay")
        .description("Ticks to keep a valid target before switching to a closer one.")
        .defaultValue(4)
        .min(0)
        .max(20)
        .sliderRange(0, 10)
        .build()
    );

    private LivingEntity target;
    private LivingEntity queuedAttackTarget;
    private int targetAge;
    private boolean aimedThisTick;

    public GrimAura() {
        super(AddonTemplate.CATEGORY, "grim-aura",
            "Automatically aims visibly and attacks using normal vanilla combat interactions.");
    }

    @Override
    public void onActivate() {
        target = null;
        queuedAttackTarget = null;
        targetAge = 0;
        aimedThisTick = false;
    }

    @Override
    public void onDeactivate() {
        resetTarget();
    }

    @EventHandler
    private void onTickPre(TickEvent.Pre event) {
        aimedThisTick = false;
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            resetTarget();
            return;
        }

        // Use the rotation sent during the previous client tick. Attacking in Pre
        // keeps the interaction before this tick's movement packet.
        if (queuedAttackTarget != null) {
            LivingEntity queued = queuedAttackTarget;
            if (isValidTarget(queued) && distanceTo(queued) <= range.get()
                && (!requireLineOfSight.get() || mc.player.hasLineOfSight(queued))) {
                Vec3 queuedPoint = aimPoint(queued);
                double queuedYaw = yawTo(queuedPoint);
                double queuedPitch = pitchTo(queuedPoint);
                boolean stillAimed = angularDistance(mc.player.getYRot(), mc.player.getXRot(),
                    (float) queuedYaw, (float) queuedPitch) <= aimTolerance.get();

                if (stillAimed && mc.player.getAttackStrengthScale(0.5f) >= 1.0f) {
                    // GrimAC 2.3.75 requires a main-hand animation before each
                    // modern-protocol attack (PacketOrderB tracks this per attack).
                    // Keep the local arm animation separate from the protocol packet.
                    // LivingEntity.swing can decline while an animation is already active,
                    // so send the required main-hand packet explicitly for every attack.
                    mc.player.swing(InteractionHand.MAIN_HAND,
                        mc.player.getItemInHand(InteractionHand.MAIN_HAND).getAttackAnimation(), false);
                    mc.player.connection.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
                    mc.gameMode.attack(mc.player, queued);
                    queuedAttackTarget = null;
                }
            } else {
                queuedAttackTarget = null;
            }
        }

        LivingEntity next = findTarget();
        if (target != null && isValidTarget(target) && distanceTo(target) <= rotationRange.get()
            && targetAge < switchDelay.get()) {
            targetAge++;
        } else if (next != target) {
            target = next;
            targetAge = 0;
        } else {
            target = next;
        }

        if (target == null) return;

        Vec3 point = aimPoint(target);
        double yaw = yawTo(point);
        double pitch = pitchTo(point);
        float nextYaw = rotateToward(mc.player.getYRot(), (float) yaw, turnSpeed.get().floatValue());
        float nextPitch = rotateToward(mc.player.getXRot(), (float) pitch, turnSpeed.get().floatValue());
        mc.player.setYRot(nextYaw);
        mc.player.setXRot(Mth.clamp(nextPitch, -90.0f, 90.0f));

        aimedThisTick = angularDistance(nextYaw, nextPitch, (float) yaw, (float) pitch) <= aimTolerance.get();
        queuedAttackTarget = aimedThisTick ? target : null;
    }

    private LivingEntity findTarget() {
        return (LivingEntity) TargetUtils.get(entity -> isValidTarget(entity)
            && distanceTo(entity) <= rotationRange.get(), SortPriority.LowestDistance);
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living) || living == mc.player) return false;
        if (!living.isAlive() || living.isRemoved() || living.isSpectator() || !living.isAttackable()) return false;
        if (ignoreInvisibles.get() && living.isInvisible()) return false;

        if (living instanceof Player player) {
            return targetPlayers.get() && (!ignoreFriends.get() || Friends.get().shouldAttack(player));
        }
        if (living instanceof Animal) return targetAnimals.get();
        return targetMonsters.get() && living instanceof Enemy;
    }

    private double distanceTo(Entity entity) {
        return mc.player == null ? Double.MAX_VALUE : mc.player.getEyePosition().distanceTo(aimPoint((LivingEntity) entity));
    }

    private Vec3 aimPoint(LivingEntity entity) {
        Vec3 eyes = mc.player.getEyePosition();
        var box = entity.getBoundingBox();
        return new Vec3(
            Mth.clamp(eyes.x, box.minX, box.maxX),
            Mth.clamp(eyes.y, box.minY, box.maxY),
            Mth.clamp(eyes.z, box.minZ, box.maxZ)
        );
    }

    private double yawTo(Vec3 point) {
        double dx = point.x - mc.player.getX();
        double dz = point.z - mc.player.getZ();
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
    }

    private double pitchTo(Vec3 point) {
        double dx = point.x - mc.player.getX();
        double dy = point.y - mc.player.getEyeY();
        double dz = point.z - mc.player.getZ();
        return -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private float rotateToward(float current, float desired, float maxChange) {
        float difference = Mth.wrapDegrees(desired - current);
        return current + Mth.clamp(difference, -maxChange, maxChange);
    }

    private double angularDistance(float yaw, float pitch, float targetYaw, float targetPitch) {
        double dyaw = Mth.wrapDegrees(targetYaw - yaw);
        double dpitch = targetPitch - pitch;
        return Math.sqrt(dyaw * dyaw + dpitch * dpitch);
    }

    private void resetTarget() {
        target = null;
        targetAge = 0;
        aimedThisTick = false;
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        resetTarget();
    }
}
