package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.Bs2Enemy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class EnemyArtTest {
    @Test void largeDamageValuesStayInsideThePassageAtMaximumSize() {
        for (int pixels : new int[]{6, 12, 30, 42}) {
            float scale = Bs2EnemyRenderer.popupScale(pixels, 0, 1.125F);
            assertTrue(.47F + .5F * scale * pixels <= .9F);
        }
        assertTrue(Bs2EnemyRenderer.popupScale(12, 0, 2) > Bs2EnemyRenderer.popupScale(12, .5F, 2));
    }

    @Test void eachObserverSeesTheSameSideOfThePatrolBeforeAndAfterContact() {
        var state = new Bs2EnemyRenderState();
        for (int dir : new int[]{2, 4, 6, 8}) {
            state.headYaw = switch (dir) { case 4 -> 90; case 6 -> -90; case 8 -> 180; default -> 0; };
            for (int[] point : new int[][]{{0, 3}, {1, -3}, {-2, 0}, {3, 1}}) {
                int patrol = MapEventRenderer.view(dir, point[0], point[1]);
                assertEquals(patrol, Bs2EnemyRenderer.view(state, point[0], point[1]));
                assertEquals(patrol, Bs2EnemyRenderer.view(state, point[0] * 2, point[1] * 2));
            }
        }
        state.headYaw = 45;
        assertEquals(2, Bs2EnemyRenderer.view(state, -4, 4));
        assertEquals(8, Bs2EnemyRenderer.view(state, 4, -4));
    }

    @Test void aLockedFanOrLineFacesTheStrikeEvenIfThePlayerRanAroundIt() {
        var state = new Bs2EnemyRenderState();
        state.headYaw = 180;
        state.phase = Bs2Enemy.Phase.WINDUP;
        state.telegraph.aim = Math.PI / 2;
        for (int shape : new int[]{1, 3}) {
            state.telegraph.shape = shape;
            assertEquals(8, Bs2EnemyRenderer.view(state, 0, -3));
            assertEquals(2, Bs2EnemyRenderer.view(state, 0, 3));
        }
        state.telegraph.shape = 2;
        assertEquals(2, Bs2EnemyRenderer.view(state, 0, -3));
        state.telegraph.shape = 1;
        state.phase = Bs2Enemy.Phase.RECOVER;
        assertEquals(2, Bs2EnemyRenderer.view(state, 0, -3));
    }

    @Test void profileAndRearAreOptionalInBattle() {
        var front = Identifier.withDefaultNamespace("front");
        var back = Identifier.withDefaultNamespace("rear");
        var side = Identifier.withDefaultNamespace("side");
        var views = new BattlerTextures.Views(back, side);
        var art = new EnemyArt(front, 1, 2, 0, 1, .4F, views);
        assertEquals(front, art.picture(2));
        assertEquals(side, art.picture(4));
        assertEquals(side, art.picture(6));
        assertEquals(back, art.picture(8));
        var plain = new EnemyArt(front, 1, 2, 0, 1, .4F, null);
        assertEquals(front, plain.picture(8));
        assertEquals(front, plain.picture(4));
        assertEquals(plain.shadow(), art.shadow());
    }

    @Test void patrolWalkUsesVxPatternsAndReturnsToThePagePoseWhenThePatrolStops() {
        var walk = new PatrolWalk();
        // Speed 2 advances one pattern per ten VX frames. The server sends a position every two ticks.
        int[] expected = {1, 1, 2, 2, 1, 0, 0, 1};
        for (int i = 0; i < expected.length; i++) {
            double x = i * 2 * 3 * 2 * 4 / 256.0;
            assertEquals(expected[i], walk.pattern(1, i * 2, x, 0));
            assertEquals(expected[i], walk.pattern(1, i * 2 + 1, x, 0));
        }
        assertEquals(0, walk.pattern(0, 20, 100, 100));
        assertEquals(1, walk.pattern(0, 22, 101.5, 101.5));
        assertEquals(0, walk.pattern(0, 25, 101.5, 101.5));
    }

    @Test void blankWalkFramesLeaveThePagePoseIntact() {
        var frames = new int[96];
        frames[6 * 12 + 11] = -1;
        var info = new BattlerTextures.CharInfo(new int[8], new boolean[8], frames);
        assertTrue(info.canWalk(4));
        assertFalse(info.canWalk(6));
        assertEquals(0, info.frame(6, 3, 2));
    }

    @Test void profilesKeepTheBrimUmbrellaEarsAndBoots() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Battlers");
        Assumptions.assumeTrue(Files.isDirectory(dir));
        for (String name : new String[]{"1", "8", "9", "10", "11", "15"}) {
            var image = ImageIO.read(dir.resolve(name + ".png").toFile());
            int w = image.getWidth(), h = image.getHeight();
            int[] front = image.getRGB(0, 0, w, h, null, 0, w);
            BattlerTextures.prepare(name, w, front, (x, y, rgb) -> {});
            int[] original = front.clone();
            int[] profile = PatrolProfile.paint(name, w, front);
            assertNotNull(profile, name);
            assertArrayEquals(original, front);
            assertFalse(java.util.Arrays.equals(front, profile));
            assertEquals(BattlerTextures.prepare(name, w, front, (x, y, rgb) -> {}),
                    BattlerTextures.prepare(name, w, profile, (x, y, rgb) -> {}), name);
            assertEquals(BattlerTextures.pivot(name, w, front), BattlerTextures.pivot(name, w, profile));
            // A replacement may have the original dimensions and face colour, but a different silhouette.
            front[front.length - 1] = -1;
            assertNull(PatrolProfile.paint(name, w, front));
        }
        assertNull(PatrolProfile.paint("9", 168, new int[168 * 190]));
    }
}
