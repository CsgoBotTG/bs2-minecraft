package dev.bs2mc.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class FormulaTest {
    // mhp mmp atk def mat mdf agi luk
    private static final int[] KNIGHT = {700, 50, 90, 30, 6, 10, 40, 15};
    private static final int[] HERO = {900, 180, 27, 27, 27, 27, 55, 55};

    private static double eval(String src) {
        Formula f = Formula.parse(src);
        assertNotNull(f, src);
        return f.eval(KNIGHT, HERO);
    }

    @Test
    void sums() {
        assertEquals(90 * 4 - 27 * 2, eval("a.atk * 4 - b.def * 2"));
        assertEquals(500, eval("500"));
        assertEquals(100 + 6 * 2 - 27 * 2, eval("100 + a.mat * 2 - b.mdf * 2"));
        assertEquals(90 * 8 - 54, eval("a.atk*8-b.def*2"));
        assertEquals(20 + 90 * 0.04 + 6 * 0.02 - 27 * 0.02 - 27 * 0.02, eval("20 + a.atk * 0.04 + a.mat * 0.02 - b.def * 0.02 - b.mdf * 0.02"), 1e-9);
        assertEquals(550 + 27 * 3, eval("550 +  b.mdf * 3"));
        assertEquals(90, eval("a.atk * 1 "));
        assertEquals(20 + 6 - 27 * 0.5, eval("20 + a.mat - b.mdf * 0.5"));
        assertEquals(0, eval(""));
        assertEquals(2 * 90, eval("2 * a.atk"));
    }

    @Test
    void atkFactor() {
        assertEquals(8, Formula.parse("a.atk * 8 - b.def * 2").atkFactor());
        assertEquals(0, Formula.parse("500").atkFactor());
    }

    @Test
    void notSumsAreLeftToTheCaller() {
        assertNull(Formula.parse("(a.atk * 4 - b.def * 2)*([100 * b.mhp/b.hp,300].min)/100"));
        assertNull(Formula.parse("1000 + b.hp*1/4 + a.mat * 4 - b.mdf * 2"));
        assertNull(Formula.parse("a.atk 4"));
        assertNull(Formula.parse("a.foo * 2"));
    }
}
