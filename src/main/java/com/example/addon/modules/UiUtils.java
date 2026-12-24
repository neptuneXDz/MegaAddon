package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import com.example.addon.uiutils.UiUtilsPanel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;

import java.util.ArrayList;
import java.util.List;

public class UiUtils extends Module {
    public static UiUtils INSTANCE;

    public boolean sendPackets = true;
    public boolean delayPackets;
    public final List<Packet<?>> packetQueue = new ArrayList<>();

    private boolean bypassFilter;
    private Screen savedScreen;

    private final Setting<Boolean> chatFeedback = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("chat-feedback")
        .description("Show a chat message after using a UI Utils control.")
        .defaultValue(true)
        .build());

    public UiUtils() {
        super(AddonTemplate.CATEGORY, "ui-utils", "Packet and utility controls for container screens.");
        INSTANCE = this;
    }

    @Override
    public void onDeactivate() {
        sendPackets = true;
        delayPackets = false;
        packetQueue.clear();
        savedScreen = null;
    }

    @EventHandler
    private void onLeave(GameLeftEvent event) {
        packetQueue.clear();
        savedScreen = null;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        UiUtilsPanel.refresh();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void onPacketSend(PacketEvent.Send event) {
        if (bypassFilter) return;
        if (!(event.packet instanceof ServerboundContainerClickPacket)
            && !(event.packet instanceof ServerboundContainerButtonClickPacket)) return;

        if (!sendPackets) event.cancel();
        else if (delayPackets) {
            if (packetQueue.size() < 4096) packetQueue.add(event.packet);
            event.cancel();
        }
    }

    public void closeWithoutPacket() {
        mc.gui.setScreen(null);
        feedback("Closed screen locally");
    }

    public void desync() {
        if (mc.player == null || mc.getConnection() == null) return;
        sendRaw(new ServerboundContainerClosePacket(mc.player.containerMenu.containerId));
        feedback("Sent container close packet; screen remains open");
    }

    public void toggleSend() {
        sendPackets = !sendPackets;
        feedback("Send packets: " + sendPackets);
    }

    public void toggleDelay() {
        delayPackets = !delayPackets;
        if (!delayPackets) {
            int sent = flushQueue(1);
            packetQueue.clear();
            feedback("Released " + sent + " delayed packet(s)");
        } else feedback("Packet delaying enabled");
    }

    public int flushQueue(int repetitions) {
        int sent = 0;
        List<Packet<?>> pending = new ArrayList<>(packetQueue);
        for (int repeat = 0; repeat < Math.max(1, Math.min(100, repetitions)); repeat++) {
            for (Packet<?> packet : pending) {
                sendRaw(packet);
                sent++;
            }
        }
        return sent;
    }

    public void releaseQueue() {
        int count = flushQueue(1);
        packetQueue.clear();
        feedback("Released " + count + " queued packet(s)");
    }

    public void disconnectAndSend() {
        if (mc.getConnection() == null) return;
        delayPackets = false;
        flushQueue(1);
        packetQueue.clear();
        mc.getConnection().getConnection().disconnect(Component.literal("Disconnected by UI Utils"));
    }

    public void enqueue(Packet<?> packet) {
        if (packetQueue.size() >= 4096) {
            feedback("Packet queue is full");
            return;
        }
        packetQueue.add(packet);
        feedback("Packet queued (" + packetQueue.size() + ")");
    }

    public void sendRaw(Packet<?> packet) {
        if (mc.getConnection() == null) return;
        bypassFilter = true;
        try {
            mc.getConnection().send(packet);
        } finally {
            bypassFilter = false;
        }
    }

    public void saveGui() {
        savedScreen = mc.gui.screen();
        if (savedScreen == null) {
            feedback("No screen is open");
            return;
        }
        feedback("Saved current screen reference");
    }

    public void copyTitleJson() {
        Screen screen = mc.gui.screen();
        if (screen == null) return;
        JsonElement json = ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, screen.getTitle())
            .result().orElse(null);
        if (json == null) {
            feedback("Could not encode screen title");
            return;
        }
        mc.keyboardHandler.setClipboard(new Gson().toJson(json));
        feedback("Copied screen title JSON");
    }

    private void feedback(String text) {
        if (chatFeedback.get()) info(text);
    }
}
