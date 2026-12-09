package dev.bs2mc.combat;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The game's damage formulas, as far as they are sums of terms: {@code 500}, {@code a.atk * 4}, {@code - b.def * 2},
 * {@code 100 + a.mat * 2 - b.mdf * 2} (about 9 in 10 of the formulas enemies use). {@code a} is the user, {@code b} the
 * target; the parameters are mhp mmp atk def mat mdf agi luk. Anything else gives {@link #parse} null and the caller
 * falls back to a plain attack (the VR mod runs every formula through its Ruby translator, rubyexpr.js - TODO port it
 * when a skill needs more).
 */
public final class Formula {
    private static final String[] PARAMS = {"mhp", "mmp", "atk", "def", "mat", "mdf", "agi", "luk"};
    private static final Pattern TERM = Pattern.compile(
            "\\s*([+-])?\\s*(?:(\\d+(?:\\.\\d+)?)\\s*\\*\\s*)?(?:([ab])\\.(\\w+)|(\\d+(?:\\.\\d+)?))(?:\\s*\\*\\s*(\\d+(?:\\.\\d+)?))?\\s*");

    /** constant + Σ a[i]·user[i] + Σ b[i]·target[i] */
    private final double constant;
    private final double[] a = new double[8], b = new double[8];

    private Formula(double constant) {
        this.constant = constant;
    }

    public static Formula parse(String src) {
        String s = src == null ? "" : src.trim();
        if (s.isEmpty()) return new Formula(0);
        Formula f = new Formula(0);
        double constant = 0;
        Matcher m = TERM.matcher(s);
        int at = 0;
        boolean first = true;
        while (at < s.length()) {
            if (!m.find(at) || m.start() != at || m.end() == at) return null;
            if (!first && m.group(1) == null) return null;           // two terms need an operator between them
            double sign = "-".equals(m.group(1)) ? -1 : 1;
            double k = sign * num(m.group(2)) * num(m.group(6));
            if (m.group(5) != null) {
                constant += k * Double.parseDouble(m.group(5));
            } else {
                int p = param(m.group(4));
                if (p < 0) return null;
                (m.group(3).equals("a") ? f.a : f.b)[p] += k;
            }
            at = m.end();
            first = false;
        }
        Formula out = new Formula(constant);
        System.arraycopy(f.a, 0, out.a, 0, 8);
        System.arraycopy(f.b, 0, out.b, 0, 8);
        return out;
    }

    private static double num(String s) {
        return s == null ? 1 : Double.parseDouble(s);
    }

    private static int param(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < PARAMS.length; i++) if (PARAMS[i].equals(n)) return i;
        return -1;
    }

    /** The formula's value for user parameters {@code user} and target parameters {@code target} (8 numbers each). */
    public double eval(int[] user, int[] target) {
        double v = constant;
        for (int i = 0; i < 8; i++) v += a[i] * user[i] + b[i] * target[i];
        return v;
    }

    /** How many times the user's ATK the formula takes (a plain attack: 4) - the VR mod calls 6 and more "heavy". */
    public double atkFactor() {
        return a[2];
    }
}
