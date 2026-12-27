package com.example.addon.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.example.addon.modules.HandChams;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AvatarRenderer.class)
public abstract class HandChamsMixin {
    @ModifyExpressionValue(
        method = "renderHand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityTranslucent(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;")
    )
    private RenderType megaaddon$handTexture(RenderType original, com.mojang.blaze3d.vertex.PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, Identifier skinTexture, ModelPart arm, boolean hasSleeve) {
        HandChams module = Modules.get().get(HandChams.class);
        if (!module.isActive()) return original;
        Identifier texture = module.keepTexture.get() ? skinTexture : meteordevelopment.meteorclient.systems.modules.render.Chams.BLANK;
        return RenderTypes.entityTranslucent(texture);
    }

    @WrapWithCondition(
        method = "renderHand",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/UvMapping;)V")
    )
    private boolean megaaddon$handColor(SubmitNodeCollector collector, ModelPart part, com.mojang.blaze3d.vertex.PoseStack poseStack, RenderType renderType, int light, int overlay, UvMapping uvMapping) {
        HandChams module = Modules.get().get(HandChams.class);
        if (!module.isActive()) return true;
        collector.submitModelPart(part, poseStack, renderType, light, OverlayTexture.NO_OVERLAY, uvMapping, module.getColor(), 0);
        return false;
    }
}
