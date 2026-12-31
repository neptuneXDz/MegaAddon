package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;

/** Lightweight, locally-rendered geometric energy wings behind the player. */
public class EnergyWings extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Boolean> movingOnly = sgGeneral.add(new BoolSetting.Builder()
        .name("moving-only").description("Only show the wings while moving.")
        .defaultValue(false).build());

    private final Setting<Boolean> animate = sgGeneral.add(new BoolSetting.Builder()
        .name("animate").description("Gently animate the wing tips.")
        .defaultValue(true).build());

    private final Setting<Double> spread = sgRender.add(new DoubleSetting.Builder()
        .name("spread").description("How far the wings extend to each side.")
        .defaultValue(1.15).min(0.4).sliderRange(0.4, 2.0).build());

    private final Setting<Double> height = sgRender.add(new DoubleSetting.Builder()
        .name("height").description("Vertical size of the wings.")
        .defaultValue(0.9).min(0.3).sliderRange(0.3, 1.6).build());

    private final Setting<Integer> featherCount = sgRender.add(new IntSetting.Builder()
        .name("feathers").description("Number of feather-like energy rays per wing.")
        .defaultValue(5).min(2).sliderRange(2, 9).build());

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color").description("Energy wing colour.")
        .defaultValue(new SettingColor(70, 190, 255, 220)).build());

    private final Setting<SettingColor> accent = sgRender.add(new ColorSetting.Builder()
        .name("accent").description("Accent colour for the outer wing edges.")
        .defaultValue(new SettingColor(180, 100, 255, 210)).build());

    public EnergyWings() {
        super(AddonTemplate.CATEGORY, "energy-wings", "Renders animated energy wings behind your player. Client-side only.");
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || mc.level == null || mc.player.isInvisible()) return;
        if (movingOnly.get() && mc.player.getDeltaMovement().horizontalDistanceSqr() < 0.0025) return;

        double yaw = Math.toRadians(mc.player.getYRot());
        double rightX = Math.cos(yaw), rightZ = Math.sin(yaw);
        double backX = Math.sin(yaw), backZ = -Math.cos(yaw);
        double flap = animate.get() ? Math.sin(mc.level.getGameTime() * 0.16) * 0.12 : 0;
        double rootX = mc.player.getX() + backX * 0.24;
        double rootY = mc.player.getY() + 1.28;
        double rootZ = mc.player.getZ() + backZ * 0.24;
        double wingSpread = spread.get();
        double wingHeight = height.get();
        SettingColor main = color.get();
        SettingColor edge = accent.get();

        for (int side : new int[]{-1, 1}) {
            double tipX = rootX + rightX * side * wingSpread + backX * 0.10;
            double tipY = rootY + wingHeight + flap;
            double tipZ = rootZ + rightZ * side * wingSpread + backZ * 0.10;
            double outerX = rootX + rightX * side * wingSpread * 0.92 + backX * 0.16;
            double outerY = rootY + wingHeight * 0.34 + flap * 0.35;
            double outerZ = rootZ + rightZ * side * wingSpread * 0.92 + backZ * 0.16;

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
}
