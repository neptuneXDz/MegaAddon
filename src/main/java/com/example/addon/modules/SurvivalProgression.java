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
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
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
        super(AddonTemplate.CATEGORY, "survival", "Autonomously gathers starter wood as the first stage of survival progression. Later stages will add crafting, mining and equipment upgrades.");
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

        // Finish this milestone as soon as a crafting table is in the inventory.
        if (hasCraftingTable()) {
            stopMovement();
            target = null;
            return;
        }

        // Convert gathered logs into planks, then use four planks in the 2x2 inventory grid.
        if (countLogs() > 0) {
            stopMovement();
            craftPlanksFromLog();
            return;
        }
        if (countPlanks() >= 4) {
            stopMovement();
            craftCraftingTable();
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

    private int countPlanks() {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(ItemTags.PLANKS)) count += stack.getCount();
        }
        return count;
    }

    private boolean hasCraftingTable() {
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            if (mc.player.getInventory().getItem(i).is(Items.CRAFTING_TABLE)) return true;
        }
        return false;
    }

    private int findInventoryMenuSlot(net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag) {
        var menu = mc.player.inventoryMenu;
        for (int slot = 9; slot <= 44; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (!stack.isEmpty() && stack.is(tag)) return slot;
        }
        return -1;
    }

    private boolean craftingGridIsEmpty() {
        var menu = mc.player.inventoryMenu;
        if (!menu.getCarried().isEmpty()) return false;
        for (int slot = 1; slot <= 4; slot++) {
            if (!menu.getSlot(slot).getItem().isEmpty()) return false;
        }
        return true;
    }

    private void clickInventorySlot(int slot, int button, ContainerInput type) {
        mc.gameMode.handleContainerInput(
            mc.player.inventoryMenu.containerId, slot, button, type, mc.player);
    }

    private void craftPlanksFromLog() {
        if (!craftingGridIsEmpty()) return;
        int logSlot = findInventoryMenuSlot(ItemTags.LOGS);
        if (logSlot == -1) return;

        // Right-click picks up one log; place it in the 2x2 grid and shift-click the recipe result.
        clickInventorySlot(logSlot, 1, ContainerInput.PICKUP);
        clickInventorySlot(1, 0, ContainerInput.PICKUP);
        clickInventorySlot(0, 0, ContainerInput.QUICK_MOVE);
    }

    private void craftCraftingTable() {
        if (!craftingGridIsEmpty()) return;
        int plankSlot = findInventoryMenuSlot(ItemTags.PLANKS);
        if (plankSlot == -1 || mc.player.inventoryMenu.getSlot(plankSlot).getItem().getCount() < 4) return;

        // Pick up the plank stack, place one plank in each 2x2 slot, then return the remainder.
        clickInventorySlot(plankSlot, 0, ContainerInput.PICKUP);
        for (int slot = 1; slot <= 4; slot++) clickInventorySlot(slot, 1, ContainerInput.PICKUP);
        clickInventorySlot(plankSlot, 0, ContainerInput.PICKUP);
        clickInventorySlot(0, 0, ContainerInput.QUICK_MOVE);
    }

    private int countLogs() {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(ItemTags.LOGS)) count += stack.getCount();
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
