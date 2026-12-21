package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

public class KnockbackModifier extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public enum DirectionMode {
        Degrees, TowardSelf, Left, Right
    }

    private final Setting<DirectionMode> mode = sgGeneral.add(new EnumSetting.Builder<DirectionMode>()
        .name("direction").description("Direction of the knockback you inflict.")
        .defaultValue(DirectionMode.Degrees).build());

    private final Setting<Integer> degrees = sgGeneral.add(new IntSetting.Builder()
        .name("knockback-direction-degrees")
        .description("Relative to your yaw: 0 forward, 90 right, 180 toward yourself, 270 left.")
        .defaultValue(180).min(0).max(360).sliderRange(0, 360)
        .visible(() -> mode.get() == DirectionMode.Degrees).build());

    private boolean attacking;
    private float originalYaw;

    public KnockbackModifier() {
        super(AddonTemplate.CATEGORY, "KnockBackModifier",
            "Changes the direction used for attacks that can apply knockback. Requires sprinting or Knockback enchantment.");
    }

    @Override
    public void onActivate() {
        attacking = false;
    }

    @EventHandler
    private void onSendPacket(PacketEvent.Send event) {
        if (attacking || mc.player == null || mc.level == null || mc.getConnection() == null) return;
        if (!(event.packet instanceof ServerboundAttackPacket)) return;

        Registry<Enchantment> enchantments = mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        if (!mc.player.isSprinting()
            && mc.player.getMainHandItem().getEnchantments().getLevel(enchantments.getOrThrow(Enchantments.KNOCKBACK)) == 0) return;

        attacking = true;
        event.cancel();
        originalYaw = mc.player.getYRot();

        float modifiedYaw = switch (mode.get()) {
            case TowardSelf -> originalYaw + 180f;
            case Left -> originalYaw - 90f;
            case Right -> originalYaw + 90f;
            case Degrees -> originalYaw + degrees.get();
        };

        mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(
            modifiedYaw, mc.player.getXRot(), mc.player.onGround(), mc.player.horizontalCollision));
        mc.getConnection().send(event.packet);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || !attacking) return;
        mc.player.setYRot(originalYaw);
        mc.player.yHeadRot = originalYaw;
        attacking = false;
    }
}
