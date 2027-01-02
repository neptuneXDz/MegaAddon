package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Places ordinary inventory blocks in front of the player's feet using the
 * normal client interaction path. It does not spoof packets or alter movement.
 */
public class GrimBridge extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgSafety = settings.createGroup("Safety");

    private final Setting<Boolean> autoSwitch = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-switch")
        .description("Switch to a usable block in the hotbar when needed.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("place-delay")
        .description("Minimum number of ticks between placement attempts.")
        .defaultValue(1)
        .range(0, 10)
        .sliderRange(0, 5)
        .build()
    );

    private final Setting<Boolean> onlyWhileMoving = sgSafety.add(new BoolSetting.Builder()
        .name("only-while-moving")
        .description("Only place while a movement key is being held.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> requireGround = sgSafety.add(new BoolSetting.Builder()
        .name("require-ground")
        .description("Only attempt placement while grounded.")
        .defaultValue(false)
        .build()
    );

    private int ticksSincePlace;
    private int lastSlot = -1;

    public GrimBridge() {
        super(AddonTemplate.CATEGORY, "grim-bridge",
            "Automatically places inventory blocks ahead of your feet using normal block interactions.");
    }

    @Override
    public void onActivate() {
        ticksSincePlace = delay.get();
        lastSlot = -1;
    }

    @Override
    public void onDeactivate() {
        restoreSlot();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;
        if (onlyWhileMoving.get() && !isMoving()) return;
        if (requireGround.get() && !mc.player.onGround()) return;

        if (ticksSincePlace < delay.get()) {
            ticksSincePlace++;
            return;
        }

        Direction forward = getForwardDirection();
        BlockPos target = mc.player.blockPosition().below().relative(forward);
        if (!mc.level.getBlockState(target).canBeReplaced()) return;

        int slot = findBlockSlot();
        if (slot < 0) return;

        if (slot != mc.player.getInventory().getSelectedSlot()) {
            if (!autoSwitch.get()) return;
            if (lastSlot < 0) lastSlot = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot(slot);
        }

        if (placeAt(target)) ticksSincePlace = 0;
    }

    private boolean placeAt(BlockPos target) {
        Direction[] sides = {
            Direction.DOWN, Direction.NORTH, Direction.SOUTH,
            Direction.EAST, Direction.WEST, Direction.UP
        };

        for (Direction side : sides) {
            BlockPos support = target.relative(side);
            BlockState state = mc.level.getBlockState(support);
            Direction clickedFace = side.getOpposite();
            if (state.isAir() || !state.isFaceSturdy(mc.level, support, clickedFace)) continue;

            Vec3 hit = Vec3.atCenterOf(support).add(
                clickedFace.getStepX() * 0.5,
                clickedFace.getStepY() * 0.5,
                clickedFace.getStepZ() * 0.5
            );
            BlockHitResult result = new BlockHitResult(hit, clickedFace, support, false);
            InteractionResult interaction = mc.gameMode.useItemOn(
                mc.player, InteractionHand.MAIN_HAND, result
            );
            if (interaction.consumesAction()) return true;
        }

        return false;
    }

    private int findBlockSlot() {
        int selected = mc.player.getInventory().getSelectedSlot();
        if (isBlock(mc.player.getInventory().getItem(selected))) return selected;
        if (!autoSwitch.get()) return -1;

        for (int i = 0; i < 9; i++) {
            if (isBlock(mc.player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private boolean isBlock(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem;
    }

    private Direction getForwardDirection() {
        float yaw = mc.player.getYRot();
        double radians = Math.toRadians(yaw);
        double x = -Math.sin(radians);
        double z = Math.cos(radians);
        return Math.abs(x) > Math.abs(z)
            ? (x > 0 ? Direction.EAST : Direction.WEST)
            : (z > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    private boolean isMoving() {
        return mc.options.keyUp.isDown() || mc.options.keyDown.isDown()
            || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown();
    }

    private void restoreSlot() {
        if (lastSlot < 0 || mc.player == null) return;
        mc.player.getInventory().setSelectedSlot(lastSlot);
        lastSlot = -1;
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        lastSlot = -1;
        ticksSincePlace = 0;
    }
}
