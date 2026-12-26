package dev.bs2mc.client;

import static dev.bs2mc.client.LightMath.*;
import static dev.bs2mc.client.VaultMesh.p;

/** The gallery climbs four blocks. The tops of the original paintings reach 16 in the north wing. */
final class DuchessHouse {
    private static final int EBONY=0x291822, TIMBER=0x5b3126, GILT=0xaa7141;
    private static final int[] CHAINS={17,31,46,61,73,88,106,126};
    private DuchessHouse() {}

    static void gallery(VaultMesh m) {
        bay(m,26,40,0,54,17.4F);
        bay(m,26,40,54,112,13.4F);
        bay(m,16,50,112,140,10.6F);
        m.across(0,70,8,17.4F,0,EBONY,TIMBER);
        m.across(0,70,8,17.4F,54,EBONY,TIMBER);
        m.across(0,70,10.56F,13.4F,112,TIMBER,EBONY);
        m.across(0,70,8,10.6F,140,TIMBER,EBONY);
        for (int z : CHAINS) {
            float top = roof(z);
            m.chandelier(33,z,top-.24F,top-4.1F,z==106?1.35F:2.08F);
        }
    }

    private static float roof(int z) {
        return z<54 ? 17.4F : z<112 ? 13.4F : 10.6F;
    }

    private static void bay(VaultMesh m,int left,int right,int start,int end,float top) {
        m.flat(0,70,top, start,end,0x21151f,0x422024);
        for (float x : new float[]{left-.08F,right+.08F}) {
            m.along(x,8,top,start,end,0x542124,EBONY);
            m.frieze(x-.3F,x+.3F,8,8.35F,start,end,TIMBER,GILT);
            m.frieze(x-.43F,x+.43F,top-.79F,top,start,end,GILT,EBONY);
            for (int z=start;z<end;z+=4) {
                m.frieze(x-.12F,x+.12F,8.35F,top-.8F,z,z+.23F,TIMBER,GILT);
            }
        }
        // Ribbed walnut coffers, with a much wider cross span over the entrance.
        for (float x=left;x<right;x+=7) {
            float r=Math.min(x+7,right);
            for (int z=start;z<end;z+=7) {
                float back=Math.min(z+7,end);
                m.flat(x+.16F,r-.16F,top-.08F,z+.15F,back-.15F,GILT,TIMBER);
                m.flat(x+.3F,r-.3F,top-.11F,z+.3F,back-.3F,0x57252b,EBONY);
                m.flat(x+.6F,r-.6F,top-.16F,z+.6F,back-.6F,0x371925,0x1e121b);
                m.band((x+r)/2,(z+back)/2,.4F,top-.24F,.63F,top-.21F,GILT,TIMBER,8);
            }
        }
        for (int z=start+1;z<end;z+=7) {
            m.frieze(left,right,top-.61F,top,z-.16F,z+.16F,EBONY,TIMBER);
            for (int dx : new int[]{-1,1}) {
                int x=dx>0?left:right;
                m.face(p(x,top-2.37F,z,TIMBER),p(x+dx*2.7F,top-.6F,z,GILT),
                        p(x+dx*2.2F,top-.57F,z,TIMBER),p(x,top-1.95F,z,EBONY));
            }
        }
    }

    static int light(int x,int y,int z) {
        float glow = 0;
        for (int s : CHAINS) glow = Math.max(glow,pool((x-33)/10F,(z-s)/10F));
        float aisle = pool((x-33)/11F,0);
        return mix(mix(0x704757,0xbd8d73,aisle),0xffdaa1,glow*(y>=6 ? 1 : .9F));
    }

    static void kitchen(VaultMesh m) {
        m.flat(0,60,6.12F,0,60,0x2d1f24,0x482d21);
        for (int x=16;x<=46;x+=2) {
            m.flat(x,x+.11F,6.05F,36,60,0x160f12,0x2f1e1a);
        }
        for (int z=37;z<60;z+=5) m.frieze(16,46,5.63F,6.1F,z-.19F,z+.19F,EBONY,TIMBER);
        for (int x : new int[]{22,40}) {
            for (int z : new int[]{42,52})
                m.frieze(x-.07F,x+.07F,5.2F,5.72F,z-.06F,z+.06F,GILT,EBONY);
            m.frieze(x-.12F,x+.12F,5.09F,5.33F,41,53,TIMBER,GILT);
            for (int z=42;z<=52;z+=2) {
                int copper=z%4==0 ? 0xb36335 : 0x6a4833;
                m.frieze(x-.06F,x+.06F,4.78F,5.1F,z-.06F,z+.06F,copper,EBONY);
                m.band(x,z,.55F,4.86F,.41F,4.24F,copper,0x4a271c,12);
                m.band(x,z,.41F,4.24F,0,4.17F,0x4a271c,copper,12);
            }
        }
        for (int z : new int[]{42,52}) {
            m.lamp(31,4.52F,z);
            m.band(31,z,.3F,5.78F,1.04F,4.98F,TIMBER,EBONY,12);
            m.band(31,z,1.04F,4.98F,.45F,5.16F,GILT,0xffffaf,12);
            m.band(31,z,.5F,5.24F,0,4.5F,0xffac55,0xffefb5,8);
        }
    }

    static int kitchenLight(int x, int z) {
        float lamp = Math.max(pool((x-31)/9F,(z-42)/7F),pool((x-31)/9F,(z-52)/8F));
        return mix(0x896259,0xffdfa9,lamp);
    }
}
