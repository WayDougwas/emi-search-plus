package com.xorume.emisearchplus.mixin;

import com.xorume.emisearchplus.ui.SearchOverlay;
import dev.emi.emi.screen.EmiScreenManager;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * O EMI recebe mouse/teclado direto do MouseHandler/KeyboardHandler, antes dos eventos de tela do NeoForge/Fabric.
 * Sem isto, um clique no menu "pesquisar por" ou na lista de sugestões chegava antes ao EMI
 * (que abria a receita do item atrás do menu).
 */
@Mixin(value = EmiScreenManager.class, remap = false)
public class EmiScreenManagerMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private static void esp$click(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (SearchOverlay.mouseClicked(event)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private static void esp$release(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (SearchOverlay.consumeRelease(event)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private static void esp$scroll(double mouseX, double mouseY, double amount, CallbackInfoReturnable<Boolean> cir) {
        if (SearchOverlay.mouseScrolled(mouseX, mouseY, amount)) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private static void esp$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (SearchOverlay.keyPressed(event)) cir.setReturnValue(true);
    }
}
