package dev.bs2mc.story;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The bonfires one travels between (the game's script 篝火移動, KURE ShortMove - the scene its bonfires call):
 * MOVE_LIST[i] = [[name, the switch that shows it, the switch that lets it be picked, the switch that takes it away],
 * [map, x, y, direction]], EXPLAN[i] its two lines, CALL_COMMON[i] the common events run on arriving. Read as the VR mod
 * reads it (scriptdata.js bonfireList), whatever the spacing and the quotes.
 */
public final class Bonfires {
    public record Bonfire(int index, String name, int switchId, int selectSw, int eraseSw, int mapId, int x, int y, int dir,
                          String desc1, String desc2, List<Integer> commons, Pin pin) {
        /** Shown in the list (as the original's window: one taken away is gone; else its switch, 0 always). */
        public boolean shown(StoryState s) {
            if (eraseSw > 0) return !s.sw(eraseSw);
            return switchId == 0 || s.sw(switchId);
        }

        public boolean pickable(StoryState s) {
            return selectSw == 0 || s.sw(selectSw);
        }
    }

    /** Scene_ShortMove's marker on the route chart, independent of the landing coordinates. */
    public record Pin(int x, int y) {}
    private static final Pattern PIN = Pattern.compile("PLAYER_ICON\\s*\\[\\s*(\\d+)\\s*\\]\\s*=\\s*\\[\\s*\\d+\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)");

    private static final String SQ = "(?:\"((?:\\\\.|[^\"\\\\])*)\"|'((?:\\\\.|[^'\\\\])*)')";
    private static final String STR = "(?:\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')";
    private static final Pattern MOVE = Pattern.compile("MOVE_LIST\\s*\\[\\s*(\\d+)\\s*\\]\\s*=\\s*\\[\\s*\\[\\s*" + SQ
            + "((?:\\s*,\\s*\\d+)*)\\s*\\]\\s*,\\s*\\[([\\d\\s,]*)\\]\\s*\\]");
    private static final Pattern EXPLAN = Pattern.compile("EXPLAN\\s*\\[\\s*(\\d+)\\s*\\]\\s*=\\s*\\[\\s*(" + STR + "(?:\\s*,\\s*" + STR + ")*)\\s*\\]");
    private static final Pattern ONE = Pattern.compile(SQ);
    private static final Pattern CALL = Pattern.compile("CALL_COMMON\\s*\\[\\s*(\\d+)\\s*\\]\\s*=\\s*\\[([\\d,\\s]*)\\]");
    private static volatile List<Bonfire> list;

    private Bonfires() {}

    /**
     * Whether a map event is one of the game's bonfires: the sword in the fire (sheet !_篝火, character 4) with something
     * to do. The same sheet also holds torches (0: the Library's ten), plain fires (5: burning rubble) and the burning
     * town's fires that do nothing - those are pictures, not bonfires.
     */
    public static boolean is(StoryData.Event e) {
        for (StoryData.Page p : e.pages())
            if (p.characterName().contains("篝火") && p.characterIndex() == 4
                    && p.list().stream().anyMatch(c -> c.code() != 0 && c.code() != 108 && c.code() != 408)) return true;
        return false;
    }

    /** Whether a bonfire burns now: its page now shows the burning row (direction 2; unlit it is 6). */
    public static boolean lit(StoryState s, int mapId, StoryData.Event e) {
        StoryData.Page p = s.page(mapId, e);
        return p != null && p.characterName().contains("篝火") && p.direction() == 2;
    }

    public static void clear() {
        list = null;
    }

    public static List<Bonfire> all() {
        List<Bonfire> l = list;
        if (l == null) list = l = load();
        return l;
    }

    private static List<Bonfire> load() {
        String src = null;
        for (String s : GameScripts.sources())
            if (s.contains("Scene_ShortMove") && MOVE.matcher(s).find()) { src = s; break; }
        if (src == null) return List.of();
        String live = GameScripts.withoutComments(src);
        Map<Integer, String[]> explan = new HashMap<>();
        Matcher m = EXPLAN.matcher(live);
        while (m.find()) {
            List<String> lines = new ArrayList<>();
            Matcher q = ONE.matcher(m.group(2));
            while (q.find()) lines.add(unquote(q.group(1) != null ? q.group(1) : q.group(2)));
            explan.put(Integer.parseInt(m.group(1)), new String[] {lines.size() > 0 ? lines.get(0) : "", lines.size() > 1 ? lines.get(1) : ""});
        }
        Map<Integer, List<Integer>> calls = new HashMap<>();
        m = CALL.matcher(live);
        while (m.find()) calls.put(Integer.parseInt(m.group(1)), ints(m.group(2)).stream().filter(v -> v > 0).toList());
        Map<Integer, Pin> pins = new HashMap<>();
        m = PIN.matcher(live);
        while (m.find()) pins.put(Integer.parseInt(m.group(1)), new Pin(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))));
        List<Bonfire> out = new ArrayList<>();
        m = MOVE.matcher(live);
        while (m.find()) {
            int i = Integer.parseInt(m.group(1));
            List<Integer> sw = ints(m.group(4)), at = ints(m.group(5));
            if (at.size() < 3 || at.get(0) == 0) continue;
            String[] d = explan.getOrDefault(i, new String[] {"", ""});
            out.add(new Bonfire(i, unquote(m.group(2) != null ? m.group(2) : m.group(3)),
                    sw.size() > 0 ? sw.get(0) : 0, sw.size() > 1 ? sw.get(1) : 0, sw.size() > 2 ? sw.get(2) : 0,
                    at.get(0), at.get(1), at.get(2), at.size() > 3 ? at.get(3) : 2, d[0], d[1], calls.getOrDefault(i, List.of()), pins.get(i)));
        }
        out.sort((a, b) -> Integer.compare(a.index(), b.index()));
        return List.copyOf(out);
    }

    private static List<Integer> ints(String s) {
        return Arrays.stream(s.split(",")).map(String::trim).filter(t -> !t.isEmpty()).map(Integer::parseInt).toList();
    }

    private static String unquote(String s) {
        return s == null ? "" : s.replaceAll("\\\\(.)", "$1");
    }
}
