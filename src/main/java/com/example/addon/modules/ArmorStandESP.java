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
import net.minecraft.world.entity.decoration.ArmorStand;

/** Highlights armor stands in the currently loaded client world. */
public class ArmorStandESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight armor stands.")
        .defaultValue(new SettingColor(100, 190, 255, 255))
        .build()
    );

    public ArmorStandESP() {
        super(AddonTemplate.CATEGORY, "armor-stand-esp", "Draws boxes around loaded armor stands.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || !stand.isAlive()) continue;
            event.renderer.box(stand.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
