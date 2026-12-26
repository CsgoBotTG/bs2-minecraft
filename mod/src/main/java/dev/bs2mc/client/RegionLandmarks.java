package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Row;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Fixed scenery outside the playfield. Unlike the sky these silhouettes have parallax. */
final class RegionLandmarks {
    private final List<Panel> panels = new ArrayList<>();
    private final Region palette;

    private RegionLandmarks(Region region) {
        palette = region;
    }

    static List<Panel> build(int id, int width, int length) {
        var scene = new RegionLandmarks(Region.at(id));
        // North-facing transfers 33/e3, 35/e7, 36/e7, 41/e6, 46/e3, 57/e23 and 9/e13.
        switch (id) {
            case 33 -> scene.cathedral(73);
            case 35 -> scene.castle(7);
            case 36 -> scene.castle(23);
            case 41 -> scene.manor(31);
            case 46 -> {
                scene.castle(29);
                scene.lowerTowers(width, length);
            }
            case 96 -> {
                if (width==110 && length==80) Slaughterhouse.foundry(new VaultMesh(scene.panels));
            }
            case 57 -> scene.castle(31);
            case 9 -> scene.college(37);
            // The same skyline from the street and the corresponding roof.
            case 347,409 -> scene.college(33);
            case 349,410 -> scene.cathedral(9);
            case 352 -> scene.castle(25);
            case 26, 201, 13, 37, 64, 25, 86 -> scene.water(id,width,length);
            default -> { return List.of(); }
        }
        return List.copyOf(scene.panels);
    }

    private Row wall(float z) {
        return new Row(panels,true,z,palette.near);
    }

    private void rect(float x, float z, float w, float y, float top, int colour) {
        wall(z).strip(x-w/2,w,y,top,top,colour,colour);
    }

    private void spire(float x, float z, float w, float eaves, float apex, int colour) {
        var row = wall(z);
        row.strip(x-w/2,w/2,eaves,eaves,apex,colour,colour);
        row.strip(x,w/2,eaves,apex,eaves,colour+0x090509,colour+0x090509);
    }

    private void tower(float x, float z, float w, float h, float peak) {
        int base = palette.near, top = base + 0x090510;
        wall(z).strip(x-w/2,w,-16,h,h,base,top);
        rect(x,z+.1F,w+1,h-1,h,base);
        rect(x,z+.1F,w+.5F,h-8,h-7.5F,base);
        for (int i=-1; i<=1; i++) {
            float cx = x+i*w*.24F;
            int pane = i==0 ? 0xFF9A715E : base-0x050405;
            rect(cx,z+.2F,w*.09F,h-6,h-3,pane);
            spire(cx,z+.2F,w*.09F,h-3,h-2,pane);
        }
        spire(x,z,w+2,h,h+peak,base);
        rect(x,z+.1F,.58F,h+peak-1,h+peak+2.6F,base);
    }

    private void cathedral(float x) {
        tower(x,-35,12,30,22);
        for (int d : new int[]{-1,1}) {
            tower(x+d*13,-23,8,24,16);
            tower(x+d*21,-20,4,13,7);
            rect(x+d*13,-22.5F,3,41,41.65F,palette.near);
        }
        rect(x,-18,20,-16,16,palette.near);
        spire(x,-18,22,16,27,palette.near);
        // Rose window with stone mullions.
        for (int i=-7; i<=7; i++) {
            float w = (float)Math.sqrt(56-i*i)*.8F;
            rect(x,-17.5F,w,16+i*.4F,16+(i+1)*.4F,0xFF836477);
        }
        rect(x,-17,.45F,13,20,palette.near);
        rect(x,-17,6,16,16.4F,palette.near);
    }

    private void castle(float x) {
        tower(x,-44,14,39,19);
        for (int d : new int[]{-1,1}) {
            tower(x+13*d,-36,8,28,17);
            tower(x+24*d,-24,11,21,13);
            tower(x+7*d,-16,6,18,11);
        }
        rect(x,-20,47,-16,13,palette.near);
        for (int i=-7; i<=7; i++) rect(x+3*i,-20,1.7F,13,14.7F,palette.near);
        wall(-43.9F).strip(x,7,58,60,58.4F,0xFF94364D,0xFF94364D);
    }

