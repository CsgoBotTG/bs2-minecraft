package dev.bs2mc.client;

/** Reverse views for forward-facing paintings with no matching detailed directional
 * sheet. Retain their exact contour, weapons, feet and headwear. Never modify the source PNG. */
final class PatrolBack {
    private PatrolBack() {}

    static boolean supported(String name, int width, int height, int hue) {
        var patrol = BattlePatrol.find(name);
        if (patrol != null)
            return patrol.width == width && patrol.height == height && Math.floorMod(hue, 360) == patrol.hue();
        if (hue % 360 != 0) return false;
        return width == 125 && height == 200 && (name.equals("10") || name.equals("11"))
                || width == 187 && height == 195 && name.equals("15")
                || width == 192 && height == 256 && name.equals("8")
                || width == 168 && height == 190 && name.equals("9")
                || width == 77 && height == 180 && name.equals("1");
    }

    // Reject a replacement picture which happens to have the same size.
    static boolean matches(String name, java.util.function.IntBinaryOperator pixel) {
        return switch (name) {
            case "1" -> pixel.applyAsInt(26, 42) == 0xFF545046;
            case "8" -> pixel.applyAsInt(95, 54) == 0xFF59645A && pixel.applyAsInt(72, 132) == 0xFF394C42;
            case "9" -> pixel.applyAsInt(89, 24) == 0xFF564139;
            case "10" -> pixel.applyAsInt(59, 48) == 0xFFD1CECC;
            case "11" -> pixel.applyAsInt(59, 48) == 0xFF48454A;
            case "15" -> pixel.applyAsInt(99, 19) == 0xFFAD7C70;
            default -> {
                var patrol = BattlePatrol.find(name);
                yield patrol != null && patrol.matches(pixel);
            }
        };
    }

    static int shade(String name, int x, int y, int pixel) {
        boolean rat = name.equals("15");
        if (pixel >>> 24 == 0) return pixel;
        int value = ((pixel >> 16 & 255) * 3 + (pixel >> 8 & 255) * 6 + (pixel & 255)) / 10;
        if (name.equals("8")) return giant(x, y, pixel, value);
        if (name.equals("9") || name.equals("1")) {
            return turn(name.equals("9"), x, y, pixel, value);
        }
        var patrol = BattlePatrol.find(name);
        if (patrol != null) return BattlePatrolBack.shade(patrol, x, y, pixel, value);
        int shade = rat ? fur(x, y, value) : coat(x, y, value);
        if (shade == -1) return pixel;
        double edge;
        if (rat) {
            double r = Math.abs(x - 99);
            double width = y < 43 ? 17 - Math.max(0, y - 31) * .36 : 17 + Math.max(0, 65 - y) * .22;
            double taper = 104 - y - Math.abs(x - 99) * .27 + 2 * Math.sin(x);
            edge = Math.min((width - r) / 6, Math.min((y - 10) / 7., taper / 17));
        } else {
            double d = x - 59 - (y - 40) * .067;
            double width = 17 + Math.max(0, 65 - y) * .16;
            edge = Math.min((width - Math.abs(d)) / 5, (102. - y) / 6);
        }
        return blend(pixel, shade, Math.clamp(edge, 0, 1));
    }

    static int blend(int pixel, int shade, double weight) {
        return (pixel & 0xFF000000) | mix(pixel, shade, 16, weight)
                | mix(pixel, shade, 8, weight) | mix(pixel, shade, 0, weight);
    }

    private static int mix(int a, int b, int shift, double amount) {
        return (int) (((a >> shift) & 255) * (1 - amount) + ((b >> shift) & 255) * amount) << shift;
    }

    // A round nape above the crossed harness and a furrow down the back.
    // Keep the spiked pauldrons, club and hands on their original silhouette.
    private static int giant(int x, int y, int pixel, int value) {
        if (y < 46) return pixel;
        double d = x - 95 + (y - 57) * .14;
        double r = Math.abs(d);
        double grain = Math.sin(.79 * x + .24 * y) + Math.cos(.57 * y - .51 * x)
                + .65 * Math.cos(1.7 * x - .33 * y) + .5 * Math.sin(y * .94 + x * 1.16);
        double weight, light;
        if (y < 84) {
            double q = Math.hypot((d - 1) / 22, (y - 65) / 18.);
            weight = Math.clamp((1.13 - q) * 6, 0, 1);
            light = 84 + grain * 10 - 60 * q * q + (64 - y) * 2.2 - d * .9;
            light += 55 * Math.exp(-((d + 6) * (d + 6) + (y - 54) * (y - 54)) / 19);
            if (r > 14) light -= 21;
            if (y > 69) light -= 14 * Math.cos((y - 72 + d * d * .011) * 1.5);
        } else if (y > 167) {
            double axis = x < 83 ? 58 + Math.max(0, y - 205) * .19 : 114 + Math.min(0, y - 215) * .14;
            double offset = Math.abs(x - axis);
            weight = Math.clamp(Math.min((y - 168) / 9., (18 - offset) / 9.), 0, .8);
            light = 15 + grain * 4 + .32 * value + 26 * Math.cos((y - 185) * .15) + offset;
            if (y > 205) light = 36 + grain * 3 + .25 * value - Math.abs(y - 219) * .7;
            if (y > 234) light += 19 * Math.cos(offset * .27) + 10;
        } else {
            if (y < 112 || value < 13) return pixel;
            double width = 17 + Math.min(20, (y - 110) * 1.2);
            weight = Math.clamp(Math.min((width - r) / 4, Math.min((y - 112) / 4., (162 - y) / 8.)), 0, 1);
            light = 23 + value * .50 + grain * 9 + 25 * Math.cos((r - 12) * .16);
            light -= 25 * Math.exp(-d * d * .08);
            light += 12 * Math.cos((y + r * .34) * .7) * Math.exp(-r / 18);
            if (y > 138) light -= (y - 138) * 1.4;
        }
        int c = Math.clamp((int) light, 6, 204);
        int shade = c << 16 | (c + (y < 167 ? 11 : 4)) << 8 | (c + (y < 167 ? 7 : 12));
        return blend(pixel, shade, weight);
    }

