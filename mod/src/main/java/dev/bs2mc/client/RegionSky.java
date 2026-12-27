package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A camera-centred panorama. The horizon is periodic, including the last pair of vertices. */
final class RegionSky {
    private static final float ROUND = 640;
    private static final int SEGMENTS = 80;
    private final Region palette;
    private final Random random;
    private final List<Panel> panels = new ArrayList<>();

    private RegionSky(Region region) {
        palette = region;
        random = new Random(region.name().hashCode());
    }

    static List<Panel> build(Region region) {
        return build(region, false);
    }

    static List<Panel> build(Region region, boolean skyDome) {
        var sky = new RegionSky(region);
        sky.paint(skyDome);
        return List.copyOf(sky.panels);
    }

    // The two exposed Winterbell crossings face open sea even with picture panoramas off.
    static List<Panel> basicOcean(int map, boolean panoramas) {
        return !panoramas && (map == 353 || map == 356) ? Ocean.PANELS : List.of();
    }

    private static final class Ocean {
        static final List<Panel> PANELS = build();

        private static List<Panel> build() {
            var out = new ArrayList<Panel>();
            int sky = 0xFF357CB5, water = 0xFF174568;
            Point top = new Point(0,100,0,sky), bottom = new Point(0,-100,0,water);
            for (int i=0; i<16; i++) {
                float l = ROUND*i/16, r = ROUND*(i+1)/16;
                Point a = at(l,100,100,sky), b = at(r,100,100,sky);
                Point c = at(l,-100,100,water), d = at(r,-100,100,water);
                out.add(new Panel(a,b,top,top));
                out.add(new Panel(at(l,0,100,0xFFA5D1EB),at(r,0,100,0xFFA5D1EB),b,a));
                out.add(new Panel(c,d,at(r,0,100,0xFF4A92B5),at(l,0,100,0xFF4A92B5)));
                out.add(new Panel(c,d,bottom,bottom));
            }
            return List.copyOf(out);
        }
    }

    private static Point at(float arc, float height, float radius, int colour) {
        double angle = 2*Math.PI*(arc%ROUND)/ROUND;
        return new Point((float)Math.sin(angle)*radius, height*radius/100, -(float)Math.cos(angle)*radius, colour);
    }

    private void band(float radius, float l, float r, float low, float high, float left, float right, int bottom, int top) {
        panels.add(new Panel(at(l,low,radius,bottom),at(r,high,radius,bottom),
                at(r,right,radius,top),at(l,left,radius,top)));
    }

    private void box(float radius, float x, float width, float y, float height, int tint) {
        band(radius,x,x+width,y,y,y+height,y+height,tint,tint);
    }

    private float slope(int i, int layer) {
        double a = 2*Math.PI*(i%SEGMENTS)/SEGMENTS;
        return (float)(Math.sin(a*4+layer)*3 + Math.sin(a*7+layer)*2 + Math.cos(a*17)*1.6);
    }

