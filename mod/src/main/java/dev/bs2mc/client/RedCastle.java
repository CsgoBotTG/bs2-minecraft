package dev.bs2mc.client;

import static dev.bs2mc.client.GreatHall.*;
import static dev.bs2mc.client.LightMath.*;
import static dev.bs2mc.client.VaultMesh.p;

/** Frissel. The entrance hall has a sunken aisle. All geometry is above the highest landing. */
final class RedCastle {
    private RedCastle() {}

    static void build(VaultMesh m, boolean throne) {
        int width=throne ? 42 : 60, length=throne ? 66 : 70;
        int cx=width/2;
        int low=0x251821, gold=0xab743b, carved=0x62362e;
        m.flat(0,width,12.15F,0,length,0x211522,0x2d1c24);
        int size=throne?14:12;
        for (int x=0;x<width;x+=size) {
            for (int z=0;z+10<=length;z+=10) {
                m.flat(x+.36F,x+size-.36F,11.98F,z+.36F,z+9.64F,carved,low);
                m.flat(x+.67F,x+size-.67F,11.92F,z+.67F,z+9.33F,0x694030,gold);
                m.flat(x+.8F,x+size-.8F,11.85F,z+.8F,z+9.2F,low,carved);
                m.flat(x+1.4F,x+size-1.4F,11.78F,z+1.4F,z+8.6F,0x361829,0x712339);
                float mid=x+size*.5F;
                m.face(p(mid,11.7F,z+2,gold),p(mid+3.5F,11.7F,z+5,carved),
                        p(mid,11.7F,z+8,gold),p(mid-3.5F,11.7F,z+5,carved));
                m.face(p(mid,11.6F,z+2.42F,low),p(mid+3,11.6F,z+5,0xa12a39),
                        p(mid,11.6F,z+7.58F,low),p(mid-3,11.6F,z+5,0x7f2536));
            }
        }
        for (int z=10;z<length;z+=10) {
            m.frieze(0,width,11.28F,12.1F,z-.42F,z+.42F,low,carved);
            m.flat(0,width,11.25F,z-.22F,z+.22F,gold,carved);
        }
        for (int x=size;x<width;x+=size) {
            m.frieze(x-.4F,x+.4F,11.38F,12.1F,0,length,low,carved);
            m.flat(x-.17F,x+.17F,11.32F,0,length,gold,carved);
        }
        // Leave the entire path to the monarch, the boss and the side doors untouched.
        if (throne) {
            m.chandelier(cx,35,11.7F,7.3F,3.8F);
            m.chandelier(cx,49,11.7F,7.3F,3.8F);
            for (int sign : new int[]{-1,1}) {
                int x=cx+sign*13;
                m.frieze(x-.48F,x+.48F,8.52F,9,29,56,carved,gold);
                for (int z=31;z<=55;z+=6) {
                    m.frieze(x-.54F,x+.54F,4.05F,11.5F,z-.52F,z+.52F,low,carved);
                    m.frieze(x-.72F,x+.72F,7.95F,8.38F,z-.72F,z+.72F,carved,gold);
                    m.frieze(x-.75F,x+.75F,10.64F,11.34F,z-.78F,z+.78F,carved,gold);
                }
            }
        } else {
            m.chandelier(cx,31,11.7F,7.5F,3.4F);
            m.chandelier(cx,54,11.7F,5.4F,2.8F);
        }
    }

    static int light(boolean throne, int x, int y, int z) {
        float u=x-(throne?21:30);
        float fill=throne? pool(u/10,(z-25)/10F) : pool(u/5,(z-46)/17F);
        float d=throne? Math.min(Math.abs(z-35),Math.abs(z-49)) : Math.min(Math.abs(z-31),Math.abs(z-54));
        float lamp=pool(u/13,d/11);
        int ambient=mix(0x896e83,0xd19380,pool(u/22,0));
        return mix(ambient,0xffedc4,Math.max(fill,lamp));
    }
}
