package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bs2mc.entity.DoorFrame;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Solid edges follow the active frame, including holes and partially opened leaves. */
enum EventRelief {
    LIBRARY(32,32,25,15,31,21), BRASS(32,64,24,39,28,44),
    PANEL(32,64,2,37,5,42), LUTWIDGE(96,96,55,39,62,47),
    FRAMED(96,96), MIRROR(32,64), LEVER(32,64), GATE(32,64,21,43,25,48);

    private final int w, h, left, top, right, bottom;
    private final List<Edge> handleEdges;

    EventRelief(int w, int h) { this(w,h,0,0,0,0); }

    EventRelief(int w, int h, int left, int top, int right, int bottom) {
        this.w = w;
        this.h = h;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        handleEdges = right<=left ? List.of() : List.of(
                new Edge(left,top,right,top,0,-1), new Edge(left,bottom,right,bottom,0,1),
                new Edge(left,top,left,bottom,-1,0), new Edge(right,top,right,bottom,1,0));
    }

    static EventRelief match(String sheet, int index, int width, int height) {
        EventRelief kind = switch (sheet) {
            case "!door" -> index == 2 ? LIBRARY : null;
            case "!Doorhoh1" -> index == 4 ? BRASS : null;
            case "!Doorh4" -> index == 7 ? GATE : null;
            case "!Door3" -> index == 4 ? PANEL : null;
            case "!_doors" -> index == 3 ? LUTWIDGE : DoorFrame.of(sheet,index) != null ? FRAMED : null;
            case "!_switches" -> index == 1 ? LEVER : null;
            case "!$Shadow-Mirror(Ace)", "!$Shadow-Mirror-Parts1(Ace)" -> index == 0 ? MIRROR : null;
            default -> null;
        };
        if (kind == null) return null;
        int sets = kind == MIRROR ? 1 : 4;
        return width == kind.w * 3 * sets && height == kind.h * (sets == 1 ? 4 : 8) ? kind : null;
    }

    // 51/e3 has a two-by-four opening. The same sheet also decorates other
    // maps (including the repeated gates of 408) with different clearances.
    boolean fitsGate(int map, double x, double z) {
        return this == GATE && map == 51 && Math.abs(x-47) < .001 && Math.abs(z-118.02) < .01;
    }

    // Seven transparent rows over the lintel and one empty column to its
    // right are common to all twelve poses. Keep the sill and centre fixed.
    int visibleHeight() { return this == GATE ? 57 : h; }
    int visibleWidth() { return this == GATE ? 31 : w; }

    // Gallery 65/e2 sits in a visual recess in a blocked tile. Sample light outside it.
    boolean recessed(int map, double x, double z) {
        return this == MIRROR && map == 65 && Math.abs(x-7) < .001 && Math.abs(z-199) < .001;
    }

    // One cache per texture lifetime, no extra disk reads or retained pixel buffers.
    private final Map<NativeImage, Map<Integer,List<Section>>> rims = new WeakHashMap<>();

    record Edge(int x, int y, int endX, int endY, int nx, int ny) {}

    List<Edge> outline(IntBinaryOperator pixel) {
        boolean[][] solid = new boolean[h+2][w+2];
        for (int y=0; y<h; y++) for (int x=0; x<w; x++)
            solid[y+1][x+1] = (pixel.applyAsInt(x,y) >>> 24) >= 26;
        List<Edge> edges = new ArrayList<>();
        // Merge contiguous runs along each boundary. Never sample outside this frame.
        for (int y=0; y<=h; y++) {
            for (int x=0; x<w;) {
                if (solid[y][x+1] == solid[y+1][x+1]) { x++; continue; }
                int start=x;
                boolean upper=solid[y][x+1];
                do { x++; } while (x<w && solid[y][x+1]==upper && solid[y+1][x+1]!=upper);
                edges.add(new Edge(start,y,x,y,0,upper ? 1 : -1));
            }
        }
        for (int x=0; x<=w; x++) {
            for (int y=0; y<h;) {
                if (solid[y+1][x] == solid[y+1][x+1]) { y++; continue; }
                int start=y;
                boolean west=solid[y+1][x];
                do { y++; } while (y<h && solid[y+1][x]==west && solid[y+1][x+1]!=west);
                edges.add(new Edge(x,start,x,y,west ? 1 : -1,0));
            }
        }
        return List.copyOf(edges);
    }

