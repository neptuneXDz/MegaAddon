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
        .name("energy-wings").description("Render layered black and purple feathered wings behind your player.")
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
        .defaultValue(new SettingColor(12, 8, 22, 245)).build());

    private final Setting<SettingColor> wingAccent = sgWings.add(new ColorSetting.Builder()
        .name("accent").description("Accent colour for the outer wing edges.")
        .defaultValue(new SettingColor(155, 55, 235, 235)).build());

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
        double flap = animateWings.get() ? Math.sin(mc.level.getGameTime() * 0.10) * 0.025 : 0;
        double rootX = mc.player.getX() + backX * 0.31;
        double rootY = mc.player.getY() + 1.30;
        double rootZ = mc.player.getZ() + backZ * 0.31;
        double spread = wingSpread.get(), height = wingHeight.get();
        SettingColor black = wingColor.get(), purple = wingAccent.get();
        SettingColor deepPurple = new SettingColor(
            Math.max(0, purple.r * 3 / 5), Math.max(0, purple.g * 3 / 5),
            Math.max(0, purple.b * 3 / 5), Math.min(245, purple.a));

        // Broad, gently arched wings with rows of downward-hanging feathers.
        // The silhouette is intentionally rounded and layered, not a set of sharp spikes.
        final int feathers = Math.max(9, featherCount.get() + 4);
        for (int side : new int[]{-1, 1}) {
            // Continuous upper wing membrane, split into short panels to follow a soft arc.
            for (int i = 0; i < feathers - 1; i++) {
                double t0 = i / (double) (feathers - 1);
                double t1 = (i + 1) / (double) (feathers - 1);
                double u0 = spread * (0.04 + t0 * 0.98);
                double u1 = spread * (0.04 + t1 * 0.98);
                double v0 = height * (0.34 + Math.sin(t0 * Math.PI) * 0.13) + flap;
                double v1 = height * (0.34 + Math.sin(t1 * Math.PI) * 0.13) + flap;
                wingQuad(event, rootX, rootY, rootZ, rightX, rightZ, backX, backZ, side,
                    u0, v0 - height * 0.10, u1, v1 - height * 0.10,
                    u1, v1 + height * 0.035, u0, v0 + height * 0.035,
                    black, black, 0.025);
            }

            // Primary feathers: broad overlapping shapes hanging from the wing's trailing edge.
            for (int i = 0; i < feathers; i++) {
                double t = i / (double) (feathers - 1);
                double u = spread * (0.06 + t * 0.91);
                double top = height * (0.31 + Math.sin(t * Math.PI) * 0.13) + flap;
                double length = height * (0.30 + Math.sin(t * Math.PI) * 0.13) * (1.0 - t * 0.18);
                double lean = spread * (0.075 + t * 0.035);
                double width = spread * 0.105;

                // Dark outer feather gives each feather a clean black edge.
                wingQuad(event, rootX, rootY, rootZ, rightX, rightZ, backX, backZ, side,
                    u - width * 0.48, top - height * 0.015,
                    u + width * 0.48, top + height * 0.015,
                    u + lean + width * 0.42, top - length,
                    u + lean - width * 0.42, top - length * 0.94,
                    black, black, 0.045 + t * 0.004);

                // Purple inner vane leaves a visible black border and a soft feather-tip shape.
                wingQuad(event, rootX, rootY, rootZ, rightX, rightZ, backX, backZ, side,
                    u - width * 0.29, top - height * 0.025,
                    u + width * 0.29, top - height * 0.005,
                    u + lean + width * 0.20, top - length * 0.88,
                    u + lean - width * 0.20, top - length * 0.83,
                    (i % 2 == 0 ? purple : deepPurple),
                    (i % 2 == 0 ? deepPurple : purple), 0.058 + t * 0.004);
            }

            // Short upper coverts create a full shoulder and blend the feather roots together.
            for (int i = 0; i < feathers - 2; i++) {
                double t = i / (double) (feathers - 3);
                double u = spread * (0.10 + t * 0.72);
                double v = height * (0.36 + Math.sin(t * Math.PI) * 0.12) + flap;
                double len = spread * 0.19;
                wingQuad(event, rootX, rootY, rootZ, rightX, rightZ, backX, backZ, side,
                    u, v + height * 0.025,
                    u + spread * 0.12, v + height * 0.015,
                    u + len, v - height * 0.16,
                    u + len * 0.55, v - height * 0.18,
                    black, black, 0.075);
                wingQuad(event, rootX, rootY, rootZ, rightX, rightZ, backX, backZ, side,
                    u + spread * 0.035, v - height * 0.005,
                    u + spread * 0.095, v - height * 0.01,
                    u + len * 0.78, v - height * 0.13,
                    u + len * 0.52, v - height * 0.14,
                    purple, deepPurple, 0.088);
            }
        }
    }

    private void wingQuad(Render3DEvent event, double rx, double ry, double rz,
                          double rightX, double rightZ, double backX, double backZ, int side,
                          double u1, double v1, double u2, double v2,
                          double u3, double v3, double u4, double v4,
                          SettingColor c1, SettingColor c2, double depth) {
        double[] a = wingPoint(rx, ry, rz, rightX, rightZ, backX, backZ, side, u1, v1, depth);
        double[] b = wingPoint(rx, ry, rz, rightX, rightZ, backX, backZ, side, u2, v2, depth);
        double[] c = wingPoint(rx, ry, rz, rightX, rightZ, backX, backZ, side, u3, v3, depth);
        double[] d = wingPoint(rx, ry, rz, rightX, rightZ, backX, backZ, side, u4, v4, depth);
        event.renderer.quad(a[0], a[1], a[2], b[0], b[1], b[2],
            c[0], c[1], c[2], d[0], d[1], d[2], c1, c2, c2, c1);
    }

    private void wingLine(Render3DEvent event, double rx, double ry, double rz,
                          double rightX, double rightZ, double backX, double backZ, int side,
                          double u1, double v1, double u2, double v2,
                          SettingColor color, double depth) {
        double[] a = wingPoint(rx, ry, rz, rightX, rightZ, backX, backZ, side, u1, v1, depth);
        double[] b = wingPoint(rx, ry, rz, rightX, rightZ, backX, backZ, side, u2, v2, depth);
        event.renderer.line(a[0], a[1], a[2], b[0], b[1], b[2], color);
    }

    private double[] wingPoint(double rx, double ry, double rz,
                               double rightX, double rightZ, double backX, double backZ,
                               int side, double u, double v, double depth) {
        return new double[] {
            rx + rightX * side * u + backX * depth,
            ry + v,
            rz + rightZ * side * u + backZ * depth
        };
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
