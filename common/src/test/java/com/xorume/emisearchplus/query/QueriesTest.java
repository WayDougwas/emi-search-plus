package com.xorume.emisearchplus.query;

import com.xorume.emisearchplus.Fakes;
import com.xorume.emisearchplus.parse.ExtPlusParser;
import dev.emi.emi.search.EmiSearch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class QueriesTest {
    @BeforeAll
    static void setUp() {
        Fakes.bootstrap();
    }

    private static boolean items(String query, String id) {
        return ExtPlusParser.parseItems(query).query.matchesUnbaked(Fakes.stack(id));
    }

    @Test
    void exactModSkipsAddons() {
        assertEquals(true, items("@=create", "create:cogwheel"));
        assertEquals(false, items("@=create", "createaddition:rod"));
        assertEquals(true, items("@=\"create\"", "create:cogwheel"));
        assertEquals(true, items("@=Create", "create:cogwheel"));
        assertEquals(true, items("-@=create", "createaddition:rod"));
        assertEquals(true, items("{@=create|@=other} &wheel", "create:cogwheel"));
        assertNull(ExtPlusParser.parseItems("@=").query, "still typing");
        assertEquals(-1, ExtPlusParser.spans("@=create iron", false).errorAt);
    }

    private static List<String> tokens(Pattern p, String text) {
        List<String> out = new ArrayList<>();
        Matcher m = p.matcher(text);
        while (m.find()) out.add(m.group());
        return out;
    }

    @Test
    void emiModeKeepsQuotedTermsWhole() {
        assertEquals(List.of("%\"building blocks\"", "iron"), tokens(Queries.EMI_TOKENS, "%\"building blocks\" iron"));
        assertEquals(List.of("-@=\"ice and fire\""), tokens(Queries.EMI_TOKENS, "-@=\"ice and fire\""));
        assertEquals(List.of("&/iron .*/"), tokens(Queries.EMI_TOKENS, "&/iron .*/"));
    }

    @Test
    void emiModeSplitsEverythingElseLikeEmi() {
        for (String q : new String[]{"iron ingot", "-@create|#c:ingots", "a & b", "a &| b", "&minecraft:stick", "/a b/ \"c d\"",
                "@\"ice and fire\"", "$/x y/", "%blocks ~fluid", "@=create", "- | &", "a|b"}) {
            assertEquals(tokens(EmiSearch.TOKENS, q), tokens(Queries.EMI_TOKENS, q), q);
        }
    }
}
