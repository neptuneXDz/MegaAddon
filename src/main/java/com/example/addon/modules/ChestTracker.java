package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;

import java.util.LinkedHashSet;
import java.util.Set;

public class ChestTracker extends Module {
    private final Setting<Boolean> render = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("render-markers").description("Draws a marker around containers opened during this session.")
        .defaultValue(true).build());
    private final Setting<Integer> maxTracked = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("maximum-tracked").description("Maximum number of container locations stored in memory.")
        .defaultValue(256).min(1).sliderRange(1, 1024).build());

    private final Set<BlockPos> locations = new LinkedHashSet<>();
    private Object lastScreen;

    public ChestTracker() {
        super(AddonTemplate.CATEGORY, "chest-tracker", "Remembers container block locations opened during the current world session.");
    }

    @Override
    public void onActivate() {
        locations.clear();
        lastScreen = null;
    }

    @Override
    public void onDeactivate() {
        locations.clear();
        lastScreen = null;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        Object screen = mc.gui.screen();
        if (!(screen instanceof AbstractContainerScreen<?>)) {
            lastScreen = screen;
            return;
        }
        if (screen == lastScreen) return;
        lastScreen = screen;

        if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit) {
            BlockPos pos = hit.getBlockPos().immutable();
            locations.add(pos);
            while (locations.size() > maxTracked.get()) {
                locations.remove(locations.iterator().next());
            }
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!render.get()) return;
        Color side = new Color(80, 180, 255, 28);
        Color line = new Color(80, 180, 255, 220);
        for (BlockPos pos : locations) {
            event.renderer.box(pos, side, line, ShapeMode.Sides, 0);
        }
    }
}
