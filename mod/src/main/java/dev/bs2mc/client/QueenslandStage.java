package dev.bs2mc.client;

import static dev.bs2mc.client.GreatHall.*;
import static dev.bs2mc.client.LightMath.*;
import static dev.bs2mc.client.VaultMesh.*;

/** The Queen's chessboard foyer, theatre and circus. Upper scenery clears the original transfer routes. */
final class QueenslandStage {
    private QueenslandStage() {}

    static void foyer(VaultMesh m) {
        // A barrel of leaded panes, springing above the two walkable side landings.
        for (int i=0;i<24;i++) {
            float a=(i-12)/12F,b=(i-11)/12F;
            float x=39+a*39,right=39+b*39;
            float y=21+12*(1-a*a),h=21+12*(1-b*b);
            int sky=mix(0x706185,0x211c38,Math.abs(a));
            int next=mix(0x706185,0x211c38,Math.abs(b));
            for (int z=0;z<70;z+=10) {
                m.face(p(x,y,z,sky),p(right,h,z,next),p(right,h,z+10,next),p(x,y,z+10,sky));
                m.face(p(x,y-.08F,z,0x231730),p(right,h-.08F,z,0x231730),
                        p(right,h-.08F,z+.35F,0xa5734c),p(x,y-.08F,z+.35F,0xa5734c));
                m.face(p(x,y-.14F,z,0x1b1123),p(x+.13F,y-.14F,z,0x1b1123),
                        p(x+.13F,y-.14F,z+10,0x442d30),p(x,y-.14F,z+10,0x442d30));
            }
            for (int z : new int[]{0,70}) {
                int colour= i%3==0 ? 0x511830:0x331325;
                m.face(p(x,5.96F,z,colour),p(right,5.96F,z,colour),p(right,h,z,0x110e1f),p(x,y,z,0x110e1f));
            }
        }
        m.along(0,5.96F,21,0,70,0x552139,0x1b1423);
        m.along(78,5.96F,21,0,70,0x552139,0x1b1423);
        // Arched curtains over the entrance and the far side of the chessboard.
        for (int sign : new int[]{-1,1}) {
            float z=35+34.8F*sign;
            for (int i=-20;i<20;i++) {
                float a=i*1.9F,b=a+1.9F;
                float base=23-9*a*a/1444, end=23-9*b*b/1444;
                int tint=i%2==0?0x79192d:0x4c1021;
                float u=39+a,v=39+b;
                m.face(p(u,base,z,tint),p(v,end,z,tint),p(v,end+6,z,0x220e26),p(u,base+6,z,0x220e26));
                m.face(p(u,base,z-sign*.1F,0xd78e50),p(v,end,z-sign*.1F,0xc17b4c),
                        p(v,end+.36F,z-sign*.1F,0x5c361c),p(u,base+.36F,z-sign*.1F,0x5c361c));
            }
            for (int i=0;i<4;i++) m.chandelier(39+sign*18,16+13*i,30.5F,14,2.4F);
        }
    }

    static void theatre(VaultMesh m) {
        m.flat(0,70,21,0,80,0x281127,0x100d17);
        for (int sign : new int[]{-1,1}) {
            int side=35+sign*29;
            m.along(side,7.99F,21,0,80,0x471329,0x140e1d);
            m.frieze(side-1,side+1,9.1F,9.8F,12,74,0x522623,0xb37742);
            for (int z=16;z<=72;z+=8) {
                m.frieze(side-.9F,side+.9F,8,21,z-.8F,z+.8F,0x321331,0x180f1d);
                m.frieze(side-1,side+1,16,16.5F,z-.9F,z+.9F,0x502f22,0xc58245);
                float lamp=side-sign*1.05F;
                m.along(lamp,10,12,z-.28F,z+.28F,0xffd480,0x9e5733);
            }
        }
        m.across(0,70,5.96F,21,0,0x380d21,0x0d0915);
        m.across(0,70,5.96F,21,80,0x380d21,0x0d0915);
        for (int z=10;z<80;z+=10) {
            m.frieze(0,70,20.18F,21,z-.36F,z+.36F,0x3c2330,0x5a2d2d);
            m.flat(0,70,20.14F,z-.08F,z+.08F,0x815338,0x421a21);
        }
        // Scalloped pelmet and footlights above the back of the stage.
        for (int i=0;i<56;i++) {
            float x=i+7, bottom=12.8F+1.7F*cos(i,14), next=12.8F+1.7F*cos(i+1,14);
            float z=12.8F+.24F*(i%2), end=12.8F+.24F*((i+1)%2);
            m.face(p(x,bottom,z,0xa01e38),p(x+1,next,end,0x610d25),
                    p(x+1,21,end,0x290d1a),p(x,21,z,0x5b1730));
            m.face(p(x,bottom,z+.04F,0xf5c777),p(x+1,next,end+.04F,0x946432),
                    p(x+1,next+.34F,end+.04F,0x523023),p(x,bottom+.34F,z+.04F,0xc49255));
        }
        for (int i=10;i<62;i+=4)
            m.frieze(i-.34F,i+.34F,10,10.64F,13,13.42F,0xffd387,0x906439);
        m.frieze(6,64,10.64F,11.02F,12,13.5F,0x372126,0x94633b);
        for (int z=32;z<=64;z+=16) m.chandelier(35,z,21,12.7F,4.35F);
    }

