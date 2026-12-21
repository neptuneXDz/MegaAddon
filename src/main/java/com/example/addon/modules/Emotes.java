package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

import java.util.Map;

public class Emotes extends Module {
    private static final Map<String, String> EMOTES = Map.ofEntries(
        Map.entry(":skull:", "☠"),
        Map.entry(":dynamite:", "🧨"),
        Map.entry(":yay:", "🎉"),
        Map.entry(":celebrate:", "🎉"),
        Map.entry(":sword:", "🗡"),
        Map.entry(":pumpkin:", "🎃"),
        Map.entry(":gift:", "🎁"),
        Map.entry(":ferris-wheel:", "🎡"),
        Map.entry(":roller-coaster:", "🎢"),
        Map.entry(":glasses:", "🕶"),
        Map.entry(":goggles:", "🥽"),
        Map.entry(":gem:", "💎"),
        Map.entry(":ring:", "💍"),
        Map.entry(":football:", "🏈"),
        Map.entry(":medal:", "🏅"),
        Map.entry(":dice:", "🎲"),
        Map.entry(":die:", "🎲"),
        Map.entry(":diamond:", "♦"),
        Map.entry(":volume:", "🔊"),
        Map.entry(":sound:", "🔊"),
        Map.entry(":music:", "🎵"),
        Map.entry(":axe:", "🪓"),
        Map.entry(":pickaxe:", "⛏"),
        Map.entry(":key:", "🔑"),
        Map.entry(":potion:", "🧪"),
        Map.entry(":splash-potion:", "⚗"),
        Map.entry(":syringe:", "💉"),
        Map.entry(":bandaid:", "🩹"),
        Map.entry(":bandage:", "🩹"),
        Map.entry(":heal:", "🩹"),
        Map.entry(":microscope:", "🔬"),
        Map.entry(":gun:", "🔫"),
        Map.entry(":pistol:", "🔫"),
        Map.entry(":bomb:", "💣"),
        Map.entry(":boom:", "💣"),
        Map.entry(":call:", "📞"),
        Map.entry(":phone:", "📞"),
        Map.entry(":telephone:", "☎"),
        Map.entry(":battery:", "🔋"),
        Map.entry(":music-disc:", "💿"),
        Map.entry(":disc:", "💿"),
        Map.entry(":film:", "📽"),
        Map.entry(":money:", "💰"),
        Map.entry(":$:", "💰"),
        Map.entry(":pin:", "📌"),
        Map.entry(":shears:", "✂"),
        Map.entry(":scissors:", "✂"),
        Map.entry(":trash:", "🗑"),
        Map.entry(":alarm:", "⏰"),
        Map.entry(":time:", "⏰"),
        Map.entry(":hourglass:", "⌛")
    );

    public Emotes() {
        super(AddonTemplate.CATEGORY, "emojify", "Replaces chat shortcuts with emojis.");
    }

    @EventHandler
    private void onMessage(SendMessageEvent event) {
        String message = event.message;
        for (Map.Entry<String, String> emote : EMOTES.entrySet()) {
            message = message.replace(emote.getKey(), emote.getValue());
        }
        event.message = message;
    }
}
