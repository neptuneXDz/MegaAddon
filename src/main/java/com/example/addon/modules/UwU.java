package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import com.example.addon.util.UwUSource;
import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

public class UwU extends Module {
    private final Setting<Integer> stutterChance = settings.getDefaultGroup().add(
        new IntSetting.Builder()
            .name("stutter-chance")
            .description("Chance of adding a stutter to each word.")
            .defaultValue(25)
            .range(0, 100)
            .sliderRange(0, 100)
            .build()
    );

    private final Setting<Integer> emojiChance = settings.getDefaultGroup().add(
        new IntSetting.Builder()
            .name("emoji-chance")
            .description("Chance of adding a cute emote to your message.")
            .defaultValue(80)
            .range(0, 100)
            .sliderRange(0, 100)
            .build()
    );

    public UwU() {
        super(AddonTemplate.CATEGORY, "uwu", "Transforms outgoing chat messages into UwU-style text.");
    }

    @EventHandler
    private void onSendMessage(SendMessageEvent event) {
        if (event.message == null || event.message.startsWith("/")) return;
        event.message = UwUSource.uwuify(event.message, stutterChance.get(), emojiChance.get());
    }
}
