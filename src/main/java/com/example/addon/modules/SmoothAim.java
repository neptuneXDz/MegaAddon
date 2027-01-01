package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Camera-only target assistance for private/local testing.
 * It does not attack, send custom packets, or alter interaction timing.
 */
public class SmoothAim extends Module {
    private final SettingGroup sgTargeting = settings.createGroup("Targeting");
    private final SettingGroup sgRotation = settings.createGroup("Rotation");

    private final Setting<Double> range = sgTargeting.add(new DoubleSetting.Builder()
        .name("range")
        .description("Maximum distance to consider a target.")
        .defaultValue(5.0)
        .range(1.0, 12.0)
        .sliderRange(1.0, 12.0)
        .build()
    );

    private final Setting<Double> fov = sgTargeting.add(new DoubleSetting.Builder()
        .name("fov")
        .description("Maximum angle from the crosshair to a target.")
        .defaultValue(90.0)
        .range(5.0, 180.0)
        .sliderRange(5.0, 180.0)
        .build()
    );

    private final Setting<Boolean> players = sgTargeting.add(new BoolSetting.Builder()
        .name("players").description("Consider other players.").defaultValue(true).build()
    );

    private final Setting<Boolean> monsters = sgTargeting.add(new BoolSetting.Builder()
        .name("monsters").description("Consider hostile mobs.").defaultValue(false).build()
    );

    private final Setting<Boolean> animals = sgTargeting.add(new BoolSetting.Builder()
        .name("animals").description("Consider passive mobs.").defaultValue(false).build()
    );

    private final Setting<Boolean> ignoreFriends = sgTargeting.add(new BoolSetting.Builder()
        .name("ignore-friends").description("Exclude Meteor friends from target selection.").defaultValue(true).build()
    );

    private final Setting<Boolean> lineOfSight = sgTargeting.add(new BoolSetting.Builder()
        .name("line-of-sight").description("Only consider targets visible through normal line of sight.").defaultValue(true).build()
    );

    private final Setting<Double> aimHeight = sgTargeting.add(new DoubleSetting.Builder()
        .name("aim-height")
        .description("Vertical aim point as a fraction of the target's bounding-box height.")
        .defaultValue(0.85)
        .range(0.1, 1.0)
        .sliderRange(0.1, 1.0)
        .build()
    );

    private final Setting<Double> smoothness = sgRotation.add(new DoubleSetting.Builder()
        .name("smoothness")
        .description("Maximum camera rotation per tick. Lower values turn more slowly.")
        .defaultValue(8.0)
        .range(0.5, 45.0)
        .sliderRange(0.5, 20.0)
        .build()
    );

    private LivingEntity target;

    public SmoothAim() {
        super(AddonTemplate.CATEGORY, "smooth-aim",
            "Camera-only smooth target assistance. Does not attack or modify network packets.");
    }

    @Override
    public void onActivate() {
        target = null;
    }

    @Override
    public void onDeactivate() {
        target = null;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) {
            target = null;
            return;
        }

        target = findTarget();
        if (target == null) return;

        Vec3 point = aimPoint(target);
        double dx = point.x - mc.player.getX();
        double dy = point.y - mc.player.getEyeY();
        double dz = point.z - mc.player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        float step = smoothness.get().floatValue();

        float yaw = rotateToward(mc.player.getYRot(), desiredYaw, step);
        float pitch = rotateToward(mc.player.getXRot(), desiredPitch, step);
        mc.player.setYRot(yaw);
        mc.player.setXRot(Mth.clamp(pitch, -90.0f, 90.0f));
    }

    private LivingEntity findTarget() {
        AABB search = mc.player.getBoundingBox().inflate(range.get());
        return mc.level.getEntitiesOfClass(LivingEntity.class, search, this::isValidTarget)
            .stream()
            .filter(entity -> !lineOfSight.get() || mc.player.hasLineOfSight(entity))
            .filter(entity -> angularError(entity) <= fov.get() * 0.5)
            .min((a, b) -> {
                int angle = Double.compare(angularError(a), angularError(b));
                return angle != 0 ? angle : Double.compare(mc.player.distanceToSqr(a), mc.player.distanceToSqr(b));
            })
            .orElse(null);
    }

    private boolean isValidTarget(Entity entity) {
        if (!(entity instanceof LivingEntity living) || living == mc.player) return false;
        if (!living.isAlive() || living.isRemoved() || living.isSpectator() || !living.isAttackable()) return false;
        if (living.isInvisible()) return false;

        if (living instanceof Player player) {
            return players.get() && (!ignoreFriends.get() || Friends.get().shouldAttack(player));
        }
        if (living instanceof Animal) return animals.get();
        return monsters.get() && living instanceof Enemy;
    }

    private Vec3 aimPoint(LivingEntity entity) {
        AABB box = entity.getBoundingBox();
        double y = box.minY + (box.maxY - box.minY) * aimHeight.get();
        return new Vec3((box.minX + box.maxX) * 0.5, y, (box.minZ + box.maxZ) * 0.5);
    }

    private double angularError(LivingEntity entity) {
        Vec3 point = aimPoint(entity);
        double dx = point.x - mc.player.getX();
        double dy = point.y - mc.player.getEyeY();
        double dz = point.z - mc.player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        double yawError = Mth.wrapDegrees(yaw - mc.player.getYRot());
        double pitchError = pitch - mc.player.getXRot();
        return Math.sqrt(yawError * yawError + pitchError * pitchError);
    }

    private float rotateToward(float current, float desired, float maxStep) {
        float difference = Mth.wrapDegrees(desired - current);
        return current + Mth.clamp(difference, -maxStep, maxStep);
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        target = null;
    }
}
