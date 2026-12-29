package dev.bs2mc.story;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class Walk2Cinema5BTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> grain = new ArrayList<>();
    private final List<Integer> fades = new ArrayList<>();
    private int map, choices;
    private int[] tone;
    private String still;

    public StoryState state() { return state; }
    public int currentMap() { return map; }

    public void message(String face, int index, int position, String text, List<String> options, int cancel) {
        if (!options.isEmpty()) choices++;
    }

    public BooleanSupplier script(String code, int mapId, int eventId) {
        if (code.equals("start_noise") || code.equals("end_noise")) {
            grain.add(code);
            state.setFlag("noise", code.equals("start_noise") ? "1" : null);
        }
        return null;
    }

    public void screen(String op, int[] args, String name) {
        if (op.equals("tone")) tone = args;
        if (op.equals("fade")) fades.add(args[0]);
        if (op.equals("pic") && args[0] == 2 && !name.isEmpty()) {
            assertNotNull(state.flag("noise"));
            still = name;
        }
    }

    public void transfer(int destination, int x, int y, int dir) {
        assertEquals(List.of(260, 18, 25), List.of(destination, x, y));
        assertNull(state.flag("noise"));
        assertEquals(List.of(0), fades);
        map = destination;
    }

    @Test void allThreeSelectionsAndReplayLeaveTheStreetNeutral() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var list = StoryData.event(274, 4).pages().getFirst().list();
        assertEquals(261, list.get(23).code());
        // The script after the missing movie is independent of video decoding.
        for (int selection : new int[]{646, 647, 648, 648}) {
            state.setSw(selection, true);
            grain.clear();
            fades.clear();
            tone = null;
            still = null;
            choices = 0;
            map = 274;
            boolean first = !state.self(274, 4, "A");
            var in = new Interpreter(this, 274, 4, list.subList(23, list.size()));
            for (int tick = 0; tick < 600 && in.running(); tick++) {
                in.tick();
                if (in.awaiting()) in.answer(0);
            }
            assertFalse(in.running(), in::where);
            assertEquals(Integer.toString(760 - selection), still);
            assertEquals(List.of("start_noise", "end_noise"), grain);
            assertEquals(List.of(0, 255), fades);
            assertEquals(260, map);
            assertFalse(state.sw(selection));
            assertTrue(state.sw(649));
            assertEquals(selection == 648 && first ? 2 : 0, choices);
            assertArrayEquals(new int[]{0, 0, 0, 0, 10}, tone);
        }
    }
}
