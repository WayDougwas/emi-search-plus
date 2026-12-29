package com.xorume.emisearchplus.query;

import com.xorume.emisearchplus.Fakes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NumericTooltipQueryTest {
    @BeforeAll
    static void setUp() {
        Fakes.bootstrap();
    }

    private static void check(boolean expected, String query, String tooltip) {
        assertEquals(expected, NumericTooltipQuery.tryCreate(query).matchesUnbaked(Fakes.withTooltip(tooltip)), query + " on " + tooltip);
    }

    @Test
    void plainNumbers() {
        check(true, "energy>1000", "Energy: 10,000 FE");
        check(false, "energy>1000", "Energy: 5 FE");
        check(true, "damage>=1.5", "1,5 damage");
    }

    @Test
    void typedThousandsSeparator() {
        check(false, "energy>1,000", "Energy: 5 FE");
        check(true, "energy>1,000", "Energy: 1,001 FE");
        check(true, "energy>=1,000,000", "Energy: 1000000 FE");
        check(true, "speed>1,5", "Speed: 2");
    }

    @Test
    void suffixInTheTooltip() {
        check(true, "energy>1k", "Energy: 10k FE");
        check(true, "energy>=1m", "Energy: 1.5M FE");
        check(true, "energy>1k", "Energy: 10 kFE");
        check(true, "energy>1k", "Energy: 10kRF");
    }

    @Test
    void unitsAreNotSuffixes() {
        check(false, "volume>1k", "Volume: 500 mB");
        check(false, "volume>1k", "Volume: 500mB");
        check(false, "duration>1k", "Duration: 3m 20s");
    }

    @Test
    void smallDecimalsAreNotThousands() {
        check(false, "speed>1", "Speed: 0.125");
    }

    @Test
    void changingTheNumberDoesNotReadTheTooltipsAgain() {
        dev.emi.emi.api.stack.EmiStack[] stacks = {Fakes.withTooltip("Attack Damage 5"), Fakes.withTooltip("Attack Damage 12")};
        Fakes.index(stacks);
        dev.emi.emi.search.EmiSearch.tooltips = new net.minecraft.client.searchtree.SuffixArray<>();
        for (var s : stacks) dev.emi.emi.search.EmiSearch.tooltips.add(new dev.emi.emi.search.SearchStack(s), "attack damage");
        dev.emi.emi.search.EmiSearch.tooltips.generate();
        try {
            var over1 = NumericTooltipQuery.tryCreate("attack damage>1");
            assertEquals(true, over1.matches(stacks[0]) && over1.matches(stacks[1]));
            int reads = Fakes.tooltipReads;
            var over10 = NumericTooltipQuery.tryCreate("attack damage>10");
            assertEquals(false, over10.matches(stacks[0]));
            assertEquals(true, over10.matches(stacks[1]));
            assertEquals(reads, Fakes.tooltipReads, "tooltips read again");

            Fakes.index(stacks);
            NumericTooltipQuery.tryCreate("attack damage>10");
            assertEquals(reads + 2, Fakes.tooltipReads, "a new index reads them again");
        } finally {
            Fakes.bootstrap();
        }
    }
}
