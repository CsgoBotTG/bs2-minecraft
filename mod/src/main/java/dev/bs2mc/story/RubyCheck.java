package dev.bs2mc.story;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A developer's check (/bs2 dev rubycheck): every Ruby line (355 + 655) of every map's events and every common event, run
 * dry through {@link Ruby}; what it does not know is counted (numbers made N) - the list of what is left to port.
 */
public final class RubyCheck {
    private RubyCheck() {}

    /** Unknown statement (numbers as N) → how many times the game has it, most first. */
    public static List<Map.Entry<String, Integer>> unknown(int maps) {
        Map<String, Integer> out = new HashMap<>();
        Ruby.World stub = new Ruby.World() {
            public int var(int id) { return 0; }
            public void setVar(int id, int value) {}
        };
        java.util.function.Consumer<List<StoryData.Cmd>> scan = list -> {
            for (int i = 0; i < list.size(); i++) {
                StoryData.Cmd c = list.get(i);
                String expr = c.code() == 111 && c.i(0) == 12 ? c.s(1) : c.code() == 122 && c.i(3) == 4 ? c.s(4) : null;
                if (expr != null) {                          // a condition's or a variable's script: must give a value
                    try { Ruby.evalStrict(expr, stub); }
                    catch (RuntimeException ex) { out.merge("?? " + expr.trim().replaceAll("\\d+", "N"), 1, Integer::sum); }
                    continue;
                }
                if (c.code() != 355) continue;
                StringBuilder code = new StringBuilder(list.get(i).s(0));
                for (int k = i + 1; k < list.size() && list.get(k).code() == 655; k++) code.append('\n').append(list.get(k).s(0));
                try {
                    Ruby.run(code.toString(), stub, line -> out.merge(line.trim().replaceAll("\\d+", "N"), 1, Integer::sum));
                } catch (RuntimeException ex) {
                    out.merge("!! " + ex.getClass().getSimpleName() + ": " + code.toString().lines().findFirst().orElse(""), 1, Integer::sum);
                }
            }
        };
        for (int id = 1; id <= maps; id++)
            for (StoryData.Event e : StoryData.events(id)) for (StoryData.Page p : e.pages()) scan.accept(p.list());
        for (StoryData.Common c : StoryData.commons()) if (c != null) scan.accept(c.list());
        return out.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).toList();
    }
}
