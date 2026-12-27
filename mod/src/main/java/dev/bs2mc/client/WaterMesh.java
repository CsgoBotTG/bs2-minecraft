package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

/** The visible skin only. Water never adds blocks, changes a height or claims a playable cell. */
final class WaterMesh {
    // Material numbers travel in the blue vertex channel to water_surface.fsh.
    static final int BEACH = 1, RIVER = 2, HARBOUR = 3, TEARS = 4, MARKET = 5, BANK = 6, TIDAL = 7;
    static final float LIFT = .025F;
    static final int HIDDEN = -2, DRY = -1;
    private static final int HORIZON = 128;

    record Patch(int x, int z, int endX, int endZ, float y, int nw, int sw, int se, int ne) {}

    static int material(int mapId) {
        return switch (mapId) {
            case 26 -> BEACH;
            case 201 -> TIDAL;
            case 9, 31, 32, 107, 108, 130, 146, 304 -> RIVER;
            case 109, 180 -> BANK;
            case 11, 13 -> HARBOUR;
            case 37, 64 -> TEARS;
            case 25, 86, 93 -> MARKET;
            default -> 0;
        };
    }

    static float height(VoxMap map) {
        return switch (material(map.mapId)) {
            case RIVER -> riverLevel(map.width,map.tops,
                    i -> map.runs(2*(i%map.width),2*(i/map.width)).length == 0);
            case HARBOUR -> -.35F; // below the alpha-cut planks on the wrecks
            default -> LIFT;
        };
    }

    // mapgen/heights.js lowers the parallax 0.45 tiles below the lowest
    // bank touching an open column. Ignore inland depressions and the tops
    // of raised balustrades, which occupy the edge cells on Tenniel Bridge.
    static float riverLevel(int w, int[] tops, IntPredicate open) {
        int bank = 0;
        for (int i=0; i<tops.length; i++) {
            if (tops[i] == VoxMap.NO_TOP || tops[i]+1 >= bank) continue;
            if (i%w > 0 && open.test(i-1) || i%w+1 < w && open.test(i+1)
                    || i >= w && open.test(i-w) || i+w < tops.length && open.test(i+w)) {
                bank = tops[i]+1;
            }
        }
        return bank-.9F;
    }

    private WaterMesh() {}

    static List<Patch> build(VoxMap m, float y, IntPredicate animated) {
        int kind = material(m.mapId);
        if (kind == 0) return List.of();
        var out = new ArrayList<Patch>();
        int[] art = new int[m.width * m.height];
        Arrays.fill(art, HIDDEN);
        // Atlas indices are local to the export. Match the exact layer of a known open
        // cell, never just "animated": the timber bridge on 109 is a composite A1 too.
        for (var face : m.faces) {
            if (face.dir() != 1 || (face.x() & 1) != 0 || (face.z() & 1) != 0
                    || face.x()<0 || face.z()<0 || face.x()>=m.sx || face.z()>=m.sz) continue;
            int i = face.x()/2 + face.z()/2*m.width;
            art[i] = DRY;
            if (kind == RIVER || face.layers().length != 1) continue;
            if (face.y() != -1 && !(m.mapId == 37 && face.y() == 9)) continue;
            int sprite = face.layers()[0].sprite();
            if (animated.test(sprite)) art[i] = sprite;
        }
        for (int layer = 0; layer <= (m.mapId == 37 ? 1 : 0); layer++) {
            int level = layer * 10;
            boolean[] wet = mask(m.mapId, m.width, art, m.tops, level);
            if (wet == null) return List.of(); // missing reference tile, retain the old horizon
            patches(out, m.width, m.height, y + level, kind, wet, m.free);
        }
        // Three walls of fog cannot close a sea viewed downwards. Continue it in
        // world space, using the same wave coordinates on either side of the join.
        if (kind == MARKET) {
            if (m.mapId != 93) flat(out,-HORIZON,m.sz,m.sx+HORIZON,m.sz+HORIZON,-1,HARBOUR);
        } else if (m.mapId == 32 || m.mapId == 304) {
            // The landing at the shop and the garden opens to the south only.
            flat(out,-HORIZON,m.sz,m.sx+HORIZON,m.sz+HORIZON,y,kind);
        } else {
            flat(out,-HORIZON,-HORIZON,0,m.sz+HORIZON,y,kind);
            flat(out,m.sx,-HORIZON,m.sx+HORIZON,m.sz+HORIZON,y,kind);
            flat(out,0,-HORIZON,m.sx,0,y,kind);
            flat(out,0,m.sz,m.sx,m.sz+HORIZON,y,kind);
        }
        return List.copyOf(out);
    }