    private void paint(boolean skyDome) {
        var p = palette;
        boolean depths = p == Region.OYSTERS || p == Region.ABYSS;
        boolean mountains = p == Region.SNOW || p == Region.RIDGES;
        boolean sea = p == Region.SHORE || p == Region.HARBOUR || p == Region.RIVER || p == Region.TEARS;
        for (int i=0; i<SEGMENTS; i++) {
            float x = ROUND*i/SEGMENTS, end = ROUND*(i+1)/SEGMENTS;
            if (!skyDome) {
                band(100,x,end,-120,-120,0,0,p.zenith,p.near);
                band(100,x,end,0,0,8,8,p.rim,p.rim);
                band(100,x,end,8,8,45,45,p.rim,p.sky);
                band(100,x,end,45,45,112,112,p.sky,p.zenith);
                for (int sign : new int[]{-1,1}) {
                    int colour = p.zenith;
                    float y = sign<0 ? -120 : 112;
                    Point pole = new Point(0,y,0,colour);
                    panels.add(new Panel(at(x,y,100,colour),at(end,y,100,colour),pole,pole));
                }
            }
            float h = sea ? 2 : p == Region.RIDGES ? 27 : p == Region.CLIFF || mountains ? 22 : 12;
            float size = p == Region.CLIFF || mountains ? 3 : sea ? .65F : 1;
            if (p==Region.TOWERS) band(96,x,end,-95,-95,-1,-1,p.zenith,p.sky);
            band(96,x,end,-1,-1,h+size*slope(i,1),h+size*slope(i+1,1),p.sky,p.far);
            if (mountains) {
                float a = h+size*slope(i,1), b = h+size*slope(i+1,1);
                band(95,x,end,a-Math.max(0,(a-15)*.37F),b-Math.max(0,(b-15)*.37F),a,b,0xFF92A6BD,0xFFC6D1DD);
            }
            if (!sea) band(91,x,end,-2,-2,7+slope(i,0),7+slope(i+1,0),p.near,p.near);
        }
        if (depths) { submerged(); return; }
        if (!mountains && p != Region.KILN && p != Region.SMOKE && p != Region.HARBOUR && p != Region.SHORE) {
            for (int i=0; i<125; i++) {
                float extent = .12F + random.nextFloat()*.32F;
                // Keep the seed for the towers stable when toggling the sky.
                float x = random.nextFloat()*ROUND, y = 24+random.nextFloat()*75;
                if (!skyDome) box(98,x,extent,y,extent*1.12F,
                        i%9 == 0 ? 0xFFD8CCBF : 0xFF807C99);
            }
        }
        if (!skyDome && (p == Region.COLLEGE || p == Region.TOWERS || p == Region.CLIFF || p == Region.CHURCHYARD))
            disc(p == Region.CHURCHYARD ? 290 : 42, p == Region.CLIFF ? 40 : 29, p == Region.COLLEGE ? 10 : 6);
        if (p == Region.CLOCK) {
            for (int i=0; i<10; i++) {
                float x = 20+64*i, y = 16+random.nextInt(26);
                box(90,x-.5F,1,y,105-y,p.far);
                gear(x,y,10+random.nextInt(12));
            }
            return;
        }
        if (sea) sea();
        for (float x=0; x<ROUND; x+=6+random.nextInt(10)) {
            float h = 9+random.nextFloat()*15;
            switch (p) {
                case SPORES -> mushroom(x,h);
                case TEA -> {
                    // Tree line behind the orchard. The high tower and tea tree belong to the map.
                    tree(x,h*1.35F);
                    crown(x,h*1.35F,5+random.nextFloat()*4,p.near);
                    box(89,x+5.6F,.8F,1,h*.82F,p.near);
                    crown(x+6,h*.82F,4+random.nextFloat()*6,p.near);
                }
                case NAMELESS, RIVER, ROSES, CHURCHYARD, TEARS -> {
                    if (sea && random.nextBoolean()) continue;
                    pine(x,h, p == Region.ROSES || p == Region.CHURCHYARD ? 3 : 1);
                    pine(x+4,h*.72F,2);
                }
                case SMOKE -> tree(x,h);
                case GARDEN, SNOW -> {
                    pine(x,h,2);
                    pine(x+5,h*.6F,1.3F);
                }
                case TOWERS, COLLEGE -> tower(x,h);
                case CASTLETOWN -> {
                    tower(x,h);
                    tower(x+6,h*.68F);
                }
                case KILN -> {
                    band(89,x-3,x,0,0,1,h,p.near,p.near);
                    band(89,x,x+5,0,0,h,1,p.near,p.near);
                    box(88,x+1,.3F,1,h*.3F,0xFFBB4E1E);
                }
                case HARBOUR -> { if (random.nextInt(5)==0) ship(x,h*.6F); }
                default -> { }
            }
        }
    }

    private Point spoke(float x, float y, float radius, double angle, int colour) {
        return at(x+radius*(float)Math.cos(angle),y+radius*(float)Math.sin(angle),89,colour);
    }

    private void gear(float x, float y, float r) {
        int c = palette.near;
        for (int i=0; i<48; i++) {
            double a = Math.PI*i/24, b = Math.PI*(i+1)/24;
            float outer = i%3==0 ? r : r*.87F;
            float inner = i%8==0 ? 0 : r*.68F;
            panels.add(new Panel(spoke(x,y,inner,a,c),spoke(x,y,outer,a,c),
                    spoke(x,y,outer,b,c),spoke(x,y,inner,b,c)));
        }
        box(88,x-r*.15F,r*.3F,y-r*.15F,r*.3F,c);
    }

    private void submerged() {
        // Shafts taper as they descend. The ocean has no stars or terrestrial horizon.
        int top = palette == Region.ABYSS ? 0xFF22547F : 0xFF33625A;
        float fade = .78F;
        int glow = LightMath.mix(palette.sky, top, fade);
        for (float x=0; x<ROUND; x+=24+random.nextInt(20)) {
            float base = 12+random.nextFloat()*26;
            // Match the background bands at both ends, including the cap above the camera.
            int foot = LightMath.mix(palette.rim, palette.sky, (base-8)/37);
            float peak = base+(112-base)*fade;
            for (int i=0; i<2; i++) {
                float l=x+10*i, w=i==0 ? 4 : 1;
                float mid = l+10*fade;
                Point left = at(mid,peak,97,glow), right = at(mid+w*(2-fade),peak,97,glow);
                panels.add(new Panel(at(l,base,97,foot),at(l+w*2,base,97,foot),right,left));
                panels.add(new Panel(left,right,at(l+w+10,112,97,palette.zenith),at(l+10,112,97,palette.zenith)));
            }
            // Drowned stone columns and broken lintels.
            float h = 7+random.nextFloat()*18;
            box(89,x,4,-3,h,palette.near);
            box(89,x+13,4,-3,h*.75F,palette.near);
            box(89,x-1,6,h-4,2,palette.near);
            if (random.nextBoolean()) box(89,x+1,9,h-3,1,palette.near);
        }
        for (int i=0; i<180; i++) {
            float size = .15F+random.nextFloat()*.37F;
            box(88,random.nextFloat()*ROUND,size,random.nextFloat()*82-12,size,top+0x101212);
        }
    }

