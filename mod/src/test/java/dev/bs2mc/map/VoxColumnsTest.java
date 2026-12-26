package dev.bs2mc.map;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class VoxColumnsTest {
    @Test void rangesClipBeforeShifting() {
        for (int low=-70;low<=70;low++) for (int high=-70;high<=70;high++) {
            long expected=0;
            for (int i=0;i<64;i++) if (i>=low && i<high) expected |= 1L<<i;
            assertEquals(expected,VoxColumns.span(low,high));
        }
    }

    @Test void freshAndRebuiltChunksMatchTheOriginalPerBlockRules(@TempDir Path temp) throws IOException {
        var file=temp.resolve("volumes.vox");
        try (var out=new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
            out.writeBytes("BS2V");
            for (int n : new int[]{VoxMap.VERSION, 1, 4, 3, 8, 136, 6, -8, 0}) out.writeInt(n);
            for (int i=0;i<12;i++) out.writeInt(i==0 ? VoxMap.NO_TOP : 54);
            for (int z=0;z<6;z++) for (int x=0;x<8;x++) {
                if (x==7 || z==5) {
                    out.writeShort(0);
                } else {
                    out.writeShort(2);
                    out.writeShort(-8);
                    out.writeShort(x==5 ? 54 : 67);
                    out.writeShort(76);
                    out.writeShort(125);
                }
            }
            out.writeInt(0); // Invisible walls may have no faces but must remain solid.
            out.writeInt(5);
            for (int[] q : new int[][]{{7,55,2,0},{7,55,2,2},{5,56,2,0},{2,55,2,2},{1,127,0,2}}) {
                out.writeShort(q[0]); out.writeShort(q[1]); out.writeShort(q[2]);
                out.writeShort(0); out.writeByte(q[3]);
                for (int k=0;k<23;k++) out.writeFloat(0);
            }
        }
        var v=VoxMap.loadForBuild(file);
        assertEquals(5,v.free.size());
        for (int step : new int[]{1,31,48,64,1000}) {
            var partial = new VoxColumns(v);
            int[] seen = {0};
            VoxColumns.Visitor collect = (x,z,base) -> {
                int expected = seen[0]++;
                assertEquals(expected % (v.sx*v.sz),z*v.sx+x);
                assertEquals(v.y0+64*(expected/(v.sx*v.sz)),base);
                partial.column(x,z,false,false);
            };
            while (!partial.advance(step,collect)) assertEquals(0,seen[0]%step);
            assertEquals(3*v.sx*v.sz,seen[0]);
            assertTrue(partial.advance(step,(x,z,base) -> fail("Replayed column")));
        }
        var plan=new VoxColumns(v);
        int end=v.y0+v.sy+MapBuilder.CLEAR;
        for (int base=v.y0;base<end;base+=64) {
            plan.slice(base,end);
            for (int z=0;z<v.sz;z++) for (int x=0;x<v.sx;x++) for (boolean old : new boolean[]{true,false}) {
                int top=v.top(x/2,z/2);
                boolean blocked=x>=4 || z<2;
                long todo=plan.column(x,z,blocked,old);
                for (int i=0;i<64;i++) {
                    int y=base+i;
                    long bit=1L<<i;
                    if (y>=end) {
                        assertEquals(0,todo&bit);
                        continue;
                    }
                    boolean solid=v.isSolid(x,y,z);
                    boolean tile=solid && !(v.isSolid(x-1,y,z)&&v.isSolid(x+1,y,z)
                            && v.isSolid(x,y-1,z)&&v.isSolid(x,y+1,z)&&v.isSolid(x,y,z-1)&&v.isSolid(x,y,z+1));
                    boolean shut=!solid && blocked && top!=VoxMap.NO_TOP && y>top && y<=top+MapBuilder.SHUT;
                    boolean prop=false,lit=false;
                    for (var q : v.free) if (!solid && q.x()==x && q.y()==y && q.z()==z) {
                        prop=true;
                        lit |= q.lit();
                    }
                    assertEquals(old || tile || shut || prop,(todo&bit)!=0);
                    assertEquals(tile,(plan.tiles&bit)!=0);
                    assertEquals(shut,(plan.barriers&bit)!=0);
                    assertEquals(prop,(plan.scenery&bit)!=0);
                    if (prop) assertEquals(lit,plan.lit(x,y,z));
                }
            }
        }
    }
}
