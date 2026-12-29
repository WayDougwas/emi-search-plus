package com.xorume.emisearchplus;

import com.mojang.datafixers.util.Pair;
import com.xorume.emisearchplus.mixin.EmiSearchWidgetAccessor;
import com.xorume.emisearchplus.mixin.RecipeBookComponentAccessor;
import com.xorume.emisearchplus.parse.RecipeMatcher;
import com.xorume.emisearchplus.platform.Platform;
import com.xorume.emisearchplus.query.Queries;
import com.xorume.emisearchplus.ui.EmiConfigEntries;
import com.xorume.emisearchplus.ui.HelpScreen;
import com.xorume.emisearchplus.ui.Highlighter;
import com.xorume.emisearchplus.ui.HoverSearch;
import com.xorume.emisearchplus.ui.RecipeSearchHolder;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiWorldInteractionRecipe;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.screen.ConfigScreen;
import dev.emi.emi.screen.widget.config.GroupNameWidget;
import dev.emi.emi.search.EmiSearch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Style;
import net.minecraft.world.level.material.Fluids;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * In-game self-test, for checking a build on each Minecraft version and loader without clicking through it.
 * Enabled with -Demisearchplus.selftest=true (the Gradle runs add it with -Pselftest).
 * Once the title screen is up it checks that every mixin applied and that the version-sensitive parts work,
 * writes selftest-report.txt into the game folder and closes the game.
 * <p>
 * Run it with -Dmixin.debug.countInjections=true too: the mixins use require = 0 so a missed injection would
 * otherwise be silent; with that flag Mixin fails the class instead, and the class-load check below reports it.
 */
public final class SelfTest {
    private static final boolean ENABLED = Boolean.getBoolean("emisearchplus.selftest");
    /** Ticks to wait on the title screen (lets resource loading and EMI's own start-up settle). */
    private static final int WAIT_TICKS = 40;

    private static int titleTicks;
    private static boolean done;

    private final List<String> lines = new ArrayList<>();
    private int failures;

    private SelfTest() {}

    public static boolean enabled() {
        return ENABLED;
    }

    /** Called every client tick by the loader entrypoints. */
    public static void tick() {
        if (!ENABLED || done) return;
        if (!(Compat.screen() instanceof TitleScreen)) return;
        if (++titleTicks < WAIT_TICKS) return;
        done = true;
        SelfTest t = new SelfTest();
        try {
            t.runAll();
        } catch (Throwable e) {
            t.fail("self-test crashed", e);
        }
        t.finish();
    }

    // ------------------------------------------------------------------ checks

