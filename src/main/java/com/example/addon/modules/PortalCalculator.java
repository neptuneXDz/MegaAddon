package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/**
 * Calculates the corresponding portal coordinates using Minecraft's 8:1
 * Overworld-to-Nether horizontal coordinate scale.
 *
 * This is a coordinate helper, not a guarantee of portal linking: Minecraft
 * still searches for a suitable existing portal and Y affects that search.
 */
public class PortalCalculator extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> updateOnChunkChange = sgGeneral.add(new BoolSetting.Builder()
        .name("update-on-chunk-change")
        .description("Print a fresh destination when you enter a different chunk.")
        .defaultValue(false)
        .build());

    private int lastChunkX = Integer.MIN_VALUE;
    private int lastChunkZ = Integer.MIN_VALUE;
    private String lastDimension = "";

    public PortalCalculator() {
        super(AddonTemplate.CATEGORY, "portal-calculator",
            "Calculates the corresponding Nether or Overworld portal coordinates.");
    }

    @Override
    public void onActivate() {
        lastChunkX = Integer.MIN_VALUE;
        lastChunkZ = Integer.MIN_VALUE;
        lastDimension = "";
        printDestination();
        rememberPosition();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!updateOnChunkChange.get() || mc.player == null || mc.level == null) return;

        BlockPos pos = mc.player.blockPosition();
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        String dimension = dimensionName();

        if (chunkX != lastChunkX || chunkZ != lastChunkZ || !dimension.equals(lastDimension)) {
            printDestination();
            rememberPosition();
        }
    }

    private void printDestination() {
        if (mc.player == null || mc.level == null) {
            info("Enter a world to calculate portal coordinates.");
            return;
        }

        if (mc.level.dimension() != Level.OVERWORLD && mc.level.dimension() != Level.NETHER) {
            info("Portal Calculator supports the Overworld and Nether only.");
            return;
        }

        BlockPos current = mc.player.blockPosition();
        boolean inOverworld = mc.level.dimension() == Level.OVERWORLD;
        int targetX = inOverworld ? (int) Math.floor(current.getX() / 8.0) : current.getX() * 8;
        int targetZ = inOverworld ? (int) Math.floor(current.getZ() / 8.0) : current.getZ() * 8;
        String destination = inOverworld ? "Nether" : "Overworld";

        ChatUtils.sendMsg(Component.literal("[MegaAddon] Portal Calculator"));
        ChatUtils.sendMsg(Component.literal("Current (" + dimensionName() + "): X " + current.getX()
            + ", Y " + current.getY() + ", Z " + current.getZ()));
        ChatUtils.sendMsg(Component.literal("Destination (" + destination + "): X " + targetX
            + ", Y " + current.getY() + ", Z " + targetZ));
        ChatUtils.sendMsg(Component.literal("Note: Y and nearby existing portals can affect the portal Minecraft links."));
    }

    private void rememberPosition() {
        if (mc.player == null || mc.level == null) return;
        BlockPos pos = mc.player.blockPosition();
        lastChunkX = pos.getX() >> 4;
        lastChunkZ = pos.getZ() >> 4;
        lastDimension = dimensionName();
    }

    private String dimensionName() {
        if (mc.level == null) return "Unknown";
        if (mc.level.dimension() == Level.OVERWORLD) return "Overworld";
        if (mc.level.dimension() == Level.NETHER) return "Nether";
        return "Other";
    }
}
