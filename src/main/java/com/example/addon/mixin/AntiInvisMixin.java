package com.example.addon.mixin;

import com.example.addon.modules.AntiInvis;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class AntiInvisMixin {
    @Inject(method = "isInvisible", at = @At("RETURN"), cancellable = true)
    private void megaaddon$showInvisiblePlayers(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player && Modules.get().isActive(AntiInvis.class)) cir.setReturnValue(false);
    }
}
