package dev.bs2mc.story;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

/**
 * The game's roaming monsters ("symbol encounters", the script シンボル): an event whose page fights (Battle
 * Processing) when touched, and whose move route calls {@code enable_symbol_encount(N)}. Setting N of the script's
 * SYMBOL_SETTING_LIST says how near the player may come before it notices them (walking / running), whether it wanders
 * meanwhile, and the balloon it shows when it does. As the VR mod plays it: noticed, the fight begins where it stands.
 */
public final class Symbols {
    /** One setting of SYMBOL_SETTING_LIST: distances in cells, idle 0 wanders / 1 stands, speed and frequency 1-6/1-5. */
    public record Setting(int range, int dashRange, int idleMode, int speedBefore, int freqBefore, int balloon) {}

    private static final Setting FALLBACK = new Setting(3, 4, 1, 3, 3, 1);
    private static final Pattern CALL = Pattern.compile("enable_symbol_encount\\((\\d+)\\)");
    private static final Pattern ENTRY = Pattern.compile("(\\d+)\\s*=>\\s*\\[\\s*([-\\d\\s,]+?),\\s*\\[([\\d\\s,]*)\\]\\s*\\]");
    private static volatile Map<Integer, Setting> settings;

    private Symbols() {}

    public static void clear() {
        settings = null;
    }

    /** The symbol setting page {@code p}'s move route turns on, or -1: not a roaming monster's page. */
    public static int symbolId(StoryData.Page p) {
        if (p == null || (p.trigger() != 1 && p.trigger() != 2) || p.moveRoute() == null) return -1;
        if (p.list().stream().noneMatch(c -> c.code() == 301)) return -1;
        for (Object o : p.moveRoute().list("list")) {
            if (!(o instanceof RObject mc) || mc.i("code") != 45) continue;
            List<Object> params = mc.list("parameters");
            if (params.isEmpty() || !(params.get(0) instanceof String src)) continue;
            Matcher m = CALL.matcher(src);
            if (m.find()) return Integer.parseInt(m.group(1));
        }
        return -1;
    }

    public static Setting setting(int id) {
        Map<Integer, Setting> s = settings;
        if (s == null) settings = s = load();
        return s.getOrDefault(id, FALLBACK);
    }

    private static Map<Integer, Setting> load() {
        Map<Integer, Setting> out = new HashMap<>();
        GameFiles files = Bs2Game.files();
        if (files == null) return out;
        try {
            if (!(files.loadData("Scripts") instanceof List<?> scripts)) return out;
            for (Object o : scripts) {
                if (!(o instanceof List<?> entry) || entry.size() < 3 || !(entry.get(2) instanceof byte[] packed)) continue;
                String src = inflate(packed);
                int at = src.indexOf("SYMBOL_SETTING_LIST");
                if (at < 0) continue;
                // the list without its comments, up to the hash's closing brace on a line of its own
                StringBuilder clean = new StringBuilder();
                for (String line : src.substring(at).split("\\r?\\n")) {
                    int hash = line.indexOf('#');
                    String code = hash >= 0 ? line.substring(0, hash) : line;
                    if (code.trim().equals("}")) break;
                    clean.append(code).append('\n');
                }
                Matcher m = ENTRY.matcher(clean);
                while (m.find()) {
                    String[] v = m.group(2).split(",");
                    int[] n = new int[v.length];
                    for (int k = 0; k < v.length; k++) n[k] = Integer.parseInt(v[k].trim());
                    if (n.length < 11) continue;
                    out.put(Integer.parseInt(m.group(1)), new Setting(n[2], n[3], n[4], n[6], n[8], n[10]));
                }
                break;
            }
        } catch (Exception ex) {
            com.mojang.logging.LogUtils.getLogger().warn("BS2: no symbol settings from the scripts: {}", ex.toString());
        }
        return out;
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
