package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;

import java.util.ArrayDeque;
import java.util.Deque;

/** A single module containing MegaAddon's local player visual effects. */
public class PlayerVfx extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgWings = settings.createGroup("Energy Wings");
    private final SettingGroup sgAfterImage = settings.createGroup("After Image");

    private final Setting<Boolean> energyWings = sgGeneral.add(new BoolSetting.Builder()
        .name("energy-wings").description("Render geometric energy wings behind your player.")
        .defaultValue(true).build());

    private final Setting<Boolean> afterImage = sgGeneral.add(new BoolSetting.Builder()
        .name("after-image").description("Leave fading copies of your previous positions.")
        .defaultValue(true).build());

    private final Setting<Boolean> wingsMovingOnly = sgWings.add(new BoolSetting.Builder()
        .name("moving-only").description("Only show wings while moving.")
        .defaultValue(false).build());

    private final Setting<Boolean> animateWings = sgWings.add(new BoolSetting.Builder()
        .name("animate").description("Gently animate the wing tips.")
        .defaultValue(true).build());

    private final Setting<Double> wingSpread = sgWings.add(new DoubleSetting.Builder()
        .name("spread").description("How far the wings extend to each side.")
        .defaultValue(1.15).min(0.4).sliderRange(0.4, 2.0).build());

    private final Setting<Double> wingHeight = sgWings.add(new DoubleSetting.Builder()
        .name("height").description("Vertical size of the wings.")
        .defaultValue(0.9).min(0.3).sliderRange(0.3, 1.6).build());

    private final Setting<Integer> featherCount = sgWings.add(new IntSetting.Builder()
        .name("feathers").description("Number of feather-like energy rays per wing.")
        .defaultValue(5).min(2).sliderRange(2, 9).build());

    private final Setting<SettingColor> wingColor = sgWings.add(new ColorSetting.Builder()
        .name("color").description("Energy wing colour.")
        .defaultValue(new SettingColor(70, 190, 255, 220)).build());

    private final Setting<SettingColor> wingAccent = sgWings.add(new ColorSetting.Builder()
        .name("accent").description("Accent colour for the outer wing edges.")
        .defaultValue(new SettingColor(180, 100, 255, 210)).build());

    private final Setting<Integer> copies = sgAfterImage.add(new IntSetting.Builder()
        .name("copies").description("Maximum number of afterimages to keep.")
        .defaultValue(7).min(2).sliderRange(2, 16).build());

    private final Setting<Integer> sampleInterval = sgAfterImage.add(new IntSetting.Builder()
        .name("sample-interval").description("Ticks between trail samples. Higher values are lighter.")
        .defaultValue(2).min(1).sliderRange(1, 6).build());

    private final Setting<Boolean> afterImageMovingOnly = sgAfterImage.add(new BoolSetting.Builder()
        .name("moving-only").description("Only create afterimages while moving.")
        .defaultValue(true).build());

    private final Setting<Boolean> filled = sgAfterImage.add(new BoolSetting.Builder()
        .name("filled").description("Draw a faint translucent fill inside each afterimage.")
        .defaultValue(false).build());

    private final Setting<SettingColor> trailColor = sgAfterImage.add(new ColorSetting.Builder()
        .name("trail-color").description("Colour of the afterimage trail.")
        .defaultValue(new SettingColor(80, 180, 255, 190)).build());

    private final Deque<Ghost> ghosts = new ArrayDeque<>();
    private int ticks;

    public PlayerVfx() {
        super(AddonTemplate.CATEGORY, "player-vfx", "Combines Energy Wings and After Image player visual effects. Client-side only.");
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
        if (!afterImage.get()) {
            ghosts.clear();
            return;
        }
        if (mc.player == null || mc.level == null) {
            ghosts.clear();
            return;
        }

        if (++ticks < sampleInterval.get()) return;
        ticks = 0;
        if (afterImageMovingOnly.get() && mc.player.getDeltaMovement().horizontalDistanceSqr() < 0.0025) return;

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
        if (mc.player == null || mc.level == null || mc.player.isInvisible()) return;

        if (energyWings.get() && (!wingsMovingOnly.get() || mc.player.getDeltaMovement().horizontalDistanceSqr() >= 0.0025)) {
            renderWings(event);
        }
        if (afterImage.get()) renderAfterImages(event);
    }

    private void renderWings(Render3DEvent event) {
        double yaw = Math.toRadians(mc.player.getYRot());
        double rightX = Math.cos(yaw), rightZ = Math.sin(yaw);
        double backX = Math.sin(yaw), backZ = -Math.cos(yaw);
        double flap = animateWings.get() ? Math.sin(mc.level.getGameTime() * 0.16) * 0.12 : 0;
        double rootX = mc.player.getX() + backX * 0.24;
        double rootY = mc.player.getY() + 1.28;
        double rootZ = mc.player.getZ() + backZ * 0.24;
        double spread = wingSpread.get(), height = wingHeight.get();
        SettingColor main = wingColor.get(), edge = wingAccent.get();

        for (int side : new int[]{-1, 1}) {
            double tipX = rootX + rightX * side * spread + backX * 0.10;
            double tipY = rootY + height + flap;
            double tipZ = rootZ + rightZ * side * spread + backZ * 0.10;
            double outerX = rootX + rightX * side * spread * 0.92 + backX * 0.16;
            double outerY = rootY + height * 0.34 + flap * 0.35;
            double outerZ = rootZ + rightZ * side * spread * 0.92 + backZ * 0.16;

            event.renderer.line(rootX, rootY, rootZ, tipX, tipY, tipZ, main);
            event.renderer.line(rootX, rootY, rootZ, outerX, outerY, outerZ, edge);
            event.renderer.line(outerX, outerY, outerZ, tipX, tipY, tipZ, edge);

            int count = featherCount.get();
            for (int i = 0; i < count; i++) {
                double t = (i + 1.0) / (count + 1.0);
                double baseX = rootX + (tipX - rootX) * t;
                double baseY = rootY + (tipY - rootY) * t;
                double baseZ = rootZ + (tipZ - rootZ) * t;
                double featherT = Math.min(1.0, t + 0.28);
                double endX = rootX + (outerX - rootX) * featherT;
                double endY = rootY + (outerY - rootY) * featherT - 0.10;
                double endZ = rootZ + (outerZ - rootZ) * featherT;
                event.renderer.line(baseX, baseY, baseZ, endX, endY, endZ, main);
            }
        }
    }

    private void renderAfterImages(Render3DEvent event) {
        if (ghosts.isEmpty()) return;
        SettingColor base = trailColor.get();
        int index = 0, total = ghosts.size();
        for (Ghost ghost : ghosts) {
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
