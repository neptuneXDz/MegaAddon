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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Highlights non-player living entities carrying equipment. */
public class MobGearESP extends Module {
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color used to highlight equipped mobs.")
        .defaultValue(new SettingColor(180, 120, 255, 255))
        .build()
    );

    public MobGearESP() {
        super(AddonTemplate.CATEGORY, "mob-gear-esp", "Highlights non-player mobs holding items or wearing armor.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.level == null) return;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity instanceof Player || !living.isAlive()) continue;

            boolean equipped = !living.getMainHandItem().isEmpty()
                || !living.getOffhandItem().isEmpty()
                || !living.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                || !living.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                || !living.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
                || !living.getItemBySlot(EquipmentSlot.FEET).isEmpty();

            if (equipped) {
                event.renderer.box(living.getBoundingBox(), color.get(), color.get(), ShapeMode.Both, 0);
            }
        }
    }
}
