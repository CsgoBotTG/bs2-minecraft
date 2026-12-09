package dev.bs2mc.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class PicturesTest {
    private static int argb(int a, int r, int g, int b) {
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Expected values: the VR mod's rotateHue (assets.js) run in Node on the same pixels. */
    @Test
    void hueMatchesTheVrMod() {
        assertEquals(argb(255, 30, 200, 105), Pictures.rotateHue(argb(255, 200, 30, 40), 150));
        assertEquals(argb(77, 15, 12, 180), Pictures.rotateHue(argb(77, 12, 180, 99), 90));     // alpha kept
        assertEquals(argb(255, 255, 251, 0), Pictures.rotateHue(argb(255, 255, 255, 0), 359));
        assertEquals(argb(255, 1, 189, 250), Pictures.rotateHue(argb(255, 1, 2, 250), -45));
        assertEquals(argb(255, 128, 128, 128), Pictures.rotateHue(argb(255, 128, 128, 128), 60)); // grey stays
        assertEquals(argb(255, 185, 10, 200), Pictures.rotateHue(argb(255, 90, 10, 200), 750));
        assertEquals(argb(255, 90, 10, 200), Pictures.rotateHue(argb(255, 90, 10, 200), 360));
    }

    @Test
    void pngHeader() {
        byte[] png = new byte[24];
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, 0, (byte) 162, 0, 0, 0, (byte) 190};
        System.arraycopy(sig, 0, png, 0, 24);
        assertArrayEquals(new int[] {162, 190}, Pictures.pngSize(png));
        assertNull(Pictures.pngSize(new byte[] {1, 2, 3}));
    }
}
