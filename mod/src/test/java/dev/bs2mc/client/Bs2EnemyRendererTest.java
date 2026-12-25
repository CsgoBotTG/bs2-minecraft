package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.entity.Bs2Enemy;
import org.junit.jupiter.api.Test;

class Bs2EnemyRendererTest {
    @Test void telegraphDrivesThePoseWithoutLeavingABrokenOrDeadEnemyInASwing() {
        var state = new Bs2EnemyRenderState();
        state.telegraph.shape = 1;
        state.phase = Bs2Enemy.Phase.WINDUP;
        assertEquals(0F, Bs2EnemyRenderer.lean(state));
        state.telegraph.progress = 0.75F;
        assertEquals(6F, Bs2EnemyRenderer.lean(state));
        state.telegraph.progress = 0.95F;
        assertEquals(-4F, Bs2EnemyRenderer.lean(state), 0.001F);
        state.telegraph.progress = 1F;
        assertEquals(0F, Bs2EnemyRenderer.lean(state), 0.001F);
        state.recoil = 0.5F;
        assertTrue(Bs2EnemyRenderer.lean(state) > 0);
        state.phase = Bs2Enemy.Phase.STAGGER;
        assertEquals(0F, Bs2EnemyRenderer.lean(state));
        state.phase = Bs2Enemy.Phase.GUARD;
        state.dying = 0.1F;
        assertEquals(0F, Bs2EnemyRenderer.lean(state));
    }

    @Test void woundedPatrolLosesItsBarButGroggyRemainsVisibleEvenForABoss() {
        var state = new Bs2EnemyRenderState();
        state.health = 0.6F;
        state.popups.add(new Bs2EnemyRenderState.Popup("10", 0.5F, 0, false));
        assertTrue(Bs2EnemyRenderer.showBar(state));
        state.popups.clear();
        assertFalse(Bs2EnemyRenderer.showBar(state));
        state.phase = Bs2Enemy.Phase.WINDUP;
        assertTrue(Bs2EnemyRenderer.showBar(state));
        state.boss = true;
        assertFalse(Bs2EnemyRenderer.showBar(state));
        state.groggy = 0;
        assertTrue(Bs2EnemyRenderer.showBar(state));
        state.groggy = 1;
        assertFalse(Bs2EnemyRenderer.showBar(state));
    }

    @Test void breakAndDeathCancelTheWarningAndOnlyBreakTintsThePicture() {
        var state = new Bs2EnemyRenderState();
        state.phase = Bs2Enemy.Phase.WINDUP;
        state.telegraph.shape = 1;
        assertSame(state.telegraph, Bs2EnemyRenderer.nextWarning(state));
        assertEquals(-1, Bs2EnemyRenderer.tint(state));
        state.phase = Bs2Enemy.Phase.STAGGER;
        assertNull(Bs2EnemyRenderer.nextWarning(state));
        assertNotEquals(-1, Bs2EnemyRenderer.tint(state));
        state.phase = Bs2Enemy.Phase.WINDUP;
        state.dying = 0.1F;
        assertNull(Bs2EnemyRenderer.nextWarning(state));
    }

    @Test void bossShowsOneWarningForTheEarliestPendingImpact() {
        var state = new Bs2EnemyRenderState();
        state.phase = Bs2Enemy.Phase.WINDUP;
        state.telegraph.progress = 1; // reused render state with shape cleared
        var later = new Telegraph.State();
        later.shape = 2;
        later.progress = 0.5F;
        var earlier = new Telegraph.State();
        earlier.shape = 3;
        earlier.progress = 0.9F;
        state.parts.add(later);
        state.parts.add(earlier);
        assertSame(earlier, Bs2EnemyRenderer.nextWarning(state));
        state.parts.remove(earlier);
        assertSame(later, Bs2EnemyRenderer.nextWarning(state));
        state.parts.clear();
        assertNull(Bs2EnemyRenderer.nextWarning(state));
    }

    @Test void perfectGuardFlashAndPoseStayInSyncAfterMonthsOfWorldTime() {
        var state = new Bs2EnemyRenderState();
        state.phase = Bs2Enemy.Phase.WINDUP;
        long start = 1L << 28;
        var t = new TelegraphData(1, 0, 0, 0, 0, 3, 0.6, 0, 0xFF5FD0, start, start + 20);
        Telegraph.read(t, start + 15, 0.75F, state.telegraph);
        assertEquals(15.75F / 20F, state.telegraph.progress);
        assertFalse(state.telegraph.flash);
        assertEquals(t.color(), Bs2EnemyRenderer.rim(state, state.telegraph) & 0xFFFFFF);
        assertTrue(Bs2EnemyRenderer.scale(state, state.telegraph) > 1);
        Telegraph.read(t, start + 16, 0, state.telegraph);
        assertTrue(state.telegraph.flash);
        assertEquals(0xFFF4E0, Bs2EnemyRenderer.rim(state, state.telegraph) & 0xFFFFFF);
        state.dying = 0.3F;
        assertEquals(0, Bs2EnemyRenderer.rim(state, Bs2EnemyRenderer.nextWarning(state)));
        assertEquals(1F, Bs2EnemyRenderer.scale(state, Bs2EnemyRenderer.nextWarning(state)));
    }
}
