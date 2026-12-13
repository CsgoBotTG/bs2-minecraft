package dev.bs2mc.data;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class EnemyDropTest {
    private static RObject slot(int kind, int id, int denominator) {
        var drop = new RObject("RPG::Enemy::DropItem");
        drop.fields.put("kind", kind);
        drop.fields.put("data_id", id);
        drop.fields.put("denominator", denominator);
        return drop;
    }

    @Test
    void kindsEmptySlotsAndDoubleDropBoundary() {
        var raw = new RObject("RPG::Enemy");
        raw.fields.put("drop_items", List.of(slot(0, 1, 1), slot(1, 273, 1), slot(2, 288, 4), slot(3, 5, 3),
                slot(1, 8, 0), slot(5, 2, 1), slot(2, 0, 1)));
        var drops = EnemyData.of(raw).drops();
        assertEquals(List.of(new EnemyData.Drop('i', 273, 1), new EnemyData.Drop('w', 288, 4),
                new EnemyData.Drop('a', 5, 3)), drops);
        assertTrue(drops.getFirst().won(0.99999, false));
        assertTrue(drops.get(1).won(0.249, false));
        assertFalse(drops.get(1).won(0.25, false));
        assertTrue(drops.get(1).won(0.25, true));
        assertFalse(drops.get(1).won(0.5, true));
    }
}
