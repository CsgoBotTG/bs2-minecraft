package dev.bs2mc.combat.progression;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class RiposteStatTest {
    @Test
    void noHealDrainMpOrFixedValue() {
        assertEquals(-1, Riposte.stat(null));
        for (int type : new int[]{0,2,3,4,6})
            assertEquals(-1, Riposte.stat(new SkillData(0,"",type,"a.mat * 4",0,2,1,0,1,"")));
        assertEquals(-1, Riposte.stat(new SkillData(0,"",1,"10",0,2,1,0,1,"")));
    }

    @Test
    void lostSwordAndCertainHitRainScaleWithMagicOnly() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Skills.rvdata2")));
        var skills = SkillData.loadAll(GameFiles.open(dir, null));
        for (int id : new int[]{14,587,589,590,838,840,846,918}) assertEquals(4, Riposte.stat(skills.get(id)));
        for (int id : new int[]{1,347,350,351,352,357,358,359,596,597,598,599}) assertEquals(2, Riposte.stat(skills.get(id)));
        assertEquals(0, Riposte.stat(skills.get(984)));
        int[] enemy = {950000,100,100,990,100,900,100,100};
        int[] user = {12000,200,400,100,500,100,100,100};
        assertEquals(Riposte.floor(950000,6,200,990), Riposte.weaponFloor(enemy,6,0,user,8000));
        assertEquals(Riposte.floor(950000,6,500,900), Riposte.weaponFloor(enemy,6,4,user,0));
        for (int id : new int[]{490,491,492,493,841,842,848}) assertEquals(-1, Riposte.stat(skills.get(id)));
    }
}