    // Fur sweeps from the ears into the white ruff. On the hollow expose the spine and ribs
    // between the shoulders. Leave the wound at the neck, ragged edges and trailing limbs intact.
    private static int turn(boolean dog, int x, int y, int pixel, int value) {
        if (dog ? y < 9 || y > 104 : y < 13 || y > 100) return pixel;
        double d = dog ? x - 99 + y * .32 : x - 27 - y * .128;
        double r = Math.abs(d);
        double grain = ((x * 73571 ^ y * 1499) * 105943 >>> 26) * .50;
        double width = dog ? 16 + 6 * Math.sin(y * .056 - 1.3) : 15 + 4 * Math.cos((y - 34) * .09);
        double light = .22 * value + grain + 23;
        if (dog) {
            double tuft = 5 * Math.sin(d * 1.8 + y * .4) + 3 * Math.sin(d * 4.5 - y * .69);
            double collar = y + .65 * r + tuft * .48;
            if (collar < 42) light += 13 + .6 * r + tuft * 2;
            else if (collar < 58) light += 93 - (collar - 42) * 3 + 3 * tuft;
            else light += 9 * Math.sin(d * .7) + tuft - 17 * Math.exp(-r * .5);
        } else {
            light += 20 + 24 * Math.cos(d * .27) - 8 * Math.cos(d * .6);
            if (y < 62) light += 11 * Math.cos(y * .91 + r * .44);
            if (r < 2) light += 14 * Math.cos(y * 1.2) - 24;
            if (y > 68) light -= y - 68;
        }
        double strength = Math.clamp(Math.min((width - r) / 4, Math.min((y - (dog ? 9 : 13)) / 6., (99 - y) / 17.)), 0, 1);
        int c = Math.clamp((int) light, 8, 203);
        int shade = c << 16 | (int) (c * (dog ? .81 : .94)) << 8 | (int) (c * .87);
        return blend(pixel, shade, strength);
    }

    private static int coat(int x, int y, int value) {
        // A high collar under the brim and two darts either side of the spine.
        double d = x - 59 - (y - 40) * 0.067;
        double r = Math.abs(d);
        if (y < 41 || y < 45 && r > 10 || y > 101 || r > 18 + Math.max(0, 65 - y) * .16) return -1;
        double fold = 9 * Math.cos(d * .37 + y * .03) + 4 * Math.sin(d * .63 - y * .08);
        double light = 46 - (y - 50) * .27 + fold + .08 * Math.min(90, value);
        if (y < 47 - d * .18) light = 10 + r * .6;
        else if (y < 53 - d * .18) light = 22 + fold + (y + d * .18 > 51.6 ? 18 : 0);
        else if (y > 96 - d * .07) light = 12 + fold * .4;
        else {
            if (r < 1) light -= 13;
            if (Math.abs(r - 11 - (y - 80) * .14) < 1) light -= 8;
            if (Math.abs(y - 60 + r * .35) < 1) light -= 14;
            if (Math.abs(y - 59 + r * .35) < 1) light += 9;
        }
        int c = Math.clamp((int) light, 5, 80);
        return c << 16 | c << 8 | c + 2;
    }

    private static int fur(int x, int y, int value) {
        int d = x - 99;
        double r = Math.abs(d);
        boolean head = y >= 11 && y < 46 && r < 18 - Math.max(0, y - 34) * .32;
        boolean spine = y >= 44 && y <= 103 && r < 19 + Math.max(0, 66 - y) * .24;
        if (!head && !spine) return -1;
        // Taper the nape between the ears. Short, uneven tufts follow the shoulder blades.
        int hash = (x * 73571 ^ (y / 2) * 1499) * 105943;
        double grain = (hash >>> 26) * .57 + 8 * Math.sin(x * 4.7 + y * .56);
        double light = 35 + grain + .16 * Math.min(value, 140);
        if (head) light += Math.max(0, 25 - y) * 4 - r * .8;
        else {
            light += 12 * Math.cos(r * .42 - y * .12) + (r > 12 ? 16 : 0);
            light -= 22 * Math.exp(-d * d * .06);
            if (y < 49 - r * .33 + 2 * Math.sin(x * .18)) light *= .52;
        }
        if (spine) {
            light += 20 * Math.exp(-Math.pow((y - 58 + r * .54) / 5, 2));
            light -= 14 * Math.exp(-Math.pow((y - 63 + r * .49) / 3, 2));
            light += 16 * Math.cos(y * 1.11) * Math.exp(-r * .44);
            light += 8;
        }
        int c = Math.clamp((int) light, 18, 165);
        return c << 16 | (int) (c * .65) << 8 | (int) (c * .59);
    }
}
