package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;

public class AttackEffects extends Module {
    private final Setting<ParticleMode> particle = settings.getDefaultGroup().add(
        new EnumSetting.Builder<ParticleMode>()
            .name("particles")
            .description("Particles spawned when you hit a living entity.")
            .defaultValue(ParticleMode.Crit)
            .build()
    );

    private final Setting<Integer> amount = settings.getDefaultGroup().add(
        new IntSetting.Builder()
            .name("particle-amount")
            .description("Number of particles spawned per hit.")
            .defaultValue(5)
            .min(1)
            .max(20)
            .visible(() -> particle.get() != ParticleMode.None)
            .build()
    );

    private final Setting<SoundMode> sound = settings.getDefaultGroup().add(
        new EnumSetting.Builder<SoundMode>()
            .name("sound")
            .description("Sound played when you hit a living entity.")
            .defaultValue(SoundMode.Orb)
            .build()
    );

    public AttackEffects() {
        super(AddonTemplate.CATEGORY, "attack-effects", "Adds particle and sound feedback when attacking living entities.");
    }

    @EventHandler
    private void onAttack(AttackEntityEvent event) {
        if (!(event.entity instanceof LivingEntity target) || mc.level == null || mc.player == null) return;

        ParticleOptions options = switch (particle.get()) {
            case Crit -> ParticleTypes.CRIT;
            case Magic -> ParticleTypes.ENCHANT;
            case Fire -> ParticleTypes.FLAME;
            case Heart -> ParticleTypes.HEART;
            case Smoke -> ParticleTypes.SMOKE;
            case Water -> ParticleTypes.SPLASH;
            case None -> null;
        };

        if (options != null) {
            for (int i = 0; i < amount.get(); i++) {
                double x = target.getX() + (Math.random() - 0.5) * target.getBbWidth();
                double y = target.getY() + target.getBbHeight() * (0.3 + Math.random() * 0.6);
                double z = target.getZ() + (Math.random() - 0.5) * target.getBbWidth();
                mc.level.addParticle(options, x, y, z, 0, 0.04, 0);
            }
        }

        switch (sound.get()) {
            case Hit -> mc.player.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 1.15f);
            case Orb -> mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.0f);
            case None -> { }
        }
    }

    public enum ParticleMode { None, Crit, Magic, Fire, Heart, Smoke, Water }
    public enum SoundMode { None, Hit, Orb }
}
