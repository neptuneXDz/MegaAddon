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
import net.minecraft.world.entity.projectile.Projectile;

/** Highlights projectiles currently loaded in the client world. */
public class ProjectileESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight projectiles.")
        .defaultValue(new SettingColor(255, 190, 60, 255))
        .build()
    );

    public ProjectileESP() {
        super(AddonTemplate.CATEGORY, "projectile-esp", "Draws boxes around loaded arrows and other projectiles.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Projectile projectile) || !projectile.isAlive()) continue;
            event.renderer.box(projectile.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
