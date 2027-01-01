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
    private int ticks;

    public OreGlow() {
        super(AddonTemplate.CATEGORY, "ore-glow", "Highlights selected ore blocks in nearby loaded terrain.");
    }

    @Override
    public void onActivate() {
        ticks = 0;
        foundOres.clear();
        scan();
    }

    @Override
    public void onDeactivate() {
        foundOres.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) {
            foundOres.clear();
            return;
        }
        if (++ticks >= scanInterval.get()) {
            ticks = 0;
            scan();
        }
    }

    private void scan() {
        foundOres.clear();
        if (mc.player == null || mc.level == null || ores.get().isEmpty()) return;

        BlockPos origin = mc.player.blockPosition();
        int r = radius.get();
        int vertical = Math.max(4, r / 2);
        List<Block> selected = ores.get();

        // Stop as soon as the marker cap is reached; never request or load an absent chunk.
        for (int y = origin.getY() - vertical; y <= origin.getY() + vertical && foundOres.size() < maxOres.get(); y++) {
            for (int x = origin.getX() - r; x <= origin.getX() + r && foundOres.size() < maxOres.get(); x++) {
                for (int z = origin.getZ() - r; z <= origin.getZ() + r && foundOres.size() < maxOres.get(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.level.hasChunkAt(pos)) continue;
                    if (selected.contains(mc.level.getBlockState(pos).getBlock())) foundOres.add(pos.immutable());
                }
            }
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
