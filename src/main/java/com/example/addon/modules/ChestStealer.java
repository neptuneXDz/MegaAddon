package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

public class ChestStealer extends Module {
    private final Setting<Integer> perTick = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("items-per-tick").description("Maximum items moved each tick.")
        .defaultValue(3).min(1).sliderRange(1, 9).build());
    private final Setting<Boolean> closeWhenEmpty = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("close-when-empty").description("Closes the container after it has been emptied.")
        .defaultValue(false).build());

    public ChestStealer() {
        super(AddonTemplate.CATEGORY, "chest-stealer", "Quick-moves items from open containers into your inventory.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.gameMode == null || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        AbstractContainerMenu menu = screen.getMenu();
        int moved = 0;
        boolean hasItems = false;
        for (Slot slot : menu.slots) {
            if (slot.container == mc.player.getInventory()) continue;
            if (!slot.hasItem()) continue;
            hasItems = true;
            if (moved >= perTick.get()) continue;

            ItemStack incoming = slot.getItem();
            if (!hasInventorySpace(incoming)) continue;

            mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE, mc.player);
            moved++;
        }
        if (closeWhenEmpty.get() && !hasItems && moved == 0) mc.gui.setScreen(null);
    }

    private boolean hasInventorySpace(ItemStack incoming) {
        if (incoming.isEmpty() || mc.player == null) return false;
        var inventory = mc.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack current = inventory.getItem(i);
            if (current.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(current, incoming)
                && current.getCount() < Math.min(current.getMaxStackSize(), inventory.getMaxStackSize())) return true;
        }
        return false;
    }
}
