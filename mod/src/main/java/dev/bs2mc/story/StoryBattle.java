package dev.bs2mc.story;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.map.MapLayout;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A battle an event started (Battle Processing, 301), fought in the world as the VR mod fights it: the troop's members
 * come out as enemies - at the event, when it stands near the player and shows someone, otherwise a few steps ahead
 * of the player - side by side across the player's view, in the troop's order from left to right. Hidden members
 * (that come out later in the game's battle events) stay out for now. It is won when they are all down, lost when
 * the whole party is, escaped (where allowed) when the party has left the battlefield and shaken off the troop.
 */
final class StoryBattle implements Interpreter.Battle, Interpreter.Troop {
    /** Blocks from the place of the battle the party must be, all of it, to have escaped. */
    static final double ESCAPE = 28.0;
    private final Escape escape = new Escape();

    /** VR combat.js: keep a gap of 15 m from every surviving member for 1.5 s. */
    static final class Escape {
        private static final double GAP = 15.0 * Bs2Enemy.BLOCKS_PER_METER;
        private long last = Long.MIN_VALUE;
        private int ticks;

        static boolean clear(double fromAnchorSq, double nearestEnemySq) {
            return fromAnchorSq > ESCAPE * ESCAPE && nearestEnemySq > GAP * GAP;
        }

        boolean tick(long now, boolean partyClear) {
            // The interpreter can poll result() several times per tick, or pause for a troop event.
            if (!partyClear) ticks = 0;
            else if (now != last) ticks = now == last + 1 ? ticks + 1 : 1;
            last = now;
            return ticks >= 30;
        }
    }

    private final ServerLevel level;
    private final BattleFooting footing;
    private final List<Bs2Enemy> enemies = new ArrayList<>();
    private final Map<Bs2Enemy, Vec3> landings = new IdentityHashMap<>();
    /** The troop's members by their index (as its battle events name them); null: hidden, not out yet. */
    private final List<Bs2Enemy> byMember = new ArrayList<>();
    private StoryData.Troop troop;
    private int encounterMap, encounterEvent;

    private BattleCheckpoint savedEncounter() {
        return host == null ? null : host.state().battleFor(encounterMap, encounterEvent);
    }
    private Interpreter.Host host;
    private Vec3 ahead = Vec3.ZERO;
    private Vec3 starter;
    private boolean boss, patrol;
    private float fieldHeight;
    /** Its battle events (Game_Troop's pages): the one running, what has run, ticks of fighting, the turn seen. */
    private Interpreter troopEvent;
    private final List<Integer> pageDone = new ArrayList<>();
    private int pageIndex, layout;
    private int ticks, turnSeen;
    private boolean turnEndPending;
    private long lastTick = -1;
    private final Vec3 anchor;
    private final boolean canEscape, canLose;
    /** Grows with every wipe of the party (PartyDeath): a battle begun before one is lost. */
    private static int wipes;
    private final int wipesAtStart = wipes;

    /** A battle that may be lost took the last wipe (its event goes on with its lose branch: nobody is sent away). */
    private static boolean lostOnPurpose;

    static boolean takeLostOnPurpose() {
        boolean was = lostOnPurpose;
        lostOnPurpose = false;
        // A lethal status pulse can kill the final member on the same tick as the party.
        // Leave the encounter attached until its 301 has selected the loss branch.
        ACTIVE.removeIf(b -> b.result >= 0);
        // (decided at the wipe itself, not when the event next asks: it asks only once the party is up again)
        for (StoryBattle b : ACTIVE) if (b.result < 0 && b.canLose && b.wipesAtStart != wipes) was = true;
        return was;
    }

    /** Battles under way (an event waits on each): a wipe the story does not allow ends them all. */
    private static final java.util.List<StoryBattle> ACTIVE = new java.util.ArrayList<>();

    static boolean active() {
        return !ACTIVE.isEmpty();
    }

    static boolean hasLiveEnemies(ServerLevel level) {
        return ACTIVE.stream().anyMatch(b -> b.level == level && b.result < 0
                && b.enemies.stream().anyMatch(e -> e.isAlive() && !e.isRemoved()));
    }

    /** The wipe goes to the game's death event: every battle under way is over (its enemies go; it counts as lost). */
    static void abandonAll() {
        for (StoryBattle b : List.copyOf(ACTIVE)) { b.result = 3; b.end(); }
        bossFight = null;
    }

    /** An unloaded live entity is not a kill. Restart from the checkpoint once a player is back. */
    static boolean unloaded() {
        return ACTIVE.stream().anyMatch(b -> b.result < 0 && b.enemies.stream().anyMatch(e ->
                e.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK && !e.isDeadOrDying()));
    }

    static void reset() {
        ACTIVE.clear();
        bossFight = null;
        bossMap = 0;
        lostOnPurpose = false;
        wipes = 0;
    }

    static void wiped() {
        lostOnPurpose = false;
        wipes++;
    }
    private int result = -1;

    /** The boss fight going on (VR arena.js: the arena hides the map's other figures but its doors), and its map. */
    private static StoryBattle bossFight;
    private static int bossMap;

    /** Whether a boss fight is going on on map {@code mapId}. */
    public static boolean bossOn(int mapId) {
        StoryBattle b = bossFight;
        if (b == null || bossMap != mapId) return false;
        if (b.result >= 0 || b.enemies.stream().allMatch(e -> e.isRemoved() || !e.isAlive())) { bossFight = null; return false; }
        return true;
    }

    private StoryBattle(BattleFooting footing, Vec3 anchor, boolean canEscape, boolean canLose) {
        this.footing = footing;
        this.level = footing.level();
        this.anchor = anchor;
        this.canEscape = canEscape;
        this.canLose = canLose;
    }

    /** Puts troop {@code troop} into the world before {@code who}; null when there is no such troop. */
    static StoryBattle start(ServerPlayer who, MapLayout m, StoryData.Troop troop, StoryData.Event event,
                             boolean canEscape, boolean canLose, boolean boss) {
        return start(who, m, troop, event, canEscape, canLose, boss, null);
    }

    /** ... and with {@code host}, its battle events run (their messages, flags and enemy commands). */
    static StoryBattle start(ServerPlayer who, MapLayout m, StoryData.Troop troop, StoryData.Event event,
                             boolean canEscape, boolean canLose, boolean boss, Interpreter.Host host) {
        if (troop == null || who == null) return null;
        ServerLevel level = (ServerLevel) who.level();
        Vec3 eye = who.position().add(0, 1.0, 0);
        Vec3 ahead = Vec3.directionFromRotation(0, who.getYRot());
        Vec3 anchor;
        StoryData.Page shown = event == null ? null : StoryState.get(level.getServer()).page(m.mapId(), event);
        int[] cell = event == null ? null : EventMotion.cell(m.mapId(), event.id());     // (where it walked to)
        int ex = event == null ? 0 : cell != null ? cell[0] : event.x(), ey = event == null ? 0 : cell != null ? cell[1] : event.y();
        boolean visible = event != null && shown != null && !shown.characterName().isEmpty()
                && Math.hypot(ex - m.cellX(who.getBlockX()), ey - m.cellY(who.getBlockZ())) < 9;
        if (visible) {
            int top = m.top(Math.clamp(ex, 0, m.width() - 1), Math.clamp(ey, 0, m.height() - 1));
            anchor = new Vec3(m.ox() + ex * MapLayout.BLOCKS + 1.0, top == MapLayout.NO_TOP ? who.getY() : top + 1.0,
                    m.oz() + ey * MapLayout.BLOCKS + 1.0);
        } else {
            // 3.2 tiles ahead, no farther than the player can see that way (a fight begun facing a wall is laid before it)
            double d = 6.4;
            while (d > 1.2) {
                Vec3 to = eye.add(ahead.scale(d));
                if (level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS) break;
                d -= 0.4;
            }
            anchor = who.position().add(ahead.scale(d));
        }
        // An invisible trigger has no patrol body. Check the approach from the hero too,
        // otherwise an open view over a gap could seed the entire fight on the other bank.
        var footing = BattleFooting.at(level, m, event == null ? 0 : event.id(), visible ? anchor : who.position(), who.position());
        StoryBattle b = new StoryBattle(footing, anchor, canEscape, canLose);
        b.troop = troop;
        b.host = host;
        b.starter = who.position();
        Vec3 approach = anchor.subtract(b.starter).multiply(1, 0, 1);
        b.ahead = approach.horizontalDistanceSqr() > 1e-6 ? approach.normalize() : ahead;
        b.boss = boss || troop.ownMusic();
        b.patrol = !b.boss && shown != null
                && (Symbols.symbolId(shown) >= 0 || PatrolGroup.accepts(m.mapId(), event.id(), shown));
        if (!b.boss && shown != null && troop.members().size() == 1 && (shown.trigger() == 1 || shown.trigger() == 2)
                && shown.list().stream().anyMatch(c -> c.code() == 301 && c.i(0) == 0 && c.i(1) == troop.id()))
            b.fieldHeight = dev.bs2mc.entity.SpriteScale.height(shown.characterName(), shown.characterIndex());
        if (b.boss) { bossFight = b; bossMap = m.mapId(); }
        // Equal members can occupy different slots. Only their original indices are stable across reloads.
        BattleCheckpoint saved = host == null || event == null ? null : host.state().battleFor(m.mapId(), event.id());
        if (saved == null && host != null) saved = host.state().battle();
        if (saved != null) {
            b.encounterMap = saved.map();
            b.encounterEvent = saved.event();
        }
        b.prepareEvents(saved);
        List<Integer> members = new ArrayList<>();
        for (int index = 0; index < troop.members().size(); index++) {
            b.byMember.add(null);
            if (!troop.members().get(index).hidden() || (saved != null && saved.revealed().contains(index)))
                members.add(index);
        }
        members.sort(Comparator.comparingInt(index -> troop.members().get(index).x()));
        for (int k = 0; k < members.size(); k++) {
            int index = members.get(k);
            if (saved != null && saved.defeated().contains(index)) continue;
            Bs2Enemy enemy = b.spawn(index, (k - (members.size() - 1) / 2.0) * 2.2,
                    troop.members().get(index).enemyId(), false);
            if (enemy == null) {
                b.end();
                if (bossFight == b) bossFight = null;
                return null; // a failed spawn cannot count as a kill
            }
            b.byMember.set(index, enemy);
        }
        ACTIVE.removeIf(o -> o.result >= 0);
        ACTIVE.add(b);
        return b;
    }

    /** Only the initial formation inherits the alert, never later reinforcements. */
    void investigate(Vec3 point) {
        if (patrol && point != null) for (Bs2Enemy enemy : enemies) enemy.investigate(point);
    }

    boolean openingStrike(ServerPlayer player, boolean surprise) {
        if (boss || byMember.isEmpty()) return false;
        // The original troop's turn-zero strike (331) also targets member zero only.
        Bs2Enemy enemy = byMember.getFirst();
        return enemy != null && enemy.openingStrike(level, player, surprise);
    }

    private BattleCheckpoint.Magic memberState(int index, Bs2Enemy e) {
        return new BattleCheckpoint.Magic(index, e.enemyId(), e.mp(), e.spellStates(),
                e.battleStatus(troop.members().get(index).enemyId()));
    }

    /** Member {@code index} comes out {@code lateral} blocks to the side of the anchor (to the player's left: minus). */
    private Bs2Enemy spawn(int index, double lateral, int form, boolean revive) {
        var checkpoint = savedEncounter();
        StoryData.Member m = troop.members().get(index);
        Bs2Enemy e = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.EVENT);
        if (e == null) return null;
        BattleCheckpoint.Magic member = null;
        if (checkpoint != null && !revive) {
            for (var entry : checkpoint.magic()) {
                if (entry.member() == index && entry.matches(m.enemyId())
                        && dev.bs2mc.data.Bs2Game.enemy(entry.form()) != null) {
                    member = entry;
                    form = member.form();
                    break;
                }
            }
        }
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);       // to the player's right... as seen by them: left to right
        e.setEnemy(form, true);
        footing.fitDinah(e, anchor);
        e.setBoss(boss);
        if (boss && troop.members().size() > 1) e.shareArena(enemies);
        e.matchFieldHeight(dev.bs2mc.entity.SpriteScale.battleHeight(form, fieldHeight));
        // In a narrow lane fill ranks back from the patrol before using space behind the hero.
        Vec3 at = footing.find(e, anchor.add(side.scale(-lateral)), enemies,
                point -> ahead.dot(point.subtract(starter)) >= e.getBbWidth() / 2.0);
        if (at == null) {
            com.mojang.logging.LogUtils.getLogger().warn("BS2: no footing on map {} for troop {} member {} near {}",
                    footing.map().mapId(), troop.id(), index, anchor);
            return null;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(at.x - starter.x, starter.z - at.z));
        e.snapTo(at.x, at.y, at.z, yaw, 0.0F);
        e.setPatrol(patrol);
        e.setYHeadRot(yaw);
        e.setPersistenceRequired();
        if (checkpoint != null) {
            if (member != null) {
                if (member.status().matches(m.enemyId())) e.restoreStatus(member.status());
                e.restoreMagic(member.mp(), member.states());
            }
            e.onBattleChanged(() -> {
                if (result >= 0 || !ACTIVE.contains(this)) return;
                var saved = savedEncounter();
                if (saved != null) host.state().updateBattle(saved.withMagic(memberState(index, e)));
            });
        }
        e.onStoryDeath(() -> {
            if (host == null || result >= 0 || !ACTIVE.contains(this)) return;
            StoryState state = host.state();
            BattleCheckpoint saved = savedEncounter();
            if (saved != null) state.updateBattle(saved.defeated(index, e.enemyId()));
        }, revive || checkpoint != null && checkpoint.revived().contains(index));
        if (!level.addFreshEntity(e)) return null;
        // 334 clears the pending drop, which was also the only copy of a fallen member's transformed form.
        if (revive && checkpoint != null) host.state().updateBattle(checkpoint.revive(index).withMagic(memberState(index, e)));
        PerformanceLog.record("story_enemy_spawn", "enemy=%d member=%d boss=%s tick=%d map=%d event=%d troop=%d cell=%d,%d",
                form, index, boss, level.getGameTime(), encounterMap, encounterEvent, troop.id(),
                footing.map().cellX(e.getBlockX()), footing.map().cellY(e.getBlockZ()));
        if (host != null && m.hidden()) {
            BattleCheckpoint saved = savedEncounter();
            if (saved != null && !saved.revealed().contains(index)) host.state().updateBattle(saved.revealed(index));
        }
        enemies.add(e);
        landings.put(e, at);
        return e;
    }

    // -- its battle events (Game_Troop): VR combat.js updateTroopEvents, a "turn" of 6 s --

    private static final int TURN_TICKS = dev.bs2mc.data.StateData.TURN_SECONDS * 20;

    /** A transformed member and the pages which changed it must resume together. T174's first page
     * grants immortality, the second removes it, changes form and heals. Replaying only one traps the fight. */
    private void prepareEvents(BattleCheckpoint saved) {
        layout = troop.members().hashCode();
        for (var page : troop.pages()) {
            pageDone.add(-1);
            layout = 31 * layout + page.span();
            layout = 31 * layout + BattleCheckpoint.Cursor.layout(page.list());
        }
        if (saved == null || saved.round().equals(BattleCheckpoint.Round.EMPTY)) return;
        if (!restoreRound(saved)) host.state().updateBattle(saved.restartPages());
    }

    private boolean restoreRound(BattleCheckpoint saved) {
        var round = saved.round();
        if (saved.troop() != troop.id() || round.layout() != layout || round.ticks() < 0
                || round.stamps().size() != pageDone.size() || round.page() < -1 || round.page() >= pageDone.size()) return false;
        if (round.page() >= 0) {
            var page = troop.pages().get(round.page());
            var in = new Interpreter(host, 0, 0, page.list()).troop(troop.id(), round.page(), this);
            if (!in.resumePage(round)) return false;
            troopEvent = in;
            pageIndex = round.page();
        }
        ticks = round.ticks();
        turnSeen = ticks / TURN_TICKS;
        turnEndPending = round.turnEnd();
        java.util.Collections.copy(pageDone, round.stamps());
        return true;
    }

    private void saveRound() {
        if (result >= 0) return;
        var saved = savedEncounter();
        if (saved == null) return;
        boolean running = troopEvent != null && troopEvent.running();
        var round = new BattleCheckpoint.Round(layout, ticks, turnEndPending, List.copyOf(pageDone),
                running ? pageIndex : -1, running ? troopEvent.cursors() : List.of(), running ? troopEvent.troopDelay() : 0);
        host.state().updateBattle(saved.withRound(round));
    }

    private void tickPage() {
        if (troopEvent.awaiting()) return;
        troopEvent.tick();
        hold(troopEvent.running() && troopEvent.awaiting());
        saveRound();
    }

    /** Once a tick: the running battle event goes on, else the first page whose conditions hold starts. */
    private void updateEvents() {
        if (level.getGameTime() == lastTick) return;
        lastTick = level.getGameTime();
        for (var enemy : enemies) {
            if (!enemy.isAlive() || enemy.isRemoved()) continue;
            Vec3 previous = landings.get(enemy);
            var at = footing.track(enemy, previous, enemies);
            if (at == previous) continue;
            if (at == null) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: lost footing on map {} for troop {} enemy {}",
                        footing.map().mapId(), troop.id(), enemy.enemyId());
                abandon(); // never count a fall into the void as a win
                return;
            }
            landings.put(enemy, at);
        }
        if (host == null || troop == null || troop.pages().isEmpty()) return;
        if (troopEvent != null && troopEvent.running()) {
            tickPage();
            if (troopEvent.running()) return;
        }
        hold(false);
        troopEvent = null;
        ticks++;
        int turn = ticks / TURN_TICKS;
        if (turn > turnSeen) { turnSeen = turn; turnEndPending = true; }
        if (enemies.stream().allMatch(e -> e.isRemoved() || !e.isAlive())) return;     // won: no page first
        StoryState s = host.state();
        List<StoryData.TroopPage> pages = troop.pages();
        for (int i = 0; i < pages.size(); i++) {
            StoryData.TroopPage p = pages.get(i);
            if (p.list().size() <= 1) continue;
            if (!p.turnEnding() && !p.turnValid() && !p.enemyValid() && !p.actorValid() && !p.switchValid()) continue;
            int stamp = p.span() == 1 ? turn : p.span() == 2 ? ticks / 20 : 0;
            if (pageDone.get(i) == stamp) continue;
            if (p.turnEnding() && !turnEndPending) continue;
            if (p.turnValid() && !(p.turnB() == 0 ? turn == p.turnA() : turn >= p.turnA() && (turn - p.turnA()) % p.turnB() == 0)) continue;
            if (p.enemyValid()) {
                Bs2Enemy e = p.enemyIndex() < byMember.size() ? byMember.get(p.enemyIndex()) : null;
                if (e == null || e.isRemoved() || !e.isAlive() || e.hpPercent() > p.enemyHp()) continue;
            }
            if (p.actorValid() && level.players().stream().filter(x -> !x.isSpectator() && x.isAlive())
                    .allMatch(x -> 100.0 * x.getHealth() / x.getMaxHealth() > p.actorHp())) continue;
            if (p.switchValid() && !s.sw(p.switchId())) continue;
            pageDone.set(i, stamp);
            pageIndex = i;
            com.mojang.logging.LogUtils.getLogger().info("BS2 story: troop {} battle event page {} (turn {})", troop.id(), i + 1, turn);
            troopEvent = new Interpreter(host, 0, 0, p.list()).troop(troop.id(), i, this);
            tickPage();                               // at once, as the game runs it
            return;
        }
        boolean ended = turnEndPending;
        turnEndPending = false;
        if (ended || ticks % 20 == 0) saveRound(); // spans count seconds between events
    }

    /** While its battle event shows a message, the fight waits (as the game's battle does). */
    private void hold(boolean on) {
        for (Bs2Enemy e : enemies) if (!e.isRemoved() && e.isNoAi() != on) e.setNoAi(on);
    }

    /** 122, game data 4. CE50 reads current HP in the same units used by 331. */
    @Override
    public int enemyData(int member, int parameter) {
        if (result >= 0 || member < 0 || member >= byMember.size()) return 0;
        var enemy = byMember.get(member);
        if (enemy == null || enemy.isRemoved()) return 0;
        return switch (parameter) {
            case 0 -> (int) Math.round(enemy.hp());
            case 1 -> enemy.mp();
            case 2 -> (int) Math.round(enemy.maxHp());
            case 3, 4, 5, 6, 7, 8, 9 -> enemy.params()[parameter - 2];
            default -> 0;
        };
    }

    /** Game_Interpreter 111/5: appearance means alive. An unrevealed member has no death state. */
    @Override
    public boolean enemyCondition(int member, int test, int state) {
        if (result >= 0 || member < 0 || member >= byMember.size()) return false;
        Bs2Enemy enemy = byMember.get(member);
        if (test == 0) return enemy != null && enemy.isAlive();
        if (test != 1 || state <= 0) return false;
        if (state == 1) {
            if (enemy != null) return enemy.isDeadOrDying();
            var saved = savedEncounter();
            return saved != null && saved.defeated().contains(member);
        }
        return enemy != null && enemy.isAlive() && enemy.statesNow().contains(state);
    }

    /** A battle event's command on its enemies (331-340; -1: all of them, else the member's index). */
    @Override
    public void command(int code, StoryData.Cmd c) {
        if (result >= 0) return;
        if (code == 340) { end(); result = 1; return; }              // abort battle
        if (code == 339 && c.i(0) != 0) return;                       // (force action of a party member: not here)
        boolean sound = true;
        int at = code == 339 ? c.i(1) : c.i(0);
        for (int k = 0; k < byMember.size(); k++) {
            if (at >= 0 && k != at) continue;
            Bs2Enemy e = byMember.get(k);
            // 335 only reveals. 334 can revive a fallen member, including after the corpse despawns.
            if (code == 335 && e != null) continue;
            if (code == 335 || code == 334 && (e == null || e.isDeadOrDying())) {
                var saved = savedEncounter();
                boolean fallen = e != null || saved != null && saved.defeated().contains(k);
                if (fallen != (code == 334)) continue;
                int form = troop.members().get(k).enemyId();
                if (e != null) form = e.enemyId();
                else if (fallen) form = saved.fallenForm(k, form);
                var replacement = spawn(k, (k - (byMember.size() - 1) / 2.0) * 2.2, form, fallen);
                if (replacement == null) {
                    if (troopEvent != null) troopEvent.stopTroopPage();
                    abandon(); // do not award a win for a member that never appeared
                    return;
                }
                if (e != null) {
                    enemies.remove(e);
                    landings.remove(e);
                    if (!e.isRemoved()) e.discard();
                }
                byMember.set(k, replacement);
                continue;
            }
            if (e == null || e.isRemoved()) continue;
            com.mojang.logging.LogUtils.getLogger().info("BS2 story: troop command {} on member {} ({})", code, k, c.params());
            switch (code) {
                case 331, 332 -> {
                    int v = c.i(2) == 0 ? c.i(3) : host.state().var(c.i(3));
                    if (c.i(1) != 0) v = -v;
                    if (code == 331) e.addGameHp(v, c.b(4));
                    else e.addGameMp(v);
                }
                case 333 -> e.eventState(c.i(2), c.i(1) == 0);
                case 334 -> e.recoverAll();
                case 336 -> {
                    e.transform(c.i(1));
                    footing.fitDinah(e, e.position());
                }
                case 337 -> {
                    if (e.isAlive() && StoryRunner.animateSkill(e, c.i(1), sound)) sound = false;
                }
                case 339 -> {
                    var skill = dev.bs2mc.data.Bs2Game.skill(c.i(2));
                    ServerPlayer target = level.players().stream().filter(x -> !x.isSpectator() && x.isAlive()
                            && e.canEngage(x) && !dev.bs2mc.combat.PlayerCombat.loading(x))
                            .min(Comparator.comparingDouble(x -> x.distanceToSqr(e))).orElse(null);
                    if (skill != null && target != null && e.isAlive()) e.forceAction(target, skill);
                }
                default -> {}
            }
        }
    }

    @Override
    public boolean answer(int choice) {
        if (troopEvent == null || !troopEvent.awaiting()) return false;
        troopEvent.answer(choice);
        saveRound();
        return true;
    }

    @Override
    public boolean awaiting() {
        return troopEvent != null && troopEvent.running() && troopEvent.awaiting();
    }

    boolean doorAllowed() {
        return result < 0 && canEscape && !boss && wipesAtStart == wipes && !PartyDeath.wipePending()
                && (troopEvent == null || !troopEvent.running()) && !unloaded()
                && enemies.stream().anyMatch(e -> e.isAlive() && !e.isRemoved());
    }

    /** Let the waiting 301 consume the same outcome as a distance escape. */
    boolean leaveThroughDoor() {
        if (!doorAllowed()) return false;
        result = 1;
        end();
        return true;
    }

    @Override
    public int result() {
        if (result >= 0) return result;
        // VX checks the party before the troop. A simultaneous knockout must not award
        // victory, even if the last enemy has already despawned during the death fade.
        if (wipes == wipesAtStart) updateEvents();
        if (result >= 0) return result;
        List<ServerPlayer> party = level.players().stream().filter(p -> !p.isSpectator()).toList();
        if (wipes != wipesAtStart || (!party.isEmpty() && party.stream().allMatch(p -> p.isDeadOrDying()))) {
            // The loss branch needs a living reader for its messages and the death event.
            if (canLose && PartyDeath.wipePending()) return -1;
            end();
            if (canLose) lostOnPurpose = true;
            return result = canLose ? 2 : 3;
        }
        if (troopEvent != null && troopEvent.running()) return -1;     // (its event first: a boss's phase as it falls)
        if (unloaded()) return -1;
        if (enemies.stream().allMatch(e -> e.isRemoved() || !e.isAlive())) {
            ACTIVE.remove(this);
            if (bossFight == this) bossFight = null;
            return result = 0;
        }
        if (canEscape && escape.tick(level.getGameTime(), !party.isEmpty() && party.stream().allMatch(p -> {
            double nearest = Double.POSITIVE_INFINITY;
            for (var e : enemies) if (e.isAlive() && !e.isRemoved()) nearest = Math.min(nearest, p.distanceToSqr(e));
            return Escape.clear(p.position().distanceToSqr(anchor), nearest);
        }))) {
            end();
            return result = 1;
        }
        return -1;
    }

    /** Game_Enemy#make_drop_items, once per defeated member, into the same bag as event rewards.
     * The original difficulty table (row 10) has a drop multiplier of 1 at every level. */
    static void grantDrops(Interpreter.Host host, List<Integer> forms, boolean doubled,
                           java.util.function.DoubleSupplier roll) {
        StoryState state = host.state();
        for (int id : forms) {
            var enemy = dev.bs2mc.data.Bs2Game.enemy(id);
            if (enemy == null) continue;
            for (var drop : enemy.drops()) {
                if (!drop.won(roll.getAsDouble(), doubled) || state.count(drop.kind(), drop.id()) >= 99) continue;
                state.add(drop.kind(), drop.id(), 1);
                host.info(drop.kind(), drop.id(), 1);
            }
        }
    }

    /** The enemies still standing leave (lost or escaped: the event's branch says what happens next). */
    void abandon() {
        result = 3;
        end();
    }

    private void end() {
        ACTIVE.remove(this);
        hold(false);
        for (Bs2Enemy e : enemies) if (!e.isRemoved()) e.discard();
    }
}
