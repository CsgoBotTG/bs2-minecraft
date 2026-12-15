package dev.bs2mc.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.bs2mc.entity.Bs2Enemy;
import org.junit.jupiter.api.Test;

class Bs2EnemyRendererTest {
    @Test void woundedPatrolLosesItsBarButGroggyRemainsVisibleEvenForABoss() {
        var state = new Bs2EnemyRenderState();
        state.health = 0.6F;
        state.popups.add(new Bs2EnemyRenderState.Popup("10", 0.5F, 0));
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
}
