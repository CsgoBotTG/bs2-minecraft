package dev.bs2mc.client;

/** Painted napes and back plates. Weapons, hands and the outside contour stay in the player's palette. */
final class BattlePatrolBack {
    private BattlePatrolBack() {}

    static int shade(BattlePatrol patrol, int x, int y, int pixel, int value) {
        return switch (patrol) {
            case HOLLOW -> hollow(x, y, pixel, value);
            case ROBBER -> robber(x, y, pixel, value);
            case MAGUS -> magus(x, y, pixel, value);
            case TORCH -> skeleton(x - 64, y - 22, pixel, value, true, -.16);
            case BOW -> skeleton(x - 40, y - 26, pixel, value, false, .41);
            case MACE -> skeleton(x - 93, y - 13, pixel, value, false, -.36);
            case WIZARD, GARDENER, KNIGHT, GUARD, PRIEST -> card(x, y, pixel, value);
            case SHROOM_WARRIOR -> mushroom(x, y, pixel, value, false);
            case SHROOM_MAGE -> mushroom(x - 4, y + 12, pixel, value, true);
            case SKULL -> fungus(x, y, pixel, value);
            case SAHUAGIN -> scales(x - 58 - .06 * y, y, 128, pixel, value);
            case BANDIT -> scales(x - 119 + .08 * y, y, 158, pixel, value);
            case CLERIC -> scales(x - 83, y - 38, 110, pixel, value);
            case PAWN -> carapace(x - 67, y - 19, pixel, value);
            case BISHOP -> carapace(x - 76, y - 55, pixel, value);
        };
    }

    private static double grain(double x, double y) {
        return Math.sin(.78 * x + .32 * y) + Math.cos(.55 * y - .42 * x) + .6 * Math.sin(1.7 * x - .33 * y);
    }

    private static int paint(int pixel, double edge, double r, double g, double b) {
        int colour = Math.clamp((int) r, 0, 255) << 16 | Math.clamp((int) g, 0, 255) << 8
                | Math.clamp((int) b, 0, 255);
        return PatrolBack.blend(pixel, colour, Math.clamp(edge, 0, 1));
    }

    private static int hollow(int x, int y, int pixel, int value) {
        double d = x - 52, r = Math.abs(d), q = Math.hypot(d / 12, (y - 19) / 15.);
        if (q < 1.16) {
            double l = 111 - 68 * q * q + 2.8 * (17 - y) + 10 * grain(x, y);
            l += 64 * Math.exp(-.05 * ((d - 4) * (d - 4) + (y - 10) * (y - 10)));
            return paint(pixel, 8 * (1.16 - q), l * 1.04, .79 * l, .88 * l + 11);
        }
        if (y < 29 || y > 107 || r >= 21) return pixel;
        double l = .32 * value + 24 + 6 * grain(x, y) + 11 * Math.sin((y - .45 * r) * .59);
        if (r < 3) l += 27 * Math.cos(.98 * y) + 21;
        if (y < 64 && r > 6) l += 38 - Math.abs(y - 47) * 2.4;
        double edge = Math.min(20 - r, Math.min(y - 29, 107 - y)) / 6;
        return paint(pixel, edge, l * 1.13, l * .72, l * .78);
    }

    private static int robber(int x, int y, int pixel, int value) {
        double d = x - 92, r = Math.abs(d), q = Math.hypot(d / 15, (y - 21) / 17.);
        if (q < 1.18) {
            double l = 51 - 1.32 * y + 9 * grain(x, y) + 11 * Math.sin(d + .3 * y);
            return paint(pixel, (1.18 - q) * 7, l * 1.8, l * .87, l * .63);
        }
        if (y < 30 || y > 112 || r > 38) return pixel;
        // The brown cape wraps the shoulders, with a folded hem over the knife belt.
        double hem = 99 - .25 * d - .008 * d * d + 2 * Math.sin(.36 * d);
        double fold = Math.cos((d + (92 - y) * .17) / (1 + y * .026));
        double l = 61 - .35 * y + .14 * value + 20 * fold + 4 * grain(x, y);
        if (hem - y < 5) l += 18;
        return paint(pixel, Math.min(35 - r, Math.min(hem - y, y - 30)) / 6, l * 1.55, l, l * .84);
    }

