package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.RObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class DungeonGateTest {
    private static void check(StoryData.Event gate, boolean closed) {
        var page = gate.pages().getFirst();
        var motion = EventMotion.of(152, gate, page);
        assertEquals(!closed, motion.transparent);
        assertEquals(closed, MapEvents.blocksPassage(152, page, motion.through, page.characterName(), page.characterIndex()));
        assertEquals(closed ? EventMotion.Contact.BUMP : EventMotion.Contact.NONE, EventMotion.contact(152, gate, page));
    }

    @Test void openingOneGateDoesNotOpenTheNextAndLeavingRestoresBoth() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
        var state = new StoryState();
        var gate = StoryData.event(152, 2);
        var next = StoryData.event(152, 3);
        EventMotion.forget(152);
        try {
            check(gate, true);
            check(next, true);
            var page = gate.pages().getFirst();
            var cmd = page.list().stream().filter(c -> c.code() == 205 && c.i(0) == 0).findFirst().orElseThrow();
            var done = EventMotion.start(152, gate, page, (RObject) cmd.params().get(1));
            for (int i = 0; i < 10 && !done.getAsBoolean(); i++) EventMotion.tick(152, state, List.of());
            assertTrue(done.getAsBoolean());
            check(gate, false);
            check(next, true);
            EventMotion.forget(152);
            check(gate, true);
            check(next, true);
        } finally {
            EventMotion.forget(152);
        }
    }
}
