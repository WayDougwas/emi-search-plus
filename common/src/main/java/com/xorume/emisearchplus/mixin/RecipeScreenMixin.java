package com.xorume.emisearchplus.mixin;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.ui.Highlighter;
import com.xorume.emisearchplus.ui.RecipeFilter;
import com.xorume.emisearchplus.ui.RecipeSearchHolder;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.screen.RecipeScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.PreeditEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import com.mojang.datafixers.util.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Barra de pesquisa na tela de receitas do EMI: filtra as receitas mostradas (Extended+: &lt;entradas &gt;saídas ^outros). */
@Mixin(value = RecipeScreen.class, remap = false)
public abstract class RecipeScreenMixin extends Screen implements RecipeSearchHolder {
    @Shadow private Map<EmiRecipeCategory, List<EmiRecipe>> recipes;
    @Shadow private List<dev.emi.emi.screen.WidgetGroup> currentPage;
    @Shadow private int tab;
    @Shadow private int page;
    @Shadow private int tabPage;
    @Shadow int backgroundWidth;
    @Shadow int backgroundHeight;
    @Shadow int x;
    @Shadow int y;

    @Shadow public abstract EmiRecipeCategory getFocusedCategory();
    @Shadow public abstract void focusCategory(EmiRecipeCategory category);

    @Unique private Map<EmiRecipeCategory, List<EmiRecipe>> esp$all;
    @Unique private EditBox esp$box;
    @Unique private String esp$text = "";
    @Unique private boolean esp$focused;
    @Unique private boolean esp$noMatch;
    @Unique private int esp$shown = -1;
    @Unique private int esp$total;
    @Unique private volatile int esp$gen;
    @Unique private List<Pair<Integer, Style>> esp$styles = List.of();
    /** Matcher (main thread) usado para destacar os slots que bateram. */
    @Unique private com.xorume.emisearchplus.parse.RecipeMatcher esp$highlight;

    protected RecipeScreenMixin(Component title) {
        super(title);
    }

    @Unique
    private boolean esp$enabled() {
        return Config.get().recipeSearch && this.height >= 140;
    }

    @Override
    public EditBox esp$searchBox() {
        return esp$box;
    }

    @Override
    public void esp$focusSearch() {
        esp$focus(true);
    }

    // ------------------------------------------------------------------ layout

    /** Abre 18 px embaixo do fundo para a barra. */
    @Inject(method = "init", at = @At(value = "FIELD", target = "Ldev/emi/emi/screen/RecipeScreen;backgroundHeight:I",
            opcode = 181, shift = At.Shift.AFTER, ordinal = 0))
    private void esp$shrink(CallbackInfo ci) {
        if (esp$enabled()) backgroundHeight -= 18;
    }

