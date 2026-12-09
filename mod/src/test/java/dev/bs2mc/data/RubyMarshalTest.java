package dev.bs2mc.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Hand-made Marshal 4.8 data: checks each type without the game's files (runs on GitHub Actions too). */
class RubyMarshalTest {
    private static byte[] bytes(Object... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(4);
        out.write(8);
        for (Object p : parts) {
            if (p instanceof String s) out.writeBytes(s.getBytes(StandardCharsets.UTF_8));
            else out.write(((Number) p).intValue());
        }
        return out.toByteArray();
    }

    @Test
    void integers() {
        assertEquals(0, RubyMarshal.load(bytes("i", 0)));
        assertEquals(5, RubyMarshal.load(bytes("i", 10)));             // small: n + 5
        assertEquals(-3, RubyMarshal.load(bytes("i", -8 & 0xFF)));      // small negative: n - 5
        assertEquals(300, RubyMarshal.load(bytes("i", 2, 0x2C, 0x01))); // 2 bytes little-endian
        assertEquals(-129, RubyMarshal.load(bytes("i", 0xFE, 0x7F, 0xFF)));
        assertEquals(1L << 40, RubyMarshal.load(bytes("l", "+", 8, 0, 0, 0, 0, 0, 1)));
    }

    @Test
    void stringsSymbolsAndLinks() {
        // ["héllo" (UTF-8), :a, :a (symlink), "héllo" (object link)]
        byte[] utf = "héllo".getBytes(StandardCharsets.UTF_8);
        Object v = RubyMarshal.load(bytes("[", 9,
                "I\"", utf.length + 5, "héllo", 6, ":", 6, "E", "T",
                ":", 6, "a", ";", 6, "@", 6));                  // symlink 1 = :a, object 1 = the string
        List<?> list = assertInstanceOf(List.class, v);
        assertEquals("héllo", list.get(0));
        assertEquals("a", list.get(1));
        assertEquals("a", list.get(2));
        assertSame(list.get(0), list.get(3));
    }

    @Test
    void binaryStringStaysBytes() {
        Object v = RubyMarshal.load(bytes("\"", 7, 0xFF, 0x00));
        assertArrayEquals(new byte[] {(byte) 0xFF, 0}, (byte[]) v);
    }

    @Test
    void hashObjectFloatAndTable() {
        // {1 => o:RPG::X{@n=1.5, @t=Table 2x1}}
        ByteArrayOutputStream table = new ByteArrayOutputStream();
        for (int x : new int[] {1, 2, 1, 1, 2}) { table.write(x); table.write(0); table.write(0); table.write(0); }
        table.write(7); table.write(0); table.write(0xF9); table.write(0xFF);   // 7, -7
        byte[] t = table.toByteArray();
        Object[] head = {"{", 6, "i", 6, "o:", 11, "RPG::X", 7, ":", 7, "@n", "f", 8, "1.5", ":", 7, "@t", "u:", 10, "Table", t.length + 5};
        Object[] all = new Object[head.length + t.length];
        System.arraycopy(head, 0, all, 0, head.length);
        for (int i = 0; i < t.length; i++) all[head.length + i] = t[i] & 0xFF;
        Map<?, ?> map = assertInstanceOf(Map.class, RubyMarshal.load(bytes(all)));
        RObject o = assertInstanceOf(RObject.class, map.get(1));
        assertEquals("RPG::X", o.className);
        assertEquals(1.5, o.d("n"));
        RTable tab = o.table("t");
        assertEquals(2, tab.xsize());
        assertEquals(7, tab.get(0, 0, 0));
        assertEquals(-7, tab.get(1, 0, 0));
        assertEquals(0, tab.get(5, 0, 0));
        assertNull(o.get("missing"));
    }
}
