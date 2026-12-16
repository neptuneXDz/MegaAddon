package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.world.entity.player.Player;

/**
 * Sends a notification when another player enters the configured distance.
 * It only uses entities already known to the local client.
 */
public class PlayerAlarm extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> radius = sgGeneral.add(new DoubleSetting.Builder()
        .name("radius")
        .description("Distance at which to notify you about another player.")
        .defaultValue(32.0)
        .range(4.0, 256.0)
        .sliderRange(4.0, 128.0)
        .build()
    );

    private final Set<UUID> nearbyPlayers = new HashSet<>();

    public PlayerAlarm() {
        super(AddonTemplate.CATEGORY, "player-alarm", "Notifies you when another player comes within range.");
    }

    @Override
    public void onActivate() {
        nearbyPlayers.clear();
    }

    @Override
    public void onDeactivate() {
        nearbyPlayers.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.level == null || mc.player == null) return;

        Set<UUID> nowNearby = new HashSet<>();
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive()) continue;

            if (mc.player.distanceTo(player) <= radius.get()) {
                UUID id = player.getUUID();
                nowNearby.add(id);

                if (nearbyPlayers.add(id)) {
                    info("%s is within %.0f blocks.", player.getName().getString(), radius.get());
                }
            }
        }

        nearbyPlayers.retainAll(nowNearby);
    }
}
