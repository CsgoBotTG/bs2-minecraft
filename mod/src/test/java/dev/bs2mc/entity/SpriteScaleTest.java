package dev.bs2mc.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class SpriteScaleTest {
    @Test void standingPosesAndDisguisesUseTheCombatant() {
        assertEquals(27F / 16F, SpriteScale.battleHeight(1, 15F / 16F));
        assertEquals(2F, SpriteScale.battleHeight(8, 22F / 16F));
        assertTrue(SpriteScale.battleHeight(9, 22F / 16F) > 2F);
        assertTrue(SpriteScale.battleHeight(4, 2F) > SpriteScale.battleHeight(130, 2F));
        assertEquals(2.875F, SpriteScale.battleHeight(183, 2.875F));
        assertEquals(0F, SpriteScale.battleHeight(183, 0F));
    }

    @Test void smallDoorsHaveHeadroomButTallGatesKeepTheirOriginalArt() {
        assertTrue(SpriteScale.shortDoor("!door"));
        assertTrue(SpriteScale.shortDoor("!Door1"));
        assertFalse(SpriteScale.shortDoor("!Door3"));
        assertFalse(SpriteScale.shortDoor("!Doorhoh1"));
        assertEquals(3F, SpriteScale.DOOR_HEIGHT);
    }

    @Test void fieldHeightsUseVisibleRowsInTheOriginalWalkCycle() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Characters");
        Assumptions.assumeTrue(Files.isDirectory(dir));
        assertEquals(2F, SpriteScale.measure(ImageIO.read(dir.resolve("$主人公.png").toFile()), true)[0]);
        assertEquals(2F, SpriteScale.measure(ImageIO.read(dir.resolve("紳士.png").toFile()), false)[4]);
        assertEquals(3F, SpriteScale.measure(ImageIO.read(dir.resolve("首無し.png").toFile()), false)[0]);
        assertEquals(6F, SpriteScale.measure(ImageIO.read(dir.resolve("$人攫い.png").toFile()), true)[0]);
        float crawling = SpriteScale.measure(ImageIO.read(dir.resolve("$首無し亡者.png").toFile()), true)[0];
        assertTrue(crawling > 0.8F && crawling < 1.2F);
    }
}
