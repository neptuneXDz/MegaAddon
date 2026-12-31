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

import java.util.ArrayDeque;
import java.util.Deque;

/** Draws fading positional silhouettes behind the local player. */
public class AfterImage extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> copies = sgGeneral.add(new IntSetting.Builder()
        .name("copies").description("Maximum number of afterimages to keep.")
        .defaultValue(7).min(2).sliderRange(2, 16).build());

    private final Setting<Integer> sampleInterval = sgGeneral.add(new IntSetting.Builder()
        .name("sample-interval").description("Ticks between trail samples. Higher values are lighter.")
        .defaultValue(2).min(1).sliderRange(1, 6).build());

    private final Setting<Boolean> movingOnly = sgGeneral.add(new BoolSetting.Builder()
        .name("moving-only").description("Only create afterimages while moving.")
        .defaultValue(true).build());

    private final Setting<Boolean> filled = sgRender.add(new BoolSetting.Builder()
        .name("filled").description("Draw a faint translucent fill inside each afterimage.")
        .defaultValue(false).build());

    private final Setting<SettingColor> trailColor = sgRender.add(new ColorSetting.Builder()
        .name("trail-color").description("Colour of the afterimage trail.")
        .defaultValue(new SettingColor(80, 180, 255, 190)).build());

    private final Deque<Ghost> ghosts = new ArrayDeque<>();
    private int ticks;

    public AfterImage() {
        super(AddonTemplate.CATEGORY, "after-image", "Leaves a fading trail of your previous positions. Client-side only.");
    }

    @Override
    public void onActivate() {
        ghosts.clear();
        ticks = 0;
    }

    @Override
    public void onDeactivate() {
        ghosts.clear();
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        ghosts.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) {
            ghosts.clear();
            return;
        }

        if (++ticks < sampleInterval.get()) return;
        ticks = 0;

        if (movingOnly.get() && mc.player.getDeltaMovement().horizontalDistanceSqr() < 0.0025) return;

        Ghost newest = new Ghost(mc.player.getX(), mc.player.getY(), mc.player.getZ());
        if (!ghosts.isEmpty()) {
            Ghost previous = ghosts.peekLast();
            double dx = newest.x - previous.x, dy = newest.y - previous.y, dz = newest.z - previous.z;
            if (dx * dx + dy * dy + dz * dz < 0.0064) return;
        }

        ghosts.addLast(newest);
        while (ghosts.size() > copies.get()) ghosts.removeFirst();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || ghosts.isEmpty()) return;

        SettingColor base = trailColor.get();
        int index = 0;
        int total = ghosts.size();
        for (Ghost ghost : ghosts) {
            // Older positions are more transparent; the newest image is strongest.
            double age = (index + 1.0) / total;
            int alpha = Math.max(12, (int) (base.a * age * 0.72));
            SettingColor line = new SettingColor(base.r, base.g, base.b, alpha);
            SettingColor side = new SettingColor(base.r, base.g, base.b, filled.get() ? Math.max(4, alpha / 7) : 0);
            event.renderer.box(ghost.x - 0.30, ghost.y, ghost.z - 0.30,
                ghost.x + 0.30, ghost.y + 1.80, ghost.z + 0.30,
                side, line, filled.get() ? ShapeMode.Both : ShapeMode.Lines, 0);
            index++;
        }
    }

    private record Ghost(double x, double y, double z) {}
}
