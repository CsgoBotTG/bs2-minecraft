package dev.bs2mc.data;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reader for Ruby Marshal 4.8, the format of RPG Maker VX Ace's {@code .rvdata2} files
 * (a Java port of the VR mod's {@code app/src/marshal.js}, same output shapes).
 *
 * What comes out:
 * <ul>
 *   <li>nil → {@code null}, true/false → {@link Boolean}, Fixnum → {@link Integer} (or {@link Long}),
 *       Bignum → {@link Long} or {@link BigInteger}, Float → {@link Double}, Symbol → {@link String};</li>
 *   <li>String → {@link String} when it is valid UTF-8, otherwise {@code byte[]} (zlib data in Scripts.rvdata2);</li>
 *   <li>Array → {@link List}, Hash → {@link LinkedHashMap} (Integer/String keys as stored);</li>
 *   <li>Ruby object → {@link RObject} (class name + fields without the leading '@');</li>
 *   <li>Table → {@link RTable}; Color/Tone/Rect → {@link RObject} with their numbers as fields.</li>
 * </ul>
 */
public final class RubyMarshal {
    private final ByteBuffer buf;
    private final List<String> symbols = new ArrayList<>();
    private final List<Object> objects = new ArrayList<>();

    private RubyMarshal(byte[] bytes) {
        this.buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    /** Parses a whole .rvdata2 file. */
    public static Object load(byte[] bytes) {
        RubyMarshal r = new RubyMarshal(bytes);
        int major = r.u8(), minor = r.u8();
        if (major != 4 || minor != 8) throw new IllegalArgumentException("Bad marshal version " + major + "." + minor);
        return r.read();
    }

    private int u8() {
        return buf.get() & 0xFF;
    }

    /** Marshal's packed integer ("w_long"). */
    private long longValue() {
        int c = buf.get();
        if (c == 0) return 0;
        if (c > 4) return c - 5;
        if (c < -4) return c + 5;
        int n = Math.abs(c);
        long x = 0;
        for (int i = 0; i < n; i++) x |= (long) u8() << (8 * i);
        return c > 0 ? x : x - (1L << (8 * n));
    }

    private int intValue() {
        return Math.toIntExact(longValue());
    }

    private byte[] rawBytes() {
        byte[] out = new byte[intValue()];
        buf.get(out);
        return out;
    }

    private String symbol() {
        char t = (char) u8();
        switch (t) {
            case ':': return symbolBody();
            case ';': return symbols.get(intValue());
            case 'I': {                                   // a symbol with encoding ivars
                String s = symbol();
                int n = intValue();
                for (int i = 0; i < n; i++) { symbol(); read(); }
                return s;
            }
            default: throw new IllegalStateException("Expected symbol, got '" + t + "' at " + (buf.position() - 1));
        }
    }

    private String symbolBody() {
        String s = new String(rawBytes(), StandardCharsets.UTF_8);
        symbols.add(s);
        return s;
    }

    private <T> T register(T obj) {
        objects.add(obj);
        return obj;
    }

    private Object read() {
        char t = (char) u8();
        switch (t) {
            case '0': return null;
            case 'T': return Boolean.TRUE;
            case 'F': return Boolean.FALSE;
            case 'i': {
                long v = longValue();
                return v == (int) v ? (Object) (int) v : (Object) v;
            }
            case ':': return symbolBody();
            case ';': return symbols.get(intValue());
            case '@': return objects.get(intValue());
            case 'I': return readIvarWrapped();
            case '"': return register(text(rawBytes()));
            case '[': {
                int n = intValue();
                List<Object> list = register(new ArrayList<>(n));
                for (int i = 0; i < n; i++) list.add(read());
                return list;
            }
            case '{':
            case '}': {
                int n = intValue();
                Map<Object, Object> map = register(new LinkedHashMap<>());
                for (int i = 0; i < n; i++) {
                    Object k = read();
                    map.put(k, read());
                }
                if (t == '}') read();                     // the hash's default value: not needed
                return map;
            }
            case 'o': {
                RObject obj = register(new RObject(symbol()));
                int n = intValue();
                for (int i = 0; i < n; i++) {
                    String k = symbol();
                    obj.fields.put(k.startsWith("@") ? k.substring(1) : k, read());
                }
                return obj;
            }
            case 'S': {
                RObject obj = register(new RObject(symbol()));
                int n = intValue();
                for (int i = 0; i < n; i++) obj.fields.put(symbol(), read());
                return obj;
            }
            case 'u': {
                String cls = symbol();
                return register(userType(cls, rawBytes()));
            }
            case 'U': {
                RObject obj = register(new RObject(symbol()));
                obj.fields.put("__data", read());
                return obj;
            }
            case 'f': {
                String s = new String(rawBytes(), StandardCharsets.ISO_8859_1);
                int nul = s.indexOf('\0');                // older Rubies append "\0" + extra mantissa bytes: not needed
                if (nul >= 0) s = s.substring(0, nul);
                double v = switch (s) {
                    case "inf" -> Double.POSITIVE_INFINITY;
                    case "-inf" -> Double.NEGATIVE_INFINITY;
                    case "nan" -> Double.NaN;
                    default -> Double.parseDouble(s);
                };
                return register(v);
            }
            case 'l': {
                char sign = (char) u8();
                byte[] le = new byte[intValue() * 2];
                buf.get(le);
                byte[] be = new byte[le.length + 1];      // big-endian with a zero sign byte in front
                for (int i = 0; i < le.length; i++) be[be.length - 1 - i] = le[i];
                BigInteger v = new BigInteger(be);
                if (sign == '-') v = v.negate();
                return register(v.bitLength() < 64 ? (Object) v.longValue() : v);
            }
            case 'e': {
                symbol();                                 // the extending module: ignored
                return read();
            }
            case 'C': {
                symbol();                                 // a subclass of String/Array/Hash: read as the base type
                return read();
            }
            case '/': {
                RObject obj = register(new RObject("Regexp"));
                obj.fields.put("source", new String(rawBytes(), StandardCharsets.UTF_8));
                obj.fields.put("options", u8());
                return obj;
            }
            case 'c':
            case 'm':
            case 'M': {
                RObject obj = register(new RObject(t == 'c' ? "Class" : "Module"));
                obj.fields.put("name", new String(rawBytes(), StandardCharsets.UTF_8));
                return obj;
            }
            default:
                throw new IllegalStateException(String.format("Unsupported marshal type '%c' (0x%02x) at %d", t, (int) t, buf.position() - 1));
        }
    }

    /** 'I': a value followed by instance variables (for strings: the encoding, already handled by {@link #text}). */
    private Object readIvarWrapped() {
        Object v = read();
        int n = intValue();
        for (int i = 0; i < n; i++) {
            String k = symbol();
            Object val = read();
            if (v instanceof RObject o && !k.equals("E") && !k.equals("encoding")) o.fields.put(k, val);
        }
        return v;
    }

    /** RGSS3 strings are UTF-8; anything that is not valid UTF-8 (compressed scripts) stays as bytes. */
    private static Object text(byte[] b) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            return b;
        }
    }

    /** Types with their own binary dump (RGSS's Table, Color, Tone, Rect). */
    private static Object userType(String cls, byte[] data) {
        ByteBuffer d = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        switch (cls) {
            case "Table": {
                int dim = d.getInt(), xs = d.getInt(), ys = d.getInt(), zs = d.getInt(), size = d.getInt();
                short[] values = new short[size];
                d.asShortBuffer().get(values);
                return new RTable(dim, xs, ys, zs, values);
            }
            case "Color":
            case "Tone": {
                RObject o = new RObject(cls);
                o.fields.put("red", d.getDouble());
                o.fields.put("green", d.getDouble());
                o.fields.put("blue", d.getDouble());
                o.fields.put(cls.equals("Color") ? "alpha" : "gray", d.getDouble());
                return o;
            }
            case "Rect": {
                if (data.length >= 16) {
                    RObject o = new RObject(cls);
                    o.fields.put("x", d.getInt());
                    o.fields.put("y", d.getInt());
                    o.fields.put("width", d.getInt());
                    o.fields.put("height", d.getInt());
                    return o;
                }
                break;
            }
            default:
                break;
        }
        RObject o = new RObject(cls);
        o.fields.put("__bytes", data);
        return o;
    }
}
