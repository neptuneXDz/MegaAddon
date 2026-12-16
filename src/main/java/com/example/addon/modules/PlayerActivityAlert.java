package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Announces players entering or leaving the currently visible client world.
 * This is a client-side presence indicator; it does not query server data.
 */
public class PlayerActivityAlert extends Module {
    private final Set<UUID> knownPlayers = new HashSet<>();

    public PlayerActivityAlert() {
        super(AddonTemplate.CATEGORY, "player-activity-alert", "Notifies you when a player enters or leaves your current world.");
    }

    @Override
    public void onActivate() {
        knownPlayers.clear();
        if (mc.level != null) {
            mc.level.players().stream()
                .filter(player -> player != mc.player)
                .forEach(player -> knownPlayers.add(player.getUUID()));
        }
    }

    @Override
    public void onDeactivate() {
        knownPlayers.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.level == null || mc.player == null) return;

        Set<UUID> currentPlayers = new HashSet<>();
        mc.level.players().stream()
            .filter(player -> player != mc.player)
            .forEach(player -> currentPlayers.add(player.getUUID()));

        for (UUID id : currentPlayers) {
            if (knownPlayers.add(id)) {
                mc.level.players().stream()
                    .filter(player -> player.getUUID().equals(id))
                    .findFirst()
                    .ifPresent(player -> info("%s entered your visible world.", player.getName().getString()));
            }
        }

        for (UUID id : new HashSet<>(knownPlayers)) {
            if (!currentPlayers.contains(id)) {
                knownPlayers.remove(id);
                info("A player left your visible world.");
            }
        }
    }
}
