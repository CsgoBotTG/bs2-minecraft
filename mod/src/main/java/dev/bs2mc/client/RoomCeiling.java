package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import dev.bs2mc.client.CityBackdrop.Point;
import dev.bs2mc.map.MapLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Interiors with a clear span above all playable floors. Heights in blocks, measured from the exported wall tops. */
record RoomCeiling(Material material, int baseHeight, int height) {
    RoomCeiling(Material material, int height) {
        this(material,height,height);
    }

    enum Material {
        TIMBER(0x39251F,0x684834,0xFFE1A8,0xC6A28D),
        SLATE(0x222029,0x393844,0xA8CFDE,0x9CA0B9),
        IRON(0x272927,0x424945,0xB5CDC2,0xA7B3B1),
        GILT(0x322332,0x765544,0xFFCE8D,0xCDA6A5);

        final int ceiling, trim, pane, shade;
        Material(int ceiling, int trim, int pane, int shade) {
            this.ceiling = 0xFF000000 | ceiling;
            this.trim = 0xFF000000 | trim;
            this.pane = 0xFF000000 | pane;
            this.shade = 0xFF000000 | shade;
        }
    }

    static RoomCeiling at(int map) {
        return switch (map) {
            case 59,77,78,79,111,112,115,116,166 -> new RoomCeiling(Material.TIMBER,4);
            case 76,80,149,200 -> new RoomCeiling(Material.TIMBER,6);
            case 27,75 -> new RoomCeiling(Material.TIMBER,8);
            case 61 -> new RoomCeiling(Material.SLATE,4,6);
            case 62 -> new RoomCeiling(Material.SLATE,12);
            case 16,19,63,261 -> new RoomCeiling(Material.SLATE,4);
            case 119,202,252,276 -> new RoomCeiling(Material.SLATE,6);
            case 30 -> new RoomCeiling(Material.IRON,4,6);
            case 92,94,95,102,105,106 -> new RoomCeiling(Material.IRON,4);
            case 138,145,169 -> new RoomCeiling(Material.GILT,4);
            case 168,197 -> new RoomCeiling(Material.GILT,6);
            case 172 -> new RoomCeiling(Material.GILT,8);
            case 135,137,143,144,148 -> new RoomCeiling(Material.GILT,12);
            default -> null;
        };
    }

    record Lamp(int x, int z) {}

    // One light per bay, centred over an actual floor. The block mesh and the ceiling use the same positions.
    static List<Lamp> lamps(int width, int length, BiPredicate<Integer,Integer> floor) {
        var out = new ArrayList<Lamp>();
        var edges = new ArrayList<Lamp>();
        for (int z=0; z<length; z+=7) {
            for (int x=0; x<width; x+=7) {
                int best = Integer.MAX_VALUE;
                Lamp lamp = null;
                for (int v=0; v<7 && z+v<length; v++) {
                    for (int u=0; u<7 && x+u<width; u++) {
                        int d = (u-3)*(u-3)+(v-3)*(v-3);
                        if (d>=best || !floor.test(x+u,z+v)) continue;
                        best = d;
                        lamp = new Lamp((x+u)*2+1,(z+v)*2+1);
                    }
                }
                if (lamp == null) continue;
                if (best<9) out.add(lamp);
                else edges.add(lamp);
            }
        }
        // A passage may occupy only the outside columns of two adjacent bays (77).
        // Keep the original centred fittings and avoid a pair straddling the same beam.
        for (var edge : edges) {
            if (out.stream().noneMatch(l -> Math.abs(l.x-edge.x)<7 && Math.abs(l.z-edge.z)<7))
                out.add(edge);
        }
        return out;
    }

    // Keep the low span over the original corridors. Recess only the bays above
    // raised landings, including a tile of clearance around the edge of each step.
    private int roof(MapLayout map, int x, int z) {
        if (baseHeight==height) return baseHeight;
        for (int j=z/2-1; j<=z/2+7; j++) for (int i=x/2-1; i<=x/2+7; i++) {
            int top = map.top(i,j);
            if (top != MapLayout.NO_TOP && top-map.oy()+1+2.5F>baseHeight) return height;
        }
        return baseHeight;
    }

