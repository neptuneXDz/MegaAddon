package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class SmoothAim extends Module {
    private final SettingGroup sgCalibration = settings.createGroup("Calibration");
    private final SettingGroup sgAssist = settings.createGroup("Aim Assist");

    private final Setting<Integer> calibrationSeconds = sgCalibration.add(new IntSetting.Builder()
        .name("calibration-seconds")
        .description("How long the manual circle tracking calibration lasts.")
        .defaultValue(30)
        .min(10)
        .max(120)
        .sliderRange(10, 60)
        .build());

    private final Setting<Integer> circleRadius = sgCalibration.add(new IntSetting.Builder()
        .name("circle-radius")
        .description("Radius of the on-screen calibration targets.")
        .defaultValue(12)
        .min(6)
        .max(30)
        .sliderRange(6, 24)
        .build());

    private final Setting<Integer> targetRange = sgAssist.add(new IntSetting.Builder()
        .name("target-range")
        .description("Maximum distance for an AimAssist target.")
        .defaultValue(5)
        .min(1)
        .max(8)
        .sliderRange(1, 8)
        .build());

    private final Setting<Double> maxAngle = sgAssist.add(new DoubleSetting.Builder()
        .name("maximum-angle")
        .description("Maximum angular distance at which AimAssist can acquire a target.")
        .defaultValue(35)
        .range(1, 180)
        .sliderMax(90)
        .build());

    private final Setting<Boolean> targetPlayers = sgAssist.add(new BoolSetting.Builder()
        .name("target-players")
        .description("Allow AimAssist to target other players.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> targetMobs = sgAssist.add(new BoolSetting.Builder()
        .name("target-mobs")
        .description("Allow AimAssist to target hostile mobs and animals.")
        .defaultValue(false)
        .build());

    private final Setting<Boolean> requireCalibration = sgAssist.add(new BoolSetting.Builder()
        .name("require-calibration")
        .description("Keep AimAssist disabled until a calibration profile has been collected.")
        .defaultValue(true)
        .build());

    private final Random random = new Random();
    private final List<Double> movementSamples = new ArrayList<>();

    private boolean calibrating;
    private boolean calibrated;
    private long calibrationEndsAt;
    private long circleStartedAt;
    private int circleX;
    private int circleY;
    private int screenWidth;
    private int screenHeight;
    private float circleYaw;
    private float circlePitch;
    private float lastYaw;
    private float lastPitch;
    private double movementSum;
    private int movementTicks;
    private double learnedStepDegrees = 2.0;
    private double learnedReactionTicks = 8.0;
    private int completedCircles;

    public SmoothAim() {
        super(AddonTemplate.CATEGORY, "smooth-aim",
            "Learns manual aim movement with calibration circles and applies gradual AimAssist rotations.");
    }

    @Override
    public void onActivate() {
        calibrating = true;
        calibrated = false;
        completedCircles = 0;
        movementSamples.clear();
        movementSum = 0;
        movementTicks = 0;
        learnedStepDegrees = 2.0;
        learnedReactionTicks = 8.0;

        if (mc.player == null) return;
        calibrationEndsAt = System.currentTimeMillis() + calibrationSeconds.get() * 1000L;
        lastYaw = mc.player.getYRot();
        lastPitch = mc.player.getXRot();
        screenWidth = mc.getWindow().getGuiScaledWidth();
        screenHeight = mc.getWindow().getGuiScaledHeight();
        nextCircle();
        info("Manual aim calibration started. Track the circles with your crosshair for %d seconds.", calibrationSeconds.get());
    }

    @Override
    public void onDeactivate() {
        calibrating = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        if (calibrating) {
            sampleManualMovement();
            if (System.currentTimeMillis() >= calibrationEndsAt) finishCalibration();
            return;
        }

        if (requireCalibration.get() && !calibrated) return;
        LivingEntity target = findTarget();
        if (target == null) return;

        double dx = target.getX() - mc.player.getX();
        double dy = target.getEyeY() - mc.player.getEyeY();
        double dz = target.getZ() - mc.player.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        float desiredPitch = (float) (-Math.atan2(dy, horizontal) * 180.0 / Math.PI);
        float yawDelta = Mth.wrapDegrees(desiredYaw - mc.player.getYRot());
        float pitchDelta = Mth.wrapDegrees(desiredPitch - mc.player.getXRot());

        double angularDistance = Math.sqrt(yawDelta * yawDelta + pitchDelta * pitchDelta);
        if (angularDistance > maxAngle.get()) return;

        // The learned per-tick angular movement is the cap; rotation is gradual and never snaps.
        double step = Mth.clamp(learnedStepDegrees, 0.25, 8.0);
        double scale = Math.min(1.0, step / Math.max(0.001, angularDistance));
        mc.player.setYRot(mc.player.getYRot() + (float) (yawDelta * scale));
        mc.player.setXRot(Mth.clamp(mc.player.getXRot() + (float) (pitchDelta * scale), -90.0f, 90.0f));
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (!calibrating) return;

        screenWidth = event.screenWidth;
        screenHeight = event.screenHeight;
        int radius = circleRadius.get();
        int x = circleX;
        int y = circleY;

        // Draw a simple circular target from short horizontal bars.
        for (int dy = -radius; dy <= radius; dy++) {
            int halfWidth = (int) Math.sqrt(Math.max(0, radius * radius - dy * dy));
            int color = Math.abs(dy) <= 1 ? 0xFFFFFFFF : 0xFFFFC040;
            event.graphics.fill(x - halfWidth, y + dy, x + halfWidth + 1, y + dy + 1, color);
        }
        event.graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xFF202020);

        long remaining = Math.max(0, calibrationEndsAt - System.currentTimeMillis());
        String label = String.format("SmoothAim calibration: %ds | circles: %d",
            (int) Math.ceil(remaining / 1000.0), completedCircles);
        event.graphics.drawString(mc.font, label, 8, 8, 0xFFFFFFFF, true);
    }

    private void sampleManualMovement() {
        float yaw = mc.player.getYRot();
        float pitch = mc.player.getXRot();
        double delta = Math.sqrt(
            Math.pow(Mth.wrapDegrees(yaw - lastYaw), 2)
                + Math.pow(pitch - lastPitch, 2)
        );
        movementSum += delta;
        movementTicks++;
        lastYaw = yaw;
        lastPitch = pitch;

        float yawError = Math.abs(Mth.wrapDegrees(circleYaw - yaw));
        float pitchError = Math.abs(circlePitch - pitch);
        if (yawError <= 1.8f && pitchError <= 1.8f) {
            long elapsed = Math.max(1, System.currentTimeMillis() - circleStartedAt);
            movementSamples.add(movementSum / Math.max(1, movementTicks));
            learnedReactionTicks = (learnedReactionTicks * completedCircles + elapsed / 50.0)
                / (completedCircles + 1.0);
            completedCircles++;
            nextCircle();
        }
    }

    private void nextCircle() {
        if (mc.player == null) return;

        int margin = Math.max(40, circleRadius.get() + 20);
        int width = Math.max(margin * 2 + 1, screenWidth);
        int height = Math.max(margin * 2 + 1, screenHeight);
        circleX = margin + random.nextInt(Math.max(1, width - margin * 2));
        circleY = margin + random.nextInt(Math.max(1, height - margin * 2));

        // Approximate the screen-space offset as a camera-angle offset.
        double horizontalOffset = (circleX - width / 2.0) / width * 90.0;
        double verticalOffset = (circleY - height / 2.0) / height * 60.0;
        circleYaw = mc.player.getYRot() + (float) horizontalOffset;
        circlePitch = Mth.clamp(mc.player.getXRot() - (float) verticalOffset, -85.0f, 85.0f);

        movementSum = 0;
        movementTicks = 0;
        lastYaw = mc.player.getYRot();
        lastPitch = mc.player.getXRot();
        circleStartedAt = System.currentTimeMillis();
    }

    private void finishCalibration() {
        calibrating = false;
        calibrated = completedCircles >= 2;

        if (!movementSamples.isEmpty()) {
            double total = 0;
            for (double sample : movementSamples) total += sample;
            learnedStepDegrees = Mth.clamp(total / movementSamples.size(), 0.25, 8.0);
        }

        if (calibrated) {
            info("Calibration complete: %d circles, %.2f deg/tick learned, %.1f tick average reaction.",
                completedCircles, learnedStepDegrees, learnedReactionTicks);
            info("AimAssist is now using your calibration profile.");
        } else {
            info("Calibration ended with only %d circles. AimAssist remains locked; toggle the module to retry.", completedCircles);
        }
    }

    private LivingEntity findTarget() {
        double rangeSq = targetRange.get() * targetRange.get();
        return mc.level.getEntitiesOfClass(
            LivingEntity.class,
            mc.player.getBoundingBox().inflate(targetRange.get()),
            entity -> {
                if (entity == mc.player || !entity.isAlive() || entity.isRemoved()) return false;
                if (mc.player.distanceToSqr(entity) > rangeSq) return false;
                if (entity instanceof Player player) {
                    return targetPlayers.get() && Friends.get().shouldAttack(player);
                }
                return targetMobs.get() && (entity instanceof Enemy || entity instanceof Animal);
            }
        ).stream().min((a, b) -> Double.compare(mc.player.distanceToSqr(a), mc.player.distanceToSqr(b))).orElse(null);
    }
}
