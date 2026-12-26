package dev.bs2mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Visual roles only. IconSet ids are shared by all upgrades of an item. */
enum HeldPose {
    BLADE, DAGGER, POLE, FIST, BOW, GUN, SHIELD, CONSUMABLE;

    static HeldPose of(int icon, boolean main, boolean sword) {
        if (main && !sword) return CONSUMABLE;
        // Armors A65–68 and A75 occupy the shield slot but are firearms.
        if (!main) return switch (icon) {
            case 633, 634, 655, 706, 707 -> GUN;
            default -> SHIELD;
        };
        return switch (icon) {
            case 153, 706 -> GUN;
            case 407, 408 -> FIST;
            case 427, 428, 779 -> BOW;
            case 385, 679 -> DAGGER;
            case 155, 403, 413, 423, 630, 658, 764 -> POLE;
            default -> BLADE;
        };
    }

    boolean byHandle() {
        return this != FIST && this != SHIELD && this != CONSUMABLE;
    }

    /** Camera space. Negative Z points along the line of sight. The origin stays in the fist. */
    void first(PoseStack pose, int side, float swing, float guard, boolean hasShield, HeldIcon icon) {
        switch (this) {
            case SHIELD -> {
                pose.translate(side * .075F, .085F, -.083F);
                pose.mulPose(Axis.YP.rotationDegrees(side * (6 - 20 * guard)));
                pose.mulPose(Axis.XP.rotationDegrees(-10 + 9 * guard));
            }
            case CONSUMABLE -> {
                pose.translate(0, .145F, -.03F);
                pose.mulPose(Axis.YP.rotationDegrees(-side * 12));
            }
            case FIST -> {
                pose.translate(-side * .055F, .085F, -.035F);
                pose.mulPose(Axis.YP.rotationDegrees(-side * 33));
                pose.mulPose(Axis.XP.rotationDegrees(-33));
            }
            case GUN, BOW -> {
                pose.mulPose(Axis.XP.rotationDegrees(13 + 8 * swing));
                pose.mulPose(Axis.YP.rotationDegrees(-90 + side * (this == BOW ? 12 : 27)));
            }
            default -> {
                pose.mulPose(Axis.ZP.rotationDegrees(side * (10 + 33 * swing + guard * (hasShield ? 8 : 66))));
                pose.mulPose(Axis.XP.rotationDegrees(-14 - 49 * swing));
                pose.mulPose(Axis.YP.rotationDegrees(-side * 8));
            }
        }
        scale(pose, icon, true);
    }

    /** Arm space after ItemInHandLayer. Local Y points forward and Z up with the arm hanging.
     * ITEM raises an arm by 18 degrees, BLOCK by 54. Keep the shield upright in either pose. */
    void third(PoseStack pose, int side, boolean raised, HeldIcon icon) {
        switch (this) {
            case SHIELD -> {
                pose.translate(.11F * side, .10F, .08F);
                pose.mulPose(Axis.XP.rotationDegrees(raised ? 36 : 72));
                pose.mulPose(Axis.YP.rotationDegrees(-side * (raised ? 30 : 38)));
            }
            case CONSUMABLE -> {
                pose.translate(0, .08F, .11F);
                pose.mulPose(Axis.XP.rotationDegrees(72));
                pose.mulPose(Axis.YP.rotationDegrees(-side * 20));
            }
            case FIST -> {
                pose.translate(0, .11F, -.07F);
                pose.mulPose(Axis.XP.rotationDegrees(54));
            }
            case GUN, BOW -> {
                pose.mulPose(Axis.XP.rotationDegrees(raised ? 36 : 72));
                pose.mulPose(Axis.YP.rotationDegrees(-90 + side * 12));
            }
            default -> {
                pose.mulPose(Axis.XP.rotationDegrees(raised ? 10 : 42));
                pose.mulPose(Axis.YP.rotationDegrees(side * 40));
            }
        }
        scale(pose, icon, false);
    }

    private void scale(PoseStack pose, HeldIcon icon, boolean first) {
        float size = switch (this) {
            case SHIELD -> (first ? .41F : .76F) / icon.span();
            case CONSUMABLE -> (first ? .25F : .34F) / icon.span();
            case FIST -> (first ? .235F : .29F) / icon.span();
            case BOW -> first ? .017F : .032F;
            case GUN -> first ? .019F : .028F;
            case DAGGER -> first ? .016F : .026F;
            case POLE -> first ? .023F : .051F;
            case BLADE -> first ? .020F : .042F;
        };
        pose.scale(size, size, size);
    }
}
