package dev.bs2mc.client;

import static dev.bs2mc.client.GreatHall.*;
import static dev.bs2mc.client.LightMath.*;
import static dev.bs2mc.client.VaultMesh.p;

/** The red approach on 170. The high tower on the north side must stay visible above the gate. */
final class RedKeep {
    private RedKeep() {}

    static void build(VaultMesh m) {
        m.flat(0,82,30,0,60,0x260d1c,0x100917);
        for (int sign : new int[]{-1,1}) {
            int side=41+33*sign;
            m.along(side,6,30,20,60,0x41121b,0x0b070f);
            for (int z=22;z<60;z+=7) {
                for (int i=0;i<11;i++) {
                    float d=i*3, e=d+3;
                    float a=29-.018F*d*d,b=29-.018F*e*e;
                    float x=41+d*sign, next=41+e*sign;
                    m.face(p(x,a,z,0x52242a),p(next,b,z,0x341324),
                            p(next,30,z,0x110b13),p(x,30,z,0x110b13));
                    m.face(p(x,a,z,0x9a4936),p(next,b,z,0x631c22),
                            p(next,b,z+.72F,0x200f1a),p(x,a,z+.72F,0x321427));
                }
            }
        }
        m.across(0,82,6,30,21.5F,0x290e15,0x0b0710);
        m.across(0,82,6,30,59.94F,0x531127,0x0c0914);
        for (int k=0;k<8;k++) {
            float x=14+7.6F*k;
            m.across(x-1,x+1,7,23,59.85F,0x351121,0x150914);
            m.across(x-.28F,x+.28F,7,23,59.72F,0x6a211a,0xe64a33);
        }
    }

    static int light(int x, int z) {
        return mix(0x875d7e,0xffc4a4,Math.max(pool((x-41)/12F,(z-37)/15F),pool((x-41)/7F,(z-51)/15F)));
    }
}
