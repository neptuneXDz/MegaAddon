package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.EntityHitResult;

public class AutoStunSlam extends Module {
    private final Setting<Boolean> targetPlayers = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("target-players").defaultValue(true).build());
    private final Setting<Boolean> targetMobs = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("target-mobs").defaultValue(true).build());
    private final Setting<Boolean> requireFalling = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("require-mace-smash").description("Only perform the combo when a vanilla mace smash is possible.")
        .defaultValue(true).build());
    private final Setting<Boolean> switchBack = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("switch-back").defaultValue(true).build());
    private final Setting<Integer> range = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("range").defaultValue(4).min(1).sliderRange(1, 6).build());

    private int phase;
    private int axeSlot = -1;
    private int maceSlot = -1;
    private int oldSlot = -1;
    private int waitTicks;
    private LivingEntity target;

    public AutoStunSlam() {
        super(AddonTemplate.CATEGORY, "auto-stun-slam", "On an attack click, hits a valid target with an axe then follows with a mace.");
    }

    @Override
    public void onDeactivate() {
        restoreSlot();
        clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
            if (phase != 0) { restoreSlot(); clear(); }
            return;
        }

        if (phase == 0) {
            if (!mc.options.keyAttack.isDown() || !(mc.hitResult instanceof EntityHitResult hit)) return;
            Entity entity = hit.getEntity();
            if (!(entity instanceof LivingEntity living) || !valid(living)) return;
            if (requireFalling.get() && !MaceItem.canSmashAttack(mc.player)) return;
            oldSlot = mc.player.getInventory().getSelectedSlot();
            axeSlot = findAxe();
            maceSlot = findMace();
            if (axeSlot < 0 || maceSlot < 0 || axeSlot == maceSlot) { clear(); return; }
            target = living;
            mc.player.getInventory().setSelectedSlot(axeSlot);
            phase = 1;
            waitTicks = 0;
            return;
        }

        if (target == null || !valid(target) || mc.player.distanceTo(target) > range.get() + 1.0) {
            restoreSlot(); clear(); return;
        }
        if (waitTicks-- > 0) return;
        if (phase == 1) {
            if (!mc.player.getInventory().getItem(axeSlot).is(ItemTags.AXES)) { restoreSlot(); clear(); return; }
            mc.gameMode.attack(mc.player, target);
            mc.gameMode.swing(InteractionHand.MAIN_HAND);
            mc.player.getInventory().setSelectedSlot(maceSlot);
            phase = 2;
            waitTicks = 1;
        } else if (phase == 2) {
            if (!mc.player.getInventory().getItem(maceSlot).is(Items.MACE)) { restoreSlot(); clear(); return; }
            if (requireFalling.get() && !MaceItem.canSmashAttack(mc.player)) { restoreSlot(); clear(); return; }
            mc.gameMode.attack(mc.player, target);
            mc.gameMode.swing(InteractionHand.MAIN_HAND);
            restoreSlot();
            clear();
        }
    }

    private boolean valid(LivingEntity entity) {
        if (entity == mc.player || !entity.isAlive() || entity.isRemoved() || entity.isSpectator() || !entity.isAttackable()) return false;
        if (entity instanceof Player player) return targetPlayers.get() && !player.isCreative() && Friends.get().shouldAttack(player);
        return targetMobs.get();
    }

    private int findAxe() {
        int best = -1;
        for (int i = 0; i < 9; i++) if (mc.player.getInventory().getItem(i).is(ItemTags.AXES)) best = i;
        return best;
    }

    private int findMace() {
        for (int i = 0; i < 9; i++) if (mc.player.getInventory().getItem(i).is(Items.MACE)) return i;
        return -1;
    }

    private void restoreSlot() {
        if (mc.player != null && switchBack.get() && oldSlot >= 0 && oldSlot < 9) {
            int selected = mc.player.getInventory().getSelectedSlot();
            if (selected == axeSlot || selected == maceSlot) mc.player.getInventory().setSelectedSlot(oldSlot);
        }
    }

    private void clear() {
        phase = 0; axeSlot = -1; maceSlot = -1; oldSlot = -1; waitTicks = 0; target = null;
    }
}
