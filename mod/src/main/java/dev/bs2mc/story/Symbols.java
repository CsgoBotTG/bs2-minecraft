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

    /**
     * Resting at a bonfire (CLAUDE.md 9.11): the area's beaten monsters come back, everywhere, for the whole party. In the
     * game a beaten one's event turns a self switch on and a parallel page of it turns it back off a while later (never
     * a boss's: it has no such page); the mod runs no parallel pages for that - the switch goes off here. Returns how many.
     */
    public static int comeBack(StoryState st) {
        int n = 0;
        for (String key : st.selfOn()) {
            String[] k = key.split(":");
            if (k.length != 3) continue;
            int mapId = Integer.parseInt(k[0]), eventId = Integer.parseInt(k[1]);
            StoryData.Event e = StoryData.event(mapId, eventId);
            if (e == null || e.pages().stream().noneMatch(p -> p.list().stream().anyMatch(c -> c.code() == 301))) continue;
            boolean back = e.pages().stream().anyMatch(p -> p.trigger() == 4 && p.list().stream().anyMatch(c ->
                    c.code() == 123 && c.s(0).equals(k[2]) && c.i(1) == 1));
            if (!back) continue;
            st.setSelf(mapId, eventId, k[2], false);
            EventMotion.forget(mapId);           // (and they stand where the map puts them)
            n++;
        }
        return n;
    }

    /** The self switches event {@code e}'s fights turn on when won (the first 123 "on" in a Win branch, 601). */
    public static java.util.Set<String> winSwitches(StoryData.Event e) {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (StoryData.Page p : e.pages()) {
            List<StoryData.Cmd> l = p.list();
            for (int k = 0; k < l.size(); k++) {
                if (l.get(k).code() != 601) continue;
                int indent = l.get(k).indent();
                for (int j = k + 1; j < l.size() && l.get(j).indent() > indent; j++)
                    if (l.get(j).code() == 123 && l.get(j).i(1) == 0) out.add(l.get(j).s(0));
            }
        }
        return out;
    }

    /**
     * Page {@code p} of event {@code e} is a beaten monster's: in the game a parallel page that waits and brings it back.
     * Here it waits for a rest at a bonfire ({@link #comeBack}) - and the monster is not seen meanwhile.
     */
    public static boolean beaten(StoryData.Event e, StoryData.Page p) {
        return p != null && p.trigger() == 4 && p.cond().selfSwitch() && winSwitches(e).contains(p.cond().selfSwitchCh());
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
