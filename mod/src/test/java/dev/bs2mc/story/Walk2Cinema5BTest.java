package dev.bs2mc.story;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class Walk2Cinema5BTest implements Interpreter.Host {
    private final StoryState state = new StoryState();
    private final List<String> grain = new ArrayList<>();
    private final List<Integer> fades = new ArrayList<>();
    private final Set<Integer> pictures = new HashSet<>();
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
        if (op.equals("pic") && !name.isEmpty()) pictures.add(args[0]);
        if (op.equals("erase")) pictures.remove(args[0]);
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

    private void run(Interpreter in) {
        for (int tick = 0; tick < 600 && in.running(); tick++) {
            in.tick();
            if (in.awaiting()) in.answer(0);
        }
        assertFalse(in.running(), in::where);
    }

    @Test void wipeDuringFilmOrItsFinalChoiceClearsOnlyCinemaLayers() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var film = StoryData.event(274, 4).pages().getFirst().list();
        var death = StoryData.common(PartyDeath.DEATH_EVENT).list();
        for (int selection : new int[]{646, 648}) {
            map = 274;
            grain.clear();
            fades.clear();
            state.setSw(selection, true);
            pictures.add(19);
            // 646 has raised picture 2 over black. 648 has stopped the grain
            // and is holding pictures 3 and 4 for the final conversation.
            run(new Interpreter(this, 274, 4, film.subList(23, selection == 646 ? 60 : 254)));
            assertEquals(selection == 646 ? Set.of(1, 2, 19) : Set.of(1, 3, 4, 19), pictures);
            assertEquals(selection == 646, state.flag("noise") != null);
            assertEquals(34, tone[0]);
            StoryRunner.interruptCinema(this, 274, 3);
            StoryRunner.interruptCinema(this, 260, 4);
            assertTrue(state.sw(selection));
            assertTrue(pictures.contains(selection == 646 ? 2 : 4));
            assertEquals(selection == 646, state.flag("noise") != null);
            StoryRunner.interruptCinema(this, 274, 4);
            assertArrayEquals(new int[5], tone);
            state.setVar(31, selection == 646 ? 0 : 45);
            // CE11 erases slot 1 and has a separate tone only for V31 = 45.
            run(new Interpreter(this, 0, 0, death.subList(39, 54)));
            assertEquals(Set.of(19), pictures);
            assertArrayEquals(selection == 646 ? new int[5] : new int[]{-68, -68, 0, 68, 1}, tone);
            assertEquals(List.of("start_noise", "end_noise"), grain);
            assertEquals(List.of(0), fades);
            assertFalse(state.sw(selection));
            assertFalse(state.sw(649));
            assertFalse(state.self(274, 4, "A"));
        }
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
            run(new Interpreter(this, 274, 4, list.subList(23, list.size())));
            assertEquals(List.of("114", "113", "112").get(selection - 646), still);
            assertTrue(pictures.isEmpty());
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
