package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Point;
import static dev.bs2mc.client.VaultMesh.*;
import static dev.bs2mc.client.GreatHall.*;
import static dev.bs2mc.client.LightMath.*;

/** Ripon, map 34. The gallery is at +18, the side walls of the nave stop at +6. */
final class RiponVault {
    private RiponVault() {}

    static void build(VaultMesh m) {
        // Upper rooms and stair. Never cover the crosswalk at z=35..39 or the descent at x=96.
        m.flat(0,120,31.9F,0,140,0x211e2c,0x15141c);
        for (int z=0;z<=132;z+=12) {
            m.frieze(0,120,31.1F,31.9F,z,z+.65F,0x15121a,0x3c3341);
        }
        // Keep all additions above the wall coping. The windows are set back between piers.
        for (int sign : new int[]{-1,1}) {
            float x=55+19*sign;
            m.along(x,5.96F,14.05F,56,96,0x62544b,0x312c37);
            m.frieze(x-.4F,x+.4F,6,6.42F,56,96,0x302a2a,0x998266);
            m.frieze(x-.26F,x+.26F,6.42F,6.58F,56,96,0x49382d,0xc0a37a);
            m.frieze(x-.5F,x+.5F,13.55F,14.1F,56,96,0x433941,0x897763);
            for (int z=56;z<=96;z+=10) {
                m.frieze(x-.56F,x+.56F,5.92F,14,z-.64F,z+.64F,0x756559,0x352d30);
                m.frieze(x-.74F,x+.74F,12.85F,13.4F,z-.75F,z+.75F,0x382f2a,0xaf9771);
                if (z==96) continue;
                for (int i=-1;i<=1;i++) lancet(m,x,z+5+2*i,-sign,i==0);
            }
        }
        // Barrel and transverse ribs. The north end looks out over the pit, towards the upper entrance.
        for (int side : new int[]{-1,1}) {
            for (int i=0;i<8;i++) {
                float a=i/8F, b=(i+1)/8F;
                float x1=55+side*19*a, x2=55+side*19*b;
                float y1=arch(a), y2=arch(b);
                int c1=mix(0x191726,0x544752,a*a), c2=mix(0x191726,0x544752,b*b);
                m.face(p(x1,y1,56,c1),p(x1,y1,96,c1),p(x2,y2,96,c2),p(x2,y2,56,c2));
                m.face(p(x1,6,96,0x655446),p(x2,6,96,0x655446),p(x2,y2,96,0x241d2a),p(x1,y1,96,0x241d2a));
                for (int z=56;z<=96;z+=10) {
                    rib(m,x1,x2,y1,y2,z,z,.46F,.78F);
                    if (z>56) rib(m,x1,x2,y1,y2,z-5+5*a,z-5+5*b,.16F,.37F);
                    if (z<96) rib(m,x1,x2,y1,y2,z+5-5*a,z+5-5*b,.16F,.37F);
                }
            }
        }
        m.frieze(54.64F,55.36F,24.6F,26,56,96,0x836747,0x352c36);
        for (int z=56;z<=96;z+=5) {
            m.frieze(54.18F,55.82F,24.15F,25.9F,z-.82F,z+.82F,0x54412d,0xb0905b);
            m.flat(54.54F,55.46F,24.12F,z-.46F,z+.46F,0xd7904e,0xffdd9d);
        }
        rose(m,55,15,95.9F,6.35F);
        for (int sign : new int[]{-1,1}) {
            float x=55+sign*10;
            m.across(x-8.8F,x+8.8F,6.15F,6.64F,95.7F,0x332935,0xb29263);
            m.across(x-1.6F,x+1.6F,7,15,95.78F,0x382f31,0x140f19);
            for (int i=-1;i<=1;i++) {
                float xc=x+i*.9F;
                m.across(xc-.34F,xc+.34F,7.3F,14.7F-Math.abs(i),95.7F,0xb6977d,0x436097);
            }
        }
        // Separate low entrance and ambulatory, south of the nave.
        m.flat(0,98,10.8F,96,140,0x423742,0x211d2b);
        for (int z=100;z<140;z+=4) {
            m.frieze(0,98,10.15F,10.8F,z-.24F,z+.24F,0x29212a,0x76604a);
            if (z%8==0) {
                m.frieze(54,56,9.7F,10.3F,z-1,z+1,0x785734,0xa18962);
                m.lamp(55,9.61F,z);
                m.flat(54.34F,55.66F,9.65F,z-.66F,z+.66F,0xffdfa8,0xb77343);
            }
        }
        for (int x=22;x<=94;x+=12)
            m.frieze(x-.28F,x+.28F,10.21F,10.8F,96,140,0x3e3131,0x896c4a);
        m.across(0,98,5.96F,10.8F,96.12F,0x65564c,0x312736);
        m.across(0,98,5.96F,10.8F,139.96F,0x65564c,0x312736);
    }

    private static float arch(float t) {
        return 14+12*(float)Math.sqrt(1-t)*(.95F+.05F*(1-t));
    }

