package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.joml.Vector3f;

/** Bake contact shadows into the local block mesh, leaving moving characters and story signals alone. */
final class RegionLight {
    private final int width, length;
    private final int[] shadow;
    private final int tint;
    private final boolean library;
    private final GreatHall hall;
    private final byte[] glow;
    private final Daylight daylight;

    private RegionLight(RoomCeiling room, VoxMap map) {
        this(room,map.sx,map.sz,RoomCeiling.lamps(map.width,map.height,(x,z) -> map.top(x,z)==-1),map::isSolid);
    }

    RegionLight(RoomCeiling room, int width, int length, Iterable<RoomCeiling.Lamp> lamps, Solid solid) {
        this.width = width;
        this.length = length;
        shadow = null;
        daylight = null;
        hall = null;
        library = false;
        tint = room.material().shade;
        glow = new byte[(width+1)*(length+1)];
        for (var lamp : lamps) {
            int radius = 8;
            for (int z=Math.max(0,lamp.z()-radius); z<=Math.min(length,lamp.z()+radius); z++) {
                for (int x=Math.max(0,lamp.x()-radius); x<=Math.min(width,lamp.x()+radius); x++) {
                    int dx=x-lamp.x(), dz=z-lamp.z(), key=z*(width+1)+x;
                    float weight = 1-(dx*dx+dz*dz)/(float)(radius*radius);
                    if (weight<=0) continue;
                    int value = Math.round(215*weight*weight);
                    if (value>(glow[key]&255) && !LightMath.blocked(lamp.x(),1,lamp.z(),dx,dz,solid))
                        glow[key] = (byte)value;
                }
            }
        }
    }

    // Light falls into the open aisles. Sample the same floor corners from both adjoining tiles.
    private RegionLight(VoxMap map) {
        width = map.sx;
        length = map.sz;
        shadow = null;
        daylight = null;
        hall = null;
        library = true;
        tint = 0xFF706392;
        glow = new byte[(width+1)*(length+1)];
        for (int z=0; z<=length; z++) for (int x=0; x<=width; x++) {
            int floor = z < 30 ? 4 : 0;
            int open = 0;
            for (int dz=-3; dz<3; dz++) for (int dx=-3; dx<3; dx++)
                if (!map.isSolid(x+dx, floor, z+dz)) open++;
            glow[z*(width+1)+x] = (byte)(open * 4);
        }
    }

    RegionLight(GreatHall hall) {
        this.hall = hall;
        width = hall.width*2;
        length = hall.length*2;
        glow = null;
        shadow = null;
        daylight = null;
        tint = -1;
        library = false;
    }

    static RegionLight create(VoxMap map) {
        var hall = GreatHall.at(map.mapId,map.width,map.height);
        if (hall != null) return Bs2ClientConfig.ROOMS.get() ? new RegionLight(hall) : null;
        if (map.mapId == 101 && map.width == 44 && map.height == 50)
            return Bs2ClientConfig.ROOMS.get() ? new RegionLight(map) : null;
        RoomCeiling room = RoomCeiling.at(map.mapId);
        if (room != null) return Bs2ClientConfig.ROOMS.get() ? new RegionLight(room,map) : null;
        Region region = Region.at(map.mapId);
        if (region == null || !Bs2ClientConfig.REGION_LIGHT.get()) return null;
        return new RegionLight(region, map.sx, map.sz, map.free, map::isSolid, map);
    }

    interface Solid extends LightMath.Solid {}

    RegionLight(Region region, int width, int length, Iterable<VoxMap.Free> props, Solid solid) {
        this(region,width,length,props,solid,null);
    }