    /** The approach to Queensland is high above the fair. Distant buildings extend
     * down into the haze on both sides, beyond the playable bridge and balloons. */
    private void lowerTowers(int width, int length) {
        var random = new Random(46);
        for (int side : new int[]{-1,1}) {
            float edge = side<0 ? 0 : width;
            for (int i=0;i<9;i++) {
                float centre = -32+(length+52)*i/8F, end = centre+9;
                float x = edge+side*(4+random.nextInt(16));
                float h = random.nextInt(19)-14;
                int top=palette.near+0x090510;
                var row = new Row(panels,false,x,top);
                row.strip(centre,end-centre,-72,h,h,0xff121121,top);
                row.strip(centre-1,5.5F,h,h,h+6,top,0xff171228);
                row.strip(centre+4.5F,5.5F,h,h+6,h,0xff29203b,0xff171228);
                row.strip(centre+4.27F,.46F,h+5,h+9,h+9,top,top);
                var windows = new Row(panels,false,x-side*.1F,top);
                for (int k=0;k<6;k++) for (int j=0;j<3;j++) {
                    if (random.nextInt(3)==0) continue;
                    float y=h-5-5*k;
                    int tint= random.nextInt(4)==0 ? 0xffc48b51 : 0xff564268;
                    windows.strip(centre+1+j*2.9F,.9F,y,y+2,y+2,0xff382545,tint);
                }
            }
        }
    }

    private void manor(float x) {
        rect(x,-19,44,-12,16,palette.near);
        spire(x,-19,46,16,24,palette.near);
        for (int d : new int[]{-1,1}) {
            tower(x+16*d,-15,6,19,10);
            rect(x+10*d,-17,2,18,26,palette.near);
        }
        for (int i=-4; i<=4; i++) rect(x+i*3,-18,1,11,14,i%3==0 ? 0xFF885949 : palette.far);
    }

    private void college(float x) {
        rect(x,-29,41,-16,15,palette.near);
        for (int i=-8; i<=8; i++) rect(x+i*2,-28,1,10,14,i%5==1 ? 0xFF715650 : 0xFF0F1220);
        for (int i=0; i<20; i++) {
            float w = (float)Math.sqrt(400-i*i)*1.3F;
            rect(x,-29,w,15+i*.6F,15+(i+1)*.6F,palette.near+0x070817);
        }
        rect(x,-28,3,26,29,palette.near);
        rect(x,-28,.5F,29,34,palette.near);
        for (int d : new int[]{-1,1}) tower(x+d*21,-19,7,20,11);
    }

    private void water(int id, int width, int length) {
        int coast = switch (palette) {
            case SHORE -> 0xFF3D808C;
            case TEARS -> 0xFF81182E;
            default -> 0xFF253E48;
        };
        // At Billingsgate the brown waterfront is raised above the waterline.
        if (id == 25 || id == 86) {
            sheet(true,length,1,-80,width+80,-1,coast);
            return;
        }
        sheet(false,0,-1,-80,length+80,0,coast);
        if (id == 201) sheet(false,width,1,-80,length+80,0,coast);
        if (id == 37 || id == 64 || id == 13) sheet(true,length,1,0,width,0,coast);
        if (id == 13) sheet(true,0,-1,0,width,0,coast);
    }

    private void sheet(boolean alongX, float depth, int direction, int from, int to, int level, int coast) {
        float y = level-.015F;
        var edge = new Row(panels,alongX,depth,0);
        var far = new Row(panels,alongX,depth+direction*80,0);
        panels.add(new Panel(edge.at(from,y,coast),edge.at(to,y,coast),
                far.at(to,y,palette.near),far.at(from,y,palette.near)));
        var random = new Random(from+to+direction);
        for (int i=0; i<(to-from)*2; i++) {
            float x = from+random.nextFloat()*(to-from-3);
            float d = depth+direction*(.3F+random.nextFloat()*24);
            float w = random.nextFloat()*2+.5F;
            var a = new Row(panels,alongX,d,0);
            var b = new Row(panels,alongX,d+direction*.16F,0);
            int tint = coast+(i%3==0 ? 0x162023 : 0x060B0B);
            panels.add(new Panel(a.at(x,y+.02F,tint),a.at(x+w,y+.02F,tint),
                    b.at(x+w*.7F,y+.02F,tint),b.at(x+.2F,y+.02F,tint)));
        }
    }
}