    record Section(int top, int bottom, float back, float front, List<Edge> edges) {}

    // All four poses share the same socket. Trim the shaft at the end of
    // the grip in this row, including when the handle is in mid travel.
    List<Section> sections(int row, IntBinaryOperator pixel) {
        if (this != LEVER) return List.of(new Section(0,h,0,2,outline(pixel)));
        int grip = switch (row) {
            case 0 -> 35;
            case 1 -> 33;
            case 2 -> 34;
            default -> 38;
        };
        return List.of(section(0,grip,1,6,pixel), section(grip,46,2.5F,4.5F,pixel),
                section(46,h,0,7,pixel));
    }

    private Section section(int top, int bottom, float back, float front, IntBinaryOperator pixel) {
        return new Section(top,bottom,back,front,
                outline((x,y) -> y>=top && y<bottom ? pixel.applyAsInt(x,y) : 0));
    }

    // All three closed frames have opaque metal within this crop. Preserve
    // the relief depth and close the sides instead of stacking floating copies.
    List<Edge> handle(int row) {
        return row%4==0 ? handleEdges : List.of();
    }

    boolean submit(PoseStack stack, SubmitNodeCollector collector, MapEventRenderer.State state, int col, int row) {
        if (!(Minecraft.getInstance().getTextureManager().getTexture(state.texture) instanceof DynamicTexture texture))
            return false;
        var image = texture.getPixels();
        if (image == null) return false;
        var parts = rims.computeIfAbsent(image, key -> new HashMap<>()).computeIfAbsent(row*12+col,
                key -> sections(row,(x,y) -> image.getPixel(col*w+x,row*h+y)));
        int light = state.lightCoords;
        float unit = state.w / w;
        int width = image.getWidth(), height = image.getHeight();
        stack.scale(1F/visibleWidth(),1F/visibleHeight(),1);
        stack.translate(-visibleWidth()*.5F,h,0);
        collector.submitCustomGeometry(stack, RenderTypes.entityCutout(state.texture), (pose,buffer) -> {
            var mesh = new Mesh(pose,buffer,col*w,row*h,width,height,light);
            for (var part : parts) {
                if (part.edges.isEmpty()) continue;
                float back = unit*part.back, front = unit*part.front;
                mesh.face(0,part.top,w,part.bottom,back,0xFF827769,true);
                mesh.face(0,part.top,w,part.bottom,front,this == LIBRARY ? 0xFFCFC5B0 : -1,false);
                for (var edge : part.edges) mesh.edge(edge,back,front);
            }
            // The ring moves in the opening poses. Only the closed pose uses this crop.
            var rim = handle(row);
            if (!rim.isEmpty()) {
                mesh.face(left,top,right,bottom,3.5F*unit,-1,false);
                for (var edge : rim) mesh.edge(edge,2*unit,3.5F*unit);
            }
        });
        return true;
    }

    private record Mesh(PoseStack.Pose pose, VertexConsumer out, int u, int v, int width, int height, int light) {
        void face(int x,int y,int r,int b,float z,int tint,boolean back) {
            int side = back ? -1 : 1;
            if (back) { int left=x; x=r; r=left; }
            point(x,b,z,tint,0,0,side);
            point(r,b,z,tint,0,0,side);
            point(r,y,z,tint,0,0,side);
            point(x,y,z,tint,0,0,side);
        }
        void edge(Edge e,float back,float front) {
            int tint = e.ny<0 ? 0xFFE0D9C9 : 0xFF927E6B;
            // The outline walks left to right and down. Reverse the top
            // and east strips so winding agrees with their outward normal.
            if (e.ny<0 || e.nx>0) { float z=front; front=back; back=z; }
            point(e.x,e.y,back,tint,e.nx,e.ny,0);
            point(e.endX,e.endY,back,tint,e.nx,e.ny,0);
            point(e.endX,e.endY,front,tint,e.nx,e.ny,0);
            point(e.x,e.y,front,tint,e.nx,e.ny,0);
        }
        void point(int x,int y,float z,int tint,int nx,int ny,int nz) {
            out.addVertex(pose,x,-y,z).setColor(tint)
                    .setUv((u+x-.5F*nx)/width,(v+y-.5F*ny)/height)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose,nx,-ny,nz);
        }
    }
}
