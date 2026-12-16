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
import net.minecraft.world.entity.item.PrimedTnt;

/** Highlights primed TNT entities currently loaded in the client world. */
public class PrimedTntESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight primed TNT.")
        .defaultValue(new SettingColor(255, 75, 55, 255))
        .build()
    );

    public PrimedTntESP() {
        super(AddonTemplate.CATEGORY, "primed-tnt-esp", "Draws boxes around primed TNT.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof PrimedTnt tnt) || !tnt.isAlive()) continue;
            event.renderer.box(tnt.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
