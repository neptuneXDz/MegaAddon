package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps a local history of observed Overworld/Nether dimension transitions.
 * Entries are saved in the MegaAddon config directory and survive restarts.
 */
public class PortalHistory extends Module {
    private static final int MAX_ENTRIES = 100;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final Setting<Boolean> announceCrossings = sgGeneral.add(new BoolSetting.Builder()
        .name("announce-crossings")
        .description("Print a chat message whenever a portal transition is detected.")
        .defaultValue(true)
        .build());

    private final ArrayDeque<String> history = new ArrayDeque<>();
    private final Path historyFile = FabricLoader.getInstance().getConfigDir().resolve("megaaddon-portal-history.txt");

    private String lastDimension;
    private BlockPos lastPosition;

    public PortalHistory() {
        super(AddonTemplate.CATEGORY, "portal-history",
            "Records your Overworld and Nether portal crossings locally.");
    }

    @Override
    public void onActivate() {
        loadHistory();
        updateLastPosition();
        info("Loaded " + history.size() + " saved portal history entries.");
        if (!history.isEmpty()) {
            info("Most recent: " + history.peekLast());
        }
    }

    @Override
    public void onDeactivate() {
        lastDimension = null;
        lastPosition = null;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        String currentDimension = dimensionName();
        BlockPos currentPosition = mc.player.blockPosition();

        if (lastDimension != null && !lastDimension.equals(currentDimension)
            && isPortalDimension(lastDimension) && isPortalDimension(currentDimension)
            && lastPosition != null) {
            String entry = LocalDateTime.now().format(TIME_FORMAT)
                + " | " + lastDimension + " (" + format(lastPosition) + ")"
                + " -> " + currentDimension + " (" + format(currentPosition) + ")";
            addEntry(entry);
            saveHistory();
            if (announceCrossings.get()) {
                ChatUtils.sendMsg(net.minecraft.network.chat.Component.literal("[MegaAddon] Portal crossing recorded: "
                    + lastDimension + " " + format(lastPosition) + " -> "
                    + currentDimension + " " + format(currentPosition)));
            }
        }

        lastDimension = currentDimension;
        lastPosition = currentPosition.immutable();
    }

    private void updateLastPosition() {
        if (mc.player == null || mc.level == null) {
            lastDimension = null;
            lastPosition = null;
            return;
        }
        lastDimension = dimensionName();
        lastPosition = mc.player.blockPosition().immutable();
    }

    private String dimensionName() {
        if (mc.level.dimension() == Level.OVERWORLD) return "Overworld";
        if (mc.level.dimension() == Level.NETHER) return "Nether";
        return "Other";
    }

    private boolean isPortalDimension(String dimension) {
        return "Overworld".equals(dimension) || "Nether".equals(dimension);
    }

    private String format(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private void addEntry(String entry) {
        history.addLast(entry);
        while (history.size() > MAX_ENTRIES) history.removeFirst();
    }

    private void loadHistory() {
        history.clear();
        try {
            if (!Files.exists(historyFile)) return;
            List<String> lines = Files.readAllLines(historyFile, StandardCharsets.UTF_8);
            int start = Math.max(0, lines.size() - MAX_ENTRIES);
            for (int i = start; i < lines.size(); i++) {
                if (!lines.get(i).isBlank()) history.addLast(lines.get(i));
            }
        } catch (IOException e) {
            warning("Could not load portal history: " + e.getMessage());
        }
    }

    private void saveHistory() {
        try {
            Files.createDirectories(historyFile.getParent());
            Files.write(historyFile, new ArrayList<>(history), StandardCharsets.UTF_8);
        } catch (IOException e) {
            warning("Could not save portal history: " + e.getMessage());
        }
    }
}
