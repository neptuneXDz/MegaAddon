package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public class UiUtils extends Module {
    private final Setting<Boolean> closeEmptyContainers = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("close-empty-containers")
        .description("Closes a container screen once its storage slots are empty.")
        .defaultValue(false)
        .build());
    private final Setting<Boolean> closeOnDeath = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("close-on-death")
        .description("Closes an open screen when the player dies.")
        .defaultValue(true)
        .build());

    public UiUtils() {
        super(AddonTemplate.CATEGORY, "ui-utils", "Small inventory and screen quality-of-life helpers.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null) return;
        if (closeOnDeath.get() && mc.player.isDeadOrDying()) {
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
            return;
        }
        if (!closeEmptyContainers.get() || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;

        var menu = screen.getMenu();
        boolean anyStorageItem = false;
        for (var slot : menu.slots) {
            if (slot.container != mc.player.getInventory() && slot.hasItem()) {
                anyStorageItem = true;
                break;
            }
        }
        if (!anyStorageItem) mc.gui.setScreen(null);
    }
}
