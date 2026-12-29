package com.xorume.emisearchplus;

import com.xorume.emisearchplus.query.SearchIndex;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.emi.search.EmiSearch;
import net.minecraft.SharedConstants;
import net.minecraft.client.searchtree.SuffixArray;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** EMI stacks and recipes for tests that run without a game. */
public final class Fakes {
    /** How many tooltips were built, and how many stacks were looked up. */
    public static int tooltipReads, keyReads;

    private Fakes() {}

    /** Loads the vanilla registries and gives EMI an empty tooltip index. */
    public static void bootstrap() {
        Config.get().englishNames = false; // needs a running client
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        EmiSearch.tooltips = new SuffixArray<>();
        EmiSearch.tooltips.generate();
        index();
    }

    /** Makes these the stacks EMI has indexed. */
    public static void index(EmiStack... stacks) {
        Set<EmiStack> baked = Collections.newSetFromMap(new IdentityHashMap<>());
        baked.addAll(List.of(stacks));
        EmiSearch.bakedStacks = baked;
        SearchIndex.rebuild();
    }

    public static EmiStack stack(String id) {
        return new Stack(id, id, null, "");
    }

    /** A variant of an item: same id, told apart only by its NBT. */
    public static EmiStack variant(String id, String name) {
        return new Stack(id, name, named(name), "");
    }

    private static CompoundTag named(String name) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        return t;
    }

    public static EmiStack withTooltip(String line) {
        return new Stack("test:thing", "thing", null, line);
    }

    public static EmiRecipe recipe(String category, List<EmiStack> in, List<EmiStack> out) {
        return new Recipe(new EmiRecipeCategory(new ResourceLocation(category), EmiStack.EMPTY), in, out);
    }

    private static final class Stack extends EmiStack {
        private final String id, name, tooltip;
        private final CompoundTag nbt;

        Stack(String id, String name, CompoundTag nbt, String tooltip) {
            this.id = id;
            this.name = name;
            this.nbt = nbt;
            this.tooltip = tooltip;
        }

        @Override public EmiStack copy() { return new Stack(id, name, nbt, tooltip); }
        @Override public boolean isEmpty() { return false; }
        @Override public CompoundTag getNbt() { return nbt; }
        @Override public Object getKey() { keyReads++; return id; }
        @Override public ResourceLocation getId() { return new ResourceLocation(id); }
        @Override public Component getName() { return Component.literal(name); }
        @Override public List<Component> getTooltipText() { tooltipReads++; return List.of(getName(), Component.literal(tooltip)); }
        @Override public void render(net.minecraft.client.gui.GuiGraphics g, int x, int y, float delta, int flags) {}
    }

    private record Recipe(EmiRecipeCategory category, List<EmiStack> in, List<EmiStack> out) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory() { return category; }
        @Override public ResourceLocation getId() { return null; }
        @Override public List<EmiIngredient> getInputs() { return List.copyOf(in); }
        @Override public List<EmiStack> getOutputs() { return out; }
        @Override public int getDisplayWidth() { return 0; }
        @Override public int getDisplayHeight() { return 0; }
        @Override public void addWidgets(WidgetHolder widgets) {}
    }
}
