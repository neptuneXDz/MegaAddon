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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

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

    private final Setting<Integer> predictionTicks = sgGeneral.add(new IntSetting.Builder()
        .name("prediction-ticks")
        .description("How far ahead to project horizontal movement when selecting a bridge block.")
        .defaultValue(3)
        .range(1, 8)
        .sliderRange(1, 6)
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
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (onlyWhileMoving.get() && !isMoving()) return;
        if (requireGround.get() && !mc.player.onGround()) return;

        if (ticksSincePlace < delay.get()) {
            ticksSincePlace++;
            return;
        }

        BlockPos target = getPredictedTarget();
        if (!mc.level.getBlockState(target).canBeReplaced()) return;

        // Use only the real face currently targeted by the player's crosshair.
        // Fabricating a hit vector can disagree with the server's ray trace.
        if (!(mc.hitResult instanceof BlockHitResult hit)) return;
        if (!hit.getBlockPos().relative(hit.getDirection()).equals(target)) return;

        int slot = findBlockSlot();
        if (slot < 0) return;

        if (slot != mc.player.getInventory().getSelectedSlot()) {
            if (!autoSwitch.get()) return;
            if (lastSlot < 0) lastSlot = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot(slot);
        }

        InteractionResult interaction = mc.gameMode.useItemOn(
            mc.player, InteractionHand.MAIN_HAND, hit
        );
        if (interaction.consumesAction()) ticksSincePlace = 0;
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

    private BlockPos getPredictedTarget() {
        // Transform movement input into world-space horizontal direction.
        double forward = (mc.options.keyUp.isDown() ? 1 : 0)
            - (mc.options.keyDown.isDown() ? 1 : 0);
        double right = (mc.options.keyRight.isDown() ? 1 : 0)
            - (mc.options.keyLeft.isDown() ? 1 : 0);

        float yaw = mc.player.getYRot();
        double radians = Math.toRadians(yaw);
        double x = right * Math.cos(radians) - forward * Math.sin(radians);
        double z = right * Math.sin(radians) + forward * Math.cos(radians);

        // Fall back to horizontal velocity when movement is externally driven.
        if (Math.abs(x) + Math.abs(z) < 0.01) {
            x = mc.player.getDeltaMovement().x;
            z = mc.player.getDeltaMovement().z;
        }

        // Project a few ticks ahead. The projected cell naturally handles
        // diagonal paths instead of snapping to one cardinal neighbour.
        double speed = Math.sqrt(x * x + z * z);
        if (speed > 0.0001) {
            double distance = Math.max(0.12, speed) * predictionTicks.get();
            x = x / speed * distance;
            z = z / speed * distance;
        }

        return new BlockPos(
            (int) Math.floor(mc.player.getX() + x),
            mc.player.blockPosition().getY() - 1,
            (int) Math.floor(mc.player.getZ() + z)
        );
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
