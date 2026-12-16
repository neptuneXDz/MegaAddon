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
import net.minecraft.world.entity.animal.Animal;

/** Highlights passive animals currently loaded in the client world. */
public class AnimalESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight passive animals.")
        .defaultValue(new SettingColor(90, 210, 130, 255))
        .build()
    );

    public AnimalESP() {
        super(AddonTemplate.CATEGORY, "animal-esp", "Draws boxes around loaded passive animals.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Animal animal) || !animal.isAlive()) continue;
            event.renderer.box(animal.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
