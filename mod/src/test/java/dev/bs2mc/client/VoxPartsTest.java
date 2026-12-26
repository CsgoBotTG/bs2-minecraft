package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VoxPartsTest {
    private static VoxMap.Face face(int x, int y, int dir) {
        return new VoxMap.Face(x, y, 0, dir, new VoxMap.Layer[0]);
    }

    private static VoxMap.Free prop(int y, int sprite) {
        return new VoxMap.Free(0, y, 0, sprite, true, false, false,
                new float[12], new float[8], new float[3]);
    }

    @Test void wallsCornersAndPropsKeepTheOriginalFaceAndDrawOrder() {
        var up = face(0, -1, 1);
        var east = face(0, -1, 5);
        var other = face(1, -2, 1);
        var a = prop(-1, 7);
        var b = prop(-1, 5);
        var floating = prop(0, 3);
        var parts = new VoxParts<String>(List.of(face(0,-1,1), east, up, other), List.of(a, floating, b));
        long first = VoxMap.key(0,-1,0), second = VoxMap.key(1,-2,0);
        assertEquals(Long.hashCode(first), Long.hashCode(second));
        assertSame(up, parts.face(first, 1));
        assertSame(east, parts.face(first, 5));
        assertSame(other, parts.face(second, 1));
        assertNull(parts.face(second, 5));
        assertNull(parts.face(0, 1));
        assertEquals("corner", parts.part(first, "corner", (name, block) -> {
            assertNull(block.onlyFace());
            assertEquals(List.of(a, b), block.free());
            return name;
        }));
        assertEquals("wall", parts.part(second, "wall", (name, block) -> {
            assertSame(other, block.onlyFace());
            assertTrue(block.free().isEmpty());
            return name;
        }));
        assertEquals("prop", parts.part(0, "prop", (name, block) -> {
            assertNull(block.onlyFace());
            assertEquals(List.of(floating), block.free());
            return name;
        }));
        assertNull(parts.part(VoxMap.key(0,1,0), null, (ignored, block) -> fail("missing block")));
    }

    @Test void emptyPartsAreCachedAndFailedBakesCanRetry() {
        var parts = new VoxParts<String>(List.of(face(0,0,1)), List.of());
        assertThrows(IllegalStateException.class, () -> parts.part(0, null, (ignored, block) -> { throw new IllegalStateException(); }));
        assertNull(parts.part(0, null, (ignored, block) -> null));
        assertNull(parts.part(0, null, (ignored, block) -> fail("already baked")));
    }

    @Test void buildsOnceAcrossWorkersWithoutLockingNeighbouringBlocks() throws Exception {
        var parts = new VoxParts<Object>(List.of(face(0,0,1), face(1,1,1)), List.of());
        var started = new CompletableFuture<Void>();
        var ready = new CompletableFuture<Object>();
        try (var pool = Executors.newFixedThreadPool(3)) {
            var first = pool.submit(() -> parts.part(0, null, (ignored, block) -> {
                started.complete(null);
                return ready.join();
            }));
            try {
                started.get(5, TimeUnit.SECONDS);
                var same = pool.submit(() -> parts.part(0, null, (ignored, block) -> fail("duplicate bake")));
                var next = pool.submit(() -> parts.part(VoxMap.key(1,1,0), null, (ignored, block) -> new Object()));
                assertNotNull(next.get(5, TimeUnit.SECONDS));
                ready.complete(new Object());
                assertSame(first.get(5, TimeUnit.SECONDS), same.get(5, TimeUnit.SECONDS));
            } finally {
                ready.cancel(false);
            }
        }
    }
}
