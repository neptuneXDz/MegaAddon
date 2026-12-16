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
import net.minecraft.world.entity.item.FallingBlockEntity;

/** Highlights falling block entities currently loaded in the client world. */
public class FallingBlockESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight falling blocks.")
        .defaultValue(new SettingColor(210, 180, 110, 255))
        .build()
    );

    public FallingBlockESP() {
        super(AddonTemplate.CATEGORY, "falling-block-esp", "Draws boxes around falling block entities.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof FallingBlockEntity fallingBlock) || !fallingBlock.isAlive()) continue;
            event.renderer.box(fallingBlock.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
