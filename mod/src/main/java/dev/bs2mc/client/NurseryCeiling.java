package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Point;
import static dev.bs2mc.client.LightMath.*;
import static dev.bs2mc.client.VaultMesh.*;

/** A moon and a mobile over the child's bed at (7,13..15). Nothing is attached to a story event. */
final class NurseryCeiling {
    private NurseryCeiling() {}

    static void build(VaultMesh m) {
        m.flat(0,50,6.03F,0,40,0x514265,0x382842);
        for (int x=10;x<=40;x+=6) {
            m.frieze(x-.23F,x+.23F,5.72F,6.02F,12,34,0x4a2f37,0x886354);
            for (int z=13;z<33;z+=2) m.flat(x+.25F,x+5.73F,5.97F,z,z+.055F,0x39263e,0x39263e);
        }
        m.frieze(10,40,5.62F,6.03F,21.5F,22.15F,0x513444,0x926751);
        for (int x : new int[]{16,28,34}) {
            m.band(x,21.8F,.36F,5.62F,1.05F,5.21F,0x4d3025,0xbd8453,12);
            m.band(x,21.8F,1.05F,5.21F,0,5.06F,0xecad7f,0xffedb5,12);
        }
        m.frieze(14.93F,15.07F,5.26F,6,28.93F,29.07F,0x795859,0x301e34);
        m.band(15,29,.1F,5.28F,2.14F,5.08F,0x745564,0x513346,16);
        m.band(15,29,2.14F,5.08F,2.14F,4.96F,0xd1a168,0x74435b,16);
        for (int i=0;i<8;i++) {
            float x=15+2*cos(i,8),z=29+2*sin(i,8),h=4.4F+.21F*(i%2);
            m.frieze(x-.022F,x+.022F,h,5.11F,z-.022F,z+.022F,0xc09781,0x473047);
            int colour=i%2==0?0xffdb8a:0x98b8d7;
            for (int j=0;j<4;j++) {
                float a=.21F*cos(j,4),b=.32F*sin(j,4);
                m.face(p(x,h,z,colour),p(x-b*.28F,h+a*.28F,z,0x764453),
                        p(x+a,h+b,z,colour),p(x+b*.28F,h-a*.28F,z,0xe29d74));
                m.face(p(x,h,z,colour),p(x,h+a*.28F,z-b*.28F,0x704357),
                        p(x,h+b,z+a,colour),p(x,h-a*.28F,z+b*.28F,0xe09b74));
            }
        }
        // Painted crescent, facing the door.
        for (int i=0;i<16;i++) {
            double a = Math.PI*i/16, b = Math.PI*(i+1)/16;
            m.face(moon(a,false),moon(a,true),moon(b,true),moon(b,false));
        }
    }

    private static Point moon(double theta, boolean inner) {
        float y = .54F*(float)Math.cos(theta);
        // Two overlapping circles intersect exactly at the tips.
        float x = inner ? .38F-(float)Math.sqrt(.38F*.38F+.54F*.54F-y*y)
                : -.54F*(float)Math.sin(theta);
        return p(15+x,4.55F+y,29,inner?0xffecb2:0xffba57);
    }

    static int light(int x, int z) {
        float centre=pool((x-27)/13F,(z-22)/11F);
        float bed=pool((x-15)/8F,(z-27)/9F);
        return mix(0xa58db4,0xffdfc4,Math.max(centre,bed*.85F));
    }
}
