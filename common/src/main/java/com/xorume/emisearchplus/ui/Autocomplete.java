package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.TextNorm;
import com.xorume.emisearchplus.query.SearchIndex;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import com.xorume.emisearchplus.platform.Platform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Sugestões para o termo sob o cursor: @mod, #tag, &id, %aba criativa; com o campo vazio, o histórico. */
public final class Autocomplete {
    /** display: texto mostrado; insert: o que entra no lugar de [start, end). */
    /** history: a entrada de histórico/fixada que esta sugestão representa (para fixar com clique direito), ou null. */
    public record Suggestion(String display, String hint, String insert, int start, int end, String history) {
        public Suggestion(String display, String hint, String insert, int start, int end) {
            this(display, hint, insert, start, end, null);
        }
    }

    /** norm: value normalizado; key: texto pesquisado. Prontos de antemão: a lista de ids tem milhares de entradas. */
    private record Cand(String value, String hint, String norm, String key) {
        Cand(String value, String hint, String key) {
            this(value, hint, TextNorm.norm(value), key);
        }
    }

    private static List<Cand> mods, tags, ids, tabs;

    private Autocomplete() {}

    private static boolean boundary(char c) {
        return Character.isWhitespace(c) || c == '|' || c == '{' || c == '}';
    }

    /** Todas as sugestões, na ordem em que aparecem; quem mostra decide quantas cabem. */
    public static List<Suggestion> compute(String text, int cursor, List<String> history, List<String> pins) {
        List<Suggestion> out = new ArrayList<>();
        if (text.isBlank()) {
            Set<String> seen = new LinkedHashSet<>();
            if (pins != null) {
                for (String h : pins) {
                    if (h == null || h.isBlank() || !seen.add(h)) continue;
                    out.add(new Suggestion("★ " + h, "", h, 0, text.length(), h));
                }
            }
            if (history != null) {
                for (String h : history) {
                    if (h == null || h.isBlank() || !seen.add(h)) continue;
                    out.add(new Suggestion(h, "", h, 0, text.length(), h));
                }
            }
            return out;
        }
        cursor = Math.max(0, Math.min(cursor, text.length()));
        int start = 0;
        boolean quoted = false; // dentro de aspas o espaço não separa termos
        for (int i = 0; i < cursor; i++) {
            char c = text.charAt(i);
            if (c == '\\') i++;
            else if (c == '"') quoted = !quoted;
            else if (!quoted && boundary(c)) start = i + 1;
        }
        int end = quoted ? text.indexOf('"', cursor) + 1 : 0;
        if (end == 0) {
            end = cursor;
            while (end < text.length() && !boundary(text.charAt(end))) end++;
        }
        String tok = text.substring(start, cursor);
        int off = 0;
        boolean all = false;
        while (off < tok.length() && tok.charAt(off) == '-') off++;
        if (off < tok.length() && "<>^".indexOf(tok.charAt(off)) >= 0) {
            off++;
            if (off < tok.length() && tok.charAt(off) == '&') { // "<&" = todas as entradas; o "&" não é prefixo de id
                off++;
                all = true;
            }
        }
        while (off < tok.length() && tok.charAt(off) == '-') off++;
        if (off >= tok.length()) return out;
        char p = tok.charAt(off);
        String partial = tok.substring(off + 1);
        if (all && Character.isLetter(p)) { // "<&iron": sugere ids, completando para "<&&minecraft:iron_ingot"
            p = '&';
            partial = tok.substring(off);
        }
        if ("@#&%".indexOf(p) < 0) return out;
        boolean exact = p == '@' && partial.startsWith("="); // "@=mod"
        if (exact) partial = partial.substring(1);
        if (partial.startsWith("\"")) partial = partial.substring(1);
        if (partial.endsWith("\"")) partial = partial.substring(0, partial.length() - 1);
        String np = TextNorm.norm(partial);
        List<Cand> pool = switch (p) {
            case '@' -> mods();
            case '#' -> tags();
            case '&' -> ids();
            default -> tabs();
        };
        List<Cand> hits = new ArrayList<>();
        for (Cand c : pool) if (c.key.contains(np)) hits.add(c);
        hits.sort(Comparator.<Cand>comparingInt(c -> rank(c, np)).thenComparingInt(c -> c.value.length()).thenComparing(c -> c.value));
        String prefix = exact ? "@=" : String.valueOf(p);
        for (Cand c : hits) {
            // "@create" também acha os addons do Create: oferece a versão exata
            if (p == '@' && !exact && hits.size() > 1 && c.norm.equals(np)) {
                out.add(new Suggestion("@=" + c.value, Component.translatable("emisearchplus.suggest.exact_mod").getString(),
                        "@=" + c.value, start + off, end));
            }
            if (c.value.equals(partial)) continue;
            String ins = c.value.indexOf(' ') >= 0 ? "\"" + c.value + "\"" : c.value;
            out.add(new Suggestion(prefix + c.value, c.hint, prefix + ins, start + off, end));
        }
        return out;
    }

