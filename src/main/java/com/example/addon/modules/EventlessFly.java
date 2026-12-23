package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;

public class EventlessFly extends Module {
    private final Setting<Double> horizontalSpeed = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("horizontal-speed").description("Horizontal movement speed.")
        .defaultValue(0.8).min(0.1).sliderMax(3).build());
    private final Setting<Double> verticalSpeed = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("vertical-speed").description("Vertical movement speed.")
        .defaultValue(0.6).min(0.1).sliderMax(3).build());

    public EventlessFly() {
        super(AddonTemplate.CATEGORY, "eventless-fly", "Client-side free movement driven directly by player velocity.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        double forward = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        double strafe = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
        double yaw = Math.toRadians(mc.player.getYRot());
        double x = (strafe * Math.cos(yaw) - forward * Math.sin(yaw));
        double z = (forward * Math.cos(yaw) + strafe * Math.sin(yaw));
        double length = Math.sqrt(x * x + z * z);
        if (length > 0) {
            x = x / length * horizontalSpeed.get();
            z = z / length * horizontalSpeed.get();
        }

        double y = (mc.options.keyJump.isDown() ? verticalSpeed.get() : 0)
            - (mc.options.keyShift.isDown() ? verticalSpeed.get() : 0);
        mc.player.noPhysics = true;
        mc.player.setDeltaMovement(x, y, z);
        mc.player.fallDistance = 0;
    }

    @Override
    public void onDeactivate() {
        if (mc.player != null) {
            mc.player.noPhysics = false;
            mc.player.setDeltaMovement(0, 0, 0);
        }
    }
}
