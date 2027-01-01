package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lightweight MegaAddon port inspired by Trouser-Streak's BaseFinder.
 * It flags loaded chunks containing multiple user-selected utility/storage blocks.
 * Results are local heuristics, not proof that a chunk contains a player base.
 */
public class BaseFinder extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> scanRange = sgGeneral.add(new IntSetting.Builder()
        .name("scan-range")
        .description("Chunk radius around you to inspect. Only currently loaded chunks are examined.")
        .defaultValue(4).min(1).sliderRange(1, 12).build());

    private final Setting<Integer> scanInterval = sgGeneral.add(new IntSetting.Builder()
        .name("scan-interval")
        .description("Ticks between scans. Higher values reduce client workload.")
        .defaultValue(60).min(20).sliderRange(20, 200).build());

    private final Setting<Integer> minimumMatches = sgGeneral.add(new IntSetting.Builder()
        .name("minimum-matches")
        .description("Number of selected block entities needed to flag a chunk.")
        .defaultValue(3).min(1).sliderRange(1, 30).build());

    private final Setting<Boolean> chatFeedback = sgGeneral.add(new BoolSetting.Builder()
        .name("chat-feedback")
        .description("Announce newly detected candidate chunks in chat.")
        .defaultValue(true).build());

    private final Setting<Boolean> renderChunks = sgGeneral.add(new BoolSetting.Builder()
        .name("render-chunks")
        .description("Draw a marker over detected candidate chunks.")
        .defaultValue(true).build());

    private final Setting<List<Block>> blocks = sgGeneral.add(new BlockListSetting.Builder()
        .name("blocks-to-detect")
        .description("Block entities counted as possible signs of player activity.")
        .defaultValue(
            Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL, Blocks.ENDER_CHEST,
            Blocks.SHULKER_BOX, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER,
            Blocks.BREWING_STAND, Blocks.ENCHANTING_TABLE, Blocks.ANVIL,
            Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL, Blocks.HOPPER,
            Blocks.DISPENSER, Blocks.DROPPER, Blocks.BEACON
        )
        .build());

    private final Set<ChunkPos> detected = new HashSet<>();
    private int ticks;

    public BaseFinder() {
        super(AddonTemplate.CATEGORY, "BaseFinder",
            "Finds loaded chunks with clusters of selected utility and storage blocks.");
    }

    @Override
    public void onActivate() {
        ticks = 0;
        detected.clear();
    }

    @Override
    public void onDeactivate() {
        detected.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (++ticks < scanInterval.get()) return;
        ticks = 0;

        int playerChunkX = mc.player.blockPosition().getX() >> 4;
        int playerChunkZ = mc.player.blockPosition().getZ() >> 4;
        int radius = scanRange.get();

        // Keep only nearby detections. This prevents old markers accumulating as
        // the player explores and avoids rendering candidate chunks far away.
        detected.removeIf(pos -> Math.abs(pos.getX() - playerChunkX) > radius
            || Math.abs(pos.getZ() - playerChunkZ) > radius);

        for (int x = playerChunkX - radius; x <= playerChunkX + radius; x++) {
            for (int z = playerChunkZ - radius; z <= playerChunkZ + radius; z++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                int matches = 0;

                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (blocks.get().contains(blockEntity.getBlockState().getBlock())) {
                        matches++;
                    }
                }

                if (matches >= minimumMatches.get()) {
                    ChunkPos pos = new ChunkPos(x, z);
                    if (detected.add(pos) && chatFeedback.get()) {
                        String confidence = matches >= 10 ? "high" : matches >= 6 ? "medium" : "low";
                        ChatUtils.sendMsg(Component.nullToEmpty(
                            "Possible base activity (" + confidence + " confidence) near X" + pos.getMiddleBlockX()
                                + ", Z" + pos.getMiddleBlockZ() + " (" + matches + " matching blocks)."));
                    }
                }
            }
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!renderChunks.get() || mc.player == null || mc.level == null) return;
        int minY = mc.level.getMinY();
        int maxY = mc.level.getMaxY();
        Color sides = new Color(255, 70, 70, 28);
        Color lines = new Color(255, 70, 70, 190);

        for (ChunkPos pos : detected) {
            double x = pos.getMinBlockX();
            double z = pos.getMinBlockZ();
            event.renderer.box(x, minY, z, x + 16, maxY, z + 16,
                sides, lines, ShapeMode.Sides, 0);
        }
    }
}
