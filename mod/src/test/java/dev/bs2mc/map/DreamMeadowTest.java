package dev.bs2mc.map;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.story.StoryData;
import io.netty.buffer.Unpooled;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

class DreamMeadowTest {
    @Test
    void oneConnectedTreeLeavesRoomForBothActorsAndTheWaySouth() {
        var occupied = new HashSet<BlockPos>();
        for (int x = 0; x < 60; x++) for (int z = 0; z < 48; z++) for (int y = 0; y < 22; y++) {
            if (DreamMeadow.treePatch(x, y, z) < 0) continue;
            if (y < 5) assertTrue(z < 24 || x < 30, "blocked arrival or Alice");
            occupied.add(new BlockPos(x, y, z));
        }
        assertTrue(occupied.contains(new BlockPos(31, 21, 22)));
        var queue = new ArrayDeque<BlockPos>();
        queue.add(new BlockPos(31, 0, 22));
        while (!queue.isEmpty()) {
            var next = queue.removeFirst();
            if (occupied.remove(next))
                for (var dir : Direction.values()) queue.add(next.relative(dir));
        }
        assertTrue(occupied.isEmpty(), "floating leaves or detached branches");
    }

    private static void withGame() {
        assumeTrue(Files.isDirectory(Path.of(System.getProperty("bs2mc.gameDir", ""), "Data")));
    }

    @Test
    void onlyOpaquePartsOfThePlayersTreeAreUsedOnSolidBlocks() throws IOException {
        withGame();
        var files = Bs2Game.files();
        String name = Bs2Game.tileset(DreamMeadow.TILESET).sheets().get(DreamMeadow.TREE_SHEET);
        var image = ImageIO.read(new ByteArrayInputStream(files.read(files.find("Graphics/Tilesets", name, ".png"))));
        Set<Integer> checked = new HashSet<>();
        for (int x = 24; x <= 39; x++) for (int z = 15; z <= 30; z++) for (int y = 0; y < 22; y++) {
            int patch = DreamMeadow.treePatch(x, y, z);
            if (patch < 0 || !checked.add(patch)) continue;
            for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++)
                assertEquals(255, image.getRGB((patch % 16) * 16 + i, (patch / 16) * 16 + j) >>> 24, "patch " + patch);
        }
        assertFalse(checked.isEmpty());
    }

    @Test
    void handBuiltTreeReplacesOnlyTheExpectedDrawingOnMap110() throws IOException {
        withGame();
        var map = StoryData.passage(110);
        // DreamMeadow drops this entire layer, so new objects outside the tree also need review.
        for (int y = 0; y < map.height(); y++) for (int x = 0; x < map.width(); x++) {
            int expected = x >= 12 && x <= 19 && y >= 2 && y <= 12 ? 256 + 8 * (y - 2) + x - 12 : 0;
            assertEquals(expected, map.data().get(x, y, 2), "Map110 layer 2 (" + x + "," + y + ")");
        }
    }

    @Test
    void thirdRuptureWaitsForTheFarSideOfTheTree() {
        assertFalse(DreamMeadow.behindTree(99, 11, 13));
        assertFalse(DreamMeadow.behindTree(99, 15, 12));
        assertFalse(DreamMeadow.behindTree(98, 15, 9));
        assertFalse(DreamMeadow.northLip(98, 15, 9));
        withGame();
        var last = StoryData.passage(99);
        for (int x = 14; x <= 17; x++) {
            assertTrue(DreamMeadow.northLip(97, x, 9));
            assertFalse(DreamMeadow.blocked(StoryData.passage(97), x, 9));
        }
        // The left lane around the trunk must allow walking all the way to the new contact.
        for (int z = 10; z <= 13; z++) assertFalse(DreamMeadow.blocked(last, 12, z));
        for (int x = 12; x <= 16; x++) {
            assertFalse(DreamMeadow.blocked(last, x, 10));
            assertEquals(x >= 14, DreamMeadow.behindTree(99, x, 10));
        }
    }

    @Test
    void collapseChangesTheGroundWithoutWallsOrBlockingItsTriggers() throws IOException {
        withGame();
        int previous = 0;
        for (int id : new int[]{110, 97, 98, 99}) {
            var map = StoryData.passage(id);
            var layout = DreamMeadow.layout(id, MapWorld.corner(id), map);
            assertTrue(MapBuilder.current(layout));
            assertFalse(layout.vox());
            int cracks = 0, triggers = 0;
            for (int z = 0; z < layout.height(); z++) for (int x = 0; x < layout.width(); x++) {
                assertEquals(layout.oy() - 1, layout.top(x, z));
                assertEquals(map.data().get(x, z, 0), layout.tile(x, z, 0));
                assertEquals(0, layout.tile(x, z, 2));
                // TilePack only adds A1, A2 and C for these maps, even without the .vox files.
                for (int layer = 0; layer < 2; layer++) {
                    int sheet = TilePieces.piece(layout.tile(x, z, layer), 0, new int[2]);
                    assertTrue(sheet == -1 || sheet == TilePieces.SHEET_A1 || sheet == TilePieces.SHEET_A2);
                }
                if (layout.tile(x, z, 0) >= 2816 + 18 * 48) {
                    assertTrue(DreamMeadow.blocked(map, x, z));
                    cracks++;
                }
                if (StoryData.region(id, x, z) == 10) {
                    assertFalse(DreamMeadow.blocked(map, x, z));
                    triggers++;
                }
            }
            assertEquals(id == 97 ? 19 : id == 98 ? 1 : 0, triggers);
            if (id == 110) assertEquals(0, cracks);
            else assertTrue(cracks > previous, "missing collapse stage");
            previous = cracks;
            assertFalse(DreamMeadow.blocked(map, 15, 12));
            assertFalse(DreamMeadow.blocked(map, 16, 12));
            for (int x = id == 99 ? 11 : 10; x <= 15; x++) assertFalse(DreamMeadow.blocked(map, x, 13));
        }
    }

    @Test
    void previouslyImportedLayoutIsRebuiltAndNewLayoutSurvivesRejoin() throws IOException {
        withGame();
        var corner = MapWorld.corner(110);
        var old = new MapLayout(110, MapBuilder.BUILD, corner.getX(), 64, corner.getZ(), 30, 24,
                new int[0], new int[0], new int[0], true);
        assertFalse(MapBuilder.current(old));
        assertFalse(DreamMeadow.isMeadow(7));
        var meadow = DreamMeadow.layout(110, corner, StoryData.passage(110));
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.OTHER);
        try {
            MapLayout.STREAM_CODEC.encode(buf, meadow);
            var restored = MapLayout.STREAM_CODEC.decode(buf);
            assertTrue(MapBuilder.current(restored));
            assertArrayEquals(meadow.tiles(), restored.tiles());
            assertArrayEquals(meadow.tops(), restored.tops());
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
