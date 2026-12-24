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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;

public class StunSlam extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> swapBack = sgGeneral.add(new BoolSetting.Builder()
        .name("swap-back")
        .description("Return to the axe after the mace follow-up attack.")
        .defaultValue(false)
        .build());

    private Entity pendingTarget;
    private int originalSlot = -1;
    private int maceSlot = -1;

    public StunSlam() {
        super(AddonTemplate.CATEGORY, "stun-slam",
            "After an axe attack while falling, switches to a hotbar mace and immediately strikes the same entity.");
    }

    @Override
    public void onDeactivate() {
        pendingTarget = null;
        originalSlot = -1;
        maceSlot = -1;
    }

    @EventHandler
    private void onAttackEntity(AttackEntityEvent event) {
        if (mc.player == null || mc.level == null || mc.player.getMainHandItem().isEmpty()) return;
        if (!isAxe(mc.player.getMainHandItem().getItem())) return;
        if (mc.player.onGround() || mc.player.getDeltaMovement().y >= -0.05 || mc.player.fallDistance <= 0) return;
        if (event.entity == mc.player || !event.entity.isAlive() || event.entity.isRemoved()) return;

        int foundMace = findMaceSlot();
        if (foundMace == -1) return;

        // AttackEntityEvent is emitted by the actual entity-attack path, not merely by holding attack.
        pendingTarget = event.entity;
        originalSlot = mc.player.getInventory().getSelectedSlot();
        maceSlot = foundMace;
    }

    @EventHandler
    private void onPostTick(TickEvent.Post event) {
        if (pendingTarget == null) return;
        Entity target = pendingTarget;
        int fromSlot = originalSlot;
        int toSlot = maceSlot;
        pendingTarget = null;
        originalSlot = -1;
        maceSlot = -1;

        if (mc.player == null || mc.gameMode == null || mc.level == null) return;
        if (!target.isAlive() || target.isRemoved() || !mc.player.hasLineOfSight(target)) return;
        if (mc.player.onGround()) return;

        // Recheck that the mace is still present in the selected hotbar slot.
        if (toSlot < 0 || toSlot > 8 || !mc.player.getInventory().getItem(toSlot).is(Items.MACE)) return;

        InvUtils.swap(toSlot, false);
        mc.gameMode.attack(mc.player, target);

        if (swapBack.get() && fromSlot >= 0 && fromSlot <= 8 && fromSlot != toSlot) {
            InvUtils.swap(fromSlot, false);
        }
    }

    private boolean isAxe(net.minecraft.world.item.Item item) {
        return item == Items.WOODEN_AXE || item == Items.STONE_AXE || item == Items.IRON_AXE
            || item == Items.GOLDEN_AXE || item == Items.DIAMOND_AXE || item == Items.NETHERITE_AXE;
    }

    private int findMaceSlot() {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.MACE)) return slot;
        }
        return -1;
    }
}
