package com.xorume.emisearchplus.query;

import com.xorume.emisearchplus.TextNorm;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.search.EmiSearch;
import dev.emi.emi.search.Query;
import dev.emi.emi.search.TooltipQuery;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * $rótulo&gt;número: acha a linha do tooltip que contém o rótulo e compara o primeiro número depois dele.
 * Ex.: $"attack damage"&gt;=10, $energia&gt;1k, $durabilidade&lt;500.
 */
public final class NumericTooltipQuery extends Query {
    private static final Pattern FORM = Pattern.compile("^(.*?)\\s*(>=|<=|!=|>|<|=)\\s*(-?\\d+(?:[.,]\\d+)*)([kKmMgG]?)$");
    /**
     * Número e, se houver, o sufixo: colado e sem letra depois ("10k", "1.5M") ou junto da unidade de energia ("10 kFE").
     * O "m" minúsculo solto não conta: é minuto ou metro ("3m 20s").
     */
    private static final Pattern NUMBER = Pattern.compile(
            "(-?\\d[\\d.,]*)(?:([kKMgGbB])(?![\\p{L}\\p{N}])|\\s?([kKmMgG])(?=(?i:fe|rf|eu|ae|j)(?![\\p{L}\\p{N}])))?");

    private final String label;
    private final String op;
    private final double value;
    private final Set<EmiStack> valid = Collections.newSetFromMap(new IdentityHashMap<>());

    private NumericTooltipQuery(String label, String op, double value) {
        this.label = label;
        this.op = op;
        this.value = value;
        // candidatos: stacks indexados cujo tooltip contém o rótulo (conjunto do próprio EMI)
        indexed(label).forEach((s, numbers) -> {
            if (compareAny(numbers)) valid.add(s);
        });
    }

    /** Números lidos do índice atual (baked), por rótulo; só os últimos rótulos. Montar tooltips é a parte cara da busca. */
    private record Cache(Set<EmiStack> baked, Map<String, Map<EmiStack, double[]>> byLabel) {}

    private static final int CACHED_LABELS = 8;
    private static Cache cache;

    private static Map<EmiStack, double[]> indexed(String label) {
        Set<EmiStack> baked = EmiSearch.bakedStacks;
        if (baked == null) return Map.of();
        synchronized (NumericTooltipQuery.class) {
            if (cache != null && cache.baked() == baked) {
                Map<EmiStack, double[]> known = cache.byLabel().get(label);
                if (known != null) return known;
            }
        }
        // fora do lock: os tooltips são código de outros mods
        TooltipQuery pre = new TooltipQuery(label);
        Map<EmiStack, double[]> found = new IdentityHashMap<>();
        for (EmiStack s : baked) {
            if (!pre.matches(s)) continue;
            double[] n = numbers(s, label);
            if (n.length > 0) found.put(s, n);
        }
        synchronized (NumericTooltipQuery.class) {
            if (baked == EmiSearch.bakedStacks) {
                if (cache == null || cache.baked() != baked) {
                    cache = new Cache(baked, new LinkedHashMap<>(16, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<String, Map<EmiStack, double[]>> e) {
                            return size() > CACHED_LABELS;
                        }
                    });
                }
                cache.byLabel().put(label, found);
            }
        }
        return found;
    }

    /** null se o texto não for uma comparação. */
    public static Query tryCreate(String text) {
        Matcher m = FORM.matcher(text.strip());
        if (!m.matches()) return null;
        String label = TextNorm.norm(m.group(1).strip());
        if (label.isEmpty()) return null;
        double v;
        try {
            v = NumberText.parse(m.group(3), false) * scale(m.group(4));
        } catch (NumberFormatException e) {
            return null;
        }
        return new NumericTooltipQuery(label, m.group(2), v);
    }

    private static double scale(String suffix) {
        if (suffix == null) return 1;
        return switch (suffix) {
            case "k", "K" -> 1e3;
            case "m", "M" -> 1e6;
            case "g", "G", "b", "B" -> 1e9;
            default -> 1;
        };
    }

    /** O número de cada linha do tooltip que contém o rótulo. */
    private static double[] numbers(EmiStack s, String label) {
        double[] out = new double[0];
        List<Component> lines;
        try {
            lines = s.getTooltipText();
        } catch (Throwable t) {
            return out;
        }
        for (Component c : lines) {
            String raw = c.getString();
            String line = TextNorm.norm(raw);
            int at = line.indexOf(label);
            if (at < 0) continue;
            // o texto original distingue "M" (milhão) de "m"; só serve se a normalização não mudou as posições
            String src = raw.length() == line.length() ? raw : line;
            Double n = firstNumber(src, at + label.length());
            if (n == null) n = firstNumber(src, 0);
            if (n != null) {
                out = Arrays.copyOf(out, out.length + 1);
                out[out.length - 1] = n;
            }
        }
        return out;
    }

    private boolean compareAny(double[] numbers) {
        for (double n : numbers) if (compare(n)) return true;
        return false;
    }

    private static Double firstNumber(String line, int from) {
        Matcher m = NUMBER.matcher(line);
        if (!m.find(Math.min(from, line.length()))) return null;
        String raw = m.group(1);
        while (!raw.isEmpty() && (raw.endsWith(".") || raw.endsWith(","))) raw = raw.substring(0, raw.length() - 1);
        try {
            return NumberText.parse(raw, true) * scale(m.group(2) != null ? m.group(2) : m.group(3));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean compare(double n) {
        return switch (op) {
            case ">" -> n > value;
            case ">=" -> n >= value;
            case "<" -> n < value;
            case "<=" -> n <= value;
            case "!=" -> n != value;
            default -> n == value;
        };
    }

    @Override
    public boolean matches(EmiStack s) {
        return valid.contains(s);
    }

    @Override
    public boolean matchesUnbaked(EmiStack s) {
        return compareAny(numbers(s, label));
    }
}
