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
}
