package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Finds storage block entities in chunks already loaded by the client.
 * Tracers are purely visual and do not request or load additional chunks.
 */
public class StorageScanner extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> chunkRadius = sgGeneral.add(new IntSetting.Builder()
        .name("chunk-radius")
        .description("How many chunks around you to inspect. Only already-loaded chunks are checked.")
        .defaultValue(4).min(1).sliderRange(1, 8).build());

    private final Setting<Integer> scanInterval = sgGeneral.add(new IntSetting.Builder()
        .name("scan-interval")
        .description("Ticks between scans. Increase this to reduce client workload.")
        .defaultValue(40).min(10).sliderRange(10, 200).build());

    private final Setting<Integer> maxStorage = sgGeneral.add(new IntSetting.Builder()
        .name("maximum-storage")
        .description("Maximum number of storage locations remembered at once.")
        .defaultValue(512).min(16).sliderRange(16, 1024).build());

    private final Setting<Boolean> chests = sgGeneral.add(new BoolSetting.Builder()
        .name("chests")
        .description("Detect normal and trapped chests.")
        .defaultValue(true).build());

    private final Setting<Boolean> barrels = sgGeneral.add(new BoolSetting.Builder()
        .name("barrels")
        .description("Detect barrels.")
        .defaultValue(true).build());

    private final Setting<Boolean> shulkers = sgGeneral.add(new BoolSetting.Builder()
        .name("shulker-boxes")
        .description("Detect placed shulker boxes.")
        .defaultValue(true).build());

    private final Setting<Boolean> renderBoxes = sgRender.add(new BoolSetting.Builder()
        .name("storage-boxes")
        .description("Draw a box around detected storage blocks.")
        .defaultValue(true).build());

    private final Setting<Boolean> tracers = sgRender.add(new BoolSetting.Builder()
        .name("tracers")
        .description("Draw a line from your position to each detected storage block.")
        .defaultValue(true).build());

    private final Setting<Integer> tracerDistance = sgRender.add(new IntSetting.Builder()
        .name("tracer-distance")
        .description("Maximum distance in blocks at which storage tracers are drawn.")
        .defaultValue(256).min(16).sliderRange(16, 512).build());

    private final Setting<SettingColor> storageColor = sgRender.add(new ColorSetting.Builder()
        .name("storage-color")
        .description("Color used for storage boxes and tracers.")
        .defaultValue(new SettingColor(80, 190, 255, 220)).build());

    private final Set<BlockPos> foundStorage = new LinkedHashSet<>();
    private int ticks;

    public StorageScanner() {
        super(AddonTemplate.CATEGORY, "storage-scanner",
            "Finds loaded chests, barrels and shulker boxes, with tracers pointing to them.");
    }

    @Override
    public void onActivate() {
        ticks = 0;
        foundStorage.clear();
    }

    @Override
    public void onDeactivate() {
        foundStorage.clear();
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        foundStorage.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (++ticks < scanInterval.get()) return;
        ticks = 0;

        int centerX = mc.player.blockPosition().getX() >> 4;
        int centerZ = mc.player.blockPosition().getZ() >> 4;
        int radius = chunkRadius.get();

        for (int x = centerX - radius; x <= centerX + radius; x++) {
            for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                // false is important: never force-load chunks just to scan them.
                LevelChunk chunk = mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;

                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (isStorage(blockEntity)) {
                        foundStorage.add(blockEntity.getBlockPos().immutable());
                    }
                }
            }
        }

        while (foundStorage.size() > maxStorage.get()) {
            foundStorage.remove(foundStorage.iterator().next());
        }
    }

    private boolean isStorage(BlockEntity blockEntity) {
        return (chests.get() && blockEntity instanceof ChestBlockEntity)
            || (barrels.get() && blockEntity instanceof BarrelBlockEntity)
            || (shulkers.get() && blockEntity instanceof ShulkerBoxBlockEntity);
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || mc.level == null || foundStorage.isEmpty()) return;

        SettingColor color = storageColor.get();
        double maxDistanceSquared = tracerDistance.get() * (double) tracerDistance.get();
        double startX = mc.player.getX();
        double startY = mc.player.getEyeY();
        double startZ = mc.player.getZ();

        for (BlockPos pos : foundStorage) {
            double targetX = pos.getX() + 0.5;
            double targetY = pos.getY() + 0.5;
            double targetZ = pos.getZ() + 0.5;
            double dx = targetX - startX;
            double dy = targetY - startY;
            double dz = targetZ - startZ;
            if (dx * dx + dy * dy + dz * dz > maxDistanceSquared) continue;

            if (renderBoxes.get()) {
                event.renderer.box(pos, new meteordevelopment.meteorclient.utils.render.color.Color(color.r, color.g, color.b, 35),
                    color, ShapeMode.Both, 0);
            }
            if (tracers.get()) {
                event.renderer.line(startX, startY, startZ, targetX, targetY, targetZ, color);
            }
        }
    }
}
