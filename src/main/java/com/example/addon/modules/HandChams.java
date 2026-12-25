package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;\n\nimport java.util.concurrent.atomic.AtomicInteger;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

public class HandChams extends Module {\n    private static final ThreadLocal<Integer> ITEM_RENDER_DEPTH = ThreadLocal.withInitial(() -> 0);\n\n    public static void beginItemRender() {\n        ITEM_RENDER_DEPTH.set(ITEM_RENDER_DEPTH.get() + 1);\n    }\n\n    public static void endItemRender() {\n        int depth = ITEM_RENDER_DEPTH.get() - 1;\n        if (depth <= 0) ITEM_RENDER_DEPTH.remove();\n        else ITEM_RENDER_DEPTH.set(depth);\n    }\n\n    public static boolean isRenderingItem() {\n        return ITEM_RENDER_DEPTH.get() > 0;\n    }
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
        super(AddonTemplate.CATEGORY, "hand-chams", "Applies lightweight tint effects to your first-person arm and held item.");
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
