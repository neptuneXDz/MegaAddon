package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

/**
 * Automatically follows an attack against a blocking player with an axe hit
 * to disable their shield.
 */
public class ShieldPunish extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> swapBack = sgGeneral.add(new BoolSetting.Builder()
        .name("swap-back")
        .description("Return to the original hotbar slot after the shield-punishing hit.")
        .defaultValue(true)
        .build());

    private Entity pendingTarget;
    private int originalSlot = -1;
    private int axeSlot = -1;

    public ShieldPunish() {
        super(AddonTemplate.CATEGORY, "shield-punish",
            "When an attack is aimed at a blocking player, switches to a hotbar axe and follows up to disable their shield.");
    }

    @Override
    public void onDeactivate() {
        pendingTarget = null;
        originalSlot = -1;
        axeSlot = -1;
    }

    @EventHandler
    private void onAttackEntity(AttackEntityEvent event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (!(event.entity instanceof LivingEntity target)) return;
        if (!target.isAlive() || target.isRemoved() || !target.isBlocking()) return;

        int foundAxe = findAxeSlot();
        if (foundAxe == -1) return;

        pendingTarget = target;
        originalSlot = mc.player.getInventory().getSelectedSlot();
        axeSlot = foundAxe;
    }

    @EventHandler
    private void onPostTick(TickEvent.Post event) {
        if (pendingTarget == null) return;

        Entity target = pendingTarget;
        int fromSlot = originalSlot;
        int toSlot = axeSlot;
        pendingTarget = null;
        originalSlot = -1;
        axeSlot = -1;

        if (mc.player == null || mc.gameMode == null || mc.level == null) return;
        if (!(target instanceof LivingEntity living) || !living.isAlive() || living.isRemoved()) return;
        if (!mc.player.hasLineOfSight(target)) return;
        if (toSlot < 0 || toSlot > 8 || !isAxe(mc.player.getInventory().getItem(toSlot).getItem())) return;

        InvUtils.swap(toSlot, false);
        mc.gameMode.attack(mc.player, target);

        if (swapBack.get() && fromSlot >= 0 && fromSlot <= 8 && fromSlot != toSlot) {
            InvUtils.swap(fromSlot, false);
        }
    }

    private int findAxeSlot() {
        for (int slot = 0; slot < 9; slot++) {
            if (isAxe(mc.player.getInventory().getItem(slot).getItem())) return slot;
        }
        return -1;
    }

    private boolean isAxe(net.minecraft.world.item.Item item) {
        return item == Items.WOODEN_AXE || item == Items.STONE_AXE || item == Items.IRON_AXE
            || item == Items.GOLDEN_AXE || item == Items.DIAMOND_AXE || item == Items.NETHERITE_AXE;
    }
}