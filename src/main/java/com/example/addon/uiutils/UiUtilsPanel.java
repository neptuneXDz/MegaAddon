package com.example.addon.uiutils;

import com.example.addon.modules.UiUtils;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiThemes;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Adds the UiUtils controls to open container screens. */
public final class UiUtilsPanel {
    private static Button sync;
    private static Button send;
    private static Button delay;
    private static Button queue;

    private UiUtilsPanel() {}

    public static void attach(Consumer<AbstractWidget> add) {
        UiUtils module = UiUtils.INSTANCE;
        if (module == null || !module.isActive()) return;

        int x = 8, y = 8, width = 198, height = 18, gap = 3;
        sync = button("Sync ID: —", x, y, width, height, () -> {}, add);
        sync.active = false;
        y += height + gap;

        button("Close without packet", x, y, width, height, module::closeWithoutPacket, add);
        y += height + gap;
        button("De-sync", x, y, width, height, module::desync, add);
        y += height + gap;
        send = button("", x, y, width, height, module::toggleSend, add);
        y += height + gap;
        delay = button("", x, y, width, height, module::toggleDelay, add);
        y += height + gap;
        button("Save GUI", x, y, width, height, module::saveGui, add);
        y += height + gap;
        button("Disconnect and send packets", x, y, width, height, module::disconnectAndSend, add);
        y += height + gap;
        button("Fabricate packet", x, y, width, height,
            () -> MeteorClient.mc.gui.setScreen(new UiUtilsFabricateScreen(GuiThemes.get())), add);
        y += height + gap;
        button("Copy GUI Title JSON", x, y, width, height, module::copyTitleJson, add);
        y += height + gap;
        button("Release queued packets", x, y, width, height, module::releaseQueue, add);
        queue = button("Queue: 0", x, y + height + gap, width, height, () -> {}, add);
        queue.active = false;

        refresh();
    }

    public static void refresh() {
        UiUtils module = UiUtils.INSTANCE;
        if (module == null || sync == null || MeteorClient.mc.player == null) return;
        var menu = MeteorClient.mc.player.containerMenu;
        sync.setMessage(Component.literal("Sync ID: " + menu.containerId + "   Revision: " + menu.getStateId()));
        send.setMessage(Component.literal("Send packets: " + module.sendPackets));
        delay.setMessage(Component.literal("Delay packets: " + module.delayPackets));
        queue.setMessage(Component.literal("Queue: " + module.packetQueue.size()));
    }

    private static Button button(String label, int x, int y, int width, int height,
                                 Runnable action, Consumer<AbstractWidget> add) {
        Button result = Button.builder(Component.literal(label), button -> action.run())
            .bounds(x, y, width, height).build();
        add.accept(result);
        return result;
    }
}
