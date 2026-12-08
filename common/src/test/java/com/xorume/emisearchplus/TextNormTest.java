package com.xorume.emisearchplus;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextNormTest {
    @AfterEach
    void reset() {
        Config.get().accentInsensitive = true;
    }

    @Test
    void lowercasesAndStripsAccents() {
        assertEquals("picareta de ferro", TextNorm.norm("Picáreta de Ferro"));
        assertEquals("pao", TextNorm.norm("PÃO"));
        assertEquals("iron ingot", TextNorm.norm("Iron Ingot"));
        assertEquals("", TextNorm.norm(null));
    }

    @Test
    void keepsAccentsWhenDisabled() {
        Config.get().accentInsensitive = false;
        assertEquals("picáreta", TextNorm.norm("Picáreta"));
    }
}
