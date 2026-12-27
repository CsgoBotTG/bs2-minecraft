package dev.bs2mc.client;

/** Movable figures sample the same field as the masonry, with some fill light for legible faces. */
final class SpriteLighting {
    private SpriteLighting() {}

    static int tint(double worldX, double worldY, double worldZ, boolean face) {
        var map = ClientMaps.at((int)Math.floor(worldX), (int)Math.floor(worldZ));
        if (map == null || !map.vox()) return -1;
        var loaded = ClientVox.loaded(map.mapId());
        if (loaded == null) return -1;
        float x = (float)(worldX-map.ox()), y = (float)(worldY-map.oy()), z = (float)(worldZ-map.oz());
        if (loaded.ward != null) return tint(loaded.ward,x,z,face);
        if (loaded.regionLight != null && loaded.regionLight.lightsFigures())
            return tint(loaded.regionLight,x,y,z,face);
        return loaded.lanterns == null ? -1 : tint(loaded.lanterns,x,y,z,face);
    }

    static int tint(WardLight field, float x, float z, boolean face) {
        int i = (int)Math.floor(x), k = (int)Math.floor(z);
        int a = LightMath.mix(field.colour(i,k),field.colour(i+1,k),x-i);
        int b = LightMath.mix(field.colour(i,k+1),field.colour(i+1,k+1),x-i);
        return LightMath.mix(LightMath.mix(a,b,z-k),-1,face ? .54F : .23F);
    }

    static int tint(RegionLight field, float x, float y, float z, boolean face) {
        int i = (int)Math.floor(x), j = Math.round(y), k = (int)Math.floor(z);
        int a = LightMath.mix(field.colour(i,j,k),field.colour(i+1,j,k),x-i);
        int b = LightMath.mix(field.colour(i,j,k+1),field.colour(i+1,j,k+1),x-i);
        return LightMath.mix(LightMath.mix(a,b,z-k),-1,face ? .54F : .23F);
    }

    static int tint(LanternLight field, float x, float y, float z, boolean face) {
        int i = (int)Math.floor(x), j = (int)Math.floor(y), k = (int)Math.floor(z);
        float r=0, g=0, b=0;
        for (int dx=0; dx<=1; dx++) for (int dy=0; dy<=1; dy++) for (int dz=0; dz<=1; dz++) {
            float weight = (1-Math.abs(x-(i+dx)))*(1-Math.abs(y-(j+dy)))*(1-Math.abs(z-(k+dz)));
            if (weight==0) continue;
            int rgb = field.colour(i+dx,j+dy,k+dz,-1);
            r += (rgb>>16&255)*weight;
            g += (rgb>>8&255)*weight;
            b += (rgb&255)*weight;
        }
        float fill = face ? .54F : .23F;
        return 0xFF000000 | channel(r,fill)<<16 | channel(g,fill)<<8 | channel(b,fill);
    }

    private static int channel(float c, float fill) {
        return Math.round(c+(255-c)*fill);
    }
}