    private void runAll() {
        Minecraft mc = Minecraft.getInstance();
        lines.add("EMI Search Plus self-test");
        lines.add(Platform.get().loaderName()
                + " / EMI " + Platform.get().modVersion("emi").orElse("?")
                + " / emisearchplus " + Platform.get().modVersion(EmiSearchPlus.MODID).orElse("?"));
        lines.add("mixin.debug.countInjections=" + System.getProperty("mixin.debug.countInjections", "false"));
        lines.add("");

        // Each mixin target: loading the class applies our mixins; then look for our merged handlers.
        mixin("CompiledQueryMixin", "dev.emi.emi.search.EmiSearch$CompiledQuery", "esp$tokens", "esp$type", "esp$addQuery", "esp$extendedPlus");
        mixin("EmiSearchMixin", "dev.emi.emi.search.EmiSearch", "esp$add", "esp$baked");
        mixin("SearchWorkerMixin", "dev.emi.emi.search.EmiSearch$SearchWorker", "esp$fallback", "esp$clear");
        mixin("EmiSearchWidgetMixin", "dev.emi.emi.screen.widget.EmiSearchWidget", "esp$highlight", "esp$count");
        mixin("EmiScreenManagerMixin", "dev.emi.emi.screen.EmiScreenManager", "esp$click", "esp$release", "esp$scroll", "esp$key");
        mixin("RecipeScreenMixin", "dev.emi.emi.screen.RecipeScreen", "esp$shrink", "esp$shiftY", "esp$init",
                "esp$bounds", "esp$render", "esp$key", "esp$char", "esp$click");
        mixin("ConfigScreenMixin", "dev.emi.emi.screen.ConfigScreen", "esp$remember", "esp$entries", "esp$jump");

        check("RecipeScreen implements RecipeSearchHolder",
                () -> RecipeSearchHolder.class.isAssignableFrom(dev.emi.emi.screen.RecipeScreen.class));
        check("EmiSearchWidget implements EmiSearchWidgetAccessor",
                () -> EmiSearchWidgetAccessor.class.isAssignableFrom(dev.emi.emi.screen.widget.EmiSearchWidget.class));

        check("RecipeBookComponent implements RecipeBookComponentAccessor",
                () -> RecipeBookComponentAccessor.class.isAssignableFrom(net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.class));

        // EMI builds its search index when a world loads; on the title screen its item list is still empty,
        // so baking here is cheap and builds the (empty) index the query below needs. Runs EmiSearchMixin too.
        check("EMI search index bakes (EmiSearchMixin)", () -> {
            EmiSearch.bake();
            if (EmiSearch.names == null) throw new AssertionError("EmiSearch.names still null");
            return true;
        });

        // Extended+ replaces EMI's compiled query (CompiledQueryMixin at RETURN of the constructor).
        check("search query goes through Extended+", () -> {
            boolean was = Config.get().extendedPlus();
            String mode = Config.get().searchMode;
            Config.get().searchMode = "extended_plus";
            try {
                EmiSearch.CompiledQuery q = new EmiSearch.CompiledQuery("{iron|gold} -@minecraft");
                if (!(q.fullQuery instanceof Queries.Safe)) {
                    throw new AssertionError("fullQuery is " + (q.fullQuery == null ? "null" : q.fullQuery.getClass().getName()));
                }
                return true;
            } finally {
                Config.get().searchMode = mode;
                if (was != Config.get().extendedPlus()) throw new AssertionError("config not restored");
            }
        });

        // Mode "emi" keeps EMI's own parser; CompiledQueryMixin changes how it splits the text and reads each term.
        check("\"emi\" mode: quoted tabs, exact mod, excluded items in the recipe bar", () -> {
            String mode = Config.get().searchMode;
            Config.get().searchMode = "emi";
            try {
                // fluids: items have no components until a world loads
                EmiStack water = EmiStack.of(Fluids.WATER), lava = EmiStack.of(Fluids.LAVA);
                expect("%\"no such tab\" finds nothing", false, new EmiSearch.CompiledQuery("%\"no such tab\"").test(water));
                expect("~\"fluid\" water", true, new EmiSearch.CompiledQuery("~\"fluid\" water").test(water));
                expect("@=minecraft", true, new EmiSearch.CompiledQuery("@=minecraft").test(water));
                expect("@=mine", false, new EmiSearch.CompiledQuery("@=mine").test(water));
                EmiRecipe r = EmiWorldInteractionRecipe.builder().leftInput(water).rightInput(lava, false).output(lava).build();
                expect("recipe bar: water", true, new RecipeMatcher("water").test(r));
                expect("recipe bar: -water", false, new RecipeMatcher("-water").test(r));
                expect("recipe bar: -diamond", true, new RecipeMatcher("-diamond").test(r));
                expect("recipe bar: diamond | water", true, new RecipeMatcher("diamond | water").test(r));
                return true;
            } finally {
                Config.get().searchMode = mode;
            }
        });

        check("a query that is already built is reused, once", () -> {
            var q = new EmiSearch.CompiledQuery("iron").fullQuery;
            Queries.READY.set(new Queries.Ready("iron", q));
            expect("other text", false, new EmiSearch.CompiledQuery("gold").fullQuery == q);
            expect("same text", true, new EmiSearch.CompiledQuery("iron").fullQuery == q);
            expect("again", false, new EmiSearch.CompiledQuery("iron").fullQuery == q);
            return true;
        });

        // EMI's highlight list holds Tuple (SEMI for 26.1) or Pair (26.2+): our conversion must match.
        check("highlight styles match EmiSearchWidget.styles element type", () -> {
            ParameterizedType listType = (ParameterizedType) dev.emi.emi.screen.widget.EmiSearchWidget.class
                    .getDeclaredField("styles").getGenericType();
            Class<?> expected = (Class<?>) ((ParameterizedType) listType.getActualTypeArguments()[0]).getRawType();
            List<Pair<Integer, Style>> styles = Highlighter.styles("{iron|gold}", false);
            List<?> emi = Highlighter.toEmiStyles(styles);
            if (emi.isEmpty()) throw new AssertionError("empty style list");
            Class<?> actual = emi.get(0).getClass();
            if (!expected.isAssignableFrom(actual)) throw new AssertionError("expected " + expected.getName() + ", got " + actual.getName());
            return true;
        });

        // Key codes changed from GLFW to SDL in 26.3: the defaults must still be F1 and Y.
        check("help key defaults to F1", () -> keyIs(HelpScreen.KEY, "key.keyboard.f1"));
        check("search-hovered key defaults to Y", () -> keyIs(HoverSearch.KEY, "key.keyboard.y"));
        check("key mappings registered in options", () -> {
            List<net.minecraft.client.KeyMapping> all = Arrays.asList(mc.options.keyMappings);
            if (!all.contains(HelpScreen.KEY) || !all.contains(HoverSearch.KEY)) throw new AssertionError("not in Options.keyMappings");
            return true;
        });

        check("language keys present", () -> {
            Language l = Language.getInstance();
            for (String k : List.of("key.category.emisearchplus.main", "key.emisearchplus.open_help", "emisearchplus.help.title",
                    "emisearchplus.config.group")) {
                if (!l.has(k)) throw new AssertionError("missing " + k);
            }
            return true;
        });

        check("platform lists emi and emisearchplus", () -> {
            List<String> ids = Platform.get().mods().stream().map(Platform.ModEntry::id).toList();
            if (!ids.contains("emi") || !ids.contains(EmiSearchPlus.MODID)) throw new AssertionError("mods: " + ids.size());
            return Files.isDirectory(Platform.get().configDir());
        });

        // ConfigScreenMixin: our group is added to EMI's config list when the screen initializes.
        check("EMI config screen has the EMI Search Plus group", () -> {
            Screen title = Compat.screen();
            ConfigScreen cs = new ConfigScreen(title);
            Compat.setScreen(cs);
            try {
                for (Object o : cs.list.children()) {
                    if (o instanceof GroupNameWidget g && EmiConfigEntries.GROUP_ID.equals(g.id)) return true;
                }
                throw new AssertionError("group not found");
            } finally {
                Compat.setScreen(title);
            }
        });

        check("help screen opens", () -> {
            Screen title = Compat.screen();
            Compat.setScreen(new HelpScreen(title));
            boolean ok = Compat.screen() instanceof HelpScreen;
            Compat.setScreen(title);
            return ok;
        });
    }