    private RegionLight(Region region, int width, int length, Iterable<VoxMap.Free> props, Solid solid, VoxMap map) {
        this.width = width;
        this.length = length;
        glow = null;
        shadow = new int[(width+1)*(length+1)];
        hall = null;
        library = false;
        tint = switch (region) {
            case SPORES -> 0xFFE2D9FD;
            case TEARS, ROSES -> 0xFFFFDADD;
            case NAMELESS -> 0xFFC0DCD5;
            case KILN, SMOKE -> 0xFFFFD3AF;
            case CHURCHYARD, COLLEGE -> 0xFFCED3EC;
            case TEA -> 0xFFFFF3FB;
            case RIVER, HARBOUR -> 0xFFB4CCDA;
            case SHORE -> 0xFFDBE8FA;
            case CASTLETOWN, GARDEN, SNOW, RIDGES -> 0xFFDCE6FF;
            case OYSTERS -> 0xFFB7DDCF;
            case ABYSS -> 0xFF87BFF0;
            case CLOCK, TOWERS, CLIFF -> 0xFFE3D8FF;
        };
        daylight = map == null ? null : Daylight.create(map,region,tint);
        for (var prop : props) {
            if (!prop.bothSides() || prop.lit() || Math.abs(prop.normal()[1]) > .12F) continue;
            var p = prop.pos();
            float x = prop.x()+(p[0]+p[6])*.5F, z = prop.z()+(p[2]+p[8])*.5F;
            float base = prop.y()+Math.min(p[1],p[4]);
            int floor = Math.round(base);
            // Reject suspended signs, upper tiles of tall cutouts and the sides of walls.
            int ix = (int)Math.floor(x), iz = (int)Math.floor(z);
            // Upper pieces of a tree, mushroom or monument shade the ground away from
            // the trunk. Project each two-sided cutout once, with softer edges higher up.
            if (daylight != null) {
                int top = map.top(ix/2,iz/2);
                if (top != VoxMap.NO_TOP) {
                    int ground = top+1;
                    float h = prop.y()+(p[1]+p[7])*.5F-ground;
                    if (h>1.5F && h<=15) {
                        float dz = region==Region.CHURCHYARD ? -h : h;
                        contact(x-.58F*h,z+dz,ground,2.1F+.22F*h,.38F-.013F*h);
                    }
                }
            }
            if (!solid.at(ix,floor-1,iz) || solid.at(ix,floor,iz)) continue;
            contact(x,z,floor,2.4F,.40F);
            if (region == Region.SPORES || region == Region.NAMELESS || region == Region.SMOKE)
                contact(x-.8F,z+1.4F,floor,4.2F,.24F);
        }
    }

    private void contact(float cx, float cz, int y, float radius, float strength) {
        for (int z=Math.max(0,(int)(cz-radius)); z<=Math.min(length,cz+radius); z++) {
            for (int x=Math.max(0,(int)(cx-radius)); x<=Math.min(width,cx+radius); x++) {
                float amount = 1-((x-cx)*(x-cx)+(z-cz)*(z-cz))/(radius*radius);
                if (amount <= 0) continue;
                int value = Math.round(255*strength*amount*amount), key = z*(width+1)+x;
                // Two intersecting standees at the same point should cast a single shadow.
                if (value > (shadow[key]&255)) shadow[key] = y<<8 | value;
            }
        }
    }

    int colour(int x, int y, int z) {
        if (x<0 || z<0 || x>width || z>length) return tint;
        if (hall != null) return hall.light(x,y,z);
        if (glow != null) {
            int light = glow[z*(width+1)+x]&255;
            if (library && y == 0) {
                if (LibraryVault.onRunner(x, z)) return 0xFFD04D91;
                light = light*2/3;
            }
            int r=tint>>16&255, g=tint>>8&255, b=tint&255;
            return 0xFF000000 | (r+(255-r)*light/255)<<16 | (g+(255-g)*light/255)<<8 | (b+(255-b)*light/255);
        }
        int key = z*(width+1)+x;
        int base = daylight == null ? tint : daylight.colour(key,y);
        int cell = shadow[key];
        if ((cell>>8) != y || (cell&255)==0) return base;
        int light = 255-(cell&255);
        return 0xFF000000 | ((base>>16&255)*light/255)<<16 | ((base>>8&255)*light/255)<<8 | (base&255)*light/255;
    }

    boolean lightsFigures() {
        // The library floor has a painted runner, not a magenta light source.
        return lightsProps() || glow != null && !library;
    }

    boolean lightsProps() {
        return hall != null || daylight != null;
    }

    private int vertex(int x, int y, int z, Vector3f v) {
        return colour(x+Math.round(v.x),y+Math.round(v.y),z+Math.round(v.z));
    }

    BakedColors surface(int x, int y, int z, Vector3f[] vs) {
        return BakedColors.of(vertex(x,y,z,vs[0]),vertex(x,y,z,vs[1]),vertex(x,y,z,vs[2]),vertex(x,y,z,vs[3]));
    }
}
