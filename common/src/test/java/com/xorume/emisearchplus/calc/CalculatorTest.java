package com.xorume.emisearchplus.calc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CalculatorTest {
    @Test
    void evaluatesExpressions() {
        assertEquals(588.0, Calculator.tryEval("64*9+12"));
        assertEquals(30.0, Calculator.tryEval("10 x 3"));
        assertEquals(512.0, Calculator.tryEval("2^3^2"), "^ is right-associative");
        assertEquals(9.0, Calculator.tryEval("(1+2)*3"));
        assertEquals(1.0, Calculator.tryEval("10 % 3"));
        assertEquals(2.5, Calculator.tryEval("5,0/2"), "comma works as decimal point");
    }

    @Test
    void suffixes() {
        assertEquals(197.0, Calculator.tryEval("3st+5"), "st = stack of 64");
        assertEquals(187.5, Calculator.tryEval("1.5k/8"));
        assertEquals(2_000_005.0, Calculator.tryEval("2m+5"));
        assertEquals(1995.0, Calculator.tryEval("2k-5"));
        assertEquals(192.0, Calculator.tryEval("3st"));
    }

    @Test
    void thousandsSeparator() {
        assertEquals(2000.0, Calculator.tryEval("1,000*2"));
        assertEquals(2_000_000.0, Calculator.tryEval("1,000,000*2"));
        assertEquals(2001.0, Calculator.tryEval("1,000.5*2"));
        assertEquals(0.25, Calculator.tryEval("0,125*2"));
        assertEquals(2.25, Calculator.tryEval("1.125*2"), "a dot is always decimal");
    }

    @Test
    void powerBindsTighterThanMinus() {
        assertEquals(-4.0, Calculator.tryEval("-2^2"));
        assertEquals(0.5, Calculator.tryEval("2^-1"));
        assertEquals(-6.0, Calculator.tryEval("2*-3"));
    }

    @Test
    void itemNamesAreNotSums() {
        assertNull(Calculator.tryEval("64k"));
        assertNull(Calculator.tryEval("1k"));
        assertNull(Calculator.tryEval("2m"));
        assertNull(Calculator.tryEval("3x3"));
        assertNull(Calculator.tryEval("16x16"));
    }

    @Test
    void notAnExpression() {
        assertNull(Calculator.tryEval("64"), "a lone number is a search, not a calculation");
        assertNull(Calculator.tryEval("iron ingot"));
        assertNull(Calculator.tryEval("(1+2"));
        assertNull(Calculator.tryEval("1/0"), "infinity is rejected");
        assertNull(Calculator.tryEval(""));
        assertNull(Calculator.tryEval(null));
    }

    @Test
    void formatting() {
        assertEquals("588", Calculator.format(588.0));
        assertEquals("0.125", Calculator.format(0.125));
        assertEquals("= 588  (9×64 + 12)", Calculator.describe(588.0));
        assertEquals("= 128  (2×64)", Calculator.describe(128.0));
        assertEquals("= 12", Calculator.describe(12.0));
    }
}
