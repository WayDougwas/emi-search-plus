package com.xorume.emisearchplus.mixin;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.ui.Highlighter;
import com.xorume.emisearchplus.ui.SearchOverlay;
import dev.emi.emi.screen.widget.EmiSearchWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Style;
import com.mojang.datafixers.util.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Realce de sintaxe Extended+ e contador de resultados na barra principal do EMI. */
@Mixin(value = EmiSearchWidget.class, remap = false)
public abstract class EmiSearchWidgetMixin {
    // Tipo bruto: o elemento é Tuple no SEMI para 26.1 e Pair a partir de 26.2
    @SuppressWarnings("rawtypes")
    @Shadow private List styles;

    // responder do campo (lambda do construtor): roda antes do EmiSearch.search, depois de o EMI montar os estilos
    @Inject(method = "lambda$new$1", require = 0, at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/search/EmiSearch;search(Ljava/lang/String;)V"))
    private void esp$highlight(String text, CallbackInfo ci) {
        Config c = Config.get();
        if (!c.extendedPlus() || !c.syntaxHighlight || text.isEmpty()) return;
        try {
            List<Pair<Integer, Style>> s = Highlighter.styles(text, false);
            if (!s.isEmpty()) styles = Highlighter.toEmiStyles(s);
        } catch (Throwable ignored) {
        }
    }

    /** Contador de resultados: desenhado junto com a barra, para ficar embaixo dos tooltips. */
    @Inject(method = "extractWidgetRenderState", at = @At("TAIL"))
    private void esp$count(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        SearchOverlay.renderCount(g);
    }
}
