package dev.bs2mc.data;

/**
 * RGSS's Table: a 1-3 dimensional array of 16-bit numbers. Maps keep their tiles in one
 * (width × height × 4 layers), tilesets their passage flags. Index: {@code x + y*xsize + z*xsize*ysize}.
 */
public record RTable(int dim, int xsize, int ysize, int zsize, short[] data) {
    /** The value at (x, y, z), 0 outside the table. */
    public int get(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= xsize || y >= ysize || z >= zsize) return 0;
        return data[x + y * xsize + z * xsize * ysize];
    }

    public int get(int x) {
        return get(x, 0, 0);
    }

    /** As an unsigned 16-bit value (tileset flags are stored so). */
    public int getUnsigned(int x) {
        return get(x) & 0xFFFF;
    }
}
