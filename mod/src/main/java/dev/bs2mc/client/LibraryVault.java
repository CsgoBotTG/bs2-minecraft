package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Point;
import java.util.ArrayList;
import java.util.List;

/** Unreachable clerestory over the Library of Dreams. Leave the progress torches on the north wall alone. */
final class LibraryVault {
    static final int HEIGHT = 24;
    static final List<Panel> PANELS = build();

    private LibraryVault() {}

    // Along a side wall, u runs south. Along the ends, u runs east. Depth is positive into the hall.
    private record Wall(List<Panel> out, boolean side, int plane, int inward) {
        Point p(float u, float y, float d, int rgb) {
            float at = plane + inward * d;
            return side ? new Point(at, y, u, rgb | 0xFF000000) : new Point(u, y, at, rgb | 0xFF000000);
        }

        void strip(float a, float b, float bottom, float top, float d, int lo, int hi) {
            out.add(new Panel(p(a,bottom,d,lo), p(b,bottom,d,lo), p(b,top,d,hi), p(a,top,d,hi)));
        }

        void ledge(float a, float b, float y, float depth) {
            out.add(new Panel(p(a,y,0,0x100C16),p(b,y,0,0x100C16),
                    p(b,y,depth,0x36212A),p(a,y,depth,0x36212A)));
            strip(a,b,y,y+.32F,depth,0x180F17,0x492F2B);
            strip(a,b,y+.32F,y+.38F,depth,0x89593A,0x512F23);
        }

        void window(float u) {
            // A pair of narrow lancets with a shared stone surround.
            for (int sign : new int[]{-1, 1}) {
                float c = u + sign * .85F;
                for (int i = 0; i < 4; i++) {
                    float a = c - .64F + i * .32F, b = a + .32F;
                    float l = 19.8F - Math.abs(c-a) * 2.4F, r = 19.8F - Math.abs(c-b) * 2.4F;
                    int tint = i == 0 || i == 3 ? 0x433752 : 0x776081;
                    out.add(new Panel(p(a,14.4F,.04F,0x1C1729),p(b,14.4F,.04F,0x1C1729),
                            p(b,r,.04F,tint),p(a,l,.04F,tint)));
                }
                strip(c-.045F,c+.045F,14.4F,19.7F,.06F,0x100E1A,0x302339);
                for (int y=15; y<=18; y++)
                    strip(c-.65F,c+.65F,y,y+.075F,.07F,0x160F1B,0x2F2234);
            }
            ledge(u-1.85F,u+1.85F,14,.32F);
            out.add(new Panel(p(u,19.7F,.04F,0x594258),p(u+.44F,20.2F,.04F,0x755361),
                    p(u,20.7F,.04F,0xCE9971),p(u-.44F,20.2F,.04F,0x755361)));
        }

        void bays(int start, int count) {
            int end = start + count * 8;
            float base = side ? 3.95F : inward > 0 ? 13.95F : 3.95F;
            if (base > 8) {
                strip(start,start+2,7.98F,14,0,0x30212B,0x0B0812);
                strip(end-2,end,7.98F,14,0,0x30212B,0x0B0812);
            } else strip(start,end,base,14,0,0x30212B,0x0B0812);
            strip(start,end,14,HEIGHT,0,0x15101C,0x06040B);
            if (base < 8) {
                for (int i=0; i<count; i++) {
                    int u = start+i*8;
                    var volumes = new java.util.Random(plane*103L+u);
                    int[] leather = {0x46303C,0x33303F,0x564038,0x243442,0x3D2630,0x483840};
                    // Recesses with book spines in shadow, above the accessible shelves.
                    for (int shelf=0; shelf<6; shelf++) {
                        float y = 4.1F + shelf*1.52F;
                        strip(u+.42F,u+7.58F,y,y+1.37F,.03F,0x0B0810,0x201321);
                        for (float x=u+.43F; x<u+7.15F;) {
                            float width = .24F + volumes.nextFloat()*.19F;
                            float top = y+1.23F-volumes.nextFloat()*.43F;
                            strip(x,x+width,y+.1F,top,.05F,0x1B101A,leather[volumes.nextInt(leather.length)]);
                            x += width+.045F;
                        }
                        strip(u+.42F,u+7.58F,y,y+.1F,.07F,0x39252A,0x644032);
                    }
                    strip(u+3.89F,u+4.11F,4,13.3F,.10F,0x54332C,0x28141E);
                }
                ledge(start,end,8.52F,.57F);
            }
            ledge(start,end,13.9F,.71F);
            for (int i=0; i<count; i++) {
                int u = start+i*8;
                if (i%2 == 0 || !side) window(u+4);
                for (int s : new int[]{-1,1}) {
                    float x = u+4+s*3.6F;
                    out.add(new Panel(p(x,16,.22F,0x352333),p(x-s*.45F,16,.22F,0x291822),
                            p(u+4,21.6F,.22F,0x1E1320),p(u+4,22.2F,.22F,0x483040)));
                }
            }
            for (int u=start; u<=end; u+=8) {
                strip(u-.39F,u+.39F,base,20,.75F,0x4D3029,0x1D1220);
                strip(u-.24F,u+.24F,base,20,.76F,0x271621,0x0C0914);
                strip(u-.48F,u+.48F,15.8F,16.05F,.79F,0x422426,0x795033);
            }
        }
    }

