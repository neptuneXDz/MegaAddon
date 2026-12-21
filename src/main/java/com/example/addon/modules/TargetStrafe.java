package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class TargetStrafe extends Module {
    private final Setting<Double> range = settings.getDefaultGroup().add(
        new DoubleSetting.Builder()
            .name("target-range")
            .description("Maximum distance at which a living target is considered.")
            .defaultValue(6.0)
            .range(1.0, 10.0)
            .build()
    );

    private final Setting<Double> radius = settings.getDefaultGroup().add(
        new DoubleSetting.Builder()
            .name("orbit-radius")
            .description("Preferred distance from the target.")
            .defaultValue(2.5)
            .range(0.5, 5.0)
            .build()
    );

    private final Setting<Boolean> clockwise = settings.getDefaultGroup().add(
        new BoolSetting.Builder()
            .name("clockwise")
            .description("Orbit clockwise instead of counter-clockwise.")
            .defaultValue(true)
            .build()
    );

    public TargetStrafe() {
        super(AddonTemplate.CATEGORY, "target-strafe", "Moves around the nearest living target while moving.");
    }

    @EventHandler
    private void onMove(PlayerMoveEvent event) {
        if (mc.player == null || mc.level == null || event.movement == null) return;

        double inputSpeed = Math.sqrt(event.movement.x * event.movement.x + event.movement.z * event.movement.z);
        if (inputSpeed < 1.0E-4) return;

        AABB searchBox = mc.player.getBoundingBox().inflate(range.get());
        LivingEntity target = mc.level.getEntitiesOfClass(
            LivingEntity.class,
            searchBox,
            entity -> entity != mc.player && entity.isAlive()
        ).stream().min((a, b) -> Double.compare(mc.player.distanceToSqr(a), mc.player.distanceToSqr(b))).orElse(null);

        if (target == null) return;

        double dx = mc.player.getX() - target.getX();
        double dz = mc.player.getZ() - target.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 1.0E-4) return;

        double nx = dx / distance;
        double nz = dz / distance;
        double direction = clockwise.get() ? 1.0 : -1.0;
        double tangentX = -nz * direction;
        double tangentZ = nx * direction;

        double radialCorrection = Math.max(-0.35, Math.min(0.35, (distance - radius.get()) * 0.25));
        double moveX = tangentX + nx * radialCorrection;
        double moveZ = tangentZ + nz * radialCorrection;
        double length = Math.sqrt(moveX * moveX + moveZ * moveZ);
        if (length < 1.0E-4) return;

        event.movement = new Vec3(moveX / length * inputSpeed, event.movement.y, moveZ / length * inputSpeed);
    }
}
