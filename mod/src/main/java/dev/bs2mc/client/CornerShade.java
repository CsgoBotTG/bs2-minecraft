package dev.bs2mc.client;

import net.neoforged.neoforge.client.model.quad.BakedColors;

/** A face's eight neighbours in the air layer in front of it, in texture order.
 * The four corners share the edge probes. No extra meshes or frame-time sampling. */
final class CornerShade {
    private final int[] dx = new int[8], dy = new int[8], dz = new int[8];

    // Preserve the authored opening, dream sequences and expansion palettes.
    static boolean applies(int id) {
        return switch (id) {
            case 7, 10, 11, 13, 14, 15, 28, 49, 97, 98, 99, 110, 112, 113, 114, 117, 118, 119, 120,
                    121, 122, 123, 124, 125, 139, 140, 141, 178, 179 -> false;
            case 200, 201, 260, 274, 275, 276, 277, 279, 311 -> true;
            default -> id >= 1 && id <= 184;
        };
    }

    CornerShade(float[][] corners) {
        for (int i=0; i<4; i++) {
            float[] a = corners[i], b = corners[(i+1)%4];
            for (int j=0; j<3; j++) {
                int[] offsets = j==0 ? dx : j==1 ? dy : dz;
                offsets[2*i] = (int)(2*a[j]-1);
                offsets[2*i+1] = (int)(a[j]+b[j]-1);
            }
        }
    }

    // Each byte counts solid neighbours touching this vertex. Adjacent
    // coplanar faces share the same count even at a diagonal obstruction.
    int mask(LightMath.Solid solid, int x, int y, int z) {
        int result = 0;
        for (int i=0; i<8; i++) {
            if (!solid.at(x+dx[i],y+dy[i],z+dz[i])) continue;
            result += 1 << (8*(i/2));
            if ((i&1)!=0) result += 1 << (8*((i/2+1)&3));
        }
        return result;
    }

    static BakedColors shade(BakedColors base, int mask) {
        if (mask==0) return base;
        return BakedColors.of(dim(base.color(0),mask&255),dim(base.color(1),mask>>>8&255),
                dim(base.color(2),mask>>>16&255),dim(base.color(3),mask>>>24));
    }

    static int dim(int rgb, int count) {
        if (count==0) return rgb;
        // A cool, soft falloff. Keep the darkest recess at two thirds
        // brightness so that doors in already dim rooms remain legible.
        int gain = 256-29*count;
        int r = ((rgb>>16&255)*gain+128)>>8;
        int g = ((rgb>>8&255)*(gain+2*count)+128)>>8;
        int b = ((rgb&255)*(gain+6*count)+128)>>8;
        return (rgb&0xff000000) | r<<16 | g<<8 | b;
    }
}
