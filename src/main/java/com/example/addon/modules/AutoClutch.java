package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class AutoClutch extends Module {
    private final Setting<Double> minFall = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("minimum-fall-distance").description("Minimum fall distance before attempting a water clutch.")
        .defaultValue(5).min(2).sliderMax(20).build());
    private final Setting<Integer> reach = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("look-ahead").description("Maximum distance below the player to search for a landing surface.")
        .defaultValue(12).min(3).sliderRange(3, 32).build());

    private boolean attempted;

    public AutoClutch() {
        super(AddonTemplate.CATEGORY, "auto-clutch", "Attempts a water-bucket clutch when falling toward a solid surface.");
    }

    @Override
    public void onDeactivate() {
        attempted = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.player.onGround()) {
            attempted = false;
            return;
        }
        if (attempted || mc.player.fallDistance < minFall.get() || mc.player.getDeltaMovement().y >= 0) return;

        int bucketSlot = -1;
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.WATER_BUCKET)) { bucketSlot = i; break; }
        }
        if (bucketSlot < 0) return;

        Vec3 start = mc.player.getEyePosition();
        Vec3 end = start.add(0, -reach.get(), 0);
        BlockHitResult hit = mc.level.clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, mc.player));
        if (hit.getType() != Type.BLOCK) return;

        int previous = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(bucketSlot);
        var result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        if (result.consumesAction()) {
            mc.gameMode.swing(InteractionHand.MAIN_HAND);
            attempted = true;
        } else {
            mc.player.getInventory().setSelectedSlot(previous);
        }
    }
}
