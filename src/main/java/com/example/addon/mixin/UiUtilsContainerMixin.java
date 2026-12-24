package com.example.addon.mixin;

import com.example.addon.uiutils.UiUtilsPanel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class UiUtilsContainerMixin<T extends AbstractContainerMenu> extends Screen {
    protected UiUtilsContainerMixin(Component title) {
        super(title);
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void megaaddon$addUiUtilsControls(CallbackInfo info) {
        UiUtilsPanel.attach(widget -> addRenderableWidget(widget));
    }
}
