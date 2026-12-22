package com.example.addon.mixin;

import com.example.addon.modules.Cape;
import com.example.addon.util.RainbowCapeTexture;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import meteordevelopment.meteorclient.MeteorClient;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerCapeMixin extends Entity {
    protected AbstractClientPlayerCapeMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void megaaddon$applyCape(CallbackInfoReturnable<PlayerSkin> cir) {
        Cape module = Modules.get().get(Cape.class);
        if (module == null || !module.isActive()) return;
        if (!getUUID().equals(MeteorClient.mc.getUser().getProfileId())) return;

        PlayerSkin original = cir.getReturnValue();
        if (original == null) return;

        ClientAsset.Texture cape = megaaddon$getCapeAsset(module, original);
        if (cape == null) return;

        cir.setReturnValue(new PlayerSkin(
            original.body(),
            cape,
            original.elytra(),
            original.model(),
            original.secure()
        ));
    }

    @Unique
    private ClientAsset.Texture megaaddon$getCapeAsset(Cape module, PlayerSkin original) {
        Identifier id = switch (module.capes.get()) {
            case kawaii -> Identifier.fromNamespaceAndPath("megaaddon", "cape/kawaii.png");
            case cat -> Identifier.fromNamespaceAndPath("megaaddon", "cape/cat.png");
            case idk -> Identifier.fromNamespaceAndPath("megaaddon", "cape/idk.png");
            case turtle -> Identifier.fromNamespaceAndPath("megaaddon", "cape/turtle.png");
            case hutao -> Identifier.fromNamespaceAndPath("megaaddon", "cape/hutao.png");
            case vape -> Identifier.fromNamespaceAndPath("megaaddon", "cape/vape.png");
            case RETRO -> Identifier.fromNamespaceAndPath("megaaddon", "cape/retro.png");
            case h0rny -> Identifier.fromNamespaceAndPath("megaaddon", "cape/h0rny.png");
            case astolfo -> Identifier.fromNamespaceAndPath("megaaddon", "cape/astolfo.png");
            case RusherHack -> Identifier.fromNamespaceAndPath("megaaddon", "cape/rusherhack.png");
            case phobos -> Identifier.fromNamespaceAndPath("megaaddon", "cape/phobos.png");
            case Shoreline -> Identifier.fromNamespaceAndPath("megaaddon", "cape/shoreline.png");
            case future -> Identifier.fromNamespaceAndPath("megaaddon", "cape/future.png");
            case Custom1 -> Identifier.fromNamespaceAndPath("megaaddon", "cape/My Cape.png");
            case Custom2 -> Identifier.fromNamespaceAndPath("megaaddon", "cape/SkinMC-Cape-148781.png");
            case Custom3 -> Identifier.fromNamespaceAndPath("megaaddon", "cape/SkinMC-Cape-160911.png");
            case RGB -> {
                RainbowCapeTexture.init();
                yield RainbowCapeTexture.ID;
            }
            default -> null;
        };

        if (id == null) return original.cape();
        return new ClientAsset.ResourceTexture(id, id);
    }
}
