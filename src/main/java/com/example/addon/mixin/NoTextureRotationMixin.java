package com.example.addon.mixin;

import com.example.addon.modules.NoTextureRotation;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.class)
public abstract class NoTextureRotationMixin {
    @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
    private void megaaddon$fixedTextureSeed(BlockState state, BlockPos pos, CallbackInfoReturnable<Long> cir) {
        NoTextureRotation module = Modules.get().get(NoTextureRotation.class);
        if (module != null && module.isActive()) cir.setReturnValue(0L);
    }
}
