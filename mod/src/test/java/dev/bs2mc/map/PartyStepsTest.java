package dev.bs2mc.map;

import static dev.bs2mc.map.MapWorld.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PartyStepsTest {
    @Test
    void onlyCountMovesToANeighbourOnTheSameMap() {
        long start = key(101, 21, 21);
        assertTrue(adjacent(start, key(101, 22, 21)));
        assertTrue(adjacent(start, key(101, 20, 22)));
        assertFalse(adjacent(start, start));
        assertFalse(adjacent(start, key(101, 23, 21)));
        assertFalse(adjacent(start, key(1, 21, 22)));
    }
}
