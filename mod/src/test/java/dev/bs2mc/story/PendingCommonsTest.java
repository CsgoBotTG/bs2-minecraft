package dev.bs2mc.story;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PendingCommonsTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);

    @Test
    void itemMustReserveEveryEffectBeforeSpending() {
        var queue = new PendingCommons();
        assertFalse(queue.item(List.of(223), A, true, id -> true));
        assertFalse(queue.item(List.of(223, 99999), A, false, id -> id == 223));
        assertTrue(queue.isEmpty());
        assertTrue(queue.item(List.of(223, 224), A, false, id -> true));
        assertFalse(queue.item(List.of(225), B, false, id -> true));
        assertEquals(new PendingCommons.Request(223, A), queue.poll());
        assertEquals(new PendingCommons.Request(224, A), queue.poll());
        assertTrue(queue.isEmpty());
    }

    @Test
    void priorityAndDuplicateRegionKeepTheOriginalInitiators() {
        var queue = new PendingCommons();
        assertTrue(queue.region(42, A));
        assertFalse(queue.region(42, B));
        queue.travel(List.of(4, 3), B);
        queue.wipe(11);
        assertEquals(new PendingCommons.Request(11, null), queue.poll());
        assertEquals(new PendingCommons.Request(42, A), queue.poll());
        assertEquals(new PendingCommons.Request(4, B), queue.poll());
        assertEquals(new PendingCommons.Request(3, B), queue.poll());
        queue.region(42, A);
        queue.clear();
        assertNull(queue.poll());
    }
}
