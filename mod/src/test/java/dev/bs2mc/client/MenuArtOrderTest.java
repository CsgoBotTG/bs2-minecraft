package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.net.MenuPayload.Entry;
import dev.bs2mc.net.SkillOrderPayload;
import io.netty.buffer.Unpooled;
import java.util.List;
import org.junit.jupiter.api.Test;

class MenuArtOrderTest {
    private static Entry art(int position) { return new Entry("same", "", "", true, false, 1, -position); }

    private final MenuArtOrder order = new MenuArtOrder(List.of(art(0), art(0), art(2), art(0), art(1), art(3)));

    @Test void swapAndReplaceByOriginalRowsWithoutRelyingOnNamesOrIcons() {
        assertEquals(List.of(4, 2, 5), order.rows());
        order.place(5, 0);
        assertEquals(List.of(5, 2, 4), order.rows());
        order.place(3, 1);
        assertEquals(List.of(5, 3, 4), order.rows());
        order.toggle(2);
        assertEquals(List.of(5, 2, 3, 4), order.rows());
        order.move(5, -1);
        assertEquals(List.of(4, 2, 3, 5), order.rows());
        order.place(2, 4);
        assertEquals(List.of(4, 3, 5, 2), order.rows());
    }

    @Test void undoRestoresAutoModeAndSlotHistoryAndRejectsBadDrops() {
        order.toggle(0);
        order.place(3, -1);
        order.place(4, 5);
        order.place(2, 1);
        assertFalse(order.canUndo());
        order.toggle(4);
        order.all();
        assertTrue(order.automatic());
        order.clear();
        assertTrue(order.rows().isEmpty());
        order.undo();
        assertTrue(order.automatic());
        order.undo();
        assertFalse(order.automatic());
        assertEquals(List.of(2, 5), order.rows());
        order.toggle(4);
        assertEquals(List.of(4, 2, 5), order.rows());
    }

    @Test void automaticOrderSurvivesInspectionAndUndo() {
        var auto = new MenuArtOrder(List.of(art(0), new Entry("Auto", "", "All", true, false), art(1), art(2)));
        assertTrue(auto.automatic());
        assertFalse(auto.changed());
        auto.all();
        assertFalse(auto.changed());
        auto.place(3, 0);
        assertTrue(auto.changed());
        auto.undo();
        assertFalse(auto.changed());
        assertTrue(auto.automatic());
    }

    @Test void emptyEditorDoesNotTurnThePlaceholderIntoAnArt() {
        var empty = new MenuArtOrder(List.of(art(0), art(0), new Entry("none", "", "", false, false)));
        empty.toggle(2);
        empty.move(2, 1);
        empty.all();
        assertTrue(empty.rows().isEmpty());
    }

    @Test void savingCarriesOnlyMenuRevisionAndOriginalRowIndices() {
        var payload = new SkillOrderPayload("skills#493", List.of(5, 2, 4));
        var buf = Unpooled.buffer();
        try {
            SkillOrderPayload.CODEC.encode(buf, payload);
            assertEquals(payload, SkillOrderPayload.CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
