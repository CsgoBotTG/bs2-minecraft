package dev.bs2mc.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Writes a small archive the way RPG Maker does (the reader's steps backwards) and reads it back. */
class Rgss3aTest {
    @TempDir
    Path tmp;

    private static byte[] u32(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    private static byte[] crypt(byte[] data, int k) {
        byte[] out = data.clone();
        for (int i = 0; i < out.length; i += 4) {
            for (int j = 0; j < 4 && i + j < out.length; j++) out[i + j] ^= (byte) (k >>> (8 * j));
            k = k * 7 + 3;
        }
        return out;
    }

    static byte[] archive(Map<String, byte[]> files) {
        int seed = 0x13572468, key = seed * 9 + 3;
        int header = 8 + 4 + 16;                          // magic, seed, terminator
        for (String n : files.keySet()) header += 16 + n.getBytes(StandardCharsets.UTF_8).length;
        ByteArrayOutputStream index = new ByteArrayOutputStream(), body = new ByteArrayOutputStream();
        int fileKey = 0xCAFE01;
        for (var e : files.entrySet()) {
            byte[] name = e.getKey().getBytes(StandardCharsets.UTF_8);
            index.writeBytes(u32((header + body.size()) ^ key));
            index.writeBytes(u32(e.getValue().length ^ key));
            index.writeBytes(u32(fileKey ^ key));
            index.writeBytes(u32(name.length ^ key));
            for (int i = 0; i < name.length; i++) name[i] ^= (byte) (key >>> (8 * (i % 4)));
            index.writeBytes(name);
            body.writeBytes(crypt(e.getValue(), fileKey));
            fileKey += 77;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("RGSSAD\0".getBytes(StandardCharsets.US_ASCII));
        out.write(3);
        out.writeBytes(u32(seed));
        out.writeBytes(index.toByteArray());
        out.writeBytes(u32(key));                         // offset 0 = end of the list
        out.writeBytes(new byte[12]);
        out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }

    @Test
    void readsBackWhatWasPacked() throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("Data\\System.rvdata2", new byte[] {4, 8, '0'});      // Marshal nil
        files.put("Graphics/Battlers/Голем.png", "not really a png, 23 b".getBytes(StandardCharsets.UTF_8));
        Path game = Files.createDirectories(tmp.resolve("BLACK SOULS II"));
        Files.write(game.resolve("Game.rgss3a"), archive(files));

        Rgss3a arc = new Rgss3a(game.resolve("Game.rgss3a"));
        assertEquals(List.of("Data/System.rvdata2", "Graphics/Battlers/Голем.png"), arc.names());
        assertArrayEquals(files.get("Graphics/Battlers/Голем.png"), arc.read("graphics/battlers/голем.png"));
        assertNull(arc.read("Data/Map001.rvdata2"));

        // GameFiles finds the archive when given the folder above the game, too
        GameFiles gf = GameFiles.open(tmp, null);
        assertTrue(gf.hasArchive());
        assertNull(gf.loadData("System"));
        assertEquals("Graphics/Battlers/Голем.png", gf.find("Graphics/Battlers", "Голем", ".png"));
    }

    @Test
    void rejectsOtherFiles() throws IOException {
        Path f = Files.write(tmp.resolve("Game.rgss3a"), "RGSSAD\0\1rest".getBytes(StandardCharsets.US_ASCII));
        assertThrows(IOException.class, () -> new Rgss3a(f));
        assertThrows(IOException.class, () -> GameFiles.open(tmp.resolve("nowhere"), null));
    }
}
