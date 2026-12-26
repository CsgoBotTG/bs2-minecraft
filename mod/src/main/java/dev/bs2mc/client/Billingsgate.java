package dev.bs2mc.client;

import static dev.bs2mc.client.LightMath.*;
import static dev.bs2mc.client.VaultMesh.p;

/** The fish market. The ice is four blocks below the loading platform; the doors and high
 * stacks at either end stay clear. The iron trusses cross the aisle. */
final class Billingsgate {
    private static final int IRON=0x1c2934, EDGE=0x567582, BRASS=0xb57b43;
    private static final float AISLE=22;

    private Billingsgate() {}

    static void market(VaultMesh m) {
        // Cold light enters through two continuous pitches of wired glass.
        m.flat(0,110,12.5F,0,40,0x141c2b,0x243347);
        // The middle of the loading bay has a lower back wall. Close the gap above its lintel.
        m.across(21,43,4,12.5F,7.96F,0x243b50,0x18202d);
        m.frieze(21,43,4,4.35F,7.9F,8.35F,IRON,EDGE);
        for (int z : new int[]{10,31}) {
            m.across(0,110,4,12.5F,z,0x3f515c,IRON);
            m.frieze(0,110,6.8F,7.23F,z-.28F,z+.28F,IRON,EDGE);
            m.frieze(0,110,8.36F,8.7F,z-.32F,z+.32F,0x344354,IRON);
        }
        for (int x : new int[]{0,110}) {
            m.along(x,4,12.5F,10,31,0x25445a,0x13202b);
            float face = x==0 ? .08F : x-.08F;
            for (float z=15;z<26;z+=2) {
                m.along(face,6.8F,10.6F,z,z+1.68F,0x497493,0xc3deed);
                m.along(face,10.84F,11.46F,z,z+1.68F,0x769ca9,0xc3deed);
            }
        }
        for (int x=1; x<109; x+=4) {
            for (int sign : new int[]{-1,1}) {
                int glass = (x/4+sign)%3==0 ? 0x7ea3b8 : 0x53778e;
                float z0=AISLE+sign*.16F,z1=AISLE+sign*4.6F;
                slope(m,x+.08F,x+3.92F,12.16F,10.74F,z0,z1,0xc9dcec,glass);
                slope(m,x,x+4,10.7F,8.58F,z1,sign<0?10:31,0x334557,IRON);
                slope(m,x,x+.19F,12.10F,10.56F,z0,z1,EDGE,IRON);
                m.flat(x,x+4,11.29F,AISLE+sign*2.15F,AISLE+sign*2.34F,IRON,EDGE);
            }
        }
        m.frieze(0,110,11.83F,12.24F,21.75F,22.25F,IRON,EDGE);
        for (int x=5;x<110;x+=8) {
            m.frieze(x-.21F,x+.21F,7.4F,7.82F,10,31,IRON,EDGE);
            for (int sign : new int[]{-1,1}) {
                float edge=sign<0?10:31;
                float midway=AISLE+sign*4.6F;
                brace(m,x,AISLE,12,midway,10.55F);
                brace(m,x,midway,10.55F,edge,8.46F);
                brace(m,x,AISLE,7.56F,midway,10.55F);
                brace(m,x,midway,10.55F,edge-sign*1.5F,7.56F);
                float post=sign<0?12.5F:29.5F;
                m.frieze(x-.23F,x+.23F,4,9,post-.22F,post+.22F,IRON,EDGE);
            }
            if ((x-5)%16==0) lamp(m,x,AISLE,7.58F,5.5F);
        }
    }

