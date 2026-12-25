package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

public class HandChams extends Module {
    public final Setting<Mode> mode = settings.getDefaultGroup().add(
        new EnumSetting.Builder<Mode>()
            .name("mode")
            .description("Hand tint style.")
            .defaultValue(Mode.Rainbow)
            .build()
    );

    public final Setting<Boolean> keepTexture = settings.getDefaultGroup().add(
        new BoolSetting.Builder()
            .name("keep-texture")
            .description("Keep the normal skin texture visible beneath the tint.")
            .defaultValue(false)
            .build()
    );

    public final Setting<SettingColor> color = settings.getDefaultGroup().add(
        new ColorSetting.Builder()
            .name("color")
            .description("Tint used by the solid style.")
            .defaultValue(new SettingColor(160, 70, 255, 210))
            .visible(() -> mode.get() == Mode.Solid)
            .build()
    );

    public HandChams() {
        super(AddonTemplate.CATEGORY, "hand-chams", "Applies a lightweight tint effect to your first-person arm.");
    }

    public int getColor() {
        return switch (mode.get()) {
            case Solid -> color.get().getPacked();
            case Purple -> new SettingColor(155, 65, 255, 220).getPacked();
            case Rainbow -> {
                float hue = (System.currentTimeMillis() % 6000L) / 6000.0f;
                int rgb = java.awt.Color.HSBtoRGB(hue, 0.85f, 1.0f);
                yield (rgb & 0x00FFFFFF) | (220 << 24);
            }
        };
    }

    public enum Mode {
        Solid,
        Purple,
        Rainbow
    }
}
