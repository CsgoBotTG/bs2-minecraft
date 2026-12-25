package dev.bs2mc.client;

/** Three-quarter views assembled once at load time from the player's own battle art. */
final class PatrolProfile {
    private final int width;
    private final int[] front, view;

    private PatrolProfile(int width, int[] front) {
        this.width = width;
        this.front = front;
        this.view = new int[front.length];
    }

    static int[] paint(String name, int width, int[] front) {
        // The guides are specific to these silhouettes. A same-size replacement must stay intact.
        int expected = switch (name) {
            case "1" -> 0x94298697;
            case "8" -> 0xED387379;
            case "9" -> 0xD1574603;
            case "10" -> 0x73BF087C;
            case "11" -> 0xB6F833DF;
            case "15" -> 0x7A54624B;
            default -> 0;
        };
        if (expected == 0 || !PatrolBack.supported(name, width, front.length / width, 0)) return null;
        int signature = 1;
        for (int pixel : front) signature = signature * 31 + (pixel >>> 24);
        if (signature != expected) return null;
        var profile = new PatrolProfile(width, front);
        switch (name) {
            case "1" -> profile.hollow();
            case "8" -> profile.giant();
            case "9" -> profile.hound();
            case "15" -> profile.rat();
            default -> profile.coat(name.equals("11"));
        }
        return profile.view;
    }

    private void hollow() {
        // Far thigh and dangling arm. Keep the weight on the planted foot.
        strip(38,7,22,6,21, 64,12,30,6,24, 96,16,30,10,24, 154,16,30,18,32);
        strip(8,27,42,18,33, 21,18,40,8,37, 32,19,46,5,39, 43,22,46,10,38, 59,22,54,14,50,
                84,30,51,26,48, 97,31,50,31,50, 178,26,44,26,44);
        // Hunched shoulder, forearm and heavy lock of hair.
        strip(12,40,49,26,35, 29,39,55,26,42, 42,50,66,33,49, 56,53,64,39,50,
                81,49,66,43,60, 106,49,72,49,72, 160,44,72,44,72);
        strip(0,10,32,1,23, 12,10,31,1,22, 21,12,26,3,17);
    }

    private void giant() {
        // Raised club and far gauntlet.
        strip(0,0,114,0,114, 46,0,114,0,114);
        strip(46,8,40,8,40, 65,22,67,22,67, 87,35,64,35,64);
        // Belly, diagonal straps and boots.
        strip(74,70,111,46,91, 87,58,120,41,108, 104,46,124,37,114,
                129,38,138,33,127, 163,31,140,32,139, 174,32,134,32,134, 255,32,134,32,134);
        // Head under the club, then layer the spiked pauldron over the harness.
        strip(46,88,102,56,70, 56,86,107,50,76, 68,78,111,43,82, 82,79,101,51,76, 90,83,98,63,78);
        strip(52,113,154,85,126, 67,111,158,83,130, 77,101,158,73,130,
                96,95,165,68,138, 106,101,172,78,149, 115,131,187,110,166,
                128,154,192,137,175, 149,155,185,142,172);
    }

    private void hound() {
        // Leaping hind legs, far paw and the white ruff.
        strip(19,81,124,64,107, 48,56,117,49,98, 68,52,102,46,96, 82,37,100,36,99,
                99,37,99,37,99, 146,37,99,37,99);
        // Leading shoulder, paw, upright ear, exposed eye and projecting jaw.
        strip(48,102,111,76,85, 67,102,125,75,98, 81,100,133,77,110,
                100,114,148,96,130, 118,134,161,119,146);
        strip(6,76,90,54,66, 21,76,90,56,66);
        strip(6,90,118,64,92, 24,89,109,65,87, 33,89,105,63,84, 48,89,98,65,76);
        strip(14,86,91,64,69, 25,80,90,55,65, 36,80,90,48,64, 42,80,90,49,66, 49,83,89,59,68);
    }

    private void coat(boolean umbrella) {
        // Far sleeve, glove and cane. Preserve the cane's length and the feet as anchors.
        strip(52,34,47,26,39, 74,24,46,16,38, 118,12,34,11,33, 128,12,29,12,29, 160,3,17,3,17, 194,0,15,0,15);
        strip(175,28,75,28,75, 199,28,75,28,75);
        // Lapels, belt and the full flare of the hem.
        strip(42,68,75,37,52, 52,67,76,36,59, 58,54,76,30,63, 76,46,80,31,67, 99,44,84,35,72,
                119,34,89,32,80, 160,16,94,30,99, 171,26,96,30,99, 179,31,76,32,77);
        // Near sleeve with the shaft of the umbrella or the trailing hand.
        if (umbrella) {
            strip(33,68,92,50,74, 56,71,91,53,73, 87,77,104,59,86, 97,81,98,63,80);
        } else {
            strip(44,71,87,45,61, 61,73,89,43,59, 77,78,97,46,65, 114,86,107,58,79, 132,89,103,64,78);
        }
        // Brim, mask and collar.
        if (umbrella) {
            strip(10,18,44,0,26, 47,18,43,0,25, 55,18,34,0,16);
            strip(0,18,125,0,107, 42,18,125,0,107);
        } else {
            strip(23,36,72,18,54, 42,36,72,18,54);
        }
        strip(43,54,68,27,41, 49,52,68,26,40, 54,54,66,27,38);
    }

    private void rat() {
        // Spear from tip to butt, the far hand and sleeve.
        strip(37,148,167,127,146, 59,135,148,114,127, 62,132,142,111,121);
        strip(41,63,87,60,84, 80,55,78,53,76, 116,48,74,48,74,
                125,45,71,45,71, 174,0,13,0,13);
        // Body and bent knee.
        strip(38,84,115,67,103, 55,78,123,65,112, 80,77,126,71,117, 103,72,129,73,122,
                126,71,131,69,129, 132,63,134,63,134, 193,63,134,63,134);
        // Near shoulder and clenched fist.
        strip(44,116,131,95,110, 63,117,136,97,116, 79,126,148,107,129, 110,136,163,120,147,
                128,141,163,124,146);
        // Near ear and eye, then the projecting muzzle.
        strip(8,55,83,58,70, 24,55,89,61,72);
        strip(8,83,146,63,126, 18,92,146,64,118, 26,98,140,65,107, 37,102,117,70,95, 49,102,115,73,94);
        strip(12,88,98,68,78, 25,95,100,61,66, 32,95,104,53,64, 37,95,105,56,69, 44,94,105,61,73, 52,94,103,72,82);
    }

    // Successive guides give the row, the source span and its projected span. All spans are half-open.
    private void strip(int... guides) {
        for (int i = 5; i < guides.length; i += 5) {
            int y0 = guides[i - 5], y1 = guides[i];
            for (int y = y0; y <= y1; y++) {
                float t = (float) (y - y0) / (y1 - y0);
                float from = at(guides, i + 1, t), to = at(guides, i + 2, t);
                float left = at(guides, i + 3, t), right = at(guides, i + 4, t);
                for (int x = Math.round(left); x < Math.round(right); x++) {
                    int u = (int) (from + (x + .5F - left) * (to - from) / (right - left));
                    int pixel = front[y * width + u];
                    int p = y * width + x;
                    if ((pixel >>> 24) > 127 || (view[p] >>> 24) == 0) view[p] = pixel;
                }
            }
        }
    }

    private static float at(int[] values, int i, float t) {
        return values[i - 5] + (values[i] - values[i - 5]) * t;
    }
}
