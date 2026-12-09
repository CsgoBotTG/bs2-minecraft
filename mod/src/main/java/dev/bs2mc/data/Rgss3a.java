package dev.bs2mc.data;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * RPG Maker VX Ace's game archive {@code Game.rgss3a} (copies of the game without a Data/ folder pack everything in it).
 * Port of the VR mod's launcher class {@code Rgss3a} (launcher_source/BlacksoulsVR.cs). Nothing is unpacked to disk.
 *
 * <pre>
 * "RGSSAD\0" + version byte 3, then u32 seed: key = seed*9 + 3
 * entries (each u32 XOR key): offset (0 = end), size, fileKey, nameLength; name bytes XOR (key >> 8*(i%4))
 * file data: XOR 4 bytes at a time with k = fileKey, after each 4 bytes k = k*7 + 3
 * </pre>
 */
public final class Rgss3a {
    private record Entry(long offset, int size, int key) {}

    private final Path file;
    private final Map<String, Entry> entries = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final List<String> names = new ArrayList<>();

    public Rgss3a(Path file) throws IOException {
        this.file = file;
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            byte[] magic = new byte[8];
            in.readFully(magic);
            if (!new String(magic, 0, 6, StandardCharsets.US_ASCII).equals("RGSSAD") || magic[7] != 3)
                throw new IOException("Not an RGSS3A archive: " + file.getFileName());
            int key = u32(in) * 9 + 3;
            while (in.getFilePointer() + 16 <= in.length()) {
                int offset = u32(in) ^ key;
                if (offset == 0) break;
                int size = u32(in) ^ key;
                int fileKey = u32(in) ^ key;
                int nameLength = u32(in) ^ key;
                if (nameLength < 0 || nameLength > 4096) throw new IOException("Broken RGSS3A entry list");
                byte[] name = new byte[nameLength];
                in.readFully(name);
                for (int i = 0; i < name.length; i++) name[i] ^= (byte) (key >>> (8 * (i % 4)));
                String path = new String(name, StandardCharsets.UTF_8).replace('\\', '/');
                if (!entries.containsKey(path)) names.add(path);
                entries.put(path, new Entry(Integer.toUnsignedLong(offset), size, fileKey));
            }
        }
    }

    private static int u32(RandomAccessFile in) throws IOException {
        byte[] b = new byte[4];
        in.readFully(b);
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    /** Paths inside the archive, like {@code Data/Map001.rvdata2}, in archive order. */
    public List<String> names() {
        return Collections.unmodifiableList(names);
    }

    public boolean has(String path) {
        return entries.containsKey(path.replace('\\', '/'));
    }

    /** The real spelling of a path in the archive (lookups ignore case), or null. */
    public String canonical(String path) {
        String p = path.replace('\\', '/');
        for (String n : names) if (n.equalsIgnoreCase(p)) return n;
        return null;
    }

    /** A file's decrypted bytes, or null when the archive has no such file. */
    public byte[] read(String path) throws IOException {
        Entry e = entries.get(path.replace('\\', '/'));
        if (e == null) return null;
        byte[] data = new byte[e.size()];
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            in.seek(e.offset());
            in.readFully(data);
        }
        int k = e.key();
        for (int i = 0; i < data.length; i += 4) {
            for (int j = 0; j < 4 && i + j < data.length; j++) data[i + j] ^= (byte) (k >>> (8 * j));
            k = k * 7 + 3;
        }
        return data;
    }

    @Override
    public String toString() {
        return "Rgss3a[" + file.getFileName() + ", " + names.size() + " files]";
    }
}
