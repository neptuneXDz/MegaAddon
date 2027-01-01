package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

public class OreGlow extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> radius = sgGeneral.add(new IntSetting.Builder()
        .name("scan-radius")
        .description("Horizontal distance around you to search for selected ores.")
        .defaultValue(8)
        .min(2)
        .sliderRange(2, 16)
        .build());

    private final Setting<Integer> scanInterval = sgGeneral.add(new IntSetting.Builder()
        .name("scan-interval")
        .description("Ticks between scans. Higher values reduce CPU usage.")
        .defaultValue(12)
        .min(2)
        .sliderRange(2, 40)
        .build());

    private final Setting<Integer> maxOres = sgGeneral.add(new IntSetting.Builder()
        .name("maximum-markers")
        .description("Maximum number of ore blocks kept and rendered at once.")
        .defaultValue(96)
        .min(8)
        .sliderRange(8, 256)
        .build());

    private final Setting<List<Block>> ores = sgGeneral.add(new BlockListSetting.Builder()
        .name("ores")
        .description("Ore blocks to highlight.")
        .defaultValue(List.of(
            Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE,
            Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
            Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
            Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
            Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE,
            Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
            Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
            Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
            Blocks.NETHER_GOLD_ORE, Blocks.NETHER_QUARTZ_ORE,
            Blocks.ANCIENT_DEBRIS
        ))
        .build());

    private final Setting<SettingColor> sideColor = sgRender.add(new ColorSetting.Builder()
        .name("side-color")
        .description("Subtle fill colour for highlighted ore blocks.")
        .defaultValue(new SettingColor(155, 70, 255, 24))
        .build());

    private final Setting<SettingColor> lineColor = sgRender.add(new ColorSetting.Builder()
        .name("line-color")
        .description("Outline colour for highlighted ore blocks.")
        .defaultValue(new SettingColor(155, 70, 255, 220))
        .build());

    private final List<BlockPos> foundOres = new ArrayList<>();
    private final List<BlockPos> scanResults = new ArrayList<>();
    private BlockPos scanOrigin;
    private int scanRadius;
    private int scanVertical;
    private int scanCursor;
    private int scanVolume;
    private int ticksUntilScan;

    private final Setting<Integer> blocksPerTick = sgGeneral.add(new IntSetting.Builder()
        .name("blocks-per-tick")
        .description("Maximum blocks checked per tick. Lower values spread scanning work over more ticks.")
        .defaultValue(256)
        .min(32)
        .sliderRange(32, 1024)
        .build());

    public OreGlow() {
        super(AddonTemplate.CATEGORY, "ore-glow", "Highlights selected ore blocks in nearby loaded terrain.");
    }

    @Override
    public void onActivate() {
        foundOres.clear();
        startScan();
    }

    @Override
    public void onDeactivate() {
        foundOres.clear();
        scanResults.clear();
        scanOrigin = null;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) {
            foundOres.clear();
            scanResults.clear();
            scanOrigin = null;
            return;
        }

        if (scanOrigin == null) {
            if (ticksUntilScan > 0) ticksUntilScan--;
            else startScan();
            return;
        }

        // If the player travels far while a large scan is being processed, restart
        // around the new position instead of publishing markers from a stale location.
        int refreshDistance = Math.max(4, scanRadius / 2);
        if (mc.player.blockPosition().distSqr(scanOrigin) > (long) refreshDistance * refreshDistance) {
            startScan();
            return;
        }

        processScanBatch();
    }

    private void startScan() {
        if (mc.player == null || mc.level == null || ores.get().isEmpty()) {
            scanOrigin = null;
            foundOres.clear();
            return;
        }

        scanOrigin = mc.player.blockPosition().immutable();
        scanRadius = radius.get();
        scanVertical = Math.max(4, scanRadius / 2);
        int width = scanRadius * 2 + 1;
        int height = scanVertical * 2 + 1;
        scanVolume = width * width * height;
        scanCursor = 0;
        scanResults.clear();
    }

    private void processScanBatch() {
        int width = scanRadius * 2 + 1;
        int plane = width * width;
        int end = Math.min(scanVolume, scanCursor + blocksPerTick.get());
        List<Block> selected = ores.get();
        int markerLimit = maxOres.get();

        while (scanCursor < end && scanResults.size() < markerLimit) {
            int index = scanCursor++;
            int y = index / plane;
            int remainder = index % plane;
            int x = remainder / width;
            int z = remainder % width;
            BlockPos pos = new BlockPos(
                scanOrigin.getX() - scanRadius + x,
                scanOrigin.getY() - scanVertical + y,
                scanOrigin.getZ() - scanRadius + z
            );

            // hasChunkAt only checks availability; it does not load missing chunks.
            if (!mc.level.hasChunkAt(pos)) continue;
            if (selected.contains(mc.level.getBlockState(pos).getBlock())) scanResults.add(pos);
        }

        if (scanCursor >= scanVolume || scanResults.size() >= markerLimit) {
            foundOres.clear();
            foundOres.addAll(scanResults);
            scanResults.clear();
            scanOrigin = null;
            ticksUntilScan = scanInterval.get();
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.level == null || foundOres.isEmpty()) return;
        for (BlockPos pos : foundOres) {
            event.renderer.box(pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1,
                sideColor.get(), lineColor.get(), ShapeMode.Both, 0);
        }
    }
}