    private static int rank(Cand c, String np) {
        String v = c.norm;
        if (v.startsWith(np)) return 0;
        int colon = v.indexOf(':');
        if (colon >= 0 && v.startsWith(np, colon + 1)) return 1;
        if (c.key.startsWith(np)) return 2;
        return 3;
    }

    private static List<Cand> mods() {
        if (mods == null || mods.isEmpty()) {
            List<Cand> l = new ArrayList<>();
            try {
                for (com.xorume.emisearchplus.platform.Platform.ModEntry m : com.xorume.emisearchplus.platform.Platform.get().mods()) {
                    int n = SearchIndex.modCount(m.id());
                    String hint = m.name() + (n > 0 ? " · " + n : "");
                    l.add(new Cand(m.id(), hint, TextNorm.norm(m.id() + " " + m.name())));
                }
            } catch (Throwable ignored) {
            }
            mods = l;
        }
        return mods;
    }

    private static List<Cand> tags() {
        if (tags == null || tags.isEmpty()) {
            java.util.Map<String, String> hints = new java.util.TreeMap<>();
            addTags(BuiltInRegistries.FLUID, hints, " fluid");
            addTags(BuiltInRegistries.BLOCK, hints, " block");
            addTags(BuiltInRegistries.ITEM, hints, "");
            List<Cand> l = new ArrayList<>(hints.size());
            for (java.util.Map.Entry<String, String> e : hints.entrySet()) l.add(new Cand(e.getKey(), e.getValue(), e.getKey()));
            tags = l;
        }
        return tags;
    }

    /** id da tag -> "87" (itens) / "12 block" / "3 fluid"; registros posteriores sobrescrevem (itens por último). */
    private static <T> void addTags(Registry<T> reg, java.util.Map<String, String> hints, String suffix) {
        try {
            reg.getTags().forEach(p -> hints.put(p.getFirst().location().toString(), p.getSecond().size() + suffix));
        } catch (Throwable ignored) {
        }
    }

    private static List<Cand> ids() {
        if (ids == null || ids.isEmpty()) {
            List<Cand> l = new ArrayList<>();
            try {
                for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) l.add(new Cand(id.toString(), "", id.toString()));
                for (ResourceLocation id : BuiltInRegistries.FLUID.keySet()) l.add(new Cand(id.toString(), "fluid", id.toString()));
            } catch (Throwable ignored) {
            }
            ids = l;
        }
        return ids;
    }

    private static List<Cand> tabs() {
        if (tabs == null || tabs.isEmpty()) {
            List<Cand> l = new ArrayList<>();
            try {
                for (net.minecraft.world.item.CreativeModeTab tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) {
                    if (tab.getType() != net.minecraft.world.item.CreativeModeTab.Type.CATEGORY) continue;
                    String n = tab.getDisplayName().getString();
                    int c = tab.getDisplayItems().size();
                    l.add(new Cand(n, c > 0 ? String.valueOf(c) : "", TextNorm.norm(n)));
                }
            } catch (Throwable ignored) {
            }
            tabs = l;
        }
        return tabs;
    }

    /** Tags/abas mudam ao entrar num mundo. */
    public static void invalidate() {
        tags = null;
        tabs = null;
        mods = null;
    }
}
