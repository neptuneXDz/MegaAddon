package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.entity.TargetUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class MaceAura extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final Setting<Double> radius = sgGeneral.add(new DoubleSetting.Builder().name("radius").description("Target radius.").defaultValue(5).range(0.1, 10).sliderMax(10).build());
    private final Setting<Double> height = sgGeneral.add(new DoubleSetting.Builder().name("height").description("Vertical packet displacement used for the mace attack.").defaultValue(100).range(1, 255).sliderMax(255).build());
    private final Setting<Boolean> targetAnimals = sgGeneral.add(new BoolSetting.Builder().name("target-animals").defaultValue(false).build());
    private final Setting<Boolean> targetMonsters = sgGeneral.add(new BoolSetting.Builder().name("target-monsters").defaultValue(true).build());
    private final Setting<Boolean> targetPlayers = sgGeneral.add(new BoolSetting.Builder().name("target-players").defaultValue(true).build());
    private final Setting<Boolean> targetFriends = sgGeneral.add(new BoolSetting.Builder().name("target-friends").defaultValue(false).build());
    private final Setting<Boolean> triggerOnClick = sgGeneral.add(new BoolSetting.Builder().name("trigger-on-click").description("Only trigger while attack is held.").defaultValue(false).build());

    private LivingEntity target;
    private boolean jumped;

    public MaceAura() {
        super(AddonTemplate.CATEGORY, "mace-aura", "Automatically performs a packet-assisted mace smash against nearby targets.");
    }

    @Override
    public void onDeactivate() {
        target = null;
        jumped = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;
        target = (LivingEntity) TargetUtils.get(entity -> {
            if (!(entity instanceof LivingEntity living) || entity == mc.player || !living.isAlive()) return false;
            if (!PlayerUtils.isWithin(entity, radius.get())) return false;
            if (entity instanceof Player player) return targetPlayers.get() && (targetFriends.get() || meteordevelopment.meteorclient.systems.friends.Friends.get().shouldAttack(player));
            if (entity instanceof Animal) return targetAnimals.get();
            return entity instanceof Enemy && targetMonsters.get();
        }, meteordevelopment.meteorclient.utils.entity.SortPriority.LowestDistance);
    }

    @EventHandler
    private void onPostTick(TickEvent.Post event) {
        if (mc.player == null || mc.getConnection() == null || target == null || !target.isAlive() || target.isRemoved()) {
            jumped = false;
            return;
        }
        if (triggerOnClick.get() && !mc.options.keyAttack.isDown()) return;
        if (mc.player.getAttackStrengthScale(0) < 1) return;

        int packets = Math.max(1, (int) Math.ceil(height.get() / 10.0));
        for (int i = 0; i < packets; i++) {
            mc.getConnection().send(new ServerboundMovePlayerPacket.StatusOnly(false, mc.player.horizontalCollision));
        }

        if (!jumped) {
            Vec3 pos = mc.player.position().add(0, height.get(), 0);
            mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(pos.x, pos.y, pos.z, false, mc.player.horizontalCollision));
            jumped = true;
        } else {
            Vec3 pos = mc.player.position();
            mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(pos.x, pos.y, pos.z, false, mc.player.horizontalCollision));
            mc.gameMode.attack(mc.player, target);
            jumped = false;
        }
    }
}
