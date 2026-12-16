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
import net.minecraft.world.entity.item.ItemEntity;

/**
 * Highlights dropped item entities in the loaded client world.
 */
public class DroppedItemESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight dropped items.")
        .defaultValue(new SettingColor(80, 220, 120, 255))
        .build()
    );

    public DroppedItemESP() {
        super(AddonTemplate.CATEGORY, "dropped-item-esp", "Draws boxes around dropped item entities.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || !item.isAlive()) continue;
            event.renderer.box(item.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
