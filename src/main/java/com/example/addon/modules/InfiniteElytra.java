package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.InteractItemEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class InfiniteElytra extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> elytraOnTicks = sgGeneral.add(new IntSetting.Builder()
        .name("elytra-on-ticks").description("Ticks to keep the Elytra equipped.")
        .defaultValue(15).min(1).sliderRange(1, 200).build());

    private final Setting<Integer> elytraOffTicks = sgGeneral.add(new IntSetting.Builder()
        .name("elytra-off-ticks").description("Ticks to keep the Elytra unequipped.")
        .defaultValue(2).min(1).sliderRange(1, 200).build());

    private final Setting<Boolean> fireRockets = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-fire-rockets").description("Automatically use hotbar fireworks while gliding.")
        .defaultValue(true).build());

    private final Setting<Integer> timeBetweenFires = sgGeneral.add(new IntSetting.Builder()
        .name("time-between-rockets").description("Ticks between rocket uses.")
        .defaultValue(40).min(1).sliderRange(1, 200).visible(fireRockets::get).build());

    private int tickCounter;
    private boolean startedGliding;
    private int ticksSinceLastRocket;

    public InfiniteElytra() {
        super(AddonTemplate.CATEGORY, "InfiniteElytra",
            "Cycles Elytra equipment to conserve durability and can automatically use fireworks.");
    }

    @Override
    public void onActivate() {
        tickCounter = 0;
        startedGliding = false;
        ticksSinceLastRocket = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (!startedGliding) startedGliding = mc.player.isFallFlying();
        if (!startedGliding) return;

        tickCounter++;
        if (fireRockets.get()) ticksSinceLastRocket++;

        int cycleLength = elytraOnTicks.get() + elytraOffTicks.get();
        int phase = tickCounter % cycleLength;
        if (phase == 0) tickCounter = 0;

        ItemStack chest = mc.player.getItemBySlot(EquipmentSlot.CHEST);
        boolean glidingPhase = phase < elytraOnTicks.get();

        if (glidingPhase) {
            if (chest.getItem() != Items.ELYTRA) {
                for (int i = 0; i < mc.player.getInventory().getNonEquipmentItems().size(); i++) {
                    if (mc.player.getInventory().getNonEquipmentItems().get(i).getItem() == Items.ELYTRA) {
                        InvUtils.move().from(i).toArmor(2);
                        break;
                    }
                }
            }
            if (mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA
                && !mc.player.onGround() && !mc.player.isFallFlying()) {
                mc.player.connection.send(new ServerboundPlayerCommandPacket(
                    mc.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
            }
        } else if (chest.getItem() == Items.ELYTRA) {
            for (int i = 0; i < 36; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    InvUtils.move().fromArmor(2).to(i);
                    break;
                }
            }
        }

        if (glidingPhase && fireRockets.get() && ticksSinceLastRocket >= timeBetweenFires.get()) {
            for (int slot = 0; slot < 9; slot++) {
                if (mc.player.getInventory().getItem(slot).getItem() != Items.FIREWORK_ROCKET) continue;
                int previousSlot = mc.player.getInventory().getSelectedSlot();
                mc.player.getInventory().setSelectedSlot(slot);
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                mc.player.getInventory().setSelectedSlot(previousSlot);
                // Prevent repeated use attempts every tick if the interaction event is not emitted.
                ticksSinceLastRocket = 0;
                break;
            }
        }
    }

    @EventHandler
    private void onInteractItem(InteractItemEvent event) {
        if (mc.player == null) return;
        if (mc.player.getItemInHand(event.hand).getItem() == Items.FIREWORK_ROCKET) {
            ticksSinceLastRocket = 0;
        }
    }
}
