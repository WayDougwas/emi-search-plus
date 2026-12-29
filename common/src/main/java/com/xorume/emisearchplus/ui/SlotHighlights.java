package com.xorume.emisearchplus.ui;

import com.xorume.emisearchplus.parse.RecipeMatcher;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;

import java.util.Map;
import java.util.WeakHashMap;

/** Quais slots destacar. Guarda a resposta de cada slot, que é perguntada a cada quadro. */
public final class SlotHighlights {
    private record Answer(EmiIngredient stack, boolean hit) {}

    private final RecipeMatcher matcher;
    /** Fraco: os widgets das páginas que saíram da tela somem sozinhos. */
    private final Map<Object, Answer> answers = new WeakHashMap<>();

    public SlotHighlights(RecipeMatcher matcher) {
        this.matcher = matcher;
    }

    /** slot: o widget; a resposta vale enquanto ele mostrar o mesmo stack (alguns slots trocam sozinhos). */
    public boolean test(Object slot, EmiRecipe recipe, EmiIngredient stack, boolean output) {
        Answer a = answers.get(slot);
        if (a == null || a.stack() != stack) {
            a = new Answer(stack, matcher.highlights(recipe, stack, output));
            answers.put(slot, a);
        }
        return a.hit();
    }
}
