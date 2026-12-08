package com.xorume.emisearchplus.parse;

import com.xorume.emisearchplus.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The highlighting pass of the Extended+ parser (spans only: no EMI index needed). */
class ExtPlusParserTest {
    @AfterEach
    void reset() {
        Config.get().explicitAnd = false;
    }

    private static Set<ExtPlusParser.SpanKind> kinds(ExtPlusParser.Result r) {
        return r.spans.stream().map(ExtPlusParser.Span::kind).collect(Collectors.toSet());
    }

    @Test
    void plainWords() {
        ExtPlusParser.Result r = ExtPlusParser.spans("iron ingot", false);
        assertEquals(-1, r.errorAt);
        assertTrue(kinds(r).contains(ExtPlusParser.SpanKind.TEXT));
    }

    @Test
    void groupsOrAndNot() {
        ExtPlusParser.Result r = ExtPlusParser.spans("{iron|gold} -@minecraft", false);
        assertEquals(-1, r.errorAt);
        Set<ExtPlusParser.SpanKind> k = kinds(r);
        assertTrue(k.contains(ExtPlusParser.SpanKind.OPERATOR), k.toString());
        assertTrue(k.contains(ExtPlusParser.SpanKind.NEGATE), k.toString());
        assertTrue(k.contains(ExtPlusParser.SpanKind.PREFIX), k.toString());
    }

    @Test
    void regexAndQuotes() {
        Set<ExtPlusParser.SpanKind> k = kinds(ExtPlusParser.spans("r/^iron.*/ \"attack damage\"", false));
        assertTrue(k.contains(ExtPlusParser.SpanKind.REGEX), k.toString());
        assertTrue(k.contains(ExtPlusParser.SpanKind.QUOTED), k.toString());
    }

    @Test
    void recipeOperators() {
        ExtPlusParser.Result r = ExtPlusParser.spans("<#c:ingots >@create", true);
        assertEquals(-1, r.errorAt);
        assertTrue(kinds(r).contains(ExtPlusParser.SpanKind.RECIPE_OP));
    }

    @Test
    void explicitAndRejectsJuxtaposition() {
        Config.get().explicitAnd = true;
        assertEquals(6, ExtPlusParser.spans("ingot -@minecraft", false).errorAt);
        assertEquals(-1, ExtPlusParser.spans("ingot & -@minecraft", false).errorAt);
    }

    @Test
    void spansStayInsideTheText() {
        for (String q : new String[]{"{iron|gold} -@minecraft", "r/unclosed", "\"open quote", "{{{", "-", "|", "$\"attack damage\">=10"}) {
            ExtPlusParser.Result r = ExtPlusParser.spans(q, false);
            for (ExtPlusParser.Span s : r.spans) {
                assertTrue(s.start() >= 0 && s.start() <= s.end() && s.end() <= q.length(), q + " -> " + s);
            }
        }
    }
}
