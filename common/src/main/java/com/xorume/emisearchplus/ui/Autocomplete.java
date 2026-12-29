package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.Config;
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
    /** itemName: sugestão de nome de item, que aparece sem prefixo. */
    public record Suggestion(String display, String hint, String insert, int start, int end, String history, boolean itemName) {
        public Suggestion(String display, String hint, String insert, int start, int end) {
            this(display, hint, insert, start, end, null, false);
        }
    }

    /** norm: value normalizado; key: texto pesquisado. Prontos de antemão: a lista de ids tem milhares de entradas. */
    private record Cand(String value, String hint, String norm, String key) {
        Cand(String value, String hint, String key) {
            this(value, hint, TextNorm.norm(value), key);
        }
    }

    private static List<Cand> mods, tags, ids, tabs;
    private static List<SearchIndex.Name> itemNames;

    private Autocomplete() {}

    private static boolean boundary(char c) {
        return Character.isWhitespace(c) || c == '|' || c == '{' || c == '}';
    }

    /** Todas as sugestões, na ordem em que aparecem; quem mostra decide quantas cabem. */
    public static List<Suggestion> compute(String text, int cursor, List<String> history, List<String> pins) {
        return compute(text, cursor, history, pins, false);
    }

    /** names: sem prefixo, sugere nomes de itens. */
    public static List<Suggestion> compute(String text, int cursor, List<String> history, List<String> pins, boolean names) {
        List<Suggestion> out = new ArrayList<>();
        if (text.isBlank()) {
            Set<String> seen = new LinkedHashSet<>();
            if (pins != null) {
                for (String h : pins) {
                    if (h == null || h.isBlank() || !seen.add(h)) continue;
                    out.add(new Suggestion("★ " + h, "", h, 0, text.length(), h, false));
                }
            }
            if (history != null) {
                for (String h : history) {
                    if (h == null || h.isBlank() || !seen.add(h)) continue;
                    out.add(new Suggestion(h, "", h, 0, text.length(), h, false));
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
        if ("@#&%".indexOf(p) < 0) {
            if (names) names(out, text, start, off, cursor, end);
            return out;
        }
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
        boolean skipEmpty = p == '@' && Config.get().hideEmptyMods && SearchIndex.hasModCounts();
        for (Cand c : pool) {
            if (c.key.contains(np) && !(skipEmpty && SearchIndex.modCount(c.value) == 0)) hits.add(c);
        }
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

    /**
     * Nomes de itens para o texto sem prefixo antes do cursor. Um nome pode ter várias palavras: tenta primeiro
     * todas as palavras simples seguidas ("iron in"), depois cada vez menos, até só a última.
     * off: quantos sinais ("-", "<", ">", "^") há no começo do termo; eles ficam como estão.
     */
    private static void names(List<Suggestion> out, String text, int start, int off, int cursor, int end) {
        int from = start + off;
        if (text.charAt(from) == '"') {
            String partial = text.substring(from + 1, cursor);
            if (partial.indexOf('"') < 0) names(out, partial, text, from, end); // aspas já fechadas: termo pronto
            return;
        }
        if (!plain(text.substring(from, cursor))) return;
        List<Integer> starts = new ArrayList<>();
        starts.add(from);
        int st = start;
        while (off == 0 && starts.size() < 6) {
            int e = st;
            while (e > 0 && Character.isWhitespace(text.charAt(e - 1))) e--;
            if (e == st || e == 0) break;
            st = e;
            while (st > 0 && !boundary(text.charAt(st - 1))) st--;
            while (st + off < e && "-<>^".indexOf(text.charAt(st + off)) >= 0) off++;
            if (!plain(text.substring(st + off, e))) break;
            starts.add(st + off);
        }
        for (int i = starts.size() - 1; i >= 0; i--) {
            if (names(out, text.substring(starts.get(i), cursor), text, starts.get(i), end)) return;
        }
    }

    /** Uma palavra comum, sem prefixo, curinga nem outro sinal da sintaxe? */
    private static boolean plain(String word) {
        if (word.isEmpty() || !Character.isLetterOrDigit(word.charAt(0)) || word.startsWith("r/")) return false;
        for (int i = 0; i < word.length(); i++) if ("\"\\*<>^&=".indexOf(word.charAt(i)) >= 0) return false;
        return true;
    }

    /** @return true se algum nome contém partial (mesmo que ele já esteja escrito por inteiro). */
    private static boolean names(List<Suggestion> out, String partial, String text, int from, int end) {
        String np = TextNorm.norm(partial.strip().replaceAll("\\s+", " "));
        if (np.length() < 2) return false;
        if (itemNames == null || itemNames.isEmpty()) itemNames = SearchIndex.names();
        List<SearchIndex.Name> hits = new ArrayList<>();
        for (SearchIndex.Name n : itemNames) {
            if (n.norm().contains(np) || (n.english() != null && n.english().contains(np))) hits.add(n);
        }
        hits.sort(Comparator.<SearchIndex.Name>comparingInt(n -> Math.min(rank(n.norm(), np), n.english() == null ? 3 : rank(n.english(), np)))
                .thenComparingInt(n -> n.label().length()).thenComparing(SearchIndex.Name::label));
        String typed = TextNorm.norm(text.substring(from, end));
        for (SearchIndex.Name n : hits) {
            String ins = n.label().chars().allMatch(Character::isLetterOrDigit) ? n.label()
                    : "\"" + n.label().replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
            if (TextNorm.norm(ins).equals(typed)) continue;
            // achado pelo nome em inglês: mostra qual é
            out.add(new Suggestion(n.label(), n.norm().contains(np) ? "" : n.english(), ins, from, end, null, true));
        }
        return !hits.isEmpty();
    }

    /** 0: começa com o texto; 1: uma palavra dele começa; 2: no meio de uma palavra; 3: não contém. */
    private static int rank(String name, String np) {
        if (name.startsWith(np)) return 0;
        return name.contains(" " + np) ? 1 : name.contains(np) ? 2 : 3;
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

    /** Tags, abas e nomes mudam ao entrar num mundo. */
    public static void invalidate() {
        tags = null;
        tabs = null;
        mods = null;
        itemNames = null;
    }
}
