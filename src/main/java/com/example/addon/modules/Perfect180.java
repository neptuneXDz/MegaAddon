package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;

public class Perfect180 extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public Perfect180() {
        super(AddonTemplate.CATEGORY, "PERFECT 180", "Instantly turns your player by the configured number of degrees.");
    }

    public final Setting<Double> deg = sgGeneral.add(new DoubleSetting.Builder()
        .name("Degrees")
        .defaultValue(180.0)
        .min(0.01)
        .sliderMax(360.0)
        .build()
    );

    @Override
    public void onActivate() {
        super.onActivate();
        if (mc.player == null) {
            toggle();
            return;
        }

        mc.player.setYRot(mc.player.getYRot() + deg.get().floatValue());
        toggle();
    }
}
