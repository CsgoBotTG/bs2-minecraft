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

    @Test void multiMemberTroopsKeepTheirPatrolStatureEvenWithNoSingleFieldHeight() {
        assertEquals(2.1F, SpriteScale.battleHeight(13, 0));
        assertEquals(2.1F, SpriteScale.battleHeight(14, 0));
        assertEquals(31 / 16F, SpriteScale.battleHeight(17, 0));
        assertEquals(31 / 16F, SpriteScale.battleHeight(20, 0));
    }

    @Test void allThreeOriginalRatSlotsUseTheSameStatureAsTheFieldSprite() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        Assumptions.assumeTrue(Files.isDirectory(dir.resolve("Data")));
        var rat = dev.bs2mc.story.StoryData.event(131, 4).pages().getFirst();
        assertEquals("獣人_r", rat.characterName());
        assertEquals(6, rat.characterIndex());
        var sheet = ImageIO.read(dir.resolve("Graphics/Characters/獣人_r.png").toFile());
        float field = SpriteScale.measure(sheet, false)[rat.characterIndex()];
        var members = dev.bs2mc.story.StoryData.troop(24).members();
        assertEquals(3, members.size());
        for (var member : members) {
            assertEquals("15", dev.bs2mc.data.Bs2Game.enemy(member.enemyId()).battlerName());
            assertEquals(field, SpriteScale.battleHeight(member.enemyId(), 0));
        }
    }

    @Test void aPatrolUsesTheCombatBodyNotTheFullTileOrTheReachOfTheSpear() {
        assertEquals(0.6F, SpriteScale.bodyWidth(0.5F));
        assertEquals(1.8F, SpriteScale.bodyWidth(5F));
        assertEquals(0.735F, SpriteScale.bodyWidth(2.1F * 125 / 200), 0.0001F);
        assertEquals(1.04049F, SpriteScale.bodyWidth(31F / 16 * 187 / 195), 0.001F);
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
