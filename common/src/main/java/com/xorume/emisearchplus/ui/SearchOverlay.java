package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.calc.Calculator;
import com.xorume.emisearchplus.mixin.EmiSearchWidgetAccessor;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.screen.widget.EmiSearchWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.List;
import java.util.Objects;

/** Lista de sugestões e resultado da calculadora, desenhados por cima da tela, para a barra que estiver focada. */
public final class SearchOverlay {
    private static final int ROW = 11;

    private record Active(EditBox box, List<String> history, List<String> pins, boolean recipe) {}

    private static EditBox lastBox;
    private static String lastText;
    private static int lastCursor = -1;
    private static List<Autocomplete.Suggestion> suggestions = List.of();
    private static final ListScroll scroll = new ListScroll();
    private static boolean navigated;
    private static String dismissedFor;
    // área desenhada da lista (para cliques e para a roda do mouse)
    private static int listX, listY, listW, listH;

    private SearchOverlay() {}

    private static Active active() {
        Minecraft mc = Minecraft.getInstance();
        Screen screen = com.xorume.emisearchplus.Compat.screen();
        if (screen == null) return null;
        if (screen instanceof RecipeSearchHolder h) {
            EditBox b = h.esp$searchBox();
            if (b != null && b.isFocused()) return new Active(b, RecipeSearchHolder.HISTORY, HistoryStore.RECIPE_PINNED, true);
        }
        try {
            EmiSearchWidget w = mainWidget(screen);
            if (w != null && w.isFocused()) {
                return new Active(w, ((EmiSearchWidgetAccessor) (Object) w).esp$getSearchHistory(), HistoryStore.MAIN_PINNED, false);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Tela onde o EMI está ativo (inventários, receitas, configuração do EMI). */
    static boolean emiScreen(Screen screen) {
        if (screen instanceof RecipeSearchHolder || screen instanceof dev.emi.emi.screen.ConfigScreen) return true;
        try {
            dev.emi.emi.screen.EmiScreenBase base = dev.emi.emi.screen.EmiScreenBase.getCurrent();
            return base != null && !base.isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    /** A barra principal do EMI, se ela está nesta tela. */
    private static EmiSearchWidget mainWidget(Screen screen) {
        EmiSearchWidget w = EmiScreenManager.search;
        if (w == null || !w.visible || screen == null) return null;
        try {
            dev.emi.emi.screen.EmiScreenBase base = dev.emi.emi.screen.EmiScreenBase.getCurrent();
            if (base == null || base.isEmpty()) return null;
        } catch (Throwable ignored) {
        }
        HistoryStore.seed(((EmiSearchWidgetAccessor) (Object) w).esp$getSearchHistory());
        return w;
    }

    private static void refresh(Active a) {
        String text = a.box().getValue();
        int cursor = a.box().getCursorPosition();
        if (a.box() == lastBox && text.equals(lastText) && cursor == lastCursor) return;
        lastBox = a.box();
        lastText = text;
        lastCursor = cursor;
        navigated = false;
        if (!Objects.equals(dismissedFor, text)) dismissedFor = null;
        suggestions = Config.get().autocomplete && Calculator.tryEval(text) == null
                ? Autocomplete.compute(text, cursor, a.history(), a.pins(), Config.get().suggestNames(a.recipe())) : List.of();
        scroll.reset(suggestions.size());
        listW = 0;
    }

    private static boolean listVisible() {
        return !suggestions.isEmpty() && dismissedFor == null;
    }

    public static void render(GuiGraphicsExtractor g, int mx, int my) {
        HoverSearch.render(g, mx, my);
        Active a = active();
        if (a == null) {
            lastBox = null;
            suggestions = List.of();
            return;
        }
        refresh(a);
        EditBox box = a.box();
        Font font = Minecraft.getInstance().font;
        int screenH = g.guiHeight();
        g.nextStratum();
        if (Config.get().calculator) {
            Double v = Calculator.tryEval(box.getValue());
            if (v != null) {
                String s = Calculator.describe(v);
                int w = font.width(s) + 6;
                int x = box.getX() + box.getWidth() - w;
                int y = box.getY() - ROW - 1;
                if (y < 0) y = box.getY() + box.getHeight() + 1;
                g.fill(x, y, x + w, y + ROW, 0xE0101010);
                g.outline(x, y, w, ROW, 0xFF55AA55);
                g.text(font, s, x + 3, y + 2, 0xFF7FFF7F, false);
            }
        }
        if (listVisible()) {
            // embaixo da barra se couber, senão em cima, senão no lado maior com menos linhas
            int under = box.getY() + box.getHeight() + 1;
            int roomBelow = (screenH - under - 2) / ROW, roomAbove = (box.getY() - 3) / ROW;
            int rows = Math.min(Math.max(1, Config.get().maxSuggestions), suggestions.size());
            boolean below = rows <= roomBelow || (rows > roomAbove && roomBelow >= roomAbove);
            if (a.recipe() && suggestions.get(0).itemName()) {
                // aparece a cada palavra digitada: não pode tapar as receitas que a busca está filtrando
                below = below || roomBelow >= 3;
                if (!below) rows = Math.min(rows, 3);
            }
            scroll.setVisible(Math.min(rows, below ? roomBelow : roomAbove));
            rows = scroll.rows();
            int first = scroll.offset();
            // só mede as linhas à vista; a largura cresce ao rolar, mas não encolhe
            int w = Math.max(box.getWidth(), listW);
            for (int i = first; i < first + rows; i++) {
                Autocomplete.Suggestion s = suggestions.get(i);
                w = Math.max(w, font.width(s.display()) + (s.hint().isEmpty() ? 0 : font.width(s.hint()) + 8) + 10);
            }
            int h = rows * ROW + 2;
            int x = Math.max(0, Math.min(box.getX(), g.guiWidth() - w));
            int y = below ? under : box.getY() - h - 1;
            listX = x;
            listY = y;
            listW = w;
            listH = h;
            g.fill(x, y, x + w, y + h, 0xF0100010);
            g.outline(x, y, w, h, 0xFF5028A0);
            for (int i = first; i < first + rows; i++) {
                Autocomplete.Suggestion s = suggestions.get(i);
                int ry = y + 1 + (i - first) * ROW;
                boolean hover = mx >= x && mx < x + w && my >= ry && my < ry + ROW;
                if (i == scroll.selected() || hover) g.fill(x + 1, ry, x + w - 1, ry + ROW, i == scroll.selected() ? 0x806040C0 : 0x40FFFFFF);
                g.text(font, s.display(), x + 4, ry + 2, 0xFFFFFFFF, false);
                if (!s.hint().isEmpty()) {
                    g.text(font, s.hint(), x + w - 5 - font.width(s.hint()), ry + 2, 0xFF909090, false);
                }
            }
            if (scroll.scrolls()) {
                int top = y + 1 + scroll.thumbTop(h - 2);
                g.fill(x + w - 3, y + 1, x + w - 1, y + h - 1, 0x40FFFFFF);
                g.fill(x + w - 3, top, x + w - 1, top + scroll.thumbHeight(h - 2), 0xFFA080E0);
            }
        }
    }

    /** "123" dentro da barra principal, à direita, quando há busca (chamado no desenho da própria barra). */
    public static void renderCount(GuiGraphicsExtractor g) {
        if (!Config.get().showResultCount) return;
        try {
            EmiSearchWidget w = mainWidget(com.xorume.emisearchplus.Compat.screen());
            if (w == null || w.getValue().isBlank() || Calculator.tryEval(w.getValue()) != null) return;
            List<?> st = dev.emi.emi.search.EmiSearch.stacks;
            if (st == null) return;
            Font font = Minecraft.getInstance().font;
            String c = String.valueOf(st.size());
            int cw = font.width(c);
            if (font.width(w.getValue()) + cw + 12 > w.getWidth()) return;
            g.text(font, c, w.getX() + w.getWidth() - 4 - cw, w.getY() + (w.getHeight() - 8) / 2, st.isEmpty() ? 0xFFFF5555 : 0xFF808080, false);
        } catch (Throwable ignored) {
        }
    }

    private static void apply(Active a, int i) {
        if (i < 0 || i >= suggestions.size()) return;
        Autocomplete.Suggestion s = suggestions.get(i);
        String t = a.box().getValue();
        int st = Math.min(s.start(), t.length()), en = Math.min(Math.max(s.end(), st), t.length());
        String nt = t.substring(0, st) + s.insert() + t.substring(en);
        a.box().setValue(nt);
        a.box().setCursorPosition(st + s.insert().length());
        a.box().setHighlightPos(a.box().getCursorPosition());
        dismissedFor = nt; // não reabre logo depois de completar
    }

    /** @return true se a tecla foi consumida. */
    public static boolean keyPressed(KeyEvent event) {
        if (HoverSearch.keyPressed(event)) return true;
        int key = event.key();
        Screen screen = com.xorume.emisearchplus.Compat.screen();
        if (screen != null && !(screen instanceof HelpScreen) && emiScreen(screen)
                && Keys.pressed(HelpScreen.KEY, event)) {
            com.xorume.emisearchplus.Compat.setScreen(new HelpScreen(screen));
            return true;
        }
        if (screen != null && HoverSearch.tryOpen(screen, event)) return true;
        Active a = active();
        if (a == null) return false;
        refresh(a);
        boolean enter = key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
        if (enter && Config.get().calculator) {
            Double v = Calculator.tryEval(a.box().getValue());
            if (v != null) {
                String r = Calculator.format(v);
                if (event.hasShiftDown()) {
                    Minecraft.getInstance().keyboardHandler.setClipboard(r);
                } else {
                    a.box().setValue(r);
                    a.box().moveCursorToEnd(false);
                }
                return true;
            }
        }
        if (!listVisible()) return false;
        if (key == InputConstants.KEY_DOWN) {
            scroll.move(1);
            navigated = true;
            return true;
        }
        if (key == InputConstants.KEY_UP) {
            scroll.move(-1);
            navigated = true;
            return true;
        }
        if (key == InputConstants.KEY_PAGEDOWN || key == InputConstants.KEY_PAGEUP) {
            scroll.page(key == InputConstants.KEY_PAGEDOWN ? 1 : -1);
            navigated = true;
            return true;
        }
        if (key == InputConstants.KEY_TAB) {
            apply(a, scroll.selected());
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            dismissedFor = a.box().getValue();
            return true;
        }
        if (enter && navigated) {
            apply(a, scroll.selected());
            return true;
        }
        return false;
    }

    /** Botão cujo "soltar" também deve ser engolido (o EMI abre receitas no soltar). */
    private static int pendingRelease = -1;

    public static boolean consumeRelease(MouseButtonEvent event) {
        if (pendingRelease != event.button()) return false;
        pendingRelease = -1;
        return true;
    }

    /** @return true se o clique foi no menu "pesquisar por" ou numa sugestão. */
    public static boolean mouseClicked(MouseButtonEvent event) {
        boolean r = mouseClickedInner(event);
        if (r) pendingRelease = event.button();
        return r;
    }

    /** Roda do mouse. @return true se estava sobre a lista (o que há atrás dela não rola nem troca de página). */
    public static boolean mouseScrolled(double mx, double my, double amount) {
        if (active() == null || !listVisible()) return false;
        if (mx < listX || mx >= listX + listW || my < listY || my >= listY + listH) return false;
        scroll.wheel(amount);
        return true;
    }

    private static boolean mouseClickedInner(MouseButtonEvent event) {
        if (HoverSearch.mouseClicked(event)) return true;
        double mx = event.x(), my = event.y();
        int button = event.button();
        Active a = active();
        if (a == null || !listVisible() || (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT)) return false;
        if (mx < listX || mx >= listX + listW) return false;
        int row = (int) Math.floor((my - listY - 1) / ROW);
        if (row < 0 || row >= scroll.rows()) return false;
        int i = scroll.offset() + row;
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            // clique direito numa busca do histórico: fixa / desafixa
            String h = suggestions.get(i).history();
            if (h == null) return false;
            HistoryStore.togglePin(a.pins(), h);
            int first = scroll.offset();
            lastText = null; // recalcula a lista
            refresh(a);
            scroll.scrollTo(first);
            return true;
        }
        apply(a, i);
        return true;
    }
}