    static void freezer(VaultMesh m) {
        m.flat(0,80,6.6F,0,40,0x263542,0x3b4d58);
        // End walls behind the stairs, outside the transfer cells.
        m.across(12,69,4,6.6F,12,0x263542,IRON);
        m.across(12,69,4,6.6F,39.97F,0x263542,IRON);
        // Lowered passage between the cold room and the loading stair.
        for (int z : new int[]{18,25}) m.across(12,69,4,6.6F,z,0x304658,IRON);
        for (int x : new int[]{12,69}) m.along(x,4,6.6F,12,40,0x304658,IRON);
        for (int x : new int[]{14,18,63,68}) {
            int z = x<20 ? 40 : 36;
            m.along(x,4,6.6F,25,z,0x304658,IRON);
        }
        // Exposed coolant pipes with steel collars, and a staggered row of frosted light boxes.
        for (float z : new float[]{20.45F,23.55F}) {
            pipe(m,12,69,z,.32F,0x344653,0x88afba);
            for (int x=14; x<69; x+=4) pipe(m,x,x+.38F,z,.41F,IRON,EDGE);
        }
        for (int x=17; x<68; x+=8) {
            m.frieze(x-.21F,x+.21F,5.25F,6.6F,18,25,IRON,EDGE);
            frostLamp(m,x,22);
        }
        for (int x : new int[]{16,65}) {
            m.frieze(x-.1F,x+.1F,5.3F,6.6F,29.9F,30.1F,IRON,EDGE);
            frostLamp(m,x,30);
        }
        // Rime along the cold side of the pipe. All points stay above the original walls.
        var ice = new java.util.Random(92);
        for (int x=14; x<68; x+=2+ice.nextInt(6)) {
            for (int i=0; i<7; i++) {
                float a=x+.22F*i, z=20.48F, drop=ice.nextFloat()*.85F;
                var point=p(a+.07F,5-drop,z,0x76aebc);
                m.face(p(a,5.25F,z,0xc0e4ea),p(a+.2F,5.25F,z,0xb2ddea),point,point);
                m.face(p(a,5.25F,z-.14F,0x8ca4bc),p(a,5.25F,z+.14F,0xb2ddea),point,point);
            }
        }
    }

    private static void pipe(VaultMesh m,float x,float end,float z,float r,int base,int hi) {
        for (int i=0;i<8;i++) {
            float a=VaultMesh.cos(i,8), b=VaultMesh.sin(i,8);
            float c=VaultMesh.cos(i+1,8), d=VaultMesh.sin(i+1,8);
            int colour = mix(base,hi,i==5?.95F:i==4?.43F:.09F);
            slope(m,x,end,5.52F+r*b,5.52F+r*d,z+r*a,z+r*c,colour,colour);
        }
    }

    private static void frostLamp(VaultMesh m, int x, int z) {
        m.frieze(x-1.42F,x+1.42F,4.92F,5.55F,z-.61F,z+.61F,IRON,EDGE);
        m.frieze(x-1.23F,x+1.23F,4.72F,4.93F,z-.51F,z+.51F,0xe6fcff,0x669fb3);
        for (int i=-1;i<=1;i++) m.flat(x+.64F*i-.05F,x+.64F*i+.05F,4.7F,z-.51F,z+.51F,EDGE,IRON);
    }

    static int frost(int x, int y, int z) {
        float dx = Math.floorMod(x+3,8)-4;
        float light = Math.max(pool(dx/5F,(z-22)/7F),
                Math.max(pool((x-16)/6F,(z-30)/6F),pool((x-65)/6F,(z-30)/6F)));
        return mix(0x567292,0xb8efff,light*(y<=-4 ? .93F : .69F));
    }

    private static void slope(VaultMesh m, float x, float end, float a, float b, float z, float to, int high, int low) {
        m.face(p(x,a,z,high),p(end,a,z,high),p(end,b,to,low),p(x,b,to,low));
    }

    private static void brace(VaultMesh m, float x, float z0, float h0, float z1, float h1) {
        for (float side : new float[]{x-.13F,x+.13F})
            m.face(p(side,h0,z0,EDGE),p(side,h1,z1,EDGE),p(side,h1-.24F,z1,IRON),p(side,h0-.24F,z0,IRON));
        slope(m,x-.13F,x+.13F,h0-.24F,h1-.24F,z0,z1,IRON,IRON);
    }

    private static void lamp(VaultMesh m,float x,float z,float top,float y) {
        m.lamp(x,y-.37F,z);
        m.frieze(x-.09F,x+.09F,y+.33F,top,z-.09F,z+.09F,BRASS,IRON);
        m.band(x,z,.24F,y+.58F,.78F,y+.05F,EDGE,0x19262a,12);
        m.band(x,z,.78F,y+.05F,.81F,y-.08F,IRON,BRASS,12);
        m.band(x,z,.81F,y-.08F,.24F,y+.14F,0xe08738,0xffe6a1,12);
        m.band(x,z,.26F,y+.12F,.26F,y-.39F,0xffc258,0xfff3cf,8);
        m.band(x,z,.26F,y-.39F,0,y-.49F,0xfff3cf,0xffc258,8);
    }

    static int light(int x, int y, int z) {
        float u = Math.floorMod(x+3,16)-8;
        float window = pool((z-AISLE)/11F,0);
        float beam = Math.max(0,1.3F-Math.abs(Math.floorMod(x-1,8)-4));
        int cold = mix(0x5d718a,0xb4e3fb,window*(1-.18F*beam));
        float warmth = pool(u/7.8F,(z-AISLE)/7F);
        return mix(cold,0xffdb9c,warmth*(y<=-4 ? .88F : .69F));
    }
}
