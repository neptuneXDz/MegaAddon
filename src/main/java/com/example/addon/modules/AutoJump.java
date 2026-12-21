package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

public class AutoJump extends Module {
    private final Setting<Boolean> onlySprint = settings.getDefaultGroup().add(
        new BoolSetting.Builder()
            .name("only-sprint")
            .description("Only jump automatically while sprinting.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Boolean> onlyMove = settings.getDefaultGroup().add(
        new BoolSetting.Builder()
            .name("only-move")
            .description("Only jump automatically while moving.")
            .defaultValue(true)
            .build()
    );

    public AutoJump() {
        super(AddonTemplate.CATEGORY, "auto-jump", "Automatically jumps when grounded.");
    }

    @EventHandler
    private void onMove(PlayerMoveEvent event) {
        if (mc.player == null || event.movement == null) return;
        if (onlyMove.get() && !PlayerUtils.isMoving()) return;
        if (onlySprint.get() && !mc.player.isSprinting()) return;
        if (!mc.player.onGround()) return;

        double jumpVelocity = 0.40123128;
        var jumpBoost = mc.player.getEffect(MobEffects.JUMP_BOOST);
        if (jumpBoost != null) jumpVelocity += (jumpBoost.getAmplifier() + 1) * 0.1;

        mc.player.jumpFromGround();
        event.movement = new Vec3(event.movement.x, jumpVelocity, event.movement.z);
    }
}
