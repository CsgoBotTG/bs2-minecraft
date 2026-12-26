package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Point;
import java.util.List;

/** Unreachable parts of the architecture. Only built on changing rooms. */
record VaultMesh(List<Panel> panels, List<LanternLight.Lamp> lamps) {
    VaultMesh(List<Panel> panels) {
        this(panels, new java.util.ArrayList<>());
    }

    void lamp(float x, float y, float z) {
        lamps.add(new LanternLight.Lamp(x,y,z));
    }

    static Point p(float x, float y, float z, int rgb) {
        return new Point(x,y,z,0xff000000 | rgb);
    }

    void face(Point a, Point b, Point c, Point d) {
        panels.add(new Panel(a,b,c,d));
    }

    void flat(float x1, float x2, float y, float z1, float z2, int front, int back) {
        face(p(x1,y,z1,front),p(x2,y,z1,front),p(x2,y,z2,back),p(x1,y,z2,back));
    }

    void across(float x1, float x2, float y1, float y2, float z, int base, int top) {
        face(p(x1,y1,z,base), p(x2,y1,z,base), p(x2,y2,z,top), p(x1,y2,z,top));
    }

    void along(float x, float y1, float y2, float z1, float z2, int base, int top) {
        face(p(x,y1,z1,base), p(x,y1,z2,base), p(x,y2,z2,top), p(x,y2,z1,top));
    }

    void frieze(float x1, float x2, float y1, float y2, float z1, float z2, int low, int high) {
        along(x1,y1,y2,z1,z2,low,high);
        along(x2,y1,y2,z1,z2,low,high);
        across(x1,x2,y1,y2,z1,low,high);
        across(x1,x2,y1,y2,z2,low,high);
        flat(x1,x2,y1,z1,z2,low,low);
    }

    /** A band between two parallel rings, in the horizontal plane. */
    void band(float x, float z, float r1, float y1, float r2, float y2, int c1, int c2, int n) {
        for (int i=0;i<n;i++) {
            float a=cos(i,n), b=sin(i,n), c=cos(i+1,n), d=sin(i+1,n);
            face(p(x+a*r1,y1,z+b*r1,c1),p(x+c*r1,y1,z+d*r1,c1),
                    p(x+c*r2,y2,z+d*r2,c2),p(x+a*r2,y2,z+b*r2,c2));
        }
    }

    void chandelier(float x, float z, float top, float y, float radius) {
        lamp(x,y-.44F,z);
        int bronze=0x5d3925, gold=0xd49b55;
        frieze(x-.11F,x+.11F,y+.32F,top,z-.11F,z+.11F,bronze,gold);
        // A lit opaline bowl hangs inside the chain, visible from directly underneath.
        band(x,z,.13F,y+1.31F,.68F,y+.48F,bronze,gold,8);
        band(x,z,.68F,y+.48F,.48F,y-.08F,0xffac41,0xfff4bd,8);
        band(x,z,.48F,y-.08F,0,y-.42F,0xfff4bd,0xffc460,8);
        band(x,z,radius,y,radius,y+.29F,bronze,gold,16);
        band(x,z,radius-.16F,y,radius,y,bronze,gold,16);
        int ivory=0xfff5cc;
        for (int i=0;i<8;i++) {
            float u=cos(i,8), v=sin(i,8);
            float a=x+radius*u,b=z+radius*v;
            if (i%2==0) {
                face(p(x,y+3,z,bronze),p(x,y+3.16F,z,gold),p(a,y+.36F,b,gold),p(a,y+.13F,b,bronze));
                face(p(x-v*.07F,y+3,z+u*.07F,gold),p(a-v*.07F,y+.25F,b+u*.07F,bronze),
                        p(a+v*.07F,y+.25F,b-u*.07F,gold),p(x+v*.07F,y+3,z-u*.07F,bronze));
            }
            frieze(a-.12F,a+.12F,y+.27F,y+.98F,b-.12F,b+.12F,0xcb8d4a,ivory);
            across(a-.15F,a+.15F,y+.96F,y+1.34F,b,0xffad43,ivory);
            along(a,y+.96F,y+1.34F,b-.15F,b+.15F,0xffad43,ivory);
            float drop=i%2==0 ? 1.16F : .79F;
            face(p(a-.18F,y-.23F,b,0xe68c36),p(a,y-drop,b,ivory),
                    p(a+.18F,y-.23F,b,ivory),p(a,y+.06F,b,gold));
            face(p(a,y-.23F,b-.18F,ivory),p(a,y-drop,b,0xffb653),
                    p(a,y-.23F,b+.18F,0xf2ab4e),p(a,y+.06F,b,gold));
        }
    }

    static float cos(int i, int count) {
        return (float)Math.cos(2*Math.PI*(i%count)/count);
    }

    static float sin(int i, int count) {
        return (float)Math.sin(2*Math.PI*(i%count)/count);
    }
}