    List<Panel> build(MapLayout map) {
        var out = new ArrayList<Panel>();
        int width = map.width()*2, length = map.height()*2;
        int base = material.ceiling, trim = material.trim;
        // Cache each bay once. The empty border closes raised bays at the map edges.
        int[][] roofs = new int[(length+13)/14+2][(width+13)/14+2];
        for (int z=0; z<length; z+=14) for (int x=0; x<width; x+=14)
            roofs[z/14+1][x/14+1] = roof(map,x,z);
        for (int z=0; z<length; z+=14) {
            int end = Math.min(z+14,length);
            for (int x=0; x<width; x+=14) {
                int right = Math.min(x+14,width);
                int i=x/14+1, j=z/14+1, height=roofs[j][i];
                if (height>baseHeight) {
                    if (roofs[j-1][i]<height) fascia(out,true,z,x,right);
                    if (roofs[j+1][i]<height) fascia(out,true,end,x,right);
                    if (roofs[j][i-1]<height) fascia(out,false,x,z,end);
                    if (roofs[j][i+1]<height) fascia(out,false,right,z,end);
                }
                flat(out,x,z,right,end,height,base-0x0C0C0C,base);
                flat(out,x+.4F,z+.4F,right-.4F,end-.4F,height-.04F,base,base+0x090807);
                if (material == Material.TIMBER || material == Material.IRON) {
                    for (int seam=z+2; seam<end; seam+=2)
                        flat(out,x+.4F,seam,right-.4F,seam+.07F,height-.06F,base-0x080808,base);
                } else {
                    flat(out,x+.6F,z+.6F,right-.6F,end-.6F,height-.07F,trim,base);
                    flat(out,x+.76F,z+.76F,right-.76F,end-.76F,height-.09F,base+0x060507,base);
                }
            }
            beams(out,true,z,width,roofs);
        }
        for (int x=0; x<width; x+=14) beams(out,false,x,length,roofs);
        for (var lamp : lamps(map.width(),map.height(),(x,z) -> map.top(x,z)==map.oy()-1)) {
            int x = lamp.x(), z = lamp.z();
            float t = roofs[z/14+1][x/14+1]-.18F;
            float rim = x%14==1 || x%14==13 || z%14==1 || z%14==13 ? .70F : .85F;
            flat(out,x-rim,z-rim,x+rim,z+rim,t,trim,base);
            flat(out,x-.65F,z-.65F,x+.65F,z+.65F,t-.03F,material.pane,material.pane-0x191E20);
            for (int i=-1; i<=1; i++) {
                float a = x+i*.44F;
                flat(out,a-.04F,z-.65F,a+.04F,z+.65F,t-.06F,base,trim);
            }
        }
        if (map.mapId()==30 && width==140 && length==60)
            Slaughterhouse.corridors(new VaultMesh(out));
        return List.copyOf(out);
    }

    private void fascia(List<Panel> out, boolean horizontal, int at, int from, int end) {
        new CityBackdrop.Row(out,horizontal,at,0).strip(from,end-from,baseHeight,height,height,
                material.trim,material.ceiling);
    }

    // A straight beam needs only three panels, even across many bays.
    private void beams(List<Panel> out, boolean horizontal, int at, int span, int[][] roofs) {
        int row = at/14+1;
        int from = 0, y = horizontal ? roofs[row][1] : roofs[1][row];
        for (int end=14; end<span; end+=14) {
            int col = end/14+1;
            int next = horizontal ? roofs[row][col] : roofs[col][row];
            if (next == y) continue;
            beam(out,horizontal,at,from,end,y);
            from = end;
            y = next;
        }
        beam(out,horizontal,at,from,span,y);
    }

    private void beam(List<Panel> out, boolean horizontal, int at, int from, int end, int height) {
        float bottom = height-(horizontal ? .42F : .33F);
        int base = material.ceiling-0x101010;
        for (int d : new int[]{-1,1}) {
            float edge = at+d*.28F;
            new CityBackdrop.Row(out,horizontal,edge,0).strip(from,end-from,bottom,height,height,material.trim,base);
        }
        if (horizontal) flat(out,from,at-.28F,end,at+.28F,bottom,base,material.trim);
        else flat(out,at-.28F,from,at+.28F,end,bottom,base,material.trim);
    }

    private static void flat(List<Panel> out, float x, float z, float end, float back, float h, int a, int b) {
        out.add(new Panel(new Point(x,h,z,a), new Point(end,h,z,a), new Point(end,h,back,b), new Point(x,h,back,b)));
    }
}
