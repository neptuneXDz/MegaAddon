package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public class SurvivalProgression extends Module {
    private final Setting<Integer> woodTarget = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("wood-target").description("Stop gathering logs after reaching this amount.")
        .defaultValue(16).range(4, 64).sliderRange(4, 32).build());
    private final Setting<Integer> scanRadius = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("scan-radius").description("Horizontal radius used to find nearby logs.")
        .defaultValue(8).range(3, 16).sliderRange(3, 12).build());
    private final Setting<Integer> verticalRange = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("vertical-range").description("Vertical radius used when searching for logs.")
        .defaultValue(4).range(1, 8).sliderRange(1, 6).build());
    private final Setting<Double> approachDistance = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("approach-distance").description("How close to approach a log before mining.")
        .defaultValue(4.0).range(2.5, 5.0).sliderRange(2.5, 5.0).build());
    private final Setting<Double> turnSpeed = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("turn-speed").description("Maximum camera rotation per tick.")
        .defaultValue(8.0).range(1.0, 30.0).sliderRange(1.0, 20.0).build());
    private final Setting<Boolean> pauseWhenHurt = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("pause-when-hurt").description("Pause gathering briefly after taking damage.")
        .defaultValue(true).build());

    private BlockPos target;
    private float lastHealth;
    private int hurtPause;

    public SurvivalProgression() {
        super(AddonTemplate.CATEGORY, "survival-progression",
            "Autonomously gathers starter wood as the first stage of survival progression. Later stages will add crafting, mining and equipment upgrades.");
    }

    @Override
    public void onActivate() {
        target = null;
        hurtPause = 0;
        if (mc.player != null) lastHealth = mc.player.getHealth();
    }

    @Override
    public void onDeactivate() {
        target = null;
        stopMovement();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.options == null) return;

        if (pauseWhenHurt.get()) {
            float health = mc.player.getHealth();
            if (health < lastHealth) hurtPause = 40;
            lastHealth = health;
        }
        if (hurtPause > 0) {
            hurtPause--;
            stopMovement();
            return;
        }

        if (countLogs() >= woodTarget.get()) {
            stopMovement();
            target = null;
            return;
        }

        if (target == null || !isLog(target) || !BlockUtils.canBreak(target, mc.level.getBlockState(target))) {
            target = findNearestLog();
        }
        if (target == null) {
            stopMovement();
            return;
        }

        double distanceSq = mc.player.distanceToSqr(
            target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
        if (distanceSq > approachDistance.get() * approachDistance.get()) {
            walkTo(target);
        } else {
            stopMovement();
            aimAt(target);
            BlockUtils.breakBlock(target, true);
            if (mc.level.getBlockState(target).isAir()) target = null;
        }
    }

    private int countLogs() {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(net.minecraft.world.item.Items.OAK_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.SPRUCE_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.BIRCH_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.JUNGLE_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.ACACIA_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.DARK_OAK_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.MANGROVE_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.CHERRY_LOG)
                || !stack.isEmpty() && stack.is(net.minecraft.world.item.Items.PALE_OAK_LOG)) count += stack.getCount();
        }
        return count;
    }

    private BlockPos findNearestLog() {
        BlockPos origin = mc.player.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        int radius = scanRadius.get();
        int yRange = verticalRange.get();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -yRange; y <= yRange; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (!isLog(pos)) continue;
                    BlockState state = mc.level.getBlockState(pos);
                    if (!BlockUtils.canBreak(pos, state)) continue;
                    double distance = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = pos.immutable();
                    }
                }
            }
        }
        return best;
    }

    private boolean isLog(BlockPos pos) {
        return mc.level != null && mc.level.getBlockState(pos).is(BlockTags.LOGS);
    }

    private void walkTo(BlockPos pos) {
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        rotateToward(yaw, targetPitch(pos));
        mc.options.keyUp.setDown(true);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(mc.player.horizontalCollision);
    }

    private void aimAt(BlockPos pos) {
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        rotateToward(yaw, targetPitch(pos));
    }

    private float targetPitch(BlockPos pos) {
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dy = pos.getY() + 0.5 - mc.player.getEyeY();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        return (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private void rotateToward(float yaw, float pitch) {
        float maxTurn = turnSpeed.get().floatValue();
        float yawDelta = Mth.wrapDegrees(yaw - mc.player.getYRot());
        float pitchDelta = pitch - mc.player.getXRot();
        mc.player.setYRot(mc.player.getYRot() + Mth.clamp(yawDelta, -maxTurn, maxTurn));
        mc.player.setXRot(Mth.clamp(mc.player.getXRot() + Mth.clamp(pitchDelta, -maxTurn, maxTurn), -90.0f, 90.0f));
    }

    private void stopMovement() {
        if (mc.options == null) return;
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);
    }
}
