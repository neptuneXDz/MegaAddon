package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;

/** Highlights loaded end crystals without changing their behavior. */
public class EndCrystalESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight end crystals.")
        .defaultValue(new SettingColor(190, 110, 255, 255))
        .build()
    );

    public EndCrystalESP() {
        super(AddonTemplate.CATEGORY, "end-crystal-esp", "Draws boxes around loaded end crystals.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof EndCrystal crystal) || !crystal.isAlive()) continue;
            event.renderer.box(crystal.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