    private void disc(float x, float y, float r) {
        for (int row=-9; row<9; row++) {
            float w = r*(float)Math.sqrt(1-Math.pow((row+.5)/9,2));
            box(97,x-w,2*w,y+row*r/9,r/9, row < -4 ? 0xFFEACBB7 : 0xFFEEE1D1);
        }
    }

    private void mushroom(float x, float h) {
        float w = .36F*h;
        box(89,x-.07F*h,.14F*h,0,h,palette.near);
        band(89,x-w,x+w,h-2,h-2,h,h,palette.far,palette.near);
        band(89,x-w,x-w*.42F,h,h,h+.3F,h+w*.56F,palette.near,palette.near);
        box(89,x-w*.42F,w*.84F,h,w*.56F,palette.near);
        band(89,x+w*.42F,x+w,h,h,h+w*.56F,h+.3F,palette.near,palette.near);
    }

    private void pine(float x, float h, float w) {
        int c = palette.near;
        float bottom = palette == Region.TEARS || palette == Region.RIVER ? 0 : 2;
        boolean snow = palette == Region.SNOW || palette == Region.GARDEN;
        box(89,x-.35F,.7F,bottom,h*.8F,c);
        // Recesses between boughs keep neighbouring conifers distinct from the distant ridge.
        for (int j=0; j<4; j++) {
            float width = (5-j)*w*.45F, y = bottom+j*.185F*h;
            float peak = y+h*(j==3 ? .45F : .34F);
            band(89,x-width,x,y,y,y+.12F,peak,c,c);
            band(89,x,x+width,y,y,peak,y+.12F,c,c);
            if (snow && j>0) {
                int light = j==3 ? 0xFF8499AF : 0xFF667C92;
                float inset = width*.32F, edge = peak-(peak-y)*.32F;
                band(88,x-width,x-inset,y,edge-.75F,y+.1F,edge,light,light);
                band(88,x+inset,x+width,edge-.75F,y,edge,y+.1F,light,light);
            }
        }
    }

    private void crown(float x, float h, float radius, int colour) {
        for (int j=0; j<5; j++) {
            float left = (j-2.5F)*.4F, right = left+.4F;
            float a = radius*(float)Math.sqrt(Math.max(0,1-left*left));
            float b = radius*(float)Math.sqrt(Math.max(0,1-right*right));
            band(89,x+left*radius,x+right*radius,h-a,h-b,h+.73F*a,h+.73F*b,colour,colour);
        }
    }

    private void tree(float x, float h) {
        int c = palette.near;
        box(89,x-.5F,1,1,h,c);
        for (int j=0; j<4; j++) {
            float y = h*(.42F+j*.14F), end = x+(j%2==0?1:-1)*(2+random.nextFloat()*4);
            band(89,x,end,y,y+4,y+.85F,y+4.22F,c,c);
            box(89,end-.17F,.34F,y+4,random.nextFloat()*3,c);
        }
    }

    private void tower(float x, float h) {
        int c = palette.near;
        float w = 3+random.nextInt(6);
        box(89,x,w,0,h,c);
        box(89,x-.45F,w+.9F,h-1,1,c);
        band(89,x-.5F,x+w/2,h,h,h,h+w,c,c);
        band(89,x+w/2,x+w+.5F,h,h,h+w,h,c,c);
        if (random.nextBoolean()) {
            box(88,x+w*.33F,.48F,h-4,1.3F,0xFFAE816A);
            box(88,x+w*.62F,.48F,h-4,1.3F,0xFFAE816A);
        }
    }

    private void sea() {
        for (int i=0; i<SEGMENTS; i++) {
            float x = ROUND*i/SEGMENTS;
            band(92,x,x+ROUND/SEGMENTS,-32,-32,0,0,palette.near,palette.far);
        }
        for (int i=0; i<125; i++)
            box(90,random.nextFloat()*ROUND,1+random.nextFloat()*6,-.3F-random.nextFloat()*10,.16F,palette.sky);
    }

    private void ship(float x, float h) {
        int c = palette.near;
        box(89,x-5,10,0,1.4F,c);
        box(89,x-.25F,.5F,1,h,c);
        for (int j=1; j<=3; j++) {
            float w = 5-j;
            box(89,x-w,2*w,h*j*.3F,.28F,c);
        }
        band(89,x-5,x,1,h,1.3F,h+.4F,c,c);
        band(89,x,x+4,h,1,h+.4F,1.3F,c,c);
    }
}
