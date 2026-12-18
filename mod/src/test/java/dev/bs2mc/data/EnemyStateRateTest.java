package dev.bs2mc.data;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnemyStateRateTest {
    private static RObject feature(int code, int state, double value) {
        RObject f = new RObject("RPG::BaseItem::Feature");
        f.fields.put("code", code);
        f.fields.put("data_id", state);
        f.fields.put("value", value);
        return f;
    }

    @Test
    void stateModifiersMultiplyAndImmunityWinsRegardlessOfOrder() {
        RObject raw = new RObject("RPG::Enemy");
        raw.fields.put("features", List.of(feature(13, 2, 0.5), feature(13, 2, 0.5),
                feature(14, 8, 1), feature(13, 8, 2), feature(13, 13, 2), feature(14, 13, 1)));
        EnemyData enemy = EnemyData.of(raw);
        assertEquals(0.25, enemy.stateRate(2));
        assertEquals(1.0, enemy.stateRate(3));
        assertEquals(0.0, enemy.breakRate());
        assertEquals(0.0, enemy.stunRate());
    }
}
