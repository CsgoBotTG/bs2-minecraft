package dev.bs2mc.client;

import static dev.bs2mc.client.VaultMesh.p;

/** Hot service trenches below the original open grates. No pieces intersect the walking surface. */
final class Slaughterhouse {
    private static final int RUST=0x663124, HOT=0xc05429, IRON=0x281e21;

    private Slaughterhouse() {}

    static void corridors(VaultMesh m) {
        trench(m,true,10,89,34);
        trench(m,true,78,140,29);
        trench(m,false,36,60,74);
        trench(m,false,12,32,12);
        // The narrow boiler passages are four blocks high. Keep all fittings tight to the ceiling.
        service(m,true,18,53,34);
        service(m,true,91,140,29);
        service(m,false,38,60,74);
        service(m,false,12,31,12);
    }

    private static void service(VaultMesh m, boolean east, int from, int to, int centre) {
        for (int side : new int[]{-1,1}) {
            float u=centre+side*1.6F;
            tube(m,east,from,to,u,3.69F,.19F,0x281e20,0xad6d43);
            for (float j=from+.5F;j<to-.4F;j+=5)
                tube(m,east,j,j+.27F,u,3.69F,.26F,0x171719,0x665342);
        }
        for (int j=from+3;j<to;j+=10) {
            float x=east?j:centre,z=east?centre:j;
            float w=east?.14F:2,d=east?2:.14F;
            m.frieze(x-w,x+w,3.34F,3.47F,z-d,z+d,0x251d1d,0x64473e);
            m.frieze(x-w,x+w,3.46F,4,z-d,z-d+.12F,0x32221e,0x64473e);
            m.frieze(x-w,x+w,3.46F,4,z+d-.12F,z+d,0x32221e,0x64473e);
        }
    }

    private static void trench(VaultMesh m, boolean east, int from, int to, float u) {
        if (east) m.flat(from,to,-9.6F,u-6,u+6,0x180f18,0x762619);
        else m.flat(u-6,u+6,-9.8F,from,to,0x662016,0x210f13);
        tube(m,east,from,to,u-1.6F,-5,.82F,IRON,RUST);
        tube(m,east,from,to,u+1,-6.8F,1.3F,0x241011,HOT);
        for (int j=from;j<to;j+=8) {
            float x=east?j:u,z=east?u:j;
            float w=east?.21F:3.6F,d=east?3.6F:.21F;
            m.flat(x-w,x+w,-3.15F,z-d,z+d,0x482521,0x170e0e);
            m.frieze(x-w,x+w,-4,-3.15F,z-d,z+d,IRON,RUST);
            tube(m,east,j,j+.47F,u+1,-6.8F,1.49F,IRON,0x572a20);
        }
    }

    static void foundry(VaultMesh m) {
        trench(m,true,0,76,33);
        trench(m,false,65,80,85);
        // On the open side of the gantry the hot line descends to a bank of furnaces.
        m.flat(-18,112,-23,-24,42,0x210e18,0x8c2613);
        for (int i=0;i<8;i++) {
            float x=-4+13*i,z=1+(i%3)*3,top=9+(i*11)%16;
            int n=12;
            m.band(x,z,5,-23,5,top,0x4c1d16,0x2d161b,n);
            m.band(x,z,5,top,2,top+3,0x221318,0x52241a,n);
            m.band(x,z,2,top+3,2,top+11,0x411916,0x231217,n);
            for (float y : new float[]{-8,-2,top-1.7F}) {
                m.band(x,z,5.08F,y,5.08F,y+.5F,0x26131b,RUST,n);
                m.band(x,z,5.08F,y+.5F,5.08F,y+.72F,HOT,0x672614,n);
            }
            for (int j=-1;j<=1;j++) {
                float u=x+1.6F*j,front=z+(j==0?5.12F:4.9F);
                m.across(u-.48F,u+.48F,-7,-2.16F,front,0xb42f11,0x572014);
                m.across(u-.24F,u+.24F,-6.9F,-4.71F,front+.03F,0xffbc47,0xd64414);
            }
        }
        for (float y : new float[]{-2.8F,3.6F}) {
            tube(m,true,-12,110,15,y,.87F,IRON,RUST);
            for (int j=-8;j<109;j+=9) tube(m,true,j,j+.58F,15,y,1.04F,0x271417,HOT);
        }
    }

    private static void tube(VaultMesh m,boolean east,float from,float to,float u,float y,float r,int base,int high) {
        for (int i=0;i<8;i++) {
            float a=u+r*VaultMesh.cos(i,8), b=u+r*VaultMesh.cos(i+1,8);
            float h=y+r*VaultMesh.sin(i,8), k=y+r*VaultMesh.sin(i+1,8);
            int colour=LightMath.mix(base,high,i%4==1?.92F:i%4==2?.59F:.21F);
            if (east) m.face(p(from,h,a,colour),p(to,h,a,colour),p(to,k,b,colour),p(from,k,b,colour));
            else m.face(p(a,h,from,colour),p(a,h,to,colour),p(b,k,to,colour),p(b,k,from,colour));
        }
    }
}
