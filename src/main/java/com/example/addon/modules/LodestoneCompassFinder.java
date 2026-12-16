package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.Set;

/**
 * Alerts once for each lodestone compass found in the player's inventory.
 */
public class LodestoneCompassFinder extends Module {
    private final Set<Integer> reportedSlots = new HashSet<>();

    public LodestoneCompassFinder() {
        super(AddonTemplate.CATEGORY, "lodestone-compass-finder", "Alerts when a lodestone compass is present in your inventory.");
    }

    @Override
    public void onActivate() {
        reportedSlots.clear();
    }

    @Override
    public void onDeactivate() {
        reportedSlots.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null) return;

        for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++) {
            boolean hasCompass = mc.player.getInventory().getItem(slot).is(Items.COMPASS) && mc.player.getInventory().getItem(slot).has(DataComponents.LODESTONE_TRACKER);

            if (hasCompass && reportedSlots.add(slot)) {
                info("Lodestone compass found in inventory slot %d.", slot + 1);
            } else if (!hasCompass) {
                reportedSlots.remove(slot);
            }
        }
    }
}
