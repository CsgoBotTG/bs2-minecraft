package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;

/** One sample per shared block corner, baked when a map is loaded. Heights are those of
 * the actual masonry, including the hedges and cliffs that have no walkable top. */
final class Daylight {
    private static final int AIR = Short.MIN_VALUE;
    private final int[] samples;
    private final int[] colours = new int[256];

    // Snowfields and castle streets still receive skylight without an animated cloud deck.
    static boolean supports(int mapId, Region region) {
        if (region == null || LanternLight.supports(mapId)) return false;
        return switch (region) {
            case GARDEN, SNOW, RIDGES, CASTLETOWN -> true;
            default -> SkyWeather.at(region) != null;
        };
    }

    static Daylight create(VoxMap map, Region region, int tint) {
        if (!supports(map.mapId,region)) return null;
        // The invisible river barriers keep the original collision but must not shade the boats.
        boolean[] deck = map.mapId==31 || map.mapId==108 ? new boolean[map.sx*map.sz] : null;
        if (deck != null) for (var face : map.faces)
            if (face.dir()==1 && face.x()>=0 && face.z()>=0 && face.x()<map.sx && face.z()<map.sz)
                deck[face.x()+face.z()*map.sx] = true;
        return new Daylight(region, tint, map.sx, map.sz, (x,z) -> {
            if (deck != null && !deck[x+z*map.sx] && map.top(x/2,z/2)==VoxMap.NO_TOP) return AIR;
            short[] runs = map.runs(x,z);
            return runs.length == 0 ? AIR : runs[runs.length-1];
        });
    }

    interface Height {
        int at(int x, int z);
    }

    Daylight(Region region, int tint, int width, int length, Height height) {
        int shade = switch (region) {
            case TEARS, ROSES -> 0x805270;
            case KILN, SMOKE -> 0x834454;
            case NAMELESS, RIVER, HARBOUR -> 0x446678;
            case SPORES -> 0x735897;
            case GARDEN, SNOW, RIDGES, CASTLETOWN -> 0x8399BC; // reflected light from snow
            default -> 0x59628b;
        };
        for (int i=0; i<256; i++) colours[i] = LightMath.mix(tint,shade,i/255F);
        samples = new int[(width+1)*(length+1)];
        // Padded height field. Three neighbouring rays soften the edges of the shadows.
        int stride = width+22;
        short[] field = new short[stride*(length+22)];
        java.util.Arrays.fill(field,(short)AIR);
        for (int z=0; z<length; z++) for (int x=0; x<width; x++)
            field[(z+11)*stride+x+11] = (short)height.at(x,z);
        boolean south = region == Region.CHURCHYARD;
        int direction = (south ? stride : -stride);
        for (int z=0; z<=length; z++) for (int x=0; x<=width; x++) {
            int k = (z+11)*stride+x+11;
            int a=field[k-1-stride], b=field[k-stride], c=field[k-1], d=field[k];
            int y = Math.min(low(a,b),low(c,d));
            if (y == Integer.MAX_VALUE) continue;
            // Keep stairs bright. Occlude the angle where the floor meets a tall wall.
            int contact = (a>y+1?1:0)+(b>y+1?1:0)+(c>y+1?1:0)+(d>y+1?1:0);
            int start = south ? k : k-stride;
            int shadeAtFloor = 67*contact + ray(field,start,direction,y)/2
                    + (ray(field,start-1,direction,y)+ray(field,start+1,direction,y))/4;
            samples[z*(width+1)+x] = y<<8 | Math.min(244,shadeAtFloor);
        }
    }

    private static int low(int a, int b) {
        return Math.min(a == AIR ? Integer.MAX_VALUE : a, b == AIR ? Integer.MAX_VALUE : b);
    }

    // Low oblique light across the path. Long shadows lose contrast in the distance.
    private static int ray(short[] field, int start, int direction, int y) {
        if (field[start] > y+1 || field[start+direction+1] > y+1) return 127;
        if (field[start+2*direction+1] > y+2 || field[start+3*direction+2] > y+2) return 109;
        if (field[start+4*direction+2] > y+3 || field[start+5*direction+3] > y+4) return 87;
        if (field[start+7*direction+4] > y+5 || field[start+9*direction+5] > y+7) return 56;
        return 0;
    }

    int colour(int index, int y) {
        int sample = samples[index];
        int distance = Math.abs(y-(sample>>8));
        return distance >= 5 ? colours[0] : colours[(sample&255)*(5-distance)/5];
    }
}