    static void circus(VaultMesh m) {
        // A stretched canvas with an alternating broad stripe and a thin folded hem. Radius follows the
        // rectangular drum so there is no hole in the corners above the curtain.
        int n=48;
        for (int i=0;i<n;i++) {
            float x=cos(i,n), z=sin(i,n), u=cos(i+1,n),v=sin(i+1,n);
            float r=1/Math.max(Math.abs(x),Math.abs(z)), t=1/Math.max(Math.abs(u),Math.abs(v));
            float a=x*r*24, b=z*r*21, c=u*t*24, d=v*t*21;
            int fabric = i/3%2==0?0x891c3b:0x44326e;
            int dark=mix(fabric,0x100c21,.44F);
            for (int j=0;j<4;j++) {
                float s=j*.25F,f=s+.25F;
                float high=25-20*s+7*s*s,low=25-20*f+7*f*f;
                int lo=i%3==0?dark:fabric,hi=i%3==2?dark:fabric;
                m.face(p(25+a*s,high,22+b*s,lo),p(25+c*s,high,22+d*s,hi),
                        p(25+c*f,low,22+d*f,mix(hi,0x160c1e,.27F)),
                        p(25+a*f,low,22+b*f,mix(lo,0x160c1e,.27F)));
            }
            m.face(p(25+a,12,22+b,0x201029),p(25+c,12,22+d,0x201029),
                    p(25+c,6,22+d,0x421032),p(25+a,6,22+b,0x421032));
            if (i%3==0) {
                for (int j=0;j<4;j++) {
                    float s=j*.25F,f=s+.25F;
                    float high=24.86F-20*s+7*s*s,low=24.86F-20*f+7*f*f;
                    m.face(p(25+a*s,high,22+b*s,0x503229),p(25+a*s-z*.13F,high,22+b*s+x*.13F,0xa26b39),
                            p(25+a*f-z*.13F,low,22+b*f+x*.13F,0xa26b39),p(25+a*f,low,22+b*f,0x503229));
                }
            }
        }
        m.band(25,22,0,24,3,21.6F,0x300e23,0xb57843,16);
        m.band(25,22,3,21.6F,3,21,0xe3aa5e,0x573720,16);
        m.band(25,22,9,15.2F,9,14.8F,0xcb863b,0x4a2d22,32);
        for (int i=0;i<24;i++) {
            float x=cos(i,24),z=sin(i,24);
            if (i%3==0) m.face(p(25+x*3,21,22+z*3,0x562b23),p(25+x*3.1F,21,22+z*3.1F,0xe4b87b),
                    p(25+x*9.1F,15.05F,22+z*9.1F,0xb8905a),p(25+x*9,15.05F,22+z*9,0x482325));
            float a=25+x*9,b=22+z*9;
            int bulb=switch(i%3) {case 0 -> 0xffc087; case 1 -> 0xff7c65; default -> 0xbba0ff;};
            m.frieze(a-.13F,a+.13F,14.25F,14.8F,b-.13F,b+.13F,bulb,0xc58a44);
        }
    }

    static int light(GreatHall hall, int x, int y, int z) {
        if (hall==CIRCUS) {
            float spot=pool((x-25)/13F,(z-21)/12F);
            return mix(0x9a85b8,0xffd999,spot);
        }
        if (hall==THEATRE) {
            float aisle=pool((x-35)/17F,(Math.floorMod(z+8,16)-8)/11F);
            float stage=pool((x-35)/36F,(z-16)/15F);
            return mix(mix(0x836788,0xd7b5a5,aisle),0xffedbf,stage);
        }
        float window=pool((x-39)/17F,0);
        float beam=Math.abs(Math.floorMod(z,10)-5)/5F;
        float lamp=pool((Math.abs(x-39)-18)/12F,(Math.floorMod(z+3,13)-6)/11F);
        return mix(mix(0xa7889f,0xe9e5ff,window*(1-.45F*beam)),0xffdeb1,lamp);
    }
}
