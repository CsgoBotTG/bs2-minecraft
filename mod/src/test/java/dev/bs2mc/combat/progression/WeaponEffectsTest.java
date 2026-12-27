package dev.bs2mc.combat.progression;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import dev.bs2mc.data.SkillData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeaponEffectsTest {
    private static SkillData skill(int id, String formula, String note) {
        return new SkillData(id,"attack",1,formula,20,1,1,0,1,note);
    }

    @Test
    void stateChoiceIsLocalAndFallsBackForMissingSkillsOrUnknownFormula() {
        var base = skill(1, "1", "<ステート変化:2,182><ステート変化:3,183>");
        var b = skill(2, "2", "");
        assertSame(b, WeaponEffects.select(base, n -> n == 182, n -> b));
        assertSame(base, WeaponEffects.select(base, n -> false, n -> b));
        assertSame(base, WeaponEffects.select(base, n -> true, n -> n == 3 ? null : b));
        assertSame(base, WeaponEffects.select(base, n -> true, n -> skill(3,"a.unknown","")));
        assertEquals(0, WeaponEffects.nextFocus(base, n -> null));
    }

    @Test
    void guardAndDrainNeedExplicitTraitsAndConfirmedDamage() {
        var s = skill(1,"1","<防御状態無視率：50><変換攻撃判定:100><HP変換攻撃:100,100>");
        assertEquals(50, WeaponEffects.penetration(s));
        assertEquals(12, WeaponEffects.drain(s,12.9));
        assertEquals(0, WeaponEffects.drain(s,-1));
        assertEquals(0, WeaponEffects.drain(skill(1,"1","<変換攻撃判定:100>"),10));
    }

    private GameFiles game() throws IOException {
        var dir = Path.of(System.getProperty("bs2mc.gameDir", ""));
        assumeTrue(Files.isRegularFile(dir.resolve("Data/Weapons.rvdata2")));
        return GameFiles.open(dir,null);
    }

    @Test
    void repeatedSwingsBuildFocusOnlyThroughTheActiveMarker() throws IOException {
        var skills = SkillData.loadAll(game());
        var base = skills.get(852);
        int state = 0;
        for (int i = 0; i <= 8; i++) {
            int marker = state;
            var chosen = WeaponEffects.select(base, n -> n == marker, skills::get);
            assertEquals(852 + Math.min(i,7),chosen.id());
            assertEquals(Math.min(6,i+1),WeaponAttack.hits(chosen,0));
            state = WeaponEffects.nextFocus(chosen,skills::get);
            assertEquals(Math.min(188,182+i),state);
        }
        assertEquals(602, WeaponEffects.select(skills.get(601), n -> n == 127, skills::get).id());
        assertEquals(892, WeaponEffects.select(skills.get(891), n -> n == 191, skills::get).id());
        assertEquals(100, WeaponEffects.penetration(skills.get(591)));
        assertEquals(100, WeaponEffects.penetration(skills.get(498)));
        assertEquals(120, WeaponEffects.drain(skills.get(154),120));
        assertEquals(0, WeaponEffects.drain(skills.get(1),120));
    }

    @Test
    void stunNeverRollsASecondStatusAndDeathAndBreakStayOut() throws IOException {
        var game = game();
        var weapons = (List<?>) game.loadData("Weapons");
        var armor = (List<?>) game.loadData("Armors");
        assertEquals(.2, WeaponEffects.stun((RObject) weapons.get(101)));
        assertEquals(.1, WeaponEffects.stun((RObject) armor.get(105)));
        var effects = new HashMap<Integer,Double>();
        for (Object[] row : new Object[][]{{weapons,101},{weapons,89},{armor,151},{armor,139}})
            WeaponEffects.traits((RObject) ((List<?>)row[0]).get((Integer)row[1]),.5,effects::put);
        assertEquals(java.util.Map.of(2,.15,3,.15,26,.15), effects);
    }
}
