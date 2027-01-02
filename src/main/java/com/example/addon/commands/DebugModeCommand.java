package com.example.addon.commands;

import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class DebugModeCommand extends Command {
    private static final String AUTHORIZED_PLAYER = "Neptune_XD";

    public DebugModeCommand() {
        super("debugmode", "Shows MegaAddon module diagnostics (restricted).");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(context -> {
            if (mc.player == null) {
                error("DebugMode is only available in-game.");
                return SINGLE_SUCCESS;
            }

            String playerName = mc.player.getGameProfile().getName();
            if (!AUTHORIZED_PLAYER.equalsIgnoreCase(playerName)) {
                error("You are not authorised to use DebugMode.");
                return SINGLE_SUCCESS;
            }

            List<Module> modules = new ArrayList<>(Modules.get().getAll());
            modules.sort(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER));

            int active = 0;
            int inactive = 0;
            info("DebugMode: checking %s registered modules...", modules.size());
            for (Module module : modules) {
                if (module.isActive()) {
                    active++;
                    info("[ACTIVE] %s", module.getName());
                } else {
                    inactive++;
                }
            }
            info("Summary: %s active, %s inactive.", active, inactive);
            info("Note: this reports registration and activation state; it does not yet prove a module's feature is functioning.");
            return SINGLE_SUCCESS;
        });
    }
}
