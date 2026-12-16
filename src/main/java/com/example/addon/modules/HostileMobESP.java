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
import net.minecraft.world.entity.monster.Monster;

/**
 * Highlights hostile monsters that are currently loaded client-side.
 */
public class HostileMobESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight hostile mobs.")
        .defaultValue(new SettingColor(255, 110, 70, 255))
        .build()
    );

    public HostileMobESP() {
        super(AddonTemplate.CATEGORY, "hostile-mob-esp", "Draws boxes around loaded hostile monsters.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Monster monster) || !monster.isAlive()) continue;
            event.renderer.box(monster.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