    private static void expect(String what, boolean expected, boolean actual) {
        if (expected != actual) throw new AssertionError(what + ": got " + actual);
    }

    private static boolean keyIs(net.minecraft.client.KeyMapping key, String name) {
        String actual = key.getDefaultKey().getName();
        if (!name.equals(actual)) throw new AssertionError("default key is " + actual);
        return true;
    }

    private void mixin(String mixin, String target, String... handlers) {
        check(mixin + " -> " + target.substring(target.lastIndexOf('.') + 1), () -> {
            Class<?> c = Class.forName(target, false, SelfTest.class.getClassLoader());
            List<String> missing = new ArrayList<>();
            Method[] methods = c.getDeclaredMethods();
            for (String h : handlers) {
                boolean found = false;
                for (Method m : methods) {
                    if (m.getName().endsWith(h) || m.getName().contains(h + "$")) {
                        found = true;
                        break;
                    }
                }
                if (!found) missing.add(h);
            }
            if (!missing.isEmpty()) throw new AssertionError("handlers not merged: " + missing);
            return true;
        });
    }

    // ------------------------------------------------------------------ plumbing

    private interface Check {
        boolean run() throws Exception;
    }

    private void check(String name, Check c) {
        try {
            if (c.run()) {
                lines.add("PASS  " + name);
            } else {
                fail(name, null);
            }
        } catch (Throwable t) {
            fail(name, t);
        }
    }

    private void fail(String name, Throwable t) {
        failures++;
        String why = t == null ? "returned false" : t.getClass().getSimpleName() + ": " + t.getMessage();
        lines.add("FAIL  " + name + "  -- " + why);
        EmiSearchPlus.LOG.error("[self-test] FAIL {}", name, t);
    }

    private void finish() {
        lines.add("");
        lines.add("RESULT " + (failures == 0 ? "PASS" : "FAIL") + " (" + failures + " failed)");
        Minecraft mc = Minecraft.getInstance();
        Path report = mc.gameDirectory.toPath().resolve("selftest-report.txt");
        try {
            Files.write(report, lines, StandardCharsets.UTF_8);
        } catch (Exception e) {
            EmiSearchPlus.LOG.error("[self-test] could not write {}", report, e);
        }
        for (String l : lines) EmiSearchPlus.LOG.info("[self-test] {}", l);
        mc.stop();
    }
}
