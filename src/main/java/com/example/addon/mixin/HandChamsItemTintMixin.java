package com.example.addon.mixin;

import com.example.addon.modules.HandChams;
import com.mojang.blaze3d.vertex.PoseStack;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.model.geometry.ItemQuads;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SubmitNodeCollection.class)
abstract class HandChamsItemTintMixin {
    @ModifyVariable(method = "submitItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int[] megaaddon$itemTints(int[] original) {
        if (!HandChams.isRenderingItem()) return original;
        HandChams module = Modules.get().get(HandChams.class);
        if (!module.isActive()) return original;
        int color = module.getColor();
        return new int[]{color, color, color, color};
    }

    @ModifyVariable(method = "submitItem", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int megaaddon$itemOutlineColor(int original) {
        if (!HandChams.isRenderingItem()) return original;
        HandChams module = Modules.get().get(HandChams.class);
        return module.isActive() ? module.getColor() : original;
    }
}
