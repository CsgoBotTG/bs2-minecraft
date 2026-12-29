package dev.bs2mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
    MIRROR(32,64), LEVER(32,64), GATE(32,64,21,43,25,48);

    private final int w, h, left, top, right, bottom;

    EventRelief(int w, int h) { this(w,h,0,0,0,0); }

    EventRelief(int w, int h, int left, int top, int right, int bottom) {
        this.w = w;
        this.h = h;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    static EventRelief match(String sheet, int index, int width, int height) {
        EventRelief kind = switch (sheet) {
            case "!door" -> index == 2 ? LIBRARY : null;
            case "!Doorhoh1" -> index == 4 ? BRASS : null;
            case "!Doorh4" -> index == 7 ? GATE : null;
            case "!Door3" -> index == 4 ? PANEL : null;
            case "!_doors" -> index == 3 ? LUTWIDGE : null;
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

    // 65/e2 is centred *inside* the south wall. Its four stacked quads end at
    // local z=199.98. Only the artwork on this socket belongs in the aisle.
    boolean recessed(int map, double x, double z) {
        return this == MIRROR && map == 65 && Math.abs(x-7) < .001 && Math.abs(z-199) < .001;
    }

    // One cache per texture lifetime, no extra disk reads or retained pixel buffers.
    private final Map<NativeImage, Map<Integer,List<Edge>>> rims = new WeakHashMap<>();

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

    boolean submit(PoseStack stack, SubmitNodeCollector collector, MapEventRenderer.State state, int col, int row) {
        if (!(Minecraft.getInstance().getTextureManager().getTexture(state.texture) instanceof DynamicTexture texture))
            return false;
        var image = texture.getPixels();
        if (image == null) return false;
        var edges = rims.computeIfAbsent(image, key -> new HashMap<>()).computeIfAbsent(row*12+col,
                key -> outline((x,y) -> image.getPixel(col*w+x,row*h+y)));
        if (edges.isEmpty()) return true;
        int light = state.lightCoords;
        float depth = state.w / w * (this == LEVER ? 5 : 2);
        int width = image.getWidth(), height = image.getHeight();
        stack.scale(1F/visibleWidth(),1F/visibleHeight(),1);
        stack.translate(-visibleWidth()*.5F,h,0);
        collector.submitCustomGeometry(stack, RenderTypes.entityCutout(state.texture), (pose,buffer) -> {
            var mesh = new Mesh(pose,buffer,col*w,row*h,width,height,light);
            mesh.face(0,0,w,h,0,0xFF827769);
            mesh.face(0,0,w,h,depth,this == LIBRARY ? 0xFFCFC5B0 : -1);
            for (var edge : edges) mesh.edge(edge,depth);
            // The ring moves in the opening poses. Only the closed pose uses this crop.
            if (right>left && row%4==0) {
                for (int i=1;i<=3;i++) mesh.face(left,top,right,bottom,depth*(1+i*.25F),i==3 ? -1 : 0xFFA38A64);
            }
        });
        return true;
    }

    private record Mesh(PoseStack.Pose pose, VertexConsumer out, int u, int v, int width, int height, int light) {
        void face(int x,int y,int r,int b,float z,int tint) {
            point(x,b,z,tint,0,0);
            point(r,b,z,tint,0,0);
            point(r,y,z,tint,0,0);
            point(x,y,z,tint,0,0);
        }
        void edge(Edge e,float depth) {
            int tint = e.ny<0 ? 0xFFE0D9C9 : 0xFF927E6B;
            point(e.x,e.y,0,tint,e.nx,e.ny);
            point(e.endX,e.endY,0,tint,e.nx,e.ny);
            point(e.endX,e.endY,depth,tint,e.nx,e.ny);
            point(e.x,e.y,depth,tint,e.nx,e.ny);
        }
        void point(int x,int y,float z,int tint,int nx,int ny) {
            out.addVertex(pose,x,-y,z).setColor(tint)
                    .setUv((u+x-.5F*nx)/width,(v+y-.5F*ny)/height)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose,nx,-ny,nx==0 && ny==0 ? (z==0 ? -1 : 1) : 0);
        }
    }
}