    private static int magus(int x, int y, int pixel, int value) {
        if (y < 49 || y > 287 || x < 42 || x > 115) return pixel;
        double d = x - 84 + .036 * (y - 59), r = Math.abs(d);
        double width = y < 81 ? 11 : Math.min(34, 18 + .12 * (y - 81));
        double l = 27 + .16 * value + 15 * Math.cos(d * .42 + Math.sin(.023 * y)) + grain(x, y);
        double edge = Math.min(width - r, Math.min(y - 49, 287 - y)) / 5;
        if (y < 84) {
            double q = Math.hypot((d - 4) / 11, (y - 63) / 14.);
            l = 72 - 44 * Math.min(q, 1) + grain(x, y) * 5 + d * 1.7;
            if (y > 73) l += 22 * Math.cos((y - r * .34) * 1.5);
            return paint(pixel, edge, l * 1.18, l * .84, l * .88);
        }
        double chain = y - .61 * r - 108;
        double trim = Math.abs(r - 2) < 1.5 ? Math.cos(y * 1.22) : Math.cos(d * 1.12);
        if (Math.abs(chain) < 2.5 || Math.abs(r - 2) < 1.5) {
            l += 26 + 15 * Math.cos(.6 * y) + 35 * trim;
            return paint(pixel, edge, l * 1.62, l * .88, l * .47);
        }
        return paint(pixel, edge, l, .93 * l, 1.09 * l);
    }

    private static int skeleton(int x, int y, int pixel, int value, boolean hood, double lean) {
        double d = x - lean * y, r = Math.abs(d);
        if (y <= 12 && r < 13) {
            double q = Math.hypot(d / 10, y / 12.);
            double texture = 6 * grain(x, y);
            if (hood) {
                double fold = Math.abs(r - 2 - .24 * y);
                double l = 28 - y * .6 + texture + 29 * Math.exp(-fold) - 13 * Math.exp(-r);
                return paint(pixel, 6 * (1.12 - q), l * 1.23, l * .55, l * 1.31);
            }
            double l = 163 - 85 * q * q - 4.7 * y + 3 * d + texture;
            if (y > 5) l -= 32 + 28 * Math.cos(1.8 * (y - r * .3));
            if (Math.abs(y + .5 * r + .9 * Math.sin(x)) < .55) l -= 39;
            return paint(pixel, 6 * (1.16 - q), l, .91 * l, .76 * l);
        }
        // An exposed spine running down the centre of the rib cage.
        double spine = x - lean * Math.min(y, 43) - 1;
        double radius = Math.abs(spine);
        if (y < 13 || y > 57 || radius > 15) return pixel;
        double l = .51 * value;
        if (radius < 3.5) l = 112 + 45 * Math.cos(y * 1.4) + spine * 18 + .16 * value;
        else if (y < 34 - radius * .4) l += 57 + 20 * Math.sin(.85 * (y - radius * .72));
        return paint(pixel, Math.min(15 - radius, Math.min(y - 12, 57 - y)) / 5, l, l * .87, l * .78);
    }

    private static int card(int x, int y, int pixel, int value) {
        double r = Math.abs(x - 75);
        if (y <= 33 && r < 12 && x >= 64) {
            double q = Math.hypot(r / 11, (y - 15) / 15.);
            double steel = 80 - 51 * q * q + (15 - y) * 2.4 + grain(x, y) * 2;
            steel += 79 * Math.exp(-.32 * ((x - 79) * (x - 79) + .4 * (y - 8) * (y - 8)));
            if (r <= 1) steel += x == 76 ? 27 : -21;
            if (y > 21) steel = 39 + 21 * Math.cos((y + r * .35) * 1.6);
            return paint(pixel, 6 * (1.2 - q), steel, steel, steel * 1.09);
        }
        // Turn the white diagonal playing card over. Keep the raised white border around the
        // woven back; its outline follows the two oblique edges and runs behind the helmet.
        double edge = Math.min(Math.min(y - 10 + (x - 32) * .04, 100 - y - (x - 90) * .24),
                Math.min(x - 31 - .68 * (y - 10), 57 + .8 * (y - 10) - x));
        if (edge > 0) {
            double weave = Math.cos((x - .7 * y) * 1.1) + Math.cos((y + .7 * x) * 1.1);
            double shade = 89 - .58 * y + .17 * value + 16 * weave;
            if (edge < 2.8) shade += 53;
            return paint(pixel, edge, shade, shade * .24, shade * .41);
        }
        if (y > 26 && y < 93 && r < 19 && value < 155) {
            double l = .55 * value + 10 * Math.cos((y - .57 * r) * .55) + 10;
            return paint(pixel, (19 - r) / 5, l, l, 1.17 * l);
        }
        return pixel;
    }

