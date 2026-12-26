package dev.bs2mc.client;

/** Three-quarter views assembled once at load time from the player's own battle art. */
final class PatrolProfile {
    private final int width;
    private final int[] front, view;
    private final boolean smooth;

    private PatrolProfile(int width, int[] front, boolean smooth) {
        this.smooth = smooth;
        this.width = width;
        this.front = front;
        this.view = new int[front.length];
    }

    static int[] paint(String name, int width, int[] front) {
        // The guides are specific to these silhouettes. A same-size replacement must stay intact.
        var patrol = BattlePatrol.find(name);
        int expected = switch (name) {
            case "1" -> 0x94298697;
            case "8" -> 0xED387379;
            case "9" -> 0xD1574603;
            case "10" -> 0x73BF087C;
            case "11" -> 0xB6F833DF;
            case "15" -> 0x7A54624B;
            default -> patrol == null ? 0 : patrol.silhouette;
        };
        if (expected == 0 || !PatrolBack.supported(name, width, front.length / width,
                patrol == null ? 0 : patrol.hue())) return null;
        int signature = 1;
        for (int pixel : front) signature = signature * 31 + (pixel >>> 24);
        if (signature != expected) return null;
        var profile = new PatrolProfile(width, front, patrol != null);
        if (patrol != null) profile.turn(patrol);
        else switch (name) {
            case "1" -> profile.hollow();
            case "8" -> profile.giant();
            case "9" -> profile.hound();
            case "15" -> profile.rat();
            default -> profile.coat(name.equals("11"));
        }
        return profile.view;
    }

