package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.phys.AABB;

public class PulseOutline extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<SettingColor> color = sgGeneral.add(new ColorSetting.Builder()
        .name("color")
        .description("Main colour of the player outline.")
        .defaultValue(new SettingColor(155, 70, 255, 255))
        .build());

    private final Setting<Double> speed = sgGeneral.add(new DoubleSetting.Builder()
        .name("pulse-speed")
        .description("Speed of the outline's breathing animation.")
        .defaultValue(1.5)
        .range(0.1, 5.0)
        .sliderMax(5.0)
        .build());

    private final Setting<Double> thickness = sgGeneral.add(new DoubleSetting.Builder()
        .name("outline-size")
        .description("Slight expansion around the player model.")
        .defaultValue(0.045)
        .range(0.01, 0.15)
        .sliderMax(0.15)
        .build());

    public PulseOutline() {
        super(AddonTemplate.CATEGORY, "pulse-outline", "Draws a softly pulsing outline around your player.");
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (mc.player == null || mc.level == null) return;

        double pulse = (Math.sin(System.nanoTime() / 1_000_000_000.0 * speed.get() * Math.PI * 2.0) + 1.0) * 0.5;
        SettingColor base = color.get();
        // Preserve the user's configured opacity while applying the breathing pulse.
        int alpha = (int) (base.a * (0.55 + pulse * 0.45));
        SettingColor animated = new SettingColor(base.r, base.g, base.b, Math.max(0, Math.min(255, alpha)));
        AABB box = mc.player.getBoundingBox().inflate(thickness.get());

        event.renderer.box(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ,
            new SettingColor(base.r, base.g, base.b, 0), animated, ShapeMode.Lines, 0);
    }
}
