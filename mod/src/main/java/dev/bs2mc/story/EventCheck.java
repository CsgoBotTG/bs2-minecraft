package dev.bs2mc.story;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A developer's check (/bs2 dev eventcheck): every page of every event of the given maps (and every common event) run
 * through the interpreter on a scratch story state - messages answered with the first choice, battles won at once,
 * transfers and the world left alone - to find what breaks on the game's real data: an exception, a page that never
 * ends, commands passed over (not ported). Nothing of the real story changes.
 */
public final class EventCheck {
    private EventCheck() {}

    public record Report(int pages, int exceptions, int unfinished, int skipped, List<String> details) {
        public String summary() {
            return pages + " pages run, " + exceptions + " exceptions, " + unfinished + " still running, " + skipped + " commands passed over";
        }
    }

    public static Report run(List<Integer> maps, boolean commons) {
        List<String> exceptions = new ArrayList<>(), unfinished = new ArrayList<>();
        Map<String, Integer> skippedBy = new TreeMap<>();
        int[] pages = {0}, skippedTotal = {0};
        for (int mapId : maps)
            for (StoryData.Event e : StoryData.events(mapId))
                for (int pi = 0; pi < e.pages().size(); pi++) {
                    List<StoryData.Cmd> list = e.pages().get(pi).list();
                    if (list.size() <= 1) continue;
                    check("map " + mapId + " ev" + e.id() + " " + e.name() + " p" + (pi + 1), mapId, e.id(), list, exceptions, unfinished, skippedBy, pages, skippedTotal);
                }
        if (commons)
            for (StoryData.Common c : StoryData.commons())
                if (c != null && c.list().size() > 1)
                    check("CE " + c.id() + " " + c.name(), 0, 0, c.list(), exceptions, unfinished, skippedBy, pages, skippedTotal);
        List<String> out = new ArrayList<>(exceptions);
        out.addAll(unfinished);
        skippedBy.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(en -> out.add("passed over: " + en.getKey() + " x " + en.getValue()));
        return new Report(pages[0], exceptions.size(), unfinished.size(), skippedTotal[0], List.copyOf(out));
    }

    private static void check(String where, int mapId, int eventId, List<StoryData.Cmd> list,
                              List<String> exceptions, List<String> unfinished,
                              Map<String, Integer> skippedBy, int[] pages, int[] skippedTotal) {
        pages[0]++;
        StoryState scratch = new StoryState();
        Interpreter in = new Interpreter(new Interpreter.Host() {
            public StoryState state() { return scratch; }
            public void message(String face, int faceIndex, int position, String text, List<String> choices, int cancelType) {}
            public void transfer(int mapId, int x, int y, int dir) {}
            public Interpreter.Battle battle(int troopId, boolean canEscape, boolean canLose, boolean boss, int m, int ev) { return () -> 0; }
        }, mapId, eventId, list);
        try {
            int ticks = 0;
            while (in.running() && ticks++ < 20_000) {
                if (in.awaiting()) in.answer(0);
                in.tick();
            }
            if (in.running()) unfinished.add(where + ": still running after 20000 ticks at " + in.where());
        } catch (RuntimeException ex) {
            StackTraceElement at = ex.getStackTrace().length > 0 ? ex.getStackTrace()[0] : null;
            exceptions.add(where + ": " + ex + (at == null ? "" : " at " + at.getFileName() + ":" + at.getLineNumber()));
        }
        if (in.skipped() > 0) {
            skippedTotal[0] += in.skipped();
            in.skippedKinds().forEach((k, v) -> skippedBy.merge(k, v, Integer::sum));
        }
    }
}
