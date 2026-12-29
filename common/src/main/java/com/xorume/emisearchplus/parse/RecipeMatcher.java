package com.xorume.emisearchplus.parse;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.TextNorm;
import com.xorume.emisearchplus.query.Queries;
import com.xorume.emisearchplus.query.SearchIndex;
import com.xorume.emisearchplus.ui.SccStock;
import dev.emi.emi.EmiUtil;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.search.EmiSearch;
import dev.emi.emi.search.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;

/** Testa receitas contra o texto da barra de pesquisa da tela de receitas. Não é thread-safe: uma instância por thread. */
public final class RecipeMatcher {
    /** Dados que precisam ser lidos no main thread antes de filtrar. */
    public record Context(EmiPlayerInventory inventory, SccStock stock) {
        public static final Context EMPTY = new Context(null, null);
    }

    /** cond: teste da lista de ingredientes; shows: stacks a destacar (vazio se a cláusula só exclui). */
    private record Clause(ExtPlusParser.Part part, Predicate<List<? extends EmiIngredient>> cond, List<Predicate<EmiStack>> shows,
                          String text, boolean negated) {}

    /** OU de grupos; dentro de um grupo, E. */
    private final List<List<Clause>> groups = new ArrayList<>();
    private final Context ctx;
    /** Texto da cláusula -> categoria -> bate? */
    private final Map<String, Map<EmiRecipeCategory, Boolean>> categoryCache = new HashMap<>();
    public final boolean empty;

    public RecipeMatcher(String text) {
        this(text, Context.EMPTY);
    }

    public RecipeMatcher(String text, Context ctx) {
        this.ctx = ctx == null ? Context.EMPTY : ctx;
        if (Config.get().extendedPlus()) {
            ExtPlusParser.Result r = ExtPlusParser.parseRecipes(text);
            for (List<ExtPlusParser.Clause> g : r.groups) {
                List<Clause> group = new ArrayList<>();
                for (ExtPlusParser.Clause c : g) {
                    if (c.query() == null) {
                        group.add(new Clause(c.part(), null, List.of(), c.text(), c.negated()));
                    } else {
                        List<Predicate<EmiStack>> shows = new ArrayList<>();
                        group.add(new Clause(c.part(), condition(c.query(), c.all(), shows), shows, null, false));
                    }
                }
                groups.add(group);
            }
        } else if (!text.isBlank()) {
            emiMode(text);
        }
        empty = groups.isEmpty();
    }

    /** O texto usa ?inv / ?scc (precisa do Context). */
    public static boolean needsContext(String text) {
        return text.indexOf('?') >= 0;
    }

    private static Predicate<EmiStack> memo(Query q) {
        return memo((EmiStack c) -> {
            Boolean b = EmiSearch.bakedStacks != null && EmiSearch.bakedStacks.contains(c) ? q.matches(c) : q.matchesUnbaked(c);
            return b != q.negated;
        });
    }

    private static Predicate<EmiStack> memo(Predicate<EmiStack> p) {
        Map<Object, Boolean> cache = new HashMap<>();
        return s -> cache.computeIfAbsent(SearchIndex.key(s), k -> {
            try {
                return p.test(SearchIndex.canonical(s));
            } catch (Throwable t) {
                return false;
            }
        });
    }

    /** Modo "emi": "|" separa alternativas; uma alternativa só com termos "-" exclui as receitas que contêm esses itens. */
    private void emiMode(String text) {
        List<List<String>> alts = new ArrayList<>();
        alts.add(new ArrayList<>());
        Matcher m = Queries.EMI_TOKENS.matcher(text);
        while (m.find()) {
            if (m.group().equals("|")) alts.add(new ArrayList<>());
            else if (!m.group().equals("&") && !m.group().equals("-")) alts.get(alts.size() - 1).add(m.group());
        }
        for (List<String> alt : alts) {
            if (alt.isEmpty()) continue;
            List<Clause> group = new ArrayList<>();
            if (alt.stream().allMatch(t -> t.startsWith("-"))) {
                for (String t : alt) {
                    Predicate<EmiStack> p = memo(new EmiSearch.CompiledQuery(t.substring(1))::test);
                    group.add(new Clause(ExtPlusParser.Part.ANY, l -> !ingredients(l, p, false), List.of(), null, false));
                }
            } else {
                Predicate<EmiStack> p = memo(new EmiSearch.CompiledQuery(String.join(" ", alt))::test);
                group.add(new Clause(ExtPlusParser.Part.ANY, l -> ingredients(l, p, false), List.of(p), null, false));
            }
            groups.add(group);
        }
    }

    /**
     * Teste de uma cláusula sobre a lista de ingredientes. Um termo negado sozinho ("-iron") exige que nenhum
     * ingrediente bata; junto de um termo positivo ("#c:ingots -@minecraft") descreve o mesmo item.
     */
    private static Predicate<List<? extends EmiIngredient>> condition(Query q, boolean all, List<Predicate<EmiStack>> shows) {
        if (q instanceof Queries.Not n) {
            if (n.inner() instanceof Queries.Not nn) return condition(nn.inner(), all, shows);
            Predicate<EmiStack> p = memo(n.inner());
            return l -> !ingredients(l, p, false);
        }
        if (q instanceof Queries.And a && excludes(a)) {
            List<Predicate<List<? extends EmiIngredient>>> parts = conditions(a.parts(), all, shows);
            return l -> parts.stream().allMatch(p -> p.test(l));
        }
        if (q instanceof Queries.Or o && excludes(o)) {
            List<Predicate<List<? extends EmiIngredient>>> parts = conditions(o.parts(), all, shows);
            return l -> parts.stream().anyMatch(p -> p.test(l));
        }
        Predicate<EmiStack> p = memo(q);
        shows.add(p);
        return l -> ingredients(l, p, all);
    }

