package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import com.example.addon.util.RainbowCapeTexture;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WView;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

public class Cape extends Module {
    private int rgbUpdateTicks;
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    public final Setting<Capes> capes = sgGeneral.add(new EnumSetting.Builder<Capes>()
        .name("Cape")
        .description("Selected cape. Use the scrollable list below to change it.")
        .defaultValue(Capes.kawaii)
        .visible(() -> false)
        .build()
    );

    public Cape() {
        super(AddonTemplate.CATEGORY, "Capes", "Get a cape (client-side only).");
    }

    public enum Capes {
        kawaii, cat, idk, turtle, hutao, vape, RETRO, h0rny, astolfo, RusherHack, phobos, Shoreline, future, Custom1, Custom2, Custom3, RGB
    }

    public final Setting<Double> speed = sgGeneral.add(new DoubleSetting.Builder()
        .name("speed")
        .description("Color cycles per second.")
        .defaultValue(0.1)
        .min(0.01)
        .sliderMax(1)
        .visible(() -> capes.get() == Capes.RGB)
        .build()
    );

    public final Setting<Double> spread = sgGeneral.add(new DoubleSetting.Builder()
        .name("spread")
        .defaultValue(0.01)
        .min(0)
        .sliderMax(0.05)
        .visible(() -> capes.get() == Capes.RGB)
        .build()
    );

    public final Setting<Integer> alpha = sgGeneral.add(new IntSetting.Builder()
        .name("alpha")
        .defaultValue(200)
        .range(0, 255)
        .sliderRange(0, 255)
        .visible(() -> capes.get() == Capes.RGB)
        .build()
    );


    @Override
    public WWidget getWidget(GuiTheme theme) {
        WView view = theme.view();
        view.maxHeight = theme.scale(180);
        view.scrollOnlyWhenMouseOver = true;

        for (Capes cape : Capes.values()) {
            WButton button = view.add(theme.button(cape.toString())).expandX().widget();
            button.action = () -> capes.set(cape);
            button.tooltip = cape == capes.get() ? "Currently selected" : "Select " + cape;
        }

        return view;
    }

    @EventHandler
    private void onTick(TickEvent.Post ignoredEvent) {
        if (capes.get() == Capes.RGB && ++rgbUpdateTicks >= 2) {
            rgbUpdateTicks = 0;
            RainbowCapeTexture.update(speed.get().floatValue(), alpha.get(), spread.get().floatValue());
        }
    }
}