    /** Reference cells on the original maps, including the fish in the market.
     * Alpha-cut holes in a deck are filled from below. A1 banks, pools and the
     * flooded market instead retain their own artwork and floor elevation. */
    static boolean[] mask(int id, int width, int[] art, int[] tops, int level) {
        int kind = material(id);
        int sample = switch (id) {
            case 109, 180 -> width*35;
            case 37 -> width*5+14;
            case 25 -> width*2+6;
            case 86 -> width*13+30;
            case 93 -> 4;
            default -> 0;
        };
        int water = sample < art.length ? art[sample] : DRY;
        if ((kind == BANK || kind == TEARS || kind == MARKET) && water < 0) return null;
        int fish = switch (id) {
            case 25 -> 24 + 2*width;
            case 86 -> 57 + 13*width;
            case 93 -> 19 + 5*width;
            default -> -1;
        };
        int wetFish = fish >= 0 && fish < art.length ? art[fish] : DRY;
        boolean[] wet = new boolean[art.length];
        for (int i=0; i<art.length; i++) {
            wet[i] = switch (kind) {
                case BEACH, TIDAL -> art[i] >= 0;
                // Invisible retaining walls over Water1 and Water2 are still solid.
                case RIVER -> art[i] == HIDDEN && tops[i] == VoxMap.NO_TOP;
                case HARBOUR -> art[i] == HIDDEN || id == 13 && water >= 0 && art[i] == water;
                case MARKET -> art[i] == water || wetFish >= 0 && art[i] == wetFish;
                case BANK, TEARS -> art[i] == water && tops[i] == level-1;
                default -> false;
            };
        }
        return wet;
    }

    private static void flat(List<Patch> out, int x, int z, int right, int bottom, float y, int kind) {
        int c = 0xFFFFFF00 | kind;
        out.add(new Patch(x,z,right,bottom,y,c,c,c,c));
    }

    // Distance from the shared corners of the shore, in cells. A chamfer pass in
    // both directions keeps the footprint linear and softens the grid diagonals.
    static int[] depth(int w, int h, boolean[] wet) {
        int stride = w+1;
        var d = new int[stride*(h+1)];
        Arrays.fill(d, 255);
        for (int z=0; z<h; z++) for (int x=0; x<w; x++) {
            int k = z*stride+x;
            if (!wet[z*w+x]) d[k] = d[k+1] = d[k+stride] = d[k+stride+1] = 0;
        }
        for (int step : new int[]{1,-1}) {
            for (int j=0; j<d.length; j++) {
                int k = step>0 ? j : d.length-1-j, x = k%stride, row = k-step*stride;
                if (x != (step>0 ? 0 : w)) d[k] = Math.min(d[k],d[k-step]+32);
                if (row < 0 || row >= d.length) continue;
                d[k] = Math.min(d[k],d[row]+32);
                if (x > 0) d[k] = Math.min(d[k],d[row-1]+45);
                if (x < w) d[k] = Math.min(d[k],d[row+1]+45);
            }
        }
        return d;
    }

    static void patches(List<Patch> out, int w, int h, float y, int kind, boolean[] wet, List<VoxMap.Free> props) {
        int stride = w+1;
        int[] field = depth(w,h,wet);
        for (int k=0; k<field.length; k++) field[k] = 0x00FF00 | field[k] << 16 | kind;
        // Darken the actual footprints of hulls, pilings and trees at the waterline.
        for (var prop : props) {
            var p = prop.pos();
            float base = prop.y() + Math.min(p[1],p[4]);
            if (Math.abs(base-y) > .42F || Math.abs(prop.normal()[1]) > .6F) continue;
            float cx = (prop.x() + (p[0]+p[6])*.5F)*.5F;
            float cz = (prop.z() + (p[2]+p[8])*.5F)*.5F;
            for (int v=Math.max(0,(int)cz-1); v<=Math.min(h,cz+2); v++)
                for (int u=Math.max(0,(int)cx-1); u<=Math.min(w,cx+2); u++) {
                    int light = (int)(62+66*((u-cx)*(u-cx)+(v-cz)*(v-cz)));
                    int k = v*stride+u;
                    if ((field[k]>>8 & 255) > light) field[k] = (field[k]&0xFF00FF) | light<<8;
                }
        }
        for (int z=0; z<h; z++) for (int x=0; x<w; x++) {
            // Parallax rivers and seas continue below the boards and through
            // holes in the transparent A1 deck. Draw that surface once.
            boolean under = kind == RIVER || kind == HARBOUR;
            if (!under && !wet[x+z*w]) continue;
            int i = x+z*stride, end = x+1;
            // Constant strips across open water take only one quad each.
            while (end<w && (under || wet[end+z*w])) {
                int j = end+z*stride;
                if (field[j]!=field[i] || field[j+stride]!=field[i+stride]
                        || field[j+1]!=field[i] || field[j+stride+1]!=field[i+stride]) break;
                end++;
            }
            int j = end+z*stride;
            out.add(new Patch(2*x,2*z,2*end,2*(z+1),y,field[i],field[i+stride],field[j+stride],field[j]));
            x = end-1;
        }
    }
}