    private void turn(BattlePatrol patrol) {
        switch (patrol) {
            case HOLLOW -> {
                // Reach ahead with the claw; keep the tattered trousers and both bare feet.
                strip(3,28,95,52,107, 32,26,95,49,107, 41,20,99,44,107,
                        70,20,94,43,105, 99,20,90,35,98, 125,14,100,21,107,
                        158,15,99,10,94, 195,15,100,0,85, 235,20,108,0,88, 249,20,108,0,88);
                mirror();
            }
            case ROBBER -> {
                // Knife, far sleeve and flying end of the cape behind the belly.
                strip(20,0,77,5,65, 50,0,75,3,68, 85,0,70,0,61, 100,0,51,0,45);
                strip(6,72,115,37,69, 33,72,115,37,69, 47,55,132,37,96, 70,61,124,43,95,
                        90,61,124,42,99, 114,53,129,45,110, 142,51,135,48,127,
                        184,52,124,52,124, 219,52,124,52,124);
                // Folded cape, hand and bottle move together over the shoulder.
                strip(34,99,126,69,96, 54,92,145,57,110, 78,92,154,53,115,
                        93,100,168,61,129, 128,123,168,84,129);
            }
            case MAGUS -> magus();
            case TORCH -> {
                // Reach past the ribs with the torch. Keep flame, haft and hand together.
                strip(30,0,49,0,28, 49,0,43,0,29, 72,0,37,0,29);
                strip(7,50,80,19,45, 17,50,65,19,25, 27,50,65,19,25, 34,43,64,16,34, 38,39,83,18,55, 60,41,77,24,55,
                        85,36,74,29,64, 101,31,82,29,73, 128,18,92,18,85, 164,0,100,0,100, 190,0,100,0,100);
                strip(7,65,80,25,45, 27,65,80,25,45, 34,64,82,34,52);
                strip(0,100,157,72,129, 44,100,157,72,129, 64,89,157,61,129,
                        73,82,157,54,129, 84,92,157,64,129, 100,95,157,67,129);
                strip(34,70,89,43,62, 54,73,91,46,64, 68,81,92,53,64, 76,84,95,56,67);
            }
            case BOW -> {
                // The bow is already at the leading edge. Draw it behind the bent knee.
                strip(0,0,23,0,23, 53,0,17,0,17, 74,0,19,0,19, 122,0,25,0,25, 155,0,39,0,39);
                strip(39,23,41,12,30, 59,16,35,10,29, 72,7,23,6,22);
                strip(14,26,68,11,45, 33,26,68,11,45, 49,30,65,17,48, 69,33,70,21,51,
                        90,36,76,29,62, 113,25,81,23,71, 142,28,92,28,87, 174,23,94,23,94, 203,23,94,23,94);
                strip(38,56,72,38,54, 60,72,90,54,72, 73,88,109,70,91, 82,99,117,81,99, 95,99,117,81,99);
            }
            case MACE -> {
                strip(0,0,35,0,35, 40,0,54,1,38, 52,0,54,0,35, 65,0,55,0,38, 90,0,43,0,38);
                strip(1,80,110,41,65, 21,79,107,41,63, 32,60,106,38,78, 47,50,100,32,76,
                        70,55,97,42,78, 88,54,98,49,88, 119,45,110,45,103, 158,38,109,38,109, 189,38,109,38,109);
                strip(22,102,141,63,102, 62,97,141,58,102, 102,104,141,65,102);
            }
            case WIZARD, GARDENER, KNIGHT, GUARD, PRIEST -> card(patrol);
            case SHROOM_WARRIOR -> {
                // Keep the entire blade in front of the cap and bring the shield across the stem.
                strip(57,42,137,19,114, 88,40,120,18,98, 102,43,105,19,80, 119,56,106,33,82,
                        138,52,134,29,101, 144,31,137,16,115, 163,31,125,23,110, 190,25,132,25,132, 221,0,182,0,182);
                strip(0,0,45,0,45, 99,0,41,0,41, 114,0,42,0,42, 139,0,63,0,54);
                strip(85,109,143,69,103, 101,103,182,62,141, 130,112,182,69,139, 162,138,182,95,139);
            }
            case SHROOM_MAGE -> {
                // The gem, shaft, flash and grip of the staff stay in one straight line.
                strip(48,57,139,32,114, 73,47,126,30,106, 87,46,109,31,92, 117,48,114,37,99,
                        140,35,135,31,121, 177,38,133,38,133, 209,38,172,38,172);
                strip(0,0,81,0,81, 49,0,81,0,81, 69,0,43,0,43, 107,0,43,0,43,
                        121,0,63,0,59, 129,0,38,0,38, 209,0,38,0,38);
                strip(71,117,166,81,130, 89,110,171,71,132, 113,119,172,75,128,
                        126,123,172,80,129, 133,141,172,98,129);
            }
            case SKULL -> {
                // The skull already looks right. Turn its jaw out from under the tallest cap.
                strip(0,0,148,5,138, 50,0,148,5,138, 100,0,148,7,141,
                        143,0,148,4,148, 166,0,148,7,148, 180,0,122,16,138, 199,0,114,24,138);
                mirror();
            }
            case SAHUAGIN -> {
                // Hunched under the high shoulder; the near hand hangs clear of the belly.
                strip(27,18,43,12,30, 70,16,40,9,27, 119,10,45,4,33, 160,7,42,2,34);
                strip(3,27,98,3,64, 30,29,99,6,63, 50,35,93,12,65, 81,30,95,14,72,
                        116,31,80,24,65, 132,34,68,28,55, 152,38,64,31,57, 162,12,60,11,57, 179,5,60,5,60);
                strip(97,100,121,79,100, 135,95,121,80,106, 155,95,120,86,111, 165,93,120,91,118, 179,93,120,93,120);
                strip(17,70,102,44,76, 43,75,107,47,79, 75,85,115,53,83, 106,79,118,52,91,
                        133,69,121,50,102, 149,72,103,53,84, 165,74,94,55,75);
            }
            case BANDIT -> {
                strip(37,0,64,0,58, 65,0,83,0,66, 104,0,78,0,62);
                strip(3,81,160,33,101, 25,69,156,26,101, 53,38,154,30,127, 77,72,157,46,120,
                        97,80,150,59,125, 124,57,166,48,150, 160,37,175,40,170, 179,36,185,37,182,
                        206,30,201,30,201, 219,30,201,30,201);
                strip(15,124,170,75,121, 42,129,181,78,130, 55,135,191,80,136, 62,135,240,80,185,
                        83,151,240,84,173, 114,165,240,95,170);
            }
            case CLERIC -> {
                strip(0,0,50,0,50, 60,0,50,0,50, 90,0,58,0,49, 118,0,41,0,41, 209,0,41,0,41);
                strip(0,63,103,34,74, 47,65,101,36,72, 66,43,110,28,88, 96,47,105,34,86,
                        134,40,114,36,102, 157,41,119,41,110, 178,41,117,41,117, 209,41,117,41,117);
                strip(50,91,130,61,100, 76,99,168,65,134, 117,110,168,69,127,
                        142,119,168,94,143, 176,113,168,97,152);
            }
            case PAWN -> {
                strip(26,0,45,0,29, 68,0,48,0,32, 81,0,49,0,36, 124,0,47,0,33, 198,0,52,0,39);
                strip(1,43,92,17,58, 22,27,86,15,56, 46,11,90,8,62, 68,3,91,2,65, 72,46,91,25,66,
                        101,44,98,29,77, 137,45,109,37,96, 169,51,104,47,100, 199,50,108,50,108);
                strip(21,83,106,47,70, 45,88,123,49,84, 62,89,140,46,97, 69,91,140,43,92, 89,98,135,43,80,
                        113,114,141,46,73, 153,108,144,29,65, 197,107,144,28,65);
            }
            case BISHOP -> {
                // Fan the near wing out behind the eye, preserving the hanging split mantle.
                strip(0,0,84,1,39, 57,0,84,3,44, 80,0,84,15,58,
                        102,0,84,2,80, 119,0,84,0,84, 219,0,84,0,84);
                strip(0,84,137,39,102, 57,84,137,44,107, 80,84,137,58,111,
                        102,84,137,80,133, 119,84,137,84,137, 219,84,137,84,137);
            }
        }
    }

