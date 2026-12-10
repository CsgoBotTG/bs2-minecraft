package dev.bs2mc.story;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Inflater;

/** The game's Ruby scripts (Data/Scripts.rvdata2, each zlib-packed), as text - for the settings the mod reads from them. */
public final class GameScripts {
    private static volatile List<String> sources;

    private GameScripts() {}

    public static void clear() {
        sources = null;
    }

    /** Every script's source (empty without the game). */
    public static List<String> sources() {
        List<String> s = sources;
        if (s != null) return s;
        List<String> out = new ArrayList<>();
        GameFiles files = Bs2Game.files();
        try {
            if (files != null && files.loadData("Scripts") instanceof List<?> scripts)
                for (Object o : scripts)
                    if (o instanceof List<?> entry && entry.size() >= 3 && entry.get(2) instanceof byte[] packed) out.add(inflate(packed));
        } catch (Exception ex) {
            com.mojang.logging.LogUtils.getLogger().warn("BS2: the game's scripts are not readable: {}", ex.toString());
        }
        return sources = List.copyOf(out);
    }

    /** The first script containing {@code marker}, or "". */
    public static String find(String marker) {
        for (String src : sources()) if (src.contains(marker)) return src;
        return "";
    }

    /** The script without its comment lines and line-end comments outside strings (enough for the settings' lists). */
    public static String withoutComments(String src) {
        StringBuilder out = new StringBuilder();
        for (String line : src.split("\\r?\\n")) {
            if (line.trim().startsWith("#")) continue;
            boolean dq = false, sq = false;
            int cut = line.length();
            for (int k = 0; k < line.length(); k++) {
                char ch = line.charAt(k);
                if (ch == '\\') { k++; continue; }
                if (ch == '"' && !sq) dq = !dq;
                else if (ch == '\'' && !dq) sq = !sq;
                else if (ch == '#' && !dq && !sq) { cut = k; break; }
            }
            out.append(line, 0, cut).append('\n');
        }
        return out.toString();
    }

    private static String inflate(byte[] packed) throws java.util.zip.DataFormatException {
        Inflater inf = new Inflater();
        inf.setInput(packed);
        ByteArrayOutputStream out = new ByteArrayOutputStream(packed.length * 4);
        byte[] buf = new byte[8192];
        while (!inf.finished()) {
            int n = inf.inflate(buf);
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
            out.write(buf, 0, n);
        }
        inf.end();
        return out.toString(StandardCharsets.UTF_8);
    }
}