    private static List<Predicate<List<? extends EmiIngredient>>> conditions(List<Query> qs, boolean all, List<Predicate<EmiStack>> shows) {
        List<Predicate<List<? extends EmiIngredient>>> out = new ArrayList<>();
        for (Query q : qs) out.add(condition(q, all, shows));
        return out;
    }

    /** A query fala da ausência de um item (só termos negados, ou uma alternativa assim)? */
    private static boolean excludes(Query q) {
        if (q instanceof Queries.Not n) return !(n.inner() instanceof Queries.Not nn) || excludes(nn.inner());
        if (q instanceof Queries.And a) return a.parts().stream().allMatch(RecipeMatcher::excludes);
        if (q instanceof Queries.Or o) return o.parts().stream().anyMatch(RecipeMatcher::excludes);
        return false;
    }

    public boolean test(EmiRecipe r) {
        if (empty) return true;
        for (List<Clause> g : groups) {
            boolean ok = true;
            for (Clause c : g) {
                if (!clause(r, c)) {
                    ok = false;
                    break;
                }
            }
            if (ok) return true;
        }
        return false;
    }

    /**
     * Para o destaque de um slot: algum stack bate com uma cláusula que procura itens deste lado da receita?
     * recipe pode ser null; output: o slot é uma saída declarada.
     */
    public boolean highlights(EmiRecipe recipe, EmiIngredient ing, boolean output) {
        if (ing == null || ing.isEmpty()) return false;
        for (List<Clause> g : groups) {
            for (Clause c : g) {
                if (c.shows().isEmpty() || !onSide(recipe, ing, output, c.part())) continue;
                for (EmiStack s : ing.getEmiStacks()) {
                    if (s.isEmpty()) continue;
                    for (Predicate<EmiStack> p : c.shows()) if (p.test(s)) return true;
                }
            }
        }
        return false;
    }

    private static boolean onSide(EmiRecipe r, EmiIngredient ing, boolean output, ExtPlusParser.Part part) {
        if (part == ExtPlusParser.Part.ANY) return true;
        if (output) return part == ExtPlusParser.Part.OUTPUTS;
        if (r == null) return true;
        boolean in = safe(r, 0).contains(ing), out = safe(r, 1).contains(ing), other = safe(r, 2).contains(ing);
        if (!in && !out && !other) return true; // slot montado à mão pelo mod: não dá para saber o lado
        return switch (part) {
            case INPUTS -> in;
            case OUTPUTS -> out && !in && !other;
            default -> other;
        };
    }

    private boolean clause(EmiRecipe r, Clause c) {
        return switch (c.part()) {
            case INPUTS -> c.cond().test(safe(r, 0));
            case OUTPUTS -> c.cond().test(safe(r, 1));
            case OTHERS -> c.cond().test(safe(r, 2));
            case ANY -> {
                List<EmiIngredient> all = new ArrayList<>(safe(r, 0));
                all.addAll(safe(r, 1));
                all.addAll(safe(r, 2));
                yield c.cond().test(all);
            }
            case CATEGORY -> category(r, c.text()) != c.negated();
            case SPECIAL -> special(r, c.text()) != c.negated();
        };
    }

    private boolean category(EmiRecipe r, String text) {
        EmiRecipeCategory cat;
        try {
            cat = r.getCategory();
        } catch (Throwable t) {
            return false;
        }
        if (cat == null) return false;
        return categoryCache.computeIfAbsent(text, t -> new IdentityHashMap<>()).computeIfAbsent(cat, k -> {
            try {
                String ns = k.getId().getNamespace();
                if (text.startsWith("@")) {
                    String m = text.substring(1);
                    return ns.contains(m) || TextNorm.norm(EmiUtil.getModName(ns)).contains(m);
                }
                return TextNorm.norm(k.getName().getString()).contains(text) || k.getId().toString().contains(text);
            } catch (Throwable t) {
                return false;
            }
        });
    }

    private boolean special(EmiRecipe r, String key) {
        try {
            return switch (key) {
                case "inv", "inventario", "inventory" -> ctx.inventory() != null && ctx.inventory().canCraft(r);
                case "scc", "terminal", "rede" -> ctx.stock() != null && ctx.stock().hasInputs(safe(r, 0));
                default -> false;
            };
        } catch (Throwable t) {
            return false;
        }
    }

    private static List<? extends EmiIngredient> safe(EmiRecipe r, int which) {
        try {
            List<? extends EmiIngredient> l = switch (which) {
                case 0 -> r.getInputs();
                case 1 -> r.getOutputs();
                default -> r.getCatalysts();
            };
            return l == null ? List.of() : l;
        } catch (Throwable t) {
            return List.of();
        }
    }

    /** Sem &: algum ingrediente bate. Com &: todos os ingredientes (não vazios) batem. Um ingrediente bate se algum stack dele bate. */
    private static boolean ingredients(List<? extends EmiIngredient> list, Predicate<EmiStack> test, boolean all) {
        boolean any = false;
        for (EmiIngredient ing : list) {
            if (ing == null || ing.isEmpty()) continue;
            boolean m = false;
            for (EmiStack s : ing.getEmiStacks()) {
                if (!s.isEmpty() && test.test(s)) {
                    m = true;
                    break;
                }
            }
            if (m) {
                any = true;
                if (!all) return true;
            } else if (all) {
                return false;
            }
        }
        return any;
    }
}
