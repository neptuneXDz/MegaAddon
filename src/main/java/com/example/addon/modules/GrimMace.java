package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

public class GrimMace extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> fallThreshold = sgGeneral.add(new DoubleSetting.Builder()
        .name("fall-threshold")
        .description("Minimum fall distance before the smash timing alert is shown.")
        .defaultValue(3.0)
        .range(1.5, 20.0)
        .sliderMax(12.0)
        .build());

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("target-range")
        .description("Maximum distance for the target timing alert.")
        .defaultValue(5.0)
        .range(1.0, 8.0)
        .sliderMax(8.0)
        .build());

    private final Setting<Boolean> maceRequired = sgGeneral.add(new BoolSetting.Builder()
        .name("require-mace")
        .description("Only show alerts while holding a mace.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> showEstimate = sgGeneral.add(new BoolSetting.Builder()
        .name("damage-estimate")
        .description("Include a rough unarmoured smash-damage estimate in the alert.")
        .defaultValue(true)
        .build());

    private boolean alertedThisFall;

    public GrimMace() {
        super(AddonTemplate.COMBAT_TRAIN, "grim-mace",
            "Assists manual mace smashes with fall-distance, target and impact-timing alerts. Does not automate attacks or movement.");
    }

    @Override
    public void onDeactivate() {
        alertedThisFall = false;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) {
            alertedThisFall = false;
            return;
        }

        if (mc.player.onGround() || mc.player.getDeltaMovement().y >= 0) {
            alertedThisFall = false;
            return;
        }

        if (maceRequired.get() && !mc.player.getMainHandItem().is(Items.MACE)) return;
        if (!(mc.hitResult instanceof EntityHitResult hit)) return;

        Entity entity = hit.getEntity();
        if (!(entity instanceof LivingEntity target) || target == mc.player
            || !target.isAlive() || target.isRemoved()) return;
        if (mc.player.distanceTo(target) > range.get()) return;

        double fallDistance = mc.player.fallDistance;
        if (fallDistance < fallThreshold.get() || alertedThisFall) return;

        String message = "[GrimMace] Smash window: " + target.getName().getString()
            + " | fall " + String.format(java.util.Locale.ROOT, "%.1f", fallDistance) + " blocks";
        if (showEstimate.get()) {
            // Approximation only: actual damage depends on the game's smash rules,
            // enchantments, target armour and other damage modifiers.
            double estimate = 6.0 + Math.max(0.0, fallDistance - 3.0) * 4.0;
            message += " | approx. " + String.format(java.util.Locale.ROOT, "%.1f", estimate) + " base damage";
        }

        ChatUtils.sendMsg(Component.literal(message));
        alertedThisFall = true;
    }
}