    /** Mantém o topo onde estava (o EMI centraliza pela altura já reduzida). */
    @Inject(method = "init", at = @At(value = "FIELD", target = "Ldev/emi/emi/screen/RecipeScreen;y:I",
            opcode = 181, shift = At.Shift.AFTER, ordinal = 0))
    private void esp$shiftY(CallbackInfo ci) {
        if (esp$enabled()) y -= 9;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void esp$init(CallbackInfo ci) {
        if (!esp$enabled() || recipes == null) {
            esp$box = null;
            return;
        }
        if (esp$all == null) {
            esp$all = new LinkedHashMap<>(recipes);
            esp$total = RecipeFilter.count(esp$all);
        }
        EditBox b = new EditBox(this.font, x + 1, y + backgroundHeight + 3, Math.max(40, backgroundWidth - 2), 14,
                Component.translatable("emisearchplus.recipe_search"));
        b.setMaxLength(256);
        b.setHint(Component.translatable("emisearchplus.recipe_search.hint").withStyle(ChatFormatting.DARK_GRAY));
        b.setValue(esp$text);
        b.addFormatter((part, offset) -> {
            Config c = Config.get();
            if (c.extendedPlus() && c.syntaxHighlight && !esp$styles.isEmpty()) {
                try {
                    return Highlighter.format(esp$styles, part, offset);
                } catch (Throwable ignored) {
                }
            }
            return FormattedCharSequence.forward(part, Style.EMPTY);
        });
        b.setResponder(this::esp$changed);
        b.setFocused(esp$focused);
        esp$box = b;
    }

    @Inject(method = "getBounds", at = @At("RETURN"), cancellable = true)
    private void esp$bounds(CallbackInfoReturnable<Bounds> cir) {
        if (esp$box == null) return;
        Bounds b = cir.getReturnValue();
        cir.setReturnValue(new Bounds(b.x(), b.y(), b.width(), b.height() + 20));
    }

    // ------------------------------------------------------------------ filtro

    @Unique
    private void esp$changed(String text) {
        esp$text = text;
        Config c = Config.get();
        esp$styles = c.extendedPlus() && c.syntaxHighlight && !text.isEmpty() ? Highlighter.styles(text, true) : List.of();
        int gen = ++esp$gen;
        Map<EmiRecipeCategory, List<EmiRecipe>> all = esp$all;
        if (all == null) return;
        if (text.isBlank()) {
            esp$apply(null, gen);
            return;
        }
        com.xorume.emisearchplus.parse.RecipeMatcher.Context ctx = com.xorume.emisearchplus.parse.RecipeMatcher.Context.EMPTY;
        if (com.xorume.emisearchplus.parse.RecipeMatcher.needsContext(text)) {
            Minecraft mc = Minecraft.getInstance();
            ctx = new com.xorume.emisearchplus.parse.RecipeMatcher.Context(
                    mc.player == null ? null : dev.emi.emi.api.recipe.EmiPlayerInventory.of(mc.player),
                    com.xorume.emisearchplus.ui.SccStock.snapshot());
        }
        com.xorume.emisearchplus.parse.RecipeMatcher.Context fctx = ctx;
        RecipeFilter.schedule(() -> {
            if (gen != esp$gen) return;
            Map<EmiRecipeCategory, List<EmiRecipe>> res = RecipeFilter.filter(all, text, fctx, () -> gen != esp$gen);
            if (res == null) return;
            Minecraft.getInstance().execute(() -> esp$apply(res, gen));
        });
    }

    @Unique
    private void esp$apply(Map<EmiRecipeCategory, List<EmiRecipe>> res, int gen) {
        if (gen != esp$gen || esp$all == null) return;
        try {
            esp$highlight = res == null || !Config.get().highlightMatches ? null
                    : new com.xorume.emisearchplus.parse.RecipeMatcher(esp$text);
        } catch (Throwable t) {
            esp$highlight = null;
        }
        Map<EmiRecipeCategory, List<EmiRecipe>> target;
        if (res == null) {
            target = esp$all;
            esp$noMatch = false;
            esp$shown = -1;
        } else if (res.isEmpty()) {
            // o EMI não aceita um mapa vazio: mantém o que está na tela e cobre com o aviso
            esp$noMatch = true;
            esp$shown = 0;
            return;
        } else {
            target = res;
            esp$noMatch = false;
            esp$shown = RecipeFilter.count(res);
        }
        if (target == recipes) return;
        EmiRecipeCategory focused = null;
        try {
            focused = getFocusedCategory();
        } catch (Throwable ignored) {
        }
        boolean keep = focused != null && target.containsKey(focused);
        recipes = target;
        if (!keep) {
            tab = 0;
            page = 0;
            tabPage = 0;
        }
        esp$focused = esp$box != null && esp$box.isFocused();
        int cursor = esp$box != null ? esp$box.getCursorPosition() : -1;
        this.rebuildWidgets();
        if (esp$box != null && cursor >= 0) {
            esp$box.setCursorPosition(Math.min(cursor, esp$box.getValue().length()));
            // sem isto o resto do texto ficava selecionado e a próxima letra digitada o apagava
            esp$box.setHighlightPos(esp$box.getCursorPosition());
        }
        if (keep) {
            try {
                // já na categoria certa: focusCategory voltaria para a página 0
                if (getFocusedCategory() != focused) focusCategory(focused);
            } catch (Throwable ignored) {
            }
        }
    }

    @Unique
    private void esp$focus(boolean f) {
        if (esp$box == null) return;
        if (!f && esp$box.isFocused()) RecipeSearchHolder.remember(esp$box.getValue());
        // o jogo liga/desliga o IME a cada mudança de foco: quem perde o foco vem antes de quem ganha
        if (f && EmiScreenManager.search != null && EmiScreenManager.search.isFocused()) {
            EmiScreenManager.search.setFocused(false);
        }
        esp$box.setFocused(f);
        esp$focused = f;
    }

    // ------------------------------------------------------------------ desenho

    /** Antes de o EMI soltar os tooltips guardados, para eles ficarem por cima da barra e dos contornos. */
    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/runtime/EmiDrawContext;flushDeferredTooltips()V"))
    private void esp$render(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        EditBox b = esp$box;
        if (b == null) return;
        if (b.isFocused() && EmiScreenManager.search != null && EmiScreenManager.search.isFocused()) {
            esp$focus(false);
            // tirar o foco daqui desligou o IME que a barra principal acabou de ligar
            Minecraft.getInstance().onTextInputFocusChange(EmiScreenManager.search, true);
        }
        String count = esp$shown < 0 ? "" : esp$shown + "/" + esp$total;
        int cw = count.isEmpty() ? 0 : this.font.width(count) + 6;
        b.setX(x + 1);
        b.setY(y + backgroundHeight + 3);
        b.setWidth(Math.max(40, backgroundWidth - 2 - cw - 14));
        g.nextStratum();
        com.xorume.emisearchplus.parse.RecipeMatcher hl = esp$highlight;
        if (hl != null && !esp$noMatch && currentPage != null) {
            try {
                for (dev.emi.emi.screen.WidgetGroup grp : currentPage) {
                    for (dev.emi.emi.api.widget.Widget w : grp.widgets) {
                        if (!(w instanceof dev.emi.emi.api.widget.SlotWidget sw) || !hl.highlights(grp.recipe, sw.getStack(), sw.getRecipe() != null)) continue;
                        Bounds sb = sw.getBounds();
                        int sx = grp.x() + sb.x(), sy = grp.y() + sb.y();
                        g.fill(sx + 1, sy + 1, sx + sb.width() - 1, sy + sb.height() - 1, 0x30FFD040);
                        g.outline(sx, sy, sb.width(), sb.height(), 0xFFFFC020);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (esp$noMatch) {
            g.fill(x + 4, y + 4, x + backgroundWidth - 4, y + backgroundHeight - 4, 0xD0101010);
            Component msg = Component.translatable("emisearchplus.recipe_search.none");
            g.centeredText(this.font, msg, x + backgroundWidth / 2, y + backgroundHeight / 2 - 4, 0xFFFF5555);
        }
        b.extractRenderState(g, mx, my, delta);
        if (esp$noMatch) g.outline(b.getX() - 1, b.getY() - 1, b.getWidth() + 2, b.getHeight() + 2, 0xFFFF5555);
        if (!count.isEmpty()) {
            g.text(this.font, count, b.getX() + b.getWidth() + 4, b.getY() + 3, esp$noMatch ? 0xFFFF5555 : 0xFFA0A0A0, false);
        }
        // botão "?" (ajuda)
        int hx = x + backgroundWidth - 13, hy = b.getY();
        boolean hh = mx >= hx && mx < hx + 12 && my >= hy && my < hy + 14;
        g.fill(hx, hy, hx + 12, hy + 14, hh ? 0xFF505080 : 0xFF303040);
        g.outline(hx, hy, 12, 14, 0xFF8080A0);
        g.text(this.font, "?", hx + 4, hy + 3, 0xFFFFFFFF, false);
        if (hh) g.setTooltipForNextFrame(this.font, com.xorume.emisearchplus.ui.HelpScreen.openTooltip(), mx, my);
        if (!b.isFocused() && b.isMouseOver(mx, my)) {
            g.setTooltipForNextFrame(this.font, List.of(
                    Component.translatable("emisearchplus.recipe_search.tip1").getVisualOrderText(),
                    Component.translatable("emisearchplus.recipe_search.tip2").withStyle(ChatFormatting.GRAY).getVisualOrderText(),
                    Component.translatable("emisearchplus.recipe_search.tip3").withStyle(ChatFormatting.GRAY).getVisualOrderText()), mx, my);
        }
    }

    // ------------------------------------------------------------------ entrada

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void esp$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        EditBox b = esp$box;
        if (b == null) return;
        int key = event.key();
        if (b.isFocused()) {
            if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                esp$focus(false);
            } else {
                b.keyPressed(event);
            }
            cir.setReturnValue(true);
        } else if (key == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
            esp$focus(true);
            cir.setReturnValue(true);
        }
    }

    /** Texto em composição do IME: a barra não é filha da tela, então a tela não o entregaria. */
    @Override
    public boolean preeditUpdated(PreeditEvent event) {
        EditBox b = esp$box;
        return b != null && b.isFocused() ? b.preeditUpdated(event) : super.preeditUpdated(event);
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void esp$char(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
        EditBox b = esp$box;
        if (b != null && b.isFocused()) {
            b.charTyped(event);
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void esp$click(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        EditBox b = esp$box;
        if (b == null) return;
        double mx = event.x(), my = event.y();
        int button = event.button();
        int hx = x + backgroundWidth - 13, hy = b.getY();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && mx >= hx && mx < hx + 12 && my >= hy && my < hy + 14) {
            com.xorume.emisearchplus.Compat.setScreen(new com.xorume.emisearchplus.ui.HelpScreen((Screen) (Object) this));
            cir.setReturnValue(true);
            return;
        }
        if (b.isMouseOver(mx, my)) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) b.setValue("");
            esp$focus(true);
            // o botão direito limpa e foca; para o EditBox, sempre um clique esquerdo
            b.mouseClicked(new MouseButtonEvent(mx, my, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, event.modifiers())), doubleClick);
            cir.setReturnValue(true);
        } else if (b.isFocused()) {
            esp$focus(false);
        }
    }
}
