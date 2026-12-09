package dev.bs2mc.data;

import java.io.IOException;
import java.util.List;

/** The hero's (actor 1's) class parameters from Actors.rvdata2 / Classes.rvdata2. */
public final class HeroData {
    private HeroData() {}

    /**
     * Index = level (1-99), each eight parameters: mhp mmp atk def mat mdf agi luk (RPG::Class params, a Table
     * 8 × 100). An empty array when the files do not have them.
     */
    public static int[][] readParams(GameFiles f) throws IOException {
        if (!(f.loadData("Actors") instanceof List<?> actors) || actors.size() < 2 || !(actors.get(1) instanceof RObject actor))
            return new int[0][];
        if (!(f.loadData("Classes") instanceof List<?> classes)) return new int[0][];
        int classId = actor.i("class_id");
        if (classId <= 0 || classId >= classes.size() || !(classes.get(classId) instanceof RObject c)) return new int[0][];
        RTable t = c.table("params");
        if (t == null) return new int[0][];
        int[][] out = new int[t.ysize()][];
        for (int lv = 1; lv < t.ysize(); lv++) {
            out[lv] = new int[8];
            for (int p = 0; p < 8; p++) out[lv][p] = t.get(p, lv, 0);
        }
        return out;
    }
}
