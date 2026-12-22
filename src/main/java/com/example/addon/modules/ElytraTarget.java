package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

public class ElytraTarget extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final Setting<Boolean> targetFriends = sgGeneral.add(new BoolSetting.Builder().name("target-friends").description("Allow targeting friends.").defaultValue(false).build());
    private final Setting<Double> radius = sgGeneral.add(new DoubleSetting.Builder().name("radius").description("Maximum target distance.").defaultValue(64).range(1, 256).sliderMax(256).build());
    private final Setting<Integer> interval = sgGeneral.add(new IntSetting.Builder().name("fireworks-interval").description("Ticks between firework uses.").defaultValue(10).range(1, 40).sliderRange(1, 40).build());
    private final Setting<Boolean> useRaycast = sgGeneral.add(new BoolSetting.Builder().name("require-line-of-sight").defaultValue(true).build());
    private int ticks;
    private int aimTicks;

    public ElytraTarget() {
        super(AddonTemplate.CATEGORY, "elytra-target", "Aims toward nearby players while gliding and periodically uses fireworks.");
    }

    @Override
    public void onDeactivate() {
        ticks = 0;
        aimTicks = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || !mc.player.isFallFlying() || mc.player.getItemBySlot(EquipmentSlot.CHEST).getItem() != Items.ELYTRA) {
            ticks = 0;
            aimTicks = 0;
            return;
        }

        Player target = null;
        double best = radius.get() * radius.get();
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || (!targetFriends.get() && !Friends.get().shouldAttack(player))) continue;
            double distance = mc.player.distanceToSqr(player);
            if (distance < best) {
                best = distance;
                target = player;
            }
        }

        if (target != null) {
            aimTicks++;
            if (aimTicks >= 1) {
                Rotations.rotate(Rotations.getYaw(target), Rotations.getPitch(target));
                aimTicks = 0;
            }
            if ((!useRaycast.get() || PlayerUtils.canSeeEntity(target)) && ++ticks >= interval.get()) {
                var rocket = InvUtils.findInHotbar(Items.FIREWORK_ROCKET);
                if (rocket.found()) {
                    if (rocket.getHand() != null) {
                        mc.gameMode.useItem(mc.player, rocket.getHand());
                    } else if (InvUtils.swap(rocket.slot(), true)) {
                        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                        InvUtils.swapBack();
                    }
                }
                ticks = 0;
            }
        } else {
            ticks = 0;
        }
    }
}
