package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.joml.Vector3f;

/** Cool pools of light around the ward fittings, baked into the local mesh only. */
final class WardLight {
    private static final int RADIUS = 10;
    private final int width, length;
    private final float[] light;

    static WardLight create(VoxMap map) {
        if (map.mapId < 66 || map.mapId > 69 || !Bs2ClientConfig.WARD_LIGHT.get()
                || map.free.stream().noneMatch(VoxMap.Free::diffuser)) return null;
        return new WardLight(map.sx, map.sz, map.free, map::isSolid);
    }

    interface Solid {
        boolean at(int x, int y, int z);
    }

    WardLight(int width, int length, Iterable<VoxMap.Free> props, Solid solid) {
        this.width = width;
        this.length = length;
        light = new float[(width+1)*(length+1)];
        for (var q : props) {
            if (!q.diffuser()) continue;
            var p = q.pos();
            int x = q.x() + Math.round((p[0]+p[6])*0.5F);
            int z = q.z() + Math.round((p[2]+p[8])*0.5F);
            // Trace at head height. A partition casts a shadow into the next corridor.
            int y = q.y()-3;
            for (int j = Math.max(0,z-RADIUS); j <= Math.min(length,z+RADIUS); j++) {
                for (int i = Math.max(0,x-RADIUS); i <= Math.min(width,x+RADIUS); i++) {
                    int dx = i-x, dz = j-z;
                    float falloff = 1 - (float)(dx*dx + dz*dz) / (RADIUS*RADIUS);
                    int k = j*(width+1)+i;
                    if (falloff <= 0 || falloff*falloff <= light[k]) continue;
                    int steps = 2*Math.max(Math.abs(dx),Math.abs(dz));
                    boolean blocked = false;
                    for (int n=1; n<steps; n++) {
                        if (solid.at(x + Math.floorDiv(dx*n,steps), y, z + Math.floorDiv(dz*n,steps))) {
                            blocked = true;
                            break;
                        }
                    }
                    if (!blocked) light[k] = falloff*falloff;
                }
            }
        }
    }

    int colour(int x, int z) {
        if (x<0 || z<0 || x>width || z>length) return 0xFFFFFFFF;
        float value = light[z*(width+1)+x];
        return 0xFF000000 | (121 + Math.round(108*value)) << 16
                | (134 + Math.round(113*value)) << 8 | (149 + Math.round(106*value));
    }

    private int vertex(int x, int z, Vector3f v) {
        return colour(x + Math.round(v.x), z + Math.round(v.z));
    }

    BakedColors surface(int x, int z, Vector3f[] vs, boolean reverse) {
        int a = vertex(x,z,vs[0]), b = vertex(x,z,vs[1]), c = vertex(x,z,vs[2]), d = vertex(x,z,vs[3]);
        return reverse ? BakedColors.of(d,c,b,a) : BakedColors.of(a,b,c,d);
    }
}
