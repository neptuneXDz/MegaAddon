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
import net.minecraft.world.entity.npc.Villager;

/** Highlights villagers currently loaded in the client world. */
public class VillagerESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight villagers.")
        .defaultValue(new SettingColor(90, 170, 255, 255))
        .build()
    );

    public VillagerESP() {
        super(AddonTemplate.CATEGORY, "villager-esp", "Draws boxes around loaded villagers.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Villager villager) || !villager.isAlive()) continue;
            event.renderer.box(villager.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
