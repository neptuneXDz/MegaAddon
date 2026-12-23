package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.DoAttackEvent;
import meteordevelopment.meteorclient.events.entity.player.DoItemUseEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.BlockUpdateEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

public class AreaTools extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgAutoDig = settings.createGroup("Auto Dig");
    private final SettingGroup sgGrief = settings.createGroup("Grief Detection");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Choose what AreaTools does inside the selected area.")
        .defaultValue(Mode.AutoDig)
        .build());

    private final Setting<Boolean> selectArea = sgGeneral.add(new BoolSetting.Builder()
        .name("select-area")
        .description("Enable corner selection: right-click the first corner, then left-click the second.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> chatNotifications = sgGeneral.add(new BoolSetting.Builder()
        .name("chat-notifications")
        .description("Send selection, mining and detected-change messages to chat.")
        .defaultValue(true)
        .build());

    private final Setting<Integer> maxAreaBlocks = sgAutoDig.add(new IntSetting.Builder()
        .name("maximum-area-blocks")
        .description("Safety limit for the total volume Auto Dig will scan.")
        .defaultValue(8192)
        .min(1)
        .sliderRange(512, 32768)
        .visible(() -> mode.get() == Mode.AutoDig)
        .build());

    private final Setting<Boolean> skipBlockEntities = sgAutoDig.add(new BoolSetting.Builder()
        .name("skip-block-entities")
        .description("Do not mine chests, furnaces and other blocks with block entities.")
        .defaultValue(true)
        .visible(() -> mode.get() == Mode.AutoDig)
        .build());

    private final Setting<Boolean> renderSelection = sgRender.add(new BoolSetting.Builder()
        .name("render-selection")
        .description("Draw the selected cuboid in the world.")
        .defaultValue(true)
        .build());

    private final Setting<SettingColor> sideColor = sgRender.add(new ColorSetting.Builder()
        .name("side-color")
        .description("Colour of the selected area's faces.")
        .defaultValue(new SettingColor(70, 160, 255, 30))
        .build());

    private final Setting<SettingColor> lineColor = sgRender.add(new ColorSetting.Builder()
        .name("line-color")
        .description("Colour of the selected area's outline.")
        .defaultValue(new SettingColor(70, 160, 255, 230))
        .build());

    private BlockPos firstCorner;
    private BlockPos secondCorner;
    private final List<BlockPos> pendingBlocks = new ArrayList<>();
    private BlockPos activeTarget;
    private boolean autoDigPrepared;
    private boolean areaTooLarge;

    public AreaTools() {
        super(AddonTemplate.CATEGORY, "area-tools",
            "Selects a cuboid for automatic mining or client-side block-change detection.");
    }

    @Override
    public void onActivate() {
        firstCorner = null;
        secondCorner = null;
        pendingBlocks.clear();
        activeTarget = null;
        autoDigPrepared = false;
        areaTooLarge = false;
        selectArea.set(true);
        message("Right-click the first corner, then left-click the second corner.");
    }

    @Override
    public void onDeactivate() {
        if (mc.gameMode != null && activeTarget != null) mc.gameMode.stopDestroyBlock();
        pendingBlocks.clear();
        activeTarget = null;
    }

    @EventHandler
    private void onFirstCorner(DoItemUseEvent event) {
        if (!selectArea.get() || mc.player == null || !(mc.hitResult instanceof BlockHitResult hit)) return;

        event.setCancelled(true);
        firstCorner = hit.getBlockPos().immutable();
        secondCorner = null;
        pendingBlocks.clear();
        activeTarget = null;
        autoDigPrepared = false;
        message("First corner set at " + format(firstCorner) + ". Left-click the second corner.");
    }

    @EventHandler
    private void onSecondCorner(DoAttackEvent event) {
        if (!selectArea.get() || mc.player == null) return;

        event.setCancelled(true);
        if (firstCorner == null) {
            message("Set the first corner first by right-clicking a block.");
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit)) {
            message("Look at a block to set the second corner.");
            return;
        }

        secondCorner = hit.getBlockPos().immutable();
        selectArea.set(false);
        pendingBlocks.clear();
        activeTarget = null;
        autoDigPrepared = false;
        areaTooLarge = false;
        message("Area selected: " + dimensions() + " blocks. Mode: " + mode.get() + ".");
        if (mode.get() == Mode.AutoDig) prepareAutoDig();
        else message("Grief Detection is monitoring block changes in this area.");
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (mode.get() != Mode.GriefDetection || !hasSelection() || !inside(event.pos)) return;

        String action;
        if (event.oldState.isAir() && !event.newState.isAir()) {
            action = "placed " + event.newState.getBlock().getName().getString();
        } else if (!event.oldState.isAir() && event.newState.isAir()) {
            action = "broke " + event.oldState.getBlock().getName().getString();
        } else if (!event.oldState.equals(event.newState)) {
            action = "changed " + event.oldState.getBlock().getName().getString()
                + " to " + event.newState.getBlock().getName().getString();
        } else {
            return;
        }

        message("Detected " + action + " at " + format(event.pos) + " (player unknown).");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mode.get() != Mode.AutoDig || !hasSelection() || mc.player == null || mc.level == null) return;
        if (!autoDigPrepared) prepareAutoDig();
        if (areaTooLarge) return;
        if (pendingBlocks.isEmpty()) {
            message("Auto Dig finished: no remaining breakable blocks in the selected area.");
            toggle();
            return;
        }

        if (activeTarget != null) {
            BlockState state = mc.level.getBlockState(activeTarget);
            if (state.isAir() || (skipBlockEntities.get() && mc.level.getBlockEntity(activeTarget) != null)
                || !BlockUtils.canBreak(activeTarget, state)) {
                pendingBlocks.remove(activeTarget);
                activeTarget = null;
            } else if (inReach(activeTarget)) {
                BlockUtils.breakBlock(activeTarget, true);
                return;
            } else {
                activeTarget = null;
            }
        }

        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (BlockPos pos : pendingBlocks) {
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir() || (skipBlockEntities.get() && mc.level.getBlockEntity(pos) != null)
                || !BlockUtils.canBreak(pos, state)) continue;

            double distance = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            if (distance <= 25.0 && distance < nearestDistance) {
                nearest = pos;
                nearestDistance = distance;
            }
        }

        if (nearest != null) {
            activeTarget = nearest;
            BlockUtils.breakBlock(activeTarget, true);
        } else {
            // Remove positions which have already become air or cannot be mined.
            pendingBlocks.removeIf(pos -> {
                BlockState state = mc.level.getBlockState(pos);
                return state.isAir() || (skipBlockEntities.get() && mc.level.getBlockEntity(pos) != null)
                    || !BlockUtils.canBreak(pos, state);
            });
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!renderSelection.get() || !hasSelection()) return;

        int minX = Math.min(firstCorner.getX(), secondCorner.getX());
        int minY = Math.min(firstCorner.getY(), secondCorner.getY());
        int minZ = Math.min(firstCorner.getZ(), secondCorner.getZ());
        int maxX = Math.max(firstCorner.getX(), secondCorner.getX()) + 1;
        int maxY = Math.max(firstCorner.getY(), secondCorner.getY()) + 1;
        int maxZ = Math.max(firstCorner.getZ(), secondCorner.getZ()) + 1;

        event.renderer.box(minX, minY, minZ, maxX, maxY, maxZ,
            sideColor.get(), lineColor.get(), ShapeMode.Both, 0);
    }

    private void prepareAutoDig() {
        autoDigPrepared = true;
        pendingBlocks.clear();
        activeTarget = null;
        if (!hasSelection() || mc.level == null) return;

        int minX = Math.min(firstCorner.getX(), secondCorner.getX());
        int minY = Math.min(firstCorner.getY(), secondCorner.getY());
        int minZ = Math.min(firstCorner.getZ(), secondCorner.getZ());
        int maxX = Math.max(firstCorner.getX(), secondCorner.getX());
        int maxY = Math.max(firstCorner.getY(), secondCorner.getY());
        int maxZ = Math.max(firstCorner.getZ(), secondCorner.getZ());

        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume > maxAreaBlocks.get()) {
            message("Selected area contains " + volume + " blocks; maximum-area-blocks is " + maxAreaBlocks.get() + ". Increase the limit or select a smaller area.");
            areaTooLarge = true;
            return;
        }

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pendingBlocks.add(new BlockPos(x, y, z));
                }
            }
        }
        message("Auto Dig queued " + pendingBlocks.size() + " positions. Move within 5 blocks of the area to mine.");
    }

    private boolean inReach(BlockPos pos) {
        return mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 25.0;
    }

    private boolean inside(BlockPos pos) {
        return pos.getX() >= Math.min(firstCorner.getX(), secondCorner.getX())
            && pos.getX() <= Math.max(firstCorner.getX(), secondCorner.getX())
            && pos.getY() >= Math.min(firstCorner.getY(), secondCorner.getY())
            && pos.getY() <= Math.max(firstCorner.getY(), secondCorner.getY())
            && pos.getZ() >= Math.min(firstCorner.getZ(), secondCorner.getZ())
            && pos.getZ() <= Math.max(firstCorner.getZ(), secondCorner.getZ());
    }

    private boolean hasSelection() {
        return firstCorner != null && secondCorner != null;
    }

    private String dimensions() {
        int x = Math.abs(firstCorner.getX() - secondCorner.getX()) + 1;
        int y = Math.abs(firstCorner.getY() - secondCorner.getY()) + 1;
        int z = Math.abs(firstCorner.getZ() - secondCorner.getZ()) + 1;
        return x + " x " + y + " x " + z;
    }

    private String format(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private void message(String text) {
        if (chatNotifications.get()) ChatUtils.sendMsg(Component.literal("[AreaTools] " + text));
    }

    private enum Mode {
        AutoDig,
        GriefDetection
    }
}