    private static void rib(VaultMesh m, float x1, float x2, float y1, float y2,
                            float z1, float z2, float half, float drop) {
        int base=half>.2F ? 0x997857 : 0x68595a;
        for (int s=-1;s<=1;s+=2) {
            float a=z1+s*half,b=z2+s*half;
            m.face(p(x1,y1,a,0x241e24),p(x2,y2,b,0x241e24),
                    p(x2,y2-drop,b,0x5e4d44),p(x1,y1-drop,a,0x5e4d44));
        }
        m.face(p(x1,y1-drop,z1-half,base),p(x2,y2-drop,z2-half,base),
                p(x2,y2-drop,z2+half,0x443637),p(x1,y1-drop,z1+half,0x443637));
    }

    private static void lancet(VaultMesh m, float x, float z, int s, boolean centre) {
        float face=x+s*.08F, glass=x+s*.13F;
        float h=centre?13.18F:12.46F;
        m.along(face,7,h,z-.96F,z+.96F,0x211b23,0x1b1825);
        for (int j : new int[]{-1,1}) {
            float a=z+j*.72F,b=z+j*.06F;
            int base=centre?0xa64c53:0x355d84;
            m.face(p(glass,7.35F,a,base),p(glass,7.35F,b,0xecc890),p(glass,h-.28F,b,0xabbccc),p(glass,h-1.5F,a,0x4c537d));
        }
        for (float y=8;y<h-1;y+=1.35F) m.along(x+s*.18F,y,y+.12F,z-.82F,z+.82F,0x271f2b,0x241c27);
    }

    private static Point glass(float cx, float cy, float z, float size, int i, float radius, int colour) {
        return p(cx+size*radius*cos(i,48),cy+size*radius*sin(i,48),z,colour);
    }

    private static void rose(VaultMesh m, float x, float y, float z, float radius) {
        // Lead, ruby lobes and a ring of twelve small gold panes.
        float[] bands={0,.14F,.19F,.36F,.4F,.74F,.79F,.9F,.94F,1};
        int[] colours={0xffdfa0,0x1c1622,0xbc6761,0x1c1622,0x738dd1,0x201e27,0xd5a36b,0x221b28,0x806444};
        for (int j=0;j<colours.length;j++) for (int i=0;i<48;i++) {
            int colour=colours[j];
            if (j==4) colour=switch(i%4) {case 1,2 -> 0x8cadde; default -> 0x84405c;};
            if (i%4==0 && (j==4 || j==6)) colour=0x251e2f;
            float a=bands[j],b=bands[j+1];
            int lo=mix(colour,0x100b23,.35F);
            m.face(glass(x,y,z,radius,i,a,lo),glass(x,y,z,radius,i+1,a,colour),
                    glass(x,y,z,radius,i+1,b,lo),glass(x,y,z,radius,i,b,colour));
        }
    }

    // Scattered window light follows the same diagonal as the pool on the flagstones.
    // Two faint concentric shells soften the edge from both the aisle and the side galleries.
    static java.util.List<CityBackdrop.Panel> shafts() {
        var panels = new java.util.ArrayList<CityBackdrop.Panel>();
        for (int sign : new int[]{-1,1}) for (int z=61;z<96;z+=10) for (int pane=-1;pane<=1;pane++) {
            int tint = pane==0 ? 0xff9780 : 0x86bdff;
            for (float radius : new float[]{.64F,1}) for (int i=0;i<8;i++) {
                int colour = ((radius<1 ? 12 : 7)<<24) | tint;
                int centre = z+pane*2;
                panels.add(new CityBackdrop.Panel(
                        ray(sign,centre,radius,i,0,colour),ray(sign,centre,radius,i+1,0,colour),
                        ray(sign,centre,radius,i+1,1,tint),ray(sign,centre,radius,i,1,tint)));
            }
        }
        return java.util.List.copyOf(panels);
    }

    private static Point ray(int side, int centre, float r, int i, int end, int colour) {
        float distance=.21F+10.7F*end;
        float turn = sin(i,8)*r;
        return new Point(55+side*(19-distance),9.88F+2.38F*turn-distance,
                centre+cos(i,8)*r*(.78F+end*.36F)-.31F*(distance+turn),colour);
    }

    static int light(int x, int y, int z) {
        if (z>=96) {
            float lamp=pool((x-55)/9F, (Math.floorMod(z+4,8)-4)/6F);
            return mix(0x9e91a3,0xffe6b5,lamp);
        }
        if (z<56 || x<36 || x>74) {
            float high=pool((x-55)/14F,(z-35)/7F);
            return mix(y<0?0x73718a:0xb2adc4,0xffe6ba,high);
        }
        float distance=19-Math.abs(x-55);
        float fill=pool((x-55)/14F,0);
        int room=mix(0x827c9d,0xd7bfbb,.24F+fill*.73F);
        // Diagonal pools below the side windows, broken by the vertical mullions.
        float v=(z-61)+.31F*(distance+y);
        float stripe=v-10*Math.round(v/10);
        float shade=pool((distance-5)/10F,stripe/3.6F);
        int pane=Math.abs(stripe)<.96F ? 0xffaaa0:0xa8dcff;
        if (Math.abs(Math.abs(stripe)-1)<.25F) shade*=.4F;
        return mix(room,pane,shade);
    }
}
