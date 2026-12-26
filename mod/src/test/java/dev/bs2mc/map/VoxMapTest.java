package dev.bs2mc.map;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class VoxMapTest {
    @Test void packDiscoveryReadsLongSpriteTablesWithoutTerrain(@TempDir Path temp) throws IOException {
        Path file = temp.resolve("Map045.vox");
        String[] names = new String[1024];
        try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
            out.writeBytes("BS2V");
            for (int n : new int[]{VoxMap.VERSION, 45, 32, 16, 64, 3, 32, -2, names.length}) out.writeInt(n);
            for (int i = 0; i < names.length; i++) {
                names[i] = "t/tile" + i;
                out.writeUTF(names[i]);
                out.writeInt(32);
                out.writeInt(32);
            }
        }
        assertArrayEquals(names, VoxMap.spriteNames(file));
        assertThrows(IOException.class, () -> VoxMap.load(file));
    }

    @Test void readsUnalignedFacesAcrossInflatedBufferBoundaries(@TempDir Path temp) throws IOException {
        Path file = temp.resolve("Map161.vox");
        int count = 2048;
        try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
            out.writeBytes("BS2V");
            for (int n : new int[]{VoxMap.VERSION, 161, 32, 16, 64, 3, 32, -2, 1}) out.writeInt(n);
            out.writeUTF("t/a");
            out.writeInt(32);
            out.writeInt(32);
            for (int i = 0; i < count/4; i++) out.writeInt(-1);
            for (int i = 0; i < count; i++) {
                out.writeShort(1);
                out.writeShort(-2);
                out.writeShort(0);
            }
            out.writeInt(count);
            for (int i = 0; i < count; i++) {
                out.writeShort(i % 64);
                out.writeShort(-1);
                out.writeShort(i / 64);
                out.writeByte(1);
                out.writeByte(1);
                out.writeShort(0);
                for (int k = 0; k < 8; k++) out.writeFloat(i + k / 8f);
            }
            out.writeInt(0);
        }
        var map = VoxMap.load(file);
        var server = VoxMap.loadForBuild(file);
        assertTrue(server.faces.isEmpty());
        assertArrayEquals(map.tops,server.tops);
        for (int z=0;z<map.sz;z++) for (int x=0;x<map.sx;x++)
            assertArrayEquals(map.runs(x,z),server.runs(x,z));
        assertEquals(count, map.faces.size());
        for (int i = 0; i < count; i++) {
            var f = map.faces.get(i);
            assertTrue(map.isSolid(f.x(), f.y(), f.z()));
            assertEquals(i, f.x() + 64*f.z());
            assertEquals(i + 0.875f, f.layers()[0].uv()[7]);
        }
        assertTrue(map.free.isEmpty());
    }
}