    static boolean onRunner(float x, float z) {
        return z >= 38 && z <= 74 && (Math.abs(x-38) <= 2 || Math.abs(x-50) <= 2);
    }

    private static Point floor(float x, float z, int rgb) {
        return new Point(x, .012F, z, rgb | 0xFF000000);
    }

    private static void runner(List<Panel> out, int x) {
        // Both long aisles are entirely clear from z=38 to 74. The centre is the original floor texture.
        int gold = 0xAC7650, edge = 0x5C3439;
        for (int sign : new int[]{-1,1}) {
            float a = x + sign * 2, b = a - sign * .15F;
            out.add(new Panel(floor(a,38,edge),floor(b,38,gold),floor(b,74,gold),floor(a,74,edge)));
            for (float z=39; z<74; z+=2) {
                out.add(new Panel(floor(b,z,edge), floor(b-sign*.18F,z-.32F,gold),
                        floor(b-sign*.38F,z,edge),floor(b-sign*.18F,z+.32F,gold)));
            }
        }
        for (int z : new int[]{38,74}) {
            float b = z == 38 ? z+.13F : z-.13F;
            out.add(new Panel(floor(x-1.85F,z,edge),floor(x+1.85F,z,edge),
                    floor(x+1.85F,b,gold),floor(x-1.85F,b,gold)));
        }
    }

    private static void rib(List<Panel> panels, int z, int side) {
        // Inset ribs curve inward to a common ridge above the reading desk.
        float x = 44 + side*23.2F, y = 16;
        for (int i=1; i<=8; i++) {
            double a = i * Math.PI / 16;
            float next = 44 + side*23.2F*(float)Math.cos(a);
            float top = 16 + 7.7F*(float)Math.sin(a);
            panels.add(new Panel(new Point(x,y,z,0xFF392334),new Point(x,y+.34F,z,0xFF140F1B),
                    new Point(next,top+.34F,z,0xFF140F1B),new Point(next,top,z,0xFF392334)));
            panels.add(new Panel(new Point(x,y,z,0xFF221724),new Point(x,y,z+.48F,0xFF362032),
                    new Point(next,top,z+.48F,0xFF362032),new Point(next,top,z,0xFF221724)));
            x = next;
            y = top;
        }
    }

    private static List<Panel> build() {
        var panels = new ArrayList<Panel>();
        runner(panels, 38);
        runner(panels, 50);
        for (int sign : new int[]{1,-1}) {
            for (int z=32; z<80; z+=8) rib(panels,z,sign);
            new Wall(panels,true,44-24*sign,sign).bays(24,7);
            new Wall(panels,false,52-28*sign,sign).bays(20,6);
        }
        panels.add(new Panel(new Point(20,HEIGHT,24,0xFF09060F),new Point(68,HEIGHT,24,0xFF09060F),
                new Point(68,HEIGHT,80,0xFF09060F),new Point(20,HEIGHT,80,0xFF09060F)));
        return List.copyOf(panels);
    }
}
