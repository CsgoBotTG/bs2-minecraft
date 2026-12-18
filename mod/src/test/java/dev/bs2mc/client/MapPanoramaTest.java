package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapPanoramaTest {
    @Test void visibleSkiesOnly() {
        var map = new RObject("RPG::Map");
        map.fields.put("parallax_name", "Ocean3");
        assertEquals("", PanoramaImage.wanted(map));
        map.fields.put("parallax_show", true);
        assertEquals("Ocean3", PanoramaImage.wanted(map));
        for (String floor : List.of("", "YukaMountains6", "SeaofClouds", "月湖", "海", "水", "川", "river",
                "LAKE", "009-Water03", "rad2", "rad3", "book02", "firecave", "monster39", "ijigen")) {
            map.fields.put("parallax_name", floor);
            assertEquals("", PanoramaImage.wanted(map), floor);
        }
    }

    @Test void oceanHorizonAndCapsIgnoreBlackBorder() {
        var input = new BufferedImage(102, 102, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 100; y++) for (int x = 0; x < 100; x++)
            input.setRGB(x + 1, y + 1, y < 54 ? 0xAA3333 : y < 58 ? 0x22BB22 : 0x3333CC);
        var image = PanoramaImage.bake("Ocean1", input);
        assertEquals(0xFF22BB22, image.fog());
        assertEquals(0xFFAA3333, image.pixels()[0]);
        assertEquals(0xFF3333CC, image.pixels()[image.pixels().length - 1]);
        int middle = image.pixels().length / 2;
        for (int x = 0; x < PanoramaImage.WIDTH; x++) assertEquals(image.fog(), image.pixels()[middle + x]);
    }

    @Test void domeMirrorsTheJoinAndProjectsTheCentreAtBothPoles() {
        var input = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 100; y++) for (int x = 0; x < 100; x++)
            input.setRGB(x, y, x < 25 ? 0xAA4444 : x < 75 ? 0x44AA44 : 0x4444AA);
        var pixels = PanoramaImage.bake("BlueSky", input).pixels();
        for (int x = 0; x < PanoramaImage.WIDTH; x++) {
            assertEquals(0xFF44AA44, pixels[x]);
            assertEquals(0xFF44AA44, pixels[pixels.length - 1 - x]);
        }
        int north = pixels.length / 2, east = north + PanoramaImage.WIDTH / 4;
        assertEquals(0xFFAA4444, pixels[east]);
        assertEquals(pixels[east], pixels[east - 1]);
        assertEquals(0xFF4444AA, pixels[north]);
    }

    private static GameFiles gameFiles() throws IOException {
        var root = Path.of(System.getProperty("bs2mc.gameDir", ""));
        Assumptions.assumeTrue(Files.isRegularFile(root.resolve("Data/System.rvdata2")));
        return GameFiles.open(root, null);
    }

    @Test void candidateSetMatchesAllMapHeadersExceptPrologueAndCottages() throws IOException {
        var game = gameFiles();
        var ids = new HashSet<Integer>();
        for (Object key : ((Map<?, ?>) game.loadData("MapInfos")).keySet()) {
            int id = (int) key;
            if (id == 389 || CottageBackdrop.outside(id)) continue;
            var map = (RObject) game.loadData(String.format(Locale.ROOT, "Map%03d", id));
            if (!PanoramaImage.wanted(map).isEmpty()) ids.add(id);
        }
        assertEquals(ids, PanoramaImage.MAPS);
    }

    @Test void noPictureOrUnsupportedMapNeedsNoFallbackTexture(@TempDir Path root) throws IOException {
        var data = Files.createDirectory(root.resolve("Data"));
        Files.createFile(data.resolve("System.rvdata2"));
        var empty = GameFiles.open(root, null);
        assertNull(PanoramaImage.load(empty, 54));
        assertNull(PanoramaImage.load(empty, 70));
        assertNull(PanoramaImage.load(empty, 389));
        Files.write(data.resolve("Map113.rvdata2"), gameFiles().read("Data/Map113.rvdata2"));
        assertNull(PanoramaImage.load(GameFiles.open(root, null), 113));
    }

    @Test void originalMapsUseGameAndRtpPictures() throws IOException {
        var game = gameFiles();
        assertEquals("精神世界", PanoramaImage.name(game, 10));
        assertEquals("StarlitSky", PanoramaImage.name(game, 45));
        assertEquals("64380033_p2_master1200", PanoramaImage.name(game, 171));
        assertEquals("Ocean3", PanoramaImage.name(game, 113));
        for (int id : List.of(45, 113, 171)) {
            var name = PanoramaImage.name(game, id);
            var panorama = PanoramaImage.load(game, id);
            if (game.find("Graphics/Parallaxes", name, ".png", ".jpg") == null) assertNull(panorama);
            else assertNotNull(panorama, name);
        }
    }
}