    // The source is his right profile. Join the visible eye, high collar, wing and mantle
    // to their reflections for the front, then put the raised sleeve and staff back on top.
    private void magus() {
        strip(0,0,68,0,57, 48,0,68,0,57, 86,0,68,0,56, 117,0,68,0,57);
        strip(0,70,94,55,77, 12,70,96,56,77, 40,68,95,55,77, 54,51,94,38,77,
                64,42,93,31,77, 74,37,91,28,77, 85,34,89,26,77, 111,34,96,26,77,
                150,30,96,22,77, 184,30,92,24,77, 263,21,92,19,77, 295,33,91,19,77, 299,33,91,19,77);
        for (int row = 0; row < view.length; row += width) {
            for (int x = 0; x < 77; x++) view[row + 153 - x] = view[row + x];
        }
        // Continue the dark folds up under the raised sleeve instead of duplicating the hand.
        for (int y = 158; y < 217; y++) {
            double weight = Math.clamp(Math.min(y - 158, 217 - y) / 10., 0, 1);
            for (int x = 31; x < 62; x++) {
                int fold = view[(215 + (y - 158) / 2) * width + x];
                int dst = y * width + 153 - x;
                if (fold >>> 24 > 240) view[dst] = PatrolBack.blend(view[dst], fold, weight);
            }
        }
        strip(31,119,169,119,169, 114,122,169,122,169, 129,104,169,104,169,
                147,105,169,105,169, 170,108,169,108,169, 176,130,169,130,169, 299,145,169,145,169);
    }

    private void mirror() {
        for (int row = 0; row < view.length; row += width) {
            for (int x = 0; x < width / 2; x++) {
                int left = row + x, right = row + width - 1 - x;
                int tmp = view[left];
                view[left] = view[right];
                view[right] = tmp;
            }
        }
    }

    private void card(BattlePatrol patrol) {
        // The suits share a stance, but the shield overlaps the sash and the other tools
        // continue below the wrist. Move those as rigid pieces, clear of the trailing boot.
        strip(31,15,55,2,35, 59,16,53,1,31, 83,16,51,2,34, 152,15,49,1,35);
        strip(2,29,87,6,55, 22,27,87,4,55, 48,29,94,10,64, 62,48,105,24,73,
                80,51,117,30,89, 92,50,125,35,97, 103,50,105,39,88,
                125,55,99,47,88, 148,54,98,50,94, 167,54,98,54,98, 199,54,99,54,99);
        strip(20,83,115,47,79, 47,90,118,54,82, 63,102,122,66,86, 74,113,134,77,98, 83,120,139,84,103);
        if (patrol == BattlePatrol.GUARD) {
            strip(48,96,159,44,107, 86,93,159,41,107, 121,102,159,50,107);
        } else {
            strip(0,112,159,76,123, 66,117,159,81,123, 78,119,159,83,123,
                    94,124,159,88,123, 150,104,159,68,123, 199,102,159,66,123);
        }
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
                    float u = from + (x + .5F - left) * (to - from) / (right - left);
                    int pixel = smooth ? sample(y * width, u - .5F) : front[y * width + (int) u];
                    int p = y * width + x;
                    if ((pixel >>> 24) > 127 || (view[p] >>> 24) == 0) view[p] = pixel;
                }
            }
        }
    }

    // Resample narrow diagonals (blades, limbs, sash) in premultiplied alpha so that
    // invisible black or white texels cannot outline the compressed profile.
    private int sample(int row, float x) {
        x = Math.clamp(x, 0, width - 1);
        int i = (int) x;
        int a = front[row + i];
        if (x == i) return a;
        int b = front[row + i + 1];
        float wa = (a >>> 24) * (1 - (x - i)), wb = (b >>> 24) * (x - i);
        int alpha = Math.round(wa + wb);
        if (alpha == 0) return 0;
        int colour = PatrolBack.blend(a, b, wb / (wa + wb));
        return alpha << 24 | (colour & 0xFFFFFF);
    }

    private static float at(int[] values, int i, float t) {
        return values[i - 5] + (values[i] - values[i - 5]) * t;
    }
}