    private static int mushroom(int x, int y, int pixel, int value, boolean violet) {
        if (y < 82 || y > 172) return pixel;
        int red = pixel >> 16 & 255, green = pixel >> 8 & 255;
        if (red > 1.25 * green) return pixel;
        double d = x - 91 + .14 * (y - 97);
        double r = Math.abs(d), width = 17 + .13 * (y - 87);
        if (r > width) return pixel;
        double edge = Math.min(width - r, Math.min(y - 82, 172 - y)) / 6;
        // The underside folds away from the viewer, with long grooves down the stem.
        double l = 53 - .48 * (y - 111) + .34 * value + 5 * grain(x, y);
        l += 18 * Math.cos(.57 * d + .09 * y) + 32 * Math.exp(-.024 * (d - 4) * (d - 4));
        if (y < 96 + .28 * r) l *= .54;
        if (y > 140 + d * .44) edge *= .47;
        return violet ? paint(pixel, edge, .81 * l, .88 * l, l * 1.18)
                : paint(pixel, edge, 1.04 * l, .98 * l, l * .49);
    }

    private static int fungus(int x, int y, int pixel, int value) {
        if (y < 85 || y > 188 || x < 34 || x > 110) return pixel;
        double d = x - 74 - 5 * Math.cos(.043 * (y - 126));
        double q = Math.hypot(d / 34, (y - 133) / 49.);
        // Continue the long branching stalk over the round back of the cranium.
        double vein = Math.abs(Math.abs(d + 2 * Math.sin(y * .13)) - .27 * (y - 91));
        double l = 143 - 55 * q * q - 1.42 * (y - 114) + .56 * d + grain(x, y) * 2;
        l += 49 * Math.exp(-.07 * vein * vein) - 29 * Math.exp(-Math.abs(vein - 5));
        l += 14 * Math.sin(d * .72 + .08 * y) * Math.max(0, (y - 128.) / 45);
        l += 8 * Math.cos(d * .53 + y * .21) + 3 * grain(x * .5, y * .3);
        double fade = Math.min((y - 85) / 28., (188 - y) / 16.);
        return paint(pixel, Math.min(fade, 4 * (1.2 - q)), l, .98 * l, l * 1.07 + 5);
    }

    private static int scales(double d, int y, int length, int pixel, int value) {
        if (y < 0 || y > length) return pixel;
        double r = Math.abs(d);
        double width = (length - 72) * .34 + 9;
        if (r >= width + 4) return pixel;
        double t = (double) y / length;
        double border = width * (.55 + .5 * Math.sin(t * Math.PI)) - r;
        // A domed head, then paired sweeps of muscle around overlapping dorsal scales.
        double q = Math.hypot(d / 16, (y - 17) / 22.);
        double l;
        if (q < 1) {
            l = 134 + 3 * (16 - y) - 48 * q * q + 12 * Math.cos(.55 * r + .02 * y);
            l += 60 * Math.exp(-.024 * ((d - 4) * (d - 4) + (y - 11) * (y - 11)));
            l -= 44 * Math.exp(-r);
            if (q > .83) l *= .7;
        } else {
            double muscle = Math.hypot((r - .45 * width) / width, (t - .36) * 1.7);
            l = 87 - t * 57 + .29 * value + 34 * Math.cos(9 * muscle);
            l += 12 * Math.cos((y - .47 * r) * .27) + d * .48;
            double radius = 3 + 6 * Math.sin(Math.PI * t);
            double plate = (y + .053 * r * r + Math.sin(.16 * y)) * .64;
            if (r < radius) {
                l = 62 * (1 - t) + 14 + 19 * Math.cos(plate) + d * 1.7;
                l += 44 * Math.exp(-.34 * (r - 3) * (r - 3));
            } else l -= 32 * Math.exp(-Math.abs(radius - r) * .42);
        }
        l += grain(d, y) * 4;
        double edge = Math.min(border, (length - y) * .4) / 7;
        return paint(pixel, edge, l * .9, l * .95, l * 1.09 + 2);
    }

    private static int carapace(int x, int y, int pixel, int value) {
        double r = Math.abs(x), q = Math.hypot(x / 17., y / 22.);
        if (q > 1.25 && (y < 0 || y > 63 || r > 20)) return pixel;
        double l = 56 - r * 1.5 - y * .32 + .15 * value + 3 * grain(x, y);
        if (q < 1) {
            l += 33 * (1 - q) + 57 * Math.exp(-.047 * ((x - 5) * (x - 5) + .6 * (y + 9) * (y + 9)));
            if (r < 2) l *= .47;
        } else {
            l += 23 * Math.cos((y + r * .62) * .87);
            if (r < 2) l += 25;
        }
        double edge = Math.max(5 * (1.22 - q), Math.min(20 - r, Math.min(y, 63 - y)) / 5);
        return paint(pixel, edge, l * 1.16, l * .79, l * .87);
    }
}
