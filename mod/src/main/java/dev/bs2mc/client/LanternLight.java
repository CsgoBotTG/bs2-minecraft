package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.joml.Vector3f;

/** Static light field in map coordinates. Sample shared corners once, including across chunk boundaries. */
final class LanternLight {
    record Lamp(float x, float y, float z) {}
    interface Solid {
        boolean at(int x, int y, int z);
    }

    private final int width, length;
    private final byte[] shade;
    private final byte[][] light;
    private final int bottom;
    final List<Lamp> lamps;

    static boolean supports(int id) {
        return CityBackdrop.city(id) || switch (id) {
            case 9, 24, 154, 155, 156, 157, 158, 159, 160 -> true;
            default -> false;
        };
    }

    static LanternLight create(VoxMap map) {
        if (!Bs2ClientConfig.LANTERNS.get() || !supports(map.mapId)) return null;
        return new LanternLight(map.sx, map.sz, map.y0, map.sy, map.free, map::isSolid);
    }

    LanternLight(int sx, int sz, int y0, int sy, List<VoxMap.Free> props, Solid solid) {
        width = sx + 1;
        length = sz + 1;
        bottom = y0;
        lamps = sources(props);
        light = new byte[sy + 1][];
        for (var lamp : lamps) illuminate(lamp, solid);
        shade = new byte[width * length];
        for (int z = 0; z < length; z++) for (int x = 0; x < width; x++) {
            // Skylight at street level. A soft, slanting edge from the upper left and
            // a shorter, isotropic contact shadow where a façade meets the pavement.
            int contact = 0;
            for (int dx = -1; dx <= 0; dx++) for (int dz = -1; dz <= 0; dz++)
                if (solid.at(x+dx, 0, z+dz)) contact++;
            int penumbra = 0;
            for (int ray = -1; ray <= 1; ray++) {
                for (int i = 1; i <= 8; i++) {
                    if (solid.at(x-i, i, z-1+(i*(2+ray))/4)) {
                        penumbra += 10-i;
                        break;
                    }
                }
            }
            shade[z*width+x] = (byte)(Math.min(2,contact)*25 + penumbra*2);
        }
    }

    static List<Lamp> sources(List<VoxMap.Free> props) {
        // Several luminous window panes make one lantern. Do not count the metal
        // housing, stained glass walls or long illuminated strips as point sources.
        var groups = new ArrayList<Lamp>();
        var count = new ArrayList<Integer>();
        for (var q : props) {
            if (!q.lit() || q.bothSides() || Math.abs(q.normal()[1]) > .1F) continue;
            float[] p = q.pos();
            float dx = p[6]-p[0], dy = p[7]-p[1], dz = p[8]-p[2];
            if (dx*dx + dz*dz > 1.6F || Math.abs(dy) > 1.65F) continue;
            float x=q.x()+p[0]+dx*.5F, y=q.y()+p[1]+dy*.5F, z=q.z()+p[2]+dz*.5F;
            int k = 0;
            for (; k < groups.size(); k++) {
                Lamp a = groups.get(k);
                if (square(x-a.x)+square(y-a.y)+square(z-a.z) > .49F) continue;
                int n = count.get(k)+1;
                groups.set(k, new Lamp(a.x+(x-a.x)/n, a.y+(y-a.y)/n, a.z+(z-a.z)/n));
                count.set(k,n);
                break;
            }
            if (k == groups.size()) {
                groups.add(new Lamp(x,y,z));
                count.add(1);
            }
        }
        return List.copyOf(groups);
    }

    private static float square(float v) { return v*v; }

    private void illuminate(Lamp lamp, Solid solid) {
        int radius = 10, vertical = 16;
        for (int y = Math.max(bottom,(int)lamp.y-vertical); y < Math.min(bottom+light.length, lamp.y+vertical); y++) {
            for (int z = Math.max(0,(int)lamp.z-radius); z < Math.min(length, lamp.z+radius); z++) {
                for (int x = Math.max(0,(int)lamp.x-radius); x < Math.min(width, lamp.x+radius); x++) {
                    float dx = x-lamp.x, dy = y-lamp.y, dz = z-lamp.z;
                    float dist = square(dx)+square(dz)+square(dy*.65F);
                    if (dist >= 100) continue;
                    int strength = Math.round(255 * square(1-dist/100));
                    if (strength == 0) continue;
                    byte[] row = light[y-bottom];
                    int key = z*width+x;
                    if (row != null && strength <= (row[key]&255)) continue;
                    if (blocked(lamp,dx,dy,dz,solid)) continue;
                    if (row == null) row = light[y-bottom] = new byte[width*length];
                    row[key] = (byte)strength;
                }
            }
        }
    }

    private static boolean blocked(Lamp l, float dx, float dy, float dz, Solid solid) {
        int steps = (int)Math.ceil(Math.max(Math.abs(dy),Math.max(Math.abs(dx),Math.abs(dz)))*2);
        for (int i = 1; i < steps; i++) {
            float t = (float)i / steps;
            if (solid.at((int)Math.floor(l.x+dx*t),(int)Math.floor(l.y+dy*t),(int)Math.floor(l.z+dz*t)))
                return true;
        }
        return false;
    }

    int light(int x, int y, int z) {
        if (x<0 || z<0 || x>=width || z>=length || y<bottom || y-bottom>=light.length) return 0;
        byte[] row = light[y-bottom];
        return row == null ? 0 : row[z*width+x]&255;
    }

    int colour(int x, int y, int z, int base) {
        if (x<0 || z<0 || x>=width || z>=length) return base;
        float warmth = light(x,y,z)/255F;
        float floor = Math.max(0, 1-Math.abs(y)*.20F);
        float occlusion = floor * (shade[z*width+x]&255)/255F;
        float cool = (1-occlusion) * (1-warmth);
        int r = Math.round((base>>16&255)*(.74F-.14F*floor)*cool + 255*warmth);
        int g = Math.round((base>>8&255)*(.80F-.13F*floor)*cool + 202*warmth);
        int b = Math.round((base&255)*(.95F-.10F*floor)*cool + 132*warmth);
        return 0xFF000000 | r<<16 | g<<8 | b;
    }

    BakedColors surface(int x, int y, int z, Vector3f[] vs, BakedColors original) {
        return BakedColors.of(vertex(x,y,z,vs[0],original.color(0)), vertex(x,y,z,vs[1],original.color(1)),
                vertex(x,y,z,vs[2],original.color(2)), vertex(x,y,z,vs[3],original.color(3)));
    }

    private int vertex(int x, int y, int z, Vector3f v, int base) {
        return colour(x+Math.round(v.x),y+Math.round(v.y),z+Math.round(v.z),base);
    }
}
