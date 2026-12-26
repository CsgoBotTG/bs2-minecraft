package dev.bs2mc.client;

import dev.bs2mc.client.BattlePatrolGait.Legs;
import java.util.function.IntBinaryOperator;

/** Guides for the detailed battle paintings on routes 10–14. All coordinates are in source pixels. */
enum BattlePatrol {
    HOLLOW(108, 250, 0x51EAFDC6, 0x940D3A42, 63, 52, 36, new Legs(138, 171, 42, 80, 16, 13, 0)),
    ROBBER(168, 220, 0x9D2B9597, 0x04760882, 85, 92, 52, new Legs(144, 178, 82, 96, 7, 10, 0)),
    MAGUS(169, 300, 0xDEDF6E8B, 0x890F6402, 77, 77, 67, null),
    TORCH(157, 191, 0xA7B360A0, 0x1D3E0979, 48, 64, 26, new Legs(103, 128, 36, 71, 15, 11, 0)),
    BOW(117, 204, 0x7019F38A, 0x2CC66A12, 63, 40, 22, new Legs(108, 136, 51, 74, 12, 10, 0)),
    MACE(141, 190, 0x18686A5A, 0x9F092762, 69, 92, 51, new Legs(100, 120, 55, 88, 14, 10, 0)),
    WIZARD(159, 200, 0xB5A936F8, 0xF5E4CB72, 77, 75, 45, cardLegs()),
    GARDENER(159, 200, 0x9D5F42C7, 0x76F5152B, 77, 75, 45, cardLegs()),
    KNIGHT(159, 200, 0x755FB772, 0xE807A820, 77, 75, 45, cardLegs()),
    GUARD(159, 200, 0x97D41C16, 0x8F9C4E3F, 77, 75, 45, cardLegs()),
    PRIEST(159, 200, 0x28519B26, 0x4C8011A2, 77, 75, 45, cardLegs()),
    SHROOM_WARRIOR(182, 222, 0x92534D29, 0x19113C55, 76, 91, 61, null),
    SHROOM_MAGE(172, 210, 0x16FE9510, 0xD4F88F45, 80, 95, 70, null),
    SKULL(148, 200, 0x55011939, 0x7B20252C, 65, 78, 72, null),
    SAHUAGIN(128, 180, 0x0A11F0A2, 0x9BFE1D7A, 63, 58, 31, new Legs(140, 163, 34, 96, 7, 6, 0)),
    BANDIT(240, 220, 0x01C5653C, 0xA0B5F40D, 114, 119, 65, new Legs(166, 188, 64, 170, 15, 10, 0)),
    CLERIC(168, 210, 0xDED60908, 0xCAC7B5A5, 83, 83, 54, new Legs(177, 191, 70, 96, 9, 6, 42)),
    PAWN(144, 200, 0x5F0575D7, 0x7E12877A, 75, 67, 42, null),
    BISHOP(137, 220, 0x4776F5C4, 0x0E3F3833, 76, 76, 41, null);

    final int width, height, silhouette;
    final float pivot;
    final Legs legs;
    private final int colours, head, side;

    BattlePatrol(int width, int height, int silhouette, int colours, int anchor, int head, int side, Legs legs) {
        this.width = width;
        this.height = height;
        this.silhouette = silhouette;
        this.colours = colours;
        this.legs = legs;
        this.head = head - anchor;
        this.side = side - anchor;
        // A wide weapon (especially the torch) must not pull the feet sideways on a turn.
        this.pivot = (float) anchor / width;
    }

    private static Legs cardLegs() {
        return new Legs(145, 169, 73, 83, 5, 8, 0);
    }

    static BattlePatrol find(String name) {
        return switch (name) {
            case "17" -> HOLLOW;
            case "18" -> ROBBER;
            case "19" -> MAGUS;
            case "23" -> TORCH;
            case "24" -> BOW;
            case "25" -> MACE;
            case "ハート配下" -> WIZARD;
            case "ハート配下２" -> GARDENER;
            case "ハート配下３" -> KNIGHT;
            case "ハート配下４" -> GUARD;
            case "ハート配下５" -> PRIEST;
            case "37" -> SHROOM_WARRIOR;
            case "38" -> SHROOM_MAGE;
            case "43" -> SKULL;
            case "56" -> SAHUAGIN;
            case "57" -> BANDIT;
            case "58" -> CLERIC;
            case "赤ポーン" -> PAWN;
            case "赤ビショップ" -> BISHOP;
            default -> null;
        };
    }

    // The hollow and the magus are recoloured by the game before the views are generated.
    int hue() {
        return switch (this) {
            case HOLLOW -> 190;
            case MAGUS -> 340;
            default -> 0;
        };
    }

    boolean floats() {
        return switch (this) {
            case SKULL, PAWN, BISHOP -> true;
            default -> false;
        };
    }

    // Ease toward the adjacent view about the planted feet. An off-centre head can already
    // be aligned on one side of the turn (e.g. the hood behind the torch), but not the other.
    float turn(int dir, double yaw, double dx, double dz) {
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        double forward = cos * dz - sin * dx, right = -sin * dz - cos * dx;
        double a = Math.abs(forward), b = Math.abs(right);
        if (a == 0 || b == 0) return 0;
        double edge = Math.min(a, b) / Math.max(a, b);
        int delta = (forward < 0 ? -head : head) - (right > 0 ? -side : side);
        if (dir == 4 || dir == 6) delta = -delta;
        // Approach about a third of the head offset from each side of the 45-degree cut.
        return (float) Math.clamp(22 * edge * edge * delta / height, -4., 4.);
    }

    // Only at texture load. A repaint can retain the original mask. Ignore the RGB padding
    // added for linear filtering, but require every visible texel in the ARGB image to match.
    boolean matches(IntBinaryOperator pixel) {
        int signature = 1;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int argb = pixel.applyAsInt(x, y);
            signature = 31 * signature + (argb >>> 24 == 0 ? 0 : argb);
        }
        return signature == colours;
    }
}
