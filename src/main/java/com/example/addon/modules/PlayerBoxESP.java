package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.player.Player;

/**
 * Draws simple boxes around other players currently present in the client world.
 */
public class PlayerBoxESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("The color used for player boxes.")
        .defaultValue(new SettingColor(255, 80, 80, 255))
        .build()
    );

    public PlayerBoxESP() {
        super(AddonTemplate.CATEGORY, "player-box-esp", "Highlights other players with simple 3D boxes.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null || mc.player == null) return;

        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive()) continue;
            event.renderer.box(player.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
        }
    }
}
