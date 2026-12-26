package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.data.Pictures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class BattlePatrolTest {
    private static final String[] PAINTINGS = {
            "17", "18", "19", "23", "24", "25", "ハート配下", "ハート配下２", "ハート配下３", "ハート配下４", "ハート配下５", "37", "38",
            "43", "56", "57", "58", "赤ポーン", "赤ビショップ"
    };

    @Test void replacementPicturesDoNotInheritTheOriginalPose() {
        for (String name : PAINTINGS) {
            var patrol = BattlePatrol.find(name);
            assertNotNull(patrol, name);
            assertTrue(PatrolBack.supported(name, patrol.width, patrol.height, patrol.hue() + 360));
            assertFalse(PatrolBack.supported(name, patrol.width, patrol.height, 30));
            assertFalse(PatrolBack.supported(name, patrol.width, patrol.height + 1, patrol.hue()));
            assertFalse(PatrolBack.matches(name, (x, y) -> 0xFFDADAFF));
            assertNull(PatrolProfile.paint(name, patrol.width, new int[patrol.width * patrol.height]));
        }
        assertNull(BattlePatrol.find("ハート配下ボス"));
        assertNull(BattlePatrolGait.moving(null, 4, .5F, .5F));
    }

    @Test void stepsAlternateWithoutCrossingTheShinsOrPullingUpTheStandingFoot() {
        for (var patrol : BattlePatrol.values()) {
            assertNull(BattlePatrolGait.moving(patrol, 2, 0, 0));
            var legs = patrol.legs;
            if (legs == null) {
                assertNull(BattlePatrolGait.moving(patrol, 4, 1, 1));
                continue;
            }
            var left = BattlePatrolGait.moving(patrol, 4, 0, .5F);
            var right = BattlePatrolGait.moving(patrol, 6, 0, -.5F);
            assertEquals(left.rise(true, false), right.rise(false, false));
            assertEquals(0F, left.rise(false, false));
            assertEquals(0F, right.rise(true, false));
            assertTrue(left.reach(true, true) < 0);
            assertTrue(right.reach(false, true) < 0);
            assertTrue(left.lean() < 0 && right.lean() < 0);
            assertTrue(BattlePatrolGait.moving(patrol, 2, 0, .5F).lean() < 0);
            assertTrue(BattlePatrolGait.moving(patrol, 8, 0, .5F).lean() > 0);
            for (int dir : new int[]{2, 4, 6, 8}) for (int deg = 0; deg < 360; deg += 5) {
                double phase = Math.toRadians(deg);
                var pose = BattlePatrolGait.moving(patrol, dir, (float) Math.sin(phase), (float) Math.cos(phase));
                assertEquals(1., Math.hypot(pose.sweep(), pose.lift()), .0001);
                assertEquals(0F, Math.min(pose.rise(true, false), pose.rise(false, false)));
                for (boolean knee : new boolean[]{true, false}) {
                    float a = legs.left() + pose.reach(true, knee);
                    float b = legs.right() + pose.reach(false, knee);
                    assertTrue(legs.staff() < a && a < b && b < patrol.width, patrol.name());
                }
            }
        }
    }

    @Test void aMagusFacingTheObserverShowsBothEyesInsteadOfHisOriginalRightProfile() {
        var original = Identifier.withDefaultNamespace("right");
        var back = Identifier.withDefaultNamespace("back");
        var face = Identifier.withDefaultNamespace("front");
        var art = new EnemyArt(original, 1, 2, 0, 1, BattlePatrol.MAGUS.pivot,
                new BattlerTextures.Views(back, face), BattlePatrol.MAGUS);
        assertEquals(face, art.picture(2));
        assertEquals(original, art.picture(4));
        assertTrue(art.mirror(4));
        assertEquals(original, art.picture(6));
        assertFalse(art.mirror(6));
        assertEquals(back, art.picture(8));
    }

    @Test void theHeadEasesIntoTheNextViewWithoutChangingTheRearCone() {
        for (var patrol : BattlePatrol.values()) {
            assertEquals(0F, patrol.turn(2, 0, 0, 0));
            assertEquals(0F, patrol.turn(2, 0, 0, 1));
            assertEquals(0F, patrol.turn(8, 0, 0, -1));
            assertEquals(0F, patrol.turn(6, 0, -1, 0));
            for (double dx : new double[]{1, -1}) for (double dz : new double[]{1, -1}) {
                int side = EnemyArt.view(0, 1, dx, .999 * dz);
                int straight = EnemyArt.view(0, 1, .999 * dx, dz);
                assertEquals(dx > 0 ? 4 : 6, side);
                assertEquals(dz > 0 ? 2 : 8, straight);
                float turn = patrol.turn(straight, 0, .999 * dx, dz);
                assertEquals(-turn, patrol.turn(side, 0, dx, .999 * dz), .001F);
                assertTrue(Math.abs(turn) <= 4);
                assertEquals(turn, patrol.turn(straight, Math.PI / 2, -dz, .999 * dx), .001F);
            }
        }
        // The torch is far to one side. The two profiles approach the front by different amounts.
        assertTrue(BattlePatrol.TORCH.turn(2, 0, .99, 1) > 3);
        assertTrue(BattlePatrol.TORCH.turn(2, 0, -.99, 1) < 0);
    }

    private static float base(int width, int[] pixels) {
        int left = width, right = -1;
        for (int i = pixels.length - 13 * width; i < pixels.length; i++) {
            if (pixels[i] >>> 24 < 26) continue;
            left = Math.min(left, i % width);
            right = Math.max(right, i % width);
        }
        assertTrue(right >= left);
        return (left + right + 1) * .5F;
    }

    @Test void localPaintingsKeepTheirHeightContourAndUnmodifiedFront() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""), "Graphics/Battlers");
        Assumptions.assumeTrue(Files.isDirectory(dir));
        for (String name : PAINTINGS) {
            var img = ImageIO.read(dir.resolve(name + ".png").toFile());
            int w = img.getWidth(), h = img.getHeight();
            int hue = switch (name) { case "17" -> 190; case "19" -> 340; default -> 0; };
            assertTrue(PatrolBack.supported(name, w, h, hue));
            if (hue != 0) {
                assertFalse(PatrolBack.matches(name, img::getRGB));
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                    img.setRGB(x, y, Pictures.rotateHue(img.getRGB(x, y), hue));
            }
            assertTrue(PatrolBack.matches(name, img::getRGB), name);
            int[] front = img.getRGB(0, 0, w, h, null, 0, w);
            var trim = BattlerTextures.prepare(name, w, front, (x, y, colour) -> {});
            int[] saved = front.clone();
            int[] side = PatrolProfile.paint(name, w, front);
            assertNotNull(side, name);
            assertFalse(Arrays.equals(front, side));
            if (!BattlePatrol.find(name).floats()) assertEquals(base(w, front), base(w, side), 2F, name);
            // No profile should cut a weapon or an outstretched hand off at a texture edge.
            for (int y = 0; y < h; y++) {
                assertTrue(side[w * y] >>> 24 < 26, name);
                assertTrue(side[w * y + w - 1] >>> 24 < 26, name);
            }
            assertEquals(trim, BattlerTextures.prepare(name, w, side, (x, y, colour) -> {}), name);
            int changed = 0, visible = 0;
            for (int i = 0; i < front.length; i++) {
                int back = PatrolBack.shade(name, i % w, i / w, front[i]);
                assertEquals(front[i] >>> 24, back >>> 24);
                if (front[i] >>> 24 >= 128) {
                    visible++;
                    if (back != front[i]) changed++;
                }
            }
            assertTrue(changed > visible / 10, name);
            assertArrayEquals(saved, front);
            // Repainting with the same silhouette also suppresses the custom views.
            assertFalse(PatrolBack.matches(name, (x, y) -> img.getRGB(x, y) ^ 0x00010101));
            front[0] ^= 0xFF000000;
            assertNull(PatrolProfile.paint(name, w, front));
        }
    }
}
