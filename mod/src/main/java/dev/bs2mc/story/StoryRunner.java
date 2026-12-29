package dev.bs2mc.story;

import com.mojang.logging.LogUtils;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.data.RObject;
import dev.bs2mc.entity.TeaCat;
import dev.bs2mc.entity.AnimEntity;
import dev.bs2mc.entity.FloorDrawing;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.entity.PickupGlow;
import net.minecraft.world.entity.Entity;
import dev.bs2mc.guide.world.GuideWorld;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapPlacements;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.map.DreamMeadow;
import dev.bs2mc.net.StoryHintPayload;
import dev.bs2mc.net.StoryPayload;
import dev.bs2mc.net.StoryInputPayload;
import dev.bs2mc.rpg.Menus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Starts the game's events on the maps and runs them, one at a time for the whole server (design §9.4: the party
 * shares one story; while an event runs, the others wait). An event starts as in the game:
 * <ul>
 *   <li>the examine key (R, the game's action button) - an event in front of the player, or under them;</li>
 *   <li>stepping on its cell (player touch / event touch) - the exits of the maps are such events;</li>
 *   <li>by itself (autorun) - on the party's map, while its page is on; a common event while its switch is on.</li>
 * </ul>
 * Its messages show on every player's screen in Wonderland; the player who started it answers (an autorun: any of
 * them). Parallel interpreters share state but do not own the story window.
 */
public final class StoryRunner {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static Interpreter current;
    private static final PatrolGroup patrols = new PatrolGroup();
    private static PartyDeath.Rest runningWipe;
    private static long currentEvent;                // (map << 32 | event) of the event running, 0: none / a common one
    private static UUID owner;
    private static StoryPayload shown;               // the message on the screens now (sent again to a new owner)
    private static boolean faceAlice;
    private static long nextPrompt;
    private static boolean windowOpen;
    private static int versionAtStart;
    private static String autorunKey;
    private static final int ABYSS_FALL_TICKS = 36;
    private static int abyssFallStarted = -1;
    /** Autoruns that ran and changed nothing, with the story's version then: not again until something changes. */
    private static final Set<String> spent = new HashSet<>();
    // Battle movement must not consume normal touch events when the interpreter becomes free.
    private static final Map<UUID, Long> battleCell = new HashMap<>();
    private static final Map<UUID, Long> lastCell = new HashMap<>();
    // One attempted step, even if the client sends another position inside the barrier during the prompt.
    private static final Map<UUID, Long> blockedCell = new HashMap<>();
    private static final Map<UUID, Boolean> hint = new HashMap<>();
    private static final Set<String> noted = new HashSet<>();

    private static final Telescope telescope = new Telescope();
    private static final BattleTone battleTone = new BattleTone();

    private StoryRunner() {}

    public static void cancelTelescope(ServerPlayer player, int token) {
        if (!canAnswer(player) || !telescope.accepts(token)) return;
        var server = player.level().getServer();
        var story = StoryState.get(server);
        if (telescope.showingPortrait() || !story.sw(394)) closeTelescope(server, story);
    }

    private static void closeTelescope(MinecraftServer server, StoryState story) {
        if (telescope.active()) {
            // A viewer may already have left Wonderland.
            var end = new dev.bs2mc.net.ScreenPayload("telescope_end", List.of(), "", false);
            for (var player : server.getPlayerList().getPlayers())
                if (player.connection != null && player.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE))
                    PacketDistributor.sendToPlayer(player, end);
        }
        telescope.close(story);
    }

    private static int sceneMode;

    // A staged page owns the picture. Only Dorothy takes over locomotion from
    // the initial balloon. A patrol, ordinary door or pickup must leave it free.
    static int sceneMode(int map, int event, List<StoryData.Cmd> list) {
        if (map == 21 && event == 6 && !list.isEmpty() && list.getFirst().code() == 213
                && list.getFirst().i(0) == 3 && list.getFirst().i(1) == 1) return 2;
        // Silent introductions. Check the live page so cleared arenas keep the player's hands.
        if (map == 130 && event == 7 && list.size() > 4 && list.get(2).code() == 213
                && list.get(2).i(0) == -1 && list.get(4).code() == 221) return 1;
        if ((map == 85 && event == 9 || map == 158 && event == 10)
                && list.stream().anyMatch(c -> c.code() == 301 && c.i(1) == (map == 85 ? 181 : 187))) return 1;
        boolean dialogue = false, staged = false, animation = false;
        for (var c : list) {
            if (c.code() == 204 || c.code() == 261) return 1;
            if (c.code() == 101) dialogue = true;
            if (c.code() == 212) animation = true;
            if (c.code() == 213 || c.code() == 205 && c.i(0) != 0) staged = true;
        }
        return (dialogue || animation) && staged ? 1 : 0;
    }

    private static void scene(MinecraftServer server, int mode) {
        if (sceneMode == mode) return;
        sceneMode = mode;
        var packet = new dev.bs2mc.net.ScreenPayload("scene", List.of(mode), "", false);
        for (var player : server.getPlayerList().getPlayers())
            if ((mode == 0 || readsStory(player)) && player.connection != null
                    && player.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE))
                PacketDistributor.sendToPlayer(player, packet);
    }

    /** Ordinary dialogue or someone else's cutscene must never suppress void rescue. */
    public static boolean scriptedFall(ServerPlayer player) {
        return current != null && player.getUUID().equals(owner) && current.scriptedFall();
    }

    public static boolean busy() {
        return telescope.active() || current != null || !pendingCommons.isEmpty() || PartyDeath.wipePending();
    }

    /** Only the battle itself leaves controls free while the interpreter is running. */
    public static boolean canEvade() {
        if (PlayerRoute.active() || PlayerRoute.riding()) return false;
        return !busy() || current != null && current.fighting() && !windowOpen && !current.awaiting()
                && !PartyDeath.wipePending() && !telescope.active();
    }

    /** A troop message locks input for every reader, including the other patrol's target. */
    public static boolean patrolPromptOpen() {
        return current != null && (windowOpen || current.awaiting())
                && (!patrols.empty() || current.mapId == 51 && current.eventId >= 13 && current.eventId <= 16);
    }

    /** Recovery items may be used during a fight on its own map, between story prompts and wipes. */
    public static boolean combatItemsAllowed(ServerPlayer player) {
        if (current == null || windowOpen || current.awaiting() || PartyDeath.wipePending()) return false;
        BattleCheckpoint fight = StoryState.get(player.level().getServer()).battle();
        MapLayout map = fight == null ? null : mapOf(player);
        return map != null && map.mapId() == fight.arena() && StoryBattle.hasLiveEnemies(player.level());
    }

    /** What story runs now and where it stands (/bs2 story). */
    public static String where() {
        return current == null ? "no story event runs" : current.where() + (owner == null ? "" : ", answered by " + owner);
    }

    private static String lastWhere;
    private static int sameFor;

    /** Whether event {@code eventId} of map {@code mapId} is running and in its fight now (its picture gives way to the enemies). */
    public static boolean battling(int mapId, int eventId) {
        return patrols.contains(mapId, eventId)
                || current != null && currentEvent == (((long) mapId << 32) | eventId) && current.fighting();
    }

    /** A roaming monster noticed {@code player}: its event runs as if they had touched it (its fight begins). */
    public static boolean engage(ServerPlayer player, int mapId, StoryData.Event e, StoryData.Page p) {
        return engage(player, mapId, e, p, -1);
    }

    private static boolean engage(ServerPlayer player, int mapId, StoryData.Event e, StoryData.Page p, int facing) {
        return engage(player, mapId, e, p, facing, null);
    }

    static boolean engage(ServerPlayer player, int mapId, StoryData.Event e, StoryData.Page p, int facing, MapEvents.Notice notice) {
        if (!canAnswer(player)) return false;
        var server = player.level().getServer();
        var state = StoryState.get(server);
        if (state.page(mapId, e) != p) return false;
        if (!busy()) {
            start(server, player, mapId, e, p, null, notice);
            if (current != null && notice != null) {
                PatrolGroup.openAlert(current, p);
                if (!current.running()) finishCurrent(server, state);
            }
            return current != null;
        }
        if (!canJoin(state, mapId, e, p)) return false;
        // Only the foreground can run the initial CE49 / backstab dialogue or a loss.
        // Leave the previous interpreter on its own 301 with its live entities intact.
        int previous = current.eventId;
        patrols.demote(state, current);
        owner = player.getUUID();
        currentEvent = ((long) mapId << 32) | e.id();
        current = new Interpreter(new ServerHost(server, e.pages().indexOf(p), false, notice), mapId, e.id(), p.list());
        LOGGER.info("BS2 story: map {} event {} ({}) starts", mapId, e.id(), e.name());
        current.tickOpening(facing);
        if (!current.running()) {
            finishCurrent(server, state);
            return false;
        }
        LOGGER.info("BS2 story: patrols active map {} events {},{}", mapId, previous, e.id());
        return true;
    }

    /** Enter the same patrol event as contact and resolve one strike on its own first member. */
    static boolean strikePatrol(ServerPlayer player, int mapId, StoryData.Event event, StoryData.Page page, int facing) {
        boolean surprise = facing > 0;
        var story = StoryState.get(player.level().getServer());
        if (story.sw(6)) return false; // Another event owns the pending hit.
        boolean joining = busy();
        if (!engage(player, mapId, event, page, facing)) return false;
        if (!joining) current.tickOpening(facing);
        var fight = current == null ? null : current.activeBattle();
        if (fight == null) return false;
        if (dev.bs2mc.dev.DevShot.ON)
            LOGGER.info("devShot: opening strike map={} event={} surprise={} S6={}", mapId, event.id(), surprise, story.sw(6));
        // CE49 only compares facing. A flank hit or an alert must not trigger its turn-zero bonus.
        if (story.sw(6)) {
            if (surprise) return true;
            story.setSw(6, false);
        }
        if (fight.openingStrike(player, surprise) && surprise) {
            for (var reader : party(player.level().getServer()))
                reader.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bs2mc.backstab"));
        }
        return true;
    }

    static boolean canJoin(StoryState state, int mapId, StoryData.Event event, StoryData.Page page) {
        return current != null && current.mapId == mapId && current.eventId != event.id()
                && state.battleFor(mapId, event.id()) == null && !state.sw(6)
                && PatrolGroup.accepts(mapId, event.id(), page) && fieldEncounter(mapId)
                && patrols.restored(state) && PatrolGroup.valid(state, state.battle());
    }

    /** Back to nothing running (the server stopped). */
    public static void reset() {
        sceneMode = 0;
        telescope.reset();
        battleTone.map(new int[5]);
        StoryBattle.reset();
        patrols.clear();
        PlayerRoute.reset();
        currentEvent = 0;
        windowOpen = false;
        battleCell.clear();
        current = null;
        runningWipe = null;
        PARALLEL_COMMONS.clear();
        PARALLEL.clear();
        PARALLEL_PAGE.clear();
        streetViewers.clear();
        StoryAudio.reset();
        animationSounds.clear();
        dark = false;
        abyssFallStarted = -1;
        travelFor = null;
        pendingCommons.clear();
        owner = null;
        shown = null;
        spent.clear();
        lastCell.clear();
        blockedCell.clear();
        lastRegion.clear();
        lastBump.clear();
        heldLock.clear();
        lastPos.clear();
        hint.clear();
    }

    public static void leave(ServerPlayer player) {
        if (telescope.active() && player.getUUID().equals(owner)) {
            var server = player.level().getServer();
            closeTelescope(server, StoryState.get(server));
        }
        UUID id = player.getUUID();
        if (travelFor == player) travelFor = null;
        lastCell.remove(id);
        streetViewers.remove(id);
        battleCell.remove(id);
        blockedCell.remove(id);
        lastRegion.remove(id);
        lastBump.remove(id);
        heldLock.remove(id);
        lastPos.remove(id);
        hint.remove(id);
    }

    // ---- starting ------------------------------------------------------------------------------------------------

    /** The examine key: the event in front of the player (any start but autorun/parallel), or under them (action). */
    public static void talk(ServerPlayer player) {
        if (player.isSpectator()) return;
        if (busy()) {
            if (current != null && current.fighting()) {
                Found target = facing(player);
                if (target != null && !escapeThrough(player, target) && !takePickup(player, target))
                    player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("hud.bs2mc.in_combat"), true);
            }
            return;
        }
        Found f = facing(player);
        if (f == null) return;
        if (Bonfires.is(f.event) && !canUseBonfire(player)) return;
        start(player.level().getServer(), player, f.map, f.event, f.page, null);
    }

    private static boolean fieldEncounter(int mapId) {
        return current != null && current.mapId == mapId && current.eventId > 0 && !windowOpen
                && pendingCommons.isEmpty() && current.fieldBattle() != null;
    }

    private static boolean escapeThrough(ServerPlayer who, Found door) {
        if (!canAnswer(who) || !fieldEncounter(door.map) || PlayerRoute.active()) return false;
        var slide = EscapeDoor.pondSlide(door.map, door.event.id(), door.page);
        if (slide != null) {
            var map = mapOf(who);
            if (map == null || !PlayerRoute.pondApproach(map, who.position())
                    || !ordinaryEncounter(StoryState.get(who.level().getServer()), door.map)) return false;
            // Like a region jump, this does not resolve 301 or set escape/victory switches.
            PlayerRoute.start(who.level().getServer(), door.map, slide, door.event.id());
            LOGGER.info("BS2 story: map 37 event 29 slides during pursuit of event {}", current.eventId);
            return true;
        }
        int dest = EscapeDoor.exit(door.map, door.event.id(), door.page, who.getDirection() == net.minecraft.core.Direction.NORTH);
        if (dest == 0 || dest == door.map) return false;
        return leaveEncounter(who, door.map, () -> prepareDoor(who, door.page, dest), source -> {
            var server = who.level().getServer();
            if (StoryState.get(server).page(door.map, door.event) != door.page) return;
            start(server, who, door.map, door.event, door.page, null);
            if (current == null) return;
            current.checkDoorFacing();
            LOGGER.info("BS2 story: escaped map {} event {} through door {} to map {}", door.map, source, door.event.id(), dest);
        });
    }

    private static boolean takePickup(ServerPlayer player, Found target) {
        if (!canAnswer(player) || !fieldEncounter(target.map) || PlayerRoute.active()) return false;
        var server = player.level().getServer();
        var state = StoryState.get(server);
        if (!ordinaryEncounter(state, target.map) || !patrols.canEscape(state)
                || !PickupGlow.matches(MapEvents.live(target.map, target.event.id()))) return false;
        if (!FieldPickup.take(new ServerHost(server), target.map, target.event, target.page)) return false;
        LOGGER.info("BS2 story: map {} picked up event {} during pursuit", target.map, target.event.id());
        return true;
    }

    private static boolean ordinaryEncounter(StoryState story, int map) {
        var saved = story.battle();
        if (saved == null || saved.frames().size() != 1
                || saved.arena() != map || saved.map() != map || saved.event() != current.eventId)
            return false;
        var source = StoryData.event(map, saved.event());
        var page = source == null ? null : story.page(map, source);
        if (!EscapeDoor.matches(page, saved) || source.pages().indexOf(page) != saved.source()
                || (EscapeDoor.rolled(map, saved.event(), page.list()) && !PatrolGroup.valid(story, saved)
                    && !PatrolGroup.soloExit(map, saved.event(), page))) return false;
        return true;
    }

    // Only the verified 602 (set B, end) may finish synchronously. The original event,
    // including its route and any ring or death checks, still owns the transition.
    private static boolean leaveEncounter(ServerPlayer who, int map, java.util.function.BooleanSupplier ready,
                                          java.util.function.IntConsumer after) {
        MinecraftServer server = who.level().getServer();
        var story = StoryState.get(server);
        if (!ordinaryEncounter(story, map)) return false;
        var saved = story.battle();
        // A missing export must not resolve the battle or spend a key.
        var fight = current.fieldBattle();
        if (fight == null || !patrols.canEscape(story) || !ready.getAsBoolean()) return false;
        if (!fight.leaveThroughDoor()) return false;
        patrols.escape();
        current.tick();
        if (current.running()) return true; // never replace an unfinished interpreter
        finishCurrent(server, story);
        if (story.self(map, saved.event(), "B")) after.accept(saved.event());
        return true;
    }

    private static boolean prepareDoor(ServerPlayer who, StoryData.Page page, int destination) {
        var transfer = page.list().stream().filter(c -> c.code() == 201).findFirst().orElse(null);
        if (transfer == null || transfer.i(0) != 0 || transfer.i(1) != destination) return false;
        return prepareLanding(who, destination, transfer.i(2), transfer.i(3));
    }

    private static boolean prepareLanding(ServerPlayer who, int destination, int x, int y) {
        try {
            var arrival = MapWorld.ensure((ServerLevel) who.level(), destination);
            if (!arrival.inside(x, y) || arrival.top(x, y) == MapLayout.NO_TOP) return false;
        } catch (IOException ex) {
            LOGGER.warn("BS2 story: cannot prepare door to map {}", destination);
            return false;
        }
        return true;
    }

    /** A player can cross into a door cell by momentum before bump detects a standstill. */
    public static boolean fieldTouch(ServerPlayer who, MapLayout map, int x, int y) {
        if (current == null || current.mapId != map.mapId() || !canAnswer(who)) return false;
        var key = cellKey(map, x, y);
        UUID id = who.getUUID();
        Long previous = battleCell.getOrDefault(id, lastCell.get(id));
        if (previous != null && previous == key) return false;
        if (!fieldEncounter(map.mapId()) || PlayerRoute.active()) return false;
        battleCell.put(id, key);
        int region = StoryData.region(map.mapId(), x, y);
        int regionKey = map.mapId() << 8 | region;
        Integer prevRegion = lastRegion.put(id, regionKey);
        if (region != 0 && (prevRegion == null || prevRegion != regionKey)) {
            // Keep the 301 interpreter and pursuers alive during a same-map jump.
            var strip = RegionJump.at(map, x, y);
            var jump = strip == null ? null : strip.route();
            if (jump != null) {
                StoryAudio.routeSe(StoryData.common(strip.common).list().getFirst().params());
                PlayerRoute.start(who.level().getServer(), map.mapId(), jump, 0);
                LOGGER.info("BS2 story: map {} region {} jumps during pursuit at {},{}", map.mapId(), region, x, y);
                return true;
            }
            var exit = EscapeDoor.regionExit(map.mapId(), region, x, y);
            if (exit != null && leaveEncounter(who, map.mapId(),
                    () -> exit.map() == map.mapId() ? map.top(exit.x(), exit.y()) != MapLayout.NO_TOP
                            : prepareLanding(who, exit.map(), exit.x(), exit.y()),
                    source -> {
                        lastCell.put(id, key);
                        pendingCommons.region(exit.common(), id);
                        LOGGER.info("BS2 story: escaped map {} event {} through region {} (common event {})",
                                map.mapId(), source, region, exit.common());
                    })) return true;
        }
        if (map.mapId() == 66) {
            int cue = WardCue.trigger(new ServerHost(who.level().getServer()), x, y);
            if (cue != 0) {
                LOGGER.info("BS2 story: map 66 event {} during pursuit", cue);
                return false;
            }
        }
        // e15 walks its own route and starts by contact, without a sight symbol.
        if (map.mapId() == 51) {
            var patrol = StoryData.event(51, 15);
            if (patrol != null && at(51, patrol, x, y)) {
                var page = StoryState.get(who.level().getServer()).page(51, patrol);
                if (PatrolGroup.accepts(51, 15, page) && engage(who, 51, patrol, page)) return false;
            }
        }
        var story = StoryState.get(who.level().getServer());
        for (var event : StoryData.events(map.mapId())) {
            if (!at(map.mapId(), event, x, y)) continue;
            var page = story.page(map.mapId(), event);
            if (page != null && page.trigger() == 1
                    && EventMotion.contact(map.mapId(), event, page) != EventMotion.Contact.NONE
                    && escapeThrough(who, new Found(map.mapId(), event, page)))
                return true;
        }
        return false;
    }

    /** MapWorld suppresses touches at the destination. Seed the previous cell explicitly so
     * returning via an action door twice cannot suppress the first step onto the same exit. */
    public static void arrived(ServerPlayer player, MapLayout map, int x, int y) {
        UUID id = player.getUUID();
        lastCell.put(id, cellKey(map, x, y));
        lastRegion.put(id, map.mapId() << 8 | StoryData.region(map.mapId(), x, y));
        lastPos.remove(id);
        heldLock.remove(id);
        blockedCell.remove(id);
        battleCell.remove(id);
    }

    private static long cellKey(MapLayout map, int x, int y) {
        return ((long) map.mapId() << 40) | ((long) x << 20) | y;
    }

    /** A CE40 fog choice precedes the boss trigger (52/e22 → e23 and 85/e2 → e9).
     * Minecraft restores walking as soon as the choice closes, long before the event interpreter is free.
     * Keep the approach side of the threshold solid for everyone until the fade finishes, even during a jump.
     * Afterward the normal touch path selects the first or rematch page, including the empty page after a victory. */
    public static boolean arenaThreshold(ServerPlayer player, MapLayout map, int x, int y) {
        int arena = map.mapId();
        // Map 172 has a door behind the mist, with the actual V8-dependent
        // battle on the next map. Only the active encounter is a vertical trigger.
        if (arena == 175) {
            var entrance = StoryData.event(175, 6);
            if (entrance == null || x != entrance.x() || y != entrance.y()) return false;
            var page = StoryState.get(player.level().getServer()).page(175, entrance);
            return page != null && page.trigger() == 1 && !empty(page);
        }
        if (arena != 52 && arena != 85 && arena != 172) return false;
        var fog = StoryData.event(arena, arena == 52 ? 22 : arena == 85 ? 2 : 46);
        var fight = StoryData.event(arena, arena == 52 ? 23 : arena == 85 ? 9 : 45);
        if (fog == null || fight == null || x != fog.x()) return false;
        if (current != null && currentEvent == (((long) arena << 32) | fog.id()) && y == fight.y()) {
            // A diagonal can finish beside the one-cell entrance, over a wall or a gap.
            double lane = map.ox() + (fog.x() + 0.5) * MapLayout.BLOCKS;
            double z = map.oz() + (fog.y() + 0.5) * MapLayout.BLOCKS;
            MapWorld.stopAt(player, map, fog.x(), fog.y(), new Vec3(lane, player.getY(), z));
        }
        // These are vertical thresholds, not floor switches. A jump still crosses them.
        return y == fog.y() || y == fight.y();
    }

    /** A bump stays on the approach side even when the last packet already returned there. */
    public enum Touch { NONE, STARTED, BLOCKED }

    public static Touch touch(ServerPlayer player, MapLayout m, int x, int y) {
        long cell = cellKey(m, x, y);
        Long blocked = blockedCell.get(player.getUUID());
        if (blocked != null && blocked != cell) blockedCell.remove(player.getUUID());
        Long was = lastCell.put(player.getUUID(), cell);
        // The last clearing remains playable until someone reaches the far side of the tree.
        if (current == null && DreamMeadow.behindTree(m.mapId(), x, y)) {
            var server = player.level().getServer();
            var e = StoryData.event(m.mapId(), PrologueCheckpoint.ABYSS_EVENT);
            var p = e == null ? null : StoryState.get(server).page(m.mapId(), e);
            if (p != null && p.trigger() == 3 && !empty(p)) {
                start(server, player, m.mapId(), e, p, null);
                return Touch.STARTED;
            }
        }
        if (current == null) regionCall(player, m, x, y, was);
        if (current != null || (was != null && was == cell)) return busy() ? Touch.STARTED : Touch.NONE;
        StoryState s = StoryState.get(player.level().getServer());
        for (StoryData.Event e : StoryData.events(m.mapId())) {
            if (!at(m.mapId(), e, x, y)) continue;
            StoryData.Page p = s.page(m.mapId(), e);
            EventMotion.Contact contact = EventMotion.contact(m.mapId(), e, p);
            if (contact == EventMotion.Contact.NONE || empty(p)) continue;
            // 152/e38 and e39 seal these exits until Nod's greeting. A jump or an old save
            // can leave someone behind the panels. Return only that player to the approach.
            if (m.mapId() == 152 && (e.id() == 31 || e.id() == 32) && !s.sw(174)) {
                MapWorld.stopAt(player, m, 2, y, new Vec3(m.ox() + 2.5 * MapLayout.BLOCKS,
                        player.getY(), m.oz() + (y + 0.5) * MapLayout.BLOCKS));
                lastCell.put(player.getUUID(), cellKey(m, 2, y));
                return Touch.BLOCKED;
            }
            Touch result = Touch.STARTED;
            // Walked into a barrier by momentum: return to the cell before it.
            if (contact == EventMotion.Contact.BUMP && was != null && (was >>> 40) == m.mapId()) {
                int px = (int) ((was >>> 20) & 0xFFFFF), py = (int) (was & 0xFFFFF);
                // At an exact corner the previous cell is diagonal. Neither side cell was visited.
                if (Math.max(Math.abs(px - x), Math.abs(py - y)) == 1) {
                    // ServerPlayer.teleportTo(x,y,z) preserves client velocity with Relative.DELTA.
                    // Stop both ends, or momentum reopens 52/e22 immediately after declining the fog.
                    MapWorld.stopAt(player, m, px, py, new Vec3(m.ox() + px * MapLayout.BLOCKS + 1.0,
                            player.getY(), m.oz() + py * MapLayout.BLOCKS + 1.0));
                    lastCell.put(player.getUUID(), was);
                    if (blocked != null && blocked == cell) return Touch.BLOCKED;
                    blockedCell.put(player.getUUID(), cell);
                    result = Touch.BLOCKED;
                }
            }
            start(player.level().getServer(), player, m.mapId(), e, p, null);
            return result;
        }
        return pendingCommons.isEmpty() ? Touch.NONE : Touch.STARTED;
    }

    /** Event {@code eventId} of map {@code m} walked into the player on cell (x, y): it starts (trigger "event touch"). */
    static void touchedBy(ServerLevel level, MapLayout m, int eventId, int x, int y) {
        if (busy() && (m.mapId() != 51 || eventId != 15)) return;
        StoryData.Event e = StoryData.event(m.mapId(), eventId);
        if (e == null) return;
        StoryData.Page p = StoryState.get(level.getServer()).page(m.mapId(), e);
        if (p == null || p.trigger() != 2 || empty(p) || Symbols.symbolId(p) >= 0) return;   // (a roaming monster: Symbols)
        for (ServerPlayer pl : level.players())
            if (!pl.isSpectator() && m.covers(pl.getBlockX(), pl.getBlockZ()) && m.cellX(pl.getBlockX()) == x && m.cellY(pl.getBlockZ()) == y) {
                if (busy()) engage(pl, m.mapId(), e, p);
                else start(level.getServer(), pl, m.mapId(), e, p, null);
                return;
            }
    }

    private static final Map<UUID, Integer> lastRegion = new HashMap<>();

    /** The map note's region calls (StoryData.regionCalls): a common event when one steps into (or stands in) a region. */
    private static void regionCall(ServerPlayer player, MapLayout map, int x, int y, Long previous) {
        int mapId = map.mapId();
        boolean moved = previous == null || previous != cellKey(map, x, y);
        int region = DreamMeadow.northLip(mapId, x, y) ? 10 : StoryData.region(mapId, x, y);
        Integer was = lastRegion.put(player.getUUID(), mapId << 8 | region);
        int[] call = StoryData.regionCalls(mapId).get(region);
        if (call == null) return;
        if (call[1] == 0 && was != null && was == (mapId << 8 | region)) return;      // type 0: only on coming in
        if (call[1] != 0 && !moved && was != null) return;                              // (type 1: each step here)
        // A second player may enter after CE71 ends and before the collapse autorun changes the map.
        if (call[0] == 71 && (mapId == 97 || mapId == 98)
                && StoryState.get(player.level().getServer()).var(55) >= mapId - 96) return;
        // Minecraft lets the camera turn independently of the step. A region's recoil
        // needs the actual approach cell, even if the common event runs a tick later.
        UUID who = player.getUUID();
        var entry = previous != null && previous >>> 40 == mapId && moved
                ? new PendingCommons.Entry(mapId, x, y, (int) (previous >>> 20 & 0xFFFFF), (int) (previous & 0xFFFFF), who)
                : new PendingCommons.Entry(mapId, x, y, x, y, who);
        if (!pendingCommons.region(call[0], who, entry)) return;
        LOGGER.info("BS2 story: map {} region {} runs common event {}", mapId, region, call[0]);
    }

    // A bumped lock stays one cell ahead. touch() clears blockedCell under the stationary player.
    private static final Map<UUID, Long> heldLock = new HashMap<>();
    private static final Map<java.util.UUID, Long> lastBump = new java.util.HashMap<>();
    private static final Map<java.util.UUID, net.minecraft.world.phys.Vec3> lastPos = new java.util.HashMap<>();

    /**
     * A player walking into an event that stands in the way (priority "same as characters": a door, someone) and starts
     * on touch: the game starts it when the player tries to step into its cell (one cannot stand on it). Where their keys
     * move them, a little ahead of where they stand; at most once a second.
     */
    public static boolean bump(ServerPlayer player, MapLayout m) {
        boolean fighting = busy();
        if (fighting && !fieldEncounter(m.mapId())) return false;
        var in = player.getLastClientInput();
        double fw = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0), side = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
        if (fw == 0 && side == 0) {
            heldLock.remove(player.getUUID());
            return false;
        }
        double yaw = Math.toRadians(player.getYRot());
        double mx = -Math.sin(yaw) * fw + Math.cos(yaw) * side, mz = Math.cos(yaw) * fw + Math.sin(yaw) * side;
        double l = Math.sqrt(mx * mx + mz * mz);
        // the first cell ahead that is not one's own (a door's picture stands solid in front of its cell: one stops
        // up to a block short of the cell itself, so look a little further than one step)
        int x = -1, y = -1;
        for (double reach : new double[] {0.9, 1.5, 2.1}) {
            int bx = (int) Math.floor(player.getX() + mx / l * reach), bz = (int) Math.floor(player.getZ() + mz / l * reach);
            if (!m.covers(bx, bz)) return false;
            if (m.cellX(bx) == m.cellX(player.getBlockX()) && m.cellY(bz) == m.cellY(player.getBlockZ())) continue;
            x = m.cellX(bx); y = m.cellY(bz);
            break;
        }
        if (x < 0) return false;
        Long held = heldLock.get(player.getUUID());
        if (held != null && held != cellKey(m, x, y)) heldLock.remove(player.getUUID());
        // ... and only while one is held back (keys down, but hardly moving since the last tick: not walking past it)
        var was = lastPos.put(player.getUUID(), player.position());
        if (was == null || was.distanceToSqr(player.position()) > 0.0025) return false;
        long now = player.level().getGameTime();
        Long last = lastBump.get(player.getUUID());
        if (!fighting && last != null && now - last < 20) return false;
        StoryState s = StoryState.get(player.level().getServer());
        for (StoryData.Event e : StoryData.events(m.mapId())) {
            if (!at(m.mapId(), e, x, y) || battling(m.mapId(), e.id())) continue;
            StoryData.Page p = s.page(m.mapId(), e);
            if (EventMotion.contact(m.mapId(), e, p) != EventMotion.Contact.BUMP || empty(p)) continue;
            if (fighting) {
                // A still-running second patrol page can temporarily refuse the door.
                // Retry on the next contact sample instead of consuming a second of input.
                boolean handled = m.mapId() == 51 && e.id() == 15
                        ? engage(player, 51, e, p) : escapeThrough(player, new Found(m.mapId(), e, p));
                if (handled) lastBump.put(player.getUUID(), now);
                return handled;
            }
            long cell = cellKey(m, x, y);
            if (e.pages().stream().anyMatch(q -> q.cond().item() && q.cond().itemId() == 47)
                    && !p.cond().item() && !p.cond().selfSwitch() && !dev.bs2mc.combat.PlaytestMode.active(player)) {
                if (held != null && held == cell) return false;
                heldLock.put(player.getUUID(), cell);
            }
            Long blocked = blockedCell.put(player.getUUID(), cell);
            if (blocked != null && blocked == cell) return false;
            lastBump.put(player.getUUID(), now);
            start(player.level().getServer(), player, m.mapId(), e, p, null);
            return true;
        }
        return false;
    }

    /** Whether the map has the game's events at all (without the game: none, and the exits work by themselves). */
    public static boolean knows(int mapId) {
        return !StoryData.events(mapId).isEmpty();
    }

    private static final double EXAMINE_REACH = 3.6;

    // VX checks the second cell in the same direction when the intervening tile is
    // a counter. Keep the normal aim, occlusion, door and page checks in facing().
    static double actionReach(int map, StoryData.Page page, int cx, int cy, int ex, int ey) {
        if (page.trigger() != 0 || page.priority() != 1
                || !(cx == ex && Math.abs(cy - ey) == 2 || cy == ey && Math.abs(cx - ex) == 2))
            return EXAMINE_REACH;
        var grid = StoryData.passage(map);
        int x = (cx + ex) / 2, y = (cy + ey) / 2;
        if (grid != null && grid.inside(x, y)) {
            for (int z = 2; z >= 0; z--)
                if ((grid.tileset().flag(grid.data().get(x, y, z)) & 0x80) != 0) return 4.5;
        }
        return EXAMINE_REACH;
    }

    // Conversations on empty cells use the event that actually draws Cheshire.
    static int examineDrawing(int map, int event) {
        if (map == 51 && event == 95) return 59;
        if (map == 2 && event == 47) return 46;
        if (map == 156 && event == 46) return 45;
        return event;
    }

    // 2/e46 faces south, four blocks up the facade. Limit approach along the street, then
    // intersect the actual plane so a steep ray cannot select empty space below the drawing.
    static double lutwidgeCatHit(Vec3 eye, Vec3 look, Vec3 base, float scale) {
        if (look.z >= 0 || eye.z <= base.z) return -1;
        double t = (base.z - eye.z) / look.z;
        if (t * look.horizontalDistance() > EXAMINE_REACH) return -1;
        // The down-facing 44 x 48 frame has ink from rows 13 through 41 (six clear rows below).
        double pixel = scale / 16.0;
        double x = eye.x + t * look.x - base.x, y = eye.y + t * look.y - base.y;
        return Math.abs(x) <= 22 * pixel && y >= 6 * pixel && y <= 35 * pixel ? t : -1;
    }

    // 160/e9 has no sprite. The oval is painted on the wall above the secret
    // door, higher than the default target for an empty action cell.
    static double portraitHit(Vec3 eye, Vec3 look, MapLayout map) {
        double depth = eye.z - (map.oz() + 42);
        if (depth <= 0 || look.z >= 0) return -1;
        double t = depth / -look.z;
        if (t * look.horizontalDistance() > EXAMINE_REACH) return -1;
        double x = eye.x + t * look.x - (map.ox() + 29);
        double y = eye.y + t * look.y - (map.oy() + 2.95);
        return Math.hypot(x / 0.75, y / 0.93) <= 1 ? t : -1;
    }

    private record Found(int map, StoryData.Event event, StoryData.Page page) {}

    /** Integrated server only. Reuse the captured ray without invoking the event or changing the hint. */
    public static void recordShotTarget(ServerPlayer player, int id, int mapId, int x, int y, Vec3 eye, Vec3 look) {
        if (!PerformanceLog.active()) return;
        MapLayout map = player == null ? null : mapOf(player);
        if (map == null || map.mapId() != mapId || map.cellX(player.getBlockX()) != x || map.cellY(player.getBlockZ()) != y) {
            PerformanceLog.record("shot_target", "id=%d status=moved", id);
            return;
        }
        var state = StoryState.get(player.level().getServer());
        var found = facing(player, map, eye, look);
        int action = found == null ? 0 : found.event.id();
        int drawing = examineDrawing(mapId, action);
        var entity = action == 0 ? null : MapEvents.live(mapId, drawing);
        boolean visible = entity != null && !entity.sheet().isEmpty() && entity.opacity() > 0;
        var fight = state.battle();
        long running = current == null ? 0 : currentEvent;
        PerformanceLog.record("shot_target", "id=%d status=sampled action=%d page=%d sprite=%d busy=%s "
                        + "running_map=%d running_event=%d troop=%d v11=%d v38=%d god=%s",
                id, action, found == null ? -1 : found.event.pages().indexOf(found.page), visible ? drawing : 0,
                busy(), running >>> 32, (int) running, fight == null ? 0 : fight.troop(),
                state.var(11), state.var(38), dev.bs2mc.combat.PlaytestMode.active(player));
    }

    /** Use the same visible target for the prompt, the examine key and the captured shot. */
    private static Found facing(ServerPlayer player) {
        MapLayout m = mapOf(player);
        return m == null ? null : facing(player, m, player.getEyePosition(), player.getViewVector(1.0F));
    }

    // Ignore a direction-only inscription when facing away. At 101 (22,26)
    // its invisible hit box otherwise wins over the NPC directly ahead.
    static boolean actionFacing(List<StoryData.Cmd> list, int direction) {
        int first = 0;
        while (first < list.size() && (list.get(first).code() == 108 || list.get(first).code() == 408)) first++;
        if (first >= list.size()) return true;
        var guard = list.get(first);
        if (guard.code() != 111 || guard.indent() != 0 || guard.i(0) != 6 || guard.i(1) != -1
                || guard.i(2) == direction) return true;
        // Never suppress a real else branch or any code following the conditional.
        for (int i = first + 1; i < list.size(); i++) {
            var c = list.get(i);
            if (c.indent() != 0) continue;
            if (c.code() == 411 && i + 2 < list.size() && list.get(i + 1).code() == 0) {
                c = list.get(i + 2);
                i += 2;
            }
            return !(c.code() == 412 && c.indent() == 0 && i + 2 == list.size() && list.getLast().code() == 0);
        }
        return true;
    }

    private static Found facing(ServerPlayer player, MapLayout m, Vec3 eye, Vec3 look) {
        StoryState s = StoryState.get(player.level().getServer());
        int cx = m.cellX(player.getBlockX()), cy = m.cellY(player.getBlockZ());
        Found best = null, under = null;
        double bestScore = Double.MAX_VALUE;
        for (StoryData.Event e : StoryData.events(m.mapId())) {
            int[] at = EventMotion.cell(m.mapId(), e.id());
            int ex = at == null ? e.x() : at[0], ey = at == null ? e.y() : at[1];
            if (Math.abs(ex - cx) > 2 || Math.abs(ey - cy) > 2) continue;
            StoryData.Page p = s.page(m.mapId(), e);
            // The patrol's hidden source is still on its original cell during battle.
            // It must not intercept an action aimed at a visible door behind it.
            if (p == null || empty(p) || battling(m.mapId(), e.id())) continue;
            boolean own = ex == cx && ey == cy;
            // the action button starts an action event; a touch event only one in the way (a door, someone: the game's
            // event bumped into) - not one lying on the floor ahead (a pit, a fall: its touch is meant for the feet)
            boolean ok = p.trigger() == 0 || (!own && p.priority() == 1
                    && EventMotion.contact(m.mapId(), e, p) != EventMotion.Contact.NONE);
            if (!ok || p.trigger() == 0 && !actionFacing(p.list(), PlayerRoute.dirOf(player.getYRot()))) continue;
            int drawing = examineDrawing(m.mapId(), e.id());
            var ent = MapEvents.live(m.mapId(), drawing);
            // Wall doors have below-player priority even while standing on their action cell.
            boolean locked = m.mapId() == 8 && e.id() == 48 && p == e.pages().getFirst();
            boolean wallDoor = locked || EscapeDoor.facesNorth(p);
            double artHit = Double.NaN;
            if (wallDoor) {
                if (ent == null || ent.opacity() == 0 || !ent.sheet().equals("!_doors")
                        || !locked && player.getDirection() != net.minecraft.core.Direction.NORTH) continue;
                var frame = ent.doorFrame();
                if (frame != null) artHit = frame.hit(eye, look, ent.position(), ent.scale(), ent.dir(), EXAMINE_REACH);
            } else if (m.vox() && m.mapId() == 160 && e.id() == 9 && ex == 14 && ey == 20) {
                artHit = portraitHit(eye, look, m);
            } else if (FloorDrawing.lying(ent)) artHit = FloorDrawing.hit(ent, eye, look, EXAMINE_REACH);
            else if (PickupGlow.matches(ent)) artHit = PickupGlow.hit(ent, eye, look, EXAMINE_REACH);
            if (!Double.isNaN(artHit)) {
                if (artHit > 0 && artHit * 0.1 < bestScore && clearView(player, eye, look, artHit, ent)) {
                    bestScore = artHit * 0.1;
                    best = new Found(m.mapId(), e, p);
                }
                continue;
            }
            // Keep the underfoot fallback for action cells without a floor drawing.
            if (own && !wallDoor && p.priority() != 1) {
                if (under == null && look.y < -0.75) under = new Found(m.mapId(), e, p);
                continue;
            }
            if (drawing != e.id() && (ent == null || ent.sheet().isEmpty() || ent.opacity() == 0)) continue;
            boolean perched = m.mapId() == 156 && e.id() == 46 && ent.sheet().equals(TeaCat.SHEET)
                    && TeaCat.perched(m, ent.position());
            if (perched || m.mapId() == 2 && e.id() == 47) {
                double distance = perched ? TeaCat.hit(eye, look, ent.position(), ent.scale(), EXAMINE_REACH)
                        : lutwidgeCatHit(eye, look, ent.position(), ent.scale());
                if (distance > 0 && distance * 0.1 < bestScore && clearView(player, eye, look, distance, ent)) {
                    bestScore = distance * 0.1;
                    best = new Found(m.mapId(), e, p);
                }
                continue;
            }
            double bx, bz, y0, y1, r;
            if (ent != null && !ent.sheet().isEmpty()) {
                bx = ent.getX(); bz = ent.getZ();
                // the drawing, not the entity's box: a picture stands up to its frame's height (a cat on a ledge, a tall
                // knight), and is a box about one tile across
                y0 = ent.getY() - 0.3;
                y1 = ent.getY() + Math.max(1.2, Math.max(ent.getBbHeight(), 2.0 * ent.scale()));
                r = 0.8;
                if (drawing != e.id()) {
                    // The drawing begins above the band's lower edge. Keep an approach from the path possible.
                    r = 1.12;
                    y0 = ent.getY() - 0.20;
                    y1 = ent.getY() + 1.65;
                }
            } else {
                bx = m.ox() + ex * MapLayout.BLOCKS + 1.0; bz = m.oz() + ey * MapLayout.BLOCKS + 1.0;
                int top = m.top(ex, ey);
                double floor = top == MapLayout.NO_TOP ? player.getY() : Math.min(top + 1, player.getY() + 1);
                y0 = Math.min(floor, player.getY()) - 0.2;
                y1 = Math.max(floor, player.getY()) + 2.6;
                r = 1.0;
            }
            // nearest approach of the view ray to the box (sampled along the ray: short, a few dozen steps)
            double bestD = Double.MAX_VALUE, enter = -1;
            double reach = actionReach(m.mapId(), p, cx, cy, ex, ey);
            for (double t = 0.3; t <= reach; t += 0.1) {
                double px = eye.x + look.x * t, py = eye.y + look.y * t, pz = eye.z + look.z * t;
                double hx = Math.max(0, Math.hypot(px - bx, pz - bz) - r);
                double hy = py < y0 ? y0 - py : py > y1 ? py - y1 : 0;
                double d = Math.hypot(hx, hy);
                if (d < bestD) bestD = d;
                if (enter < 0 && d <= 0.3) enter = t;
            }
            if (bestD > 0.3) continue;
            if (!clearView(player, eye, look, enter, ent)) continue;
            // A distant counter must not steal the action of a nearer event.
            double score = bestD * 4 + enter * 0.1 + (enter > EXAMINE_REACH ? 2 : 0);
            if (score < bestScore) { bestScore = score; best = new Found(m.mapId(), e, p); }
        }
        return best != null ? best : under;
    }

    static boolean clearView(ServerPlayer player, Vec3 eye, Vec3 look, double enter, MapEventEntity target) {
        // A closed event panel is not part of the block ray. It can itself be the action.
        if (Double.isFinite(MapEventEntity.doorDistance(player.level(), eye, eye.add(look.scale(enter)), target)))
            return false;
        // Stop just short of the surface: a door in a wall is reached at its face.
        Vec3 to = eye.add(look.scale(Math.max(0.0, enter - 0.35)));
        var hit = player.level().clip(new net.minecraft.world.level.ClipContext(eye, to,
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                || player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof dev.bs2mc.block.BonfireBlock;
    }

    /** Whether event {@code e} is on cell (x, y) now (where its moves took it, or where the map puts it). */
    private static boolean at(int mapId, StoryData.Event e, int x, int y) {
        int[] c = EventMotion.cell(mapId, e.id());
        return c == null ? e.x() == x && e.y() == y : c[0] == x && c[1] == y;
    }

    private static boolean empty(StoryData.Page p) {
        for (StoryData.Cmd c : p.list()) if (c.code() != 0 && c.code() != 108 && c.code() != 408) return false;
        return true;
    }

    private static void start(MinecraftServer server, ServerPlayer who, int mapId, StoryData.Event e, StoryData.Page p, String key) {
        start(server, who, mapId, e, p, key, null);
    }

    private static void start(MinecraftServer server, ServerPlayer who, int mapId, StoryData.Event e,
                              StoryData.Page p, String key, MapEvents.Notice notice) {
        // Another player may log in away from the arena before the owner of a saved fight.
        StoryState story = StoryState.get(server);
        if (story.pendingEncounter() || story.prologue() != null) return;
        if (key == null && canAnswer(who)) {
            boolean god = dev.bs2mc.combat.PlaytestMode.active(who);
            boolean fighting = busy() || StoryBattle.active();
            if (PlaytestDoor.gate(story, mapId, e, p, god, fighting)) {
                MapLayout map = mapOf(who);
                Vec3 dest = map == null || map.mapId() != mapId ? null : PlaytestDoor.landing(map, e, who.position());
                if (dest == null || !MapWorld.hasStandingRoom(who, (ServerLevel) who.level(), dest)
                        || !who.level().noCollision(who, who.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(dest))) {
                    who.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bs2mc.god_gate_blocked"));
                    return;
                }
                MapWorld.correctPosition(who, dest);
                MapWorld.arrived(who, map, map.cellX(who.getBlockX()), map.cellY(who.getBlockZ()));
                MapWorld.cancelDash(who);
                who.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bs2mc.god_gate"));
                return;
            }
            var passage = PlaytestDoor.passage(mapId, e, p, god, fighting);
            boolean north = who.getDirection() == net.minecraft.core.Direction.NORTH;
            if (passage == null) passage = PlaytestDoor.cityPassage(mapId, e, p, god, fighting, north);
            int destMap = PlaytestDoor.keyedDestination(mapId, e);
            if (passage != null) {
                if (!prepareDoor(who, passage, destMap)) {
                    who.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bs2mc.god_key_missing"));
                    return;
                }
                who.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bs2mc.god_key"));
                p = passage;
            } else if (destMap > 0 && p != null && p.cond().item() && p.cond().itemId() == 47
                    && (mapId == 51 || north) && !prepareDoor(who, p, destMap)) {
                // In a partial map pack, fail before commands 123 and 126 can spend the shared key.
                who.sendSystemMessage(net.minecraft.network.chat.Component.translatable("command.bs2mc.no_map", destMap));
                return;
            }
            if (e != null && e.pages().stream().anyMatch(q -> q.cond().item() && q.cond().itemId() == 47))
                LOGGER.info("BS2 lock: map={} event={} page={} I47={} A={} C={} god={}", mapId, e.id(),
                        e.pages().indexOf(p), story.count('i', 47), story.self(mapId, e.id(), "A"), story.self(mapId, e.id(), "C"), god);
        }
        List<StoryData.Cmd> list = p == null ? List.of() : p.list();
        int page = e == null ? -1 : e.pages().indexOf(p);
        current = new Interpreter(new ServerHost(server, page, false, notice), mapId, e == null ? 0 : e.id(), list);
        story.beginPrologue(current, page);
        PlayerRoute.board(mapId, e);
        if (e != null) {
            scene(server, sceneMode(mapId, e.id(), list));
            if (sceneMode == 2 && who != null) {
                var area = mapOf(who);
                if (area != null && area.mapId() == mapId)
                    MapWorld.stopAt(who, area, e.x(), e.y(), who.position());
            }
        }
        // In VX the mirror owns movement from the first turn, well before the camera pan.
        // Otherwise holding forward through a dash moves the retreat a cell closer to e49.
        if (mapId == 2 && e != null && e.id() == 58 && (page == 0 || page == 1) && who != null) {
            var area = mapOf(who);
            if (area != null && area.mapId() == mapId) {
                MapWorld.stopAt(who, area, e.x(), e.y(), who.position());
                if (who.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE))
                    PacketDistributor.sendToPlayer(who, new dev.bs2mc.net.ScreenPayload("mirror_entry", List.of(), "", false));
            }
        }
        currentEvent = e == null ? 0 : ((long) mapId << 32) | e.id();
        owner = who == null ? null : who.getUUID();
        Menus.closeHeroes(server);
        versionAtStart = StoryState.get(server).version();
        autorunKey = key;
        shown = null;
        // talked to / touched: it stops wandering and turns to who started it (the game: Game_Event#lock)
        if (key == null && who != null && e != null && p != null) {
            int[] cell = null;
            if (who.level() instanceof ServerLevel lvl && lvl.dimension() == MapWorld.WONDERLAND)
                for (MapLayout m : MapPlacements.get(lvl).maps()) if (m.mapId() == mapId && m.covers(who.getBlockX(), who.getBlockZ())) cell = new int[] {m.cellX(who.getBlockX()), m.cellY(who.getBlockZ())};
            // Turning a static floor note to the reader selects an empty row on the blood sheet.
            var drawing = MapEvents.live(mapId, e.id());
            boolean floor = FloorDrawing.lying(drawing) && !drawing.moving() && p.moveType() == 0;
            EventMotion.lock(mapId, e.id(), p.directionFix() || floor ? null : cell);
        }
        LOGGER.info("BS2 story: map {} event {} ({}) starts", mapId, e == null ? "-" : e.id(), e == null ? "" : e.name());
    }

    private static void startCommon(MinecraftServer server, ServerPlayer who, StoryData.Common ce, String key, boolean wipe,
                                    PendingCommons.Entry entry) {
        int mapId = who == null ? 0 : partyMap(server);
        current = new Interpreter(new ServerHost(server, ce.id(), wipe, null, entry), mapId, 0, ce.list());
        // I95 returns the stored loadout before CE288 clears the challenge switch.
        // This common event is called from the bag, without an autorun key.
        if (key != null || ce.id() == 288) StoryState.get(server).beginPrologue(current, ce.id());
        if (wipe) {
            runningWipe = PartyDeath.Rest.get(server);
            if (!runningWipe.restore(current)) {
                LOGGER.warn("BS2 story: incompatible CE11 checkpoint, not replaying death effects");
                current = null;
                runningWipe = null;
                return;
            }
        }
        currentEvent = 0;
        owner = who == null ? null : who.getUUID();
        Menus.closeHeroes(server);
        versionAtStart = StoryState.get(server).version();
        autorunKey = key;
        shown = null;
    }

    // ---- running -------------------------------------------------------------------------------------------------

    // ---- parallel events -------------------------------------------------------------------------------------------

    private static final Set<UUID> streetViewers = new HashSet<>();
    private static int streetRequest, streetDeadline;

    public static void streetReady(ServerPlayer player, int request) {
        if (request == streetRequest && streetViewers.remove(player.getUUID()))
            LOGGER.debug("BS2 flyover: street rendered, waiting for {} viewer(s)", streetViewers.size());
    }

    private static void prepareStreet(MinecraftServer server) {
        streetViewers.clear();
        streetDeadline = server.getTickCount() + 120;
        var packet = new dev.bs2mc.net.ScreenPayload("flyover_ready", List.of(++streetRequest), "", false);
        for (var player : server.getPlayerList().getPlayers()) {
            var map = mapOf(player);
            if (map == null || map.mapId() != 2 || player.isSpectator()
                    || player.connection == null || !player.connection.hasChannel(packet.type())) continue;
            streetViewers.add(player.getUUID());
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    private static final ParallelCommons PARALLEL_COMMONS = new ParallelCommons();

    /** The parallel pages (trigger 4) running on the party's map, by event (map << 32 | event), with the page each runs. */
    private static final Map<Long, Interpreter> PARALLEL = new HashMap<>();
    private static final Map<Long, StoryData.Page> PARALLEL_PAGE = new HashMap<>();

    /**
     * The parallel pages of the events on the party's map run beside everything else, over and over as in the game
     * (a monster you ran from coming back after a while, lights, sounds...). What they would show in the message window
     * is passed over (the window is the story's); a beaten monster's comeback waits for a bonfire (Symbols.beaten).
     */
    private static void parallel(MinecraftServer server) {
        int mapId = partyMap(server);
        StoryState s = StoryState.get(server);
        java.util.Set<Long> on = new HashSet<>();
        if (mapId > 0) for (StoryData.Event e : StoryData.events(mapId)) {
            StoryData.Page p = s.page(mapId, e);
            if (p == null || p.trigger() != 4 || ownsDialogue(mapId, e, p) || empty(p) || Symbols.beaten(e, p)) continue;
            long key = ((long) mapId << 32) | e.id();
            on.add(key);
            Interpreter in = PARALLEL.get(key);
            if (in == null || !in.running() || PARALLEL_PAGE.get(key) != p) {
                in = Interpreter.parallelPage(new ParallelHost(server), mapId, e.id(), p, server.getPlayerCount() > 1);
                PARALLEL.put(key, in);
                PARALLEL_PAGE.put(key, p);
                if (mapId == 2 && e.id() == 88 && server.getPlayerCount() > 1) prepareStreet(server);
            }
            // Only hold this parallel page. A late viewer must never block the party indefinitely.
            if (mapId == 2 && e.id() == 88 && !streetViewers.isEmpty()) {
                if (server.getTickCount() < streetDeadline) continue;
                LOGGER.debug("BS2 flyover: street readiness timed out for {} viewer(s)", streetViewers.size());
                streetViewers.clear();
            }
            in.tick();
            if (in.awaiting()) in.answer(0);
        }
        if (mapId != 2) streetViewers.clear();
        PARALLEL.keySet().retainAll(on);
        PARALLEL_PAGE.keySet().retainAll(on);
        PARALLEL_COMMONS.tick(mapId, StoryBattle.active(), StoryData.commons(), new ParallelHost(server));
    }

    /** Install the waiting event before touch/autorun can replay its introduction. Spawn on the next tick. */
    public static void recoverBattle(ServerPlayer player) {
        if (current == null && !player.isSpectator() && !PartyDeath.wipePending()
                && !dev.bs2mc.combat.PlayerCombat.loading(player)) installBattle(player, false);
    }

    /** No live encounter survives a server restart during the wipe countdown. */
    static boolean resumeDefeat(MinecraftServer server) {
        if (current != null || StoryState.get(server).battle() == null) return false;
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if ((PartyDeath.ghost(p) || !p.isSpectator()) && installBattle(p, true)) return true;
        return false;
    }

    /** Revival happens after the interpreter tick. Commit 603 before a save can restore
     * the old 301, even if a fallen reader had an unanswered troop message. */
    static void settleDefeat(MinecraftServer server) {
        var story = StoryState.get(server);
        var saved = story.battle();
        if (saved == null) return;
        boolean patrol = PatrolGroup.valid(story, saved);
        if (!patrol && !StoryState.bossContinuation(saved) && !story.resumeLoss(saved)) return;
        var loss = Interpreter.resumeBattle(new ServerHost(server, saved.source()), saved, saved.root());
        if (loss == null || !loss.resumeDefeat()) return;
        patrols.abandon(story);
        StoryBattle.abandonAll();
        if (patrol && story.sw(6)) story.setSw(6, false);  // interrupted one-shot backstab
        current = loss;
        currentEvent = ((long) saved.map() << 32) | saved.event();
        if (!canAnswer(ownerPlayer(server))) {
            var next = party(server).stream().filter(StoryRunner::canAnswer).findFirst().orElse(null);
            owner = next == null ? null : next.getUUID();
        }
        shown = null;
        windowOpen = false;
        sendAll(server, StoryPayload.closed());
        current.tick();
        story.checkpointOutcome(current);
        if (!current.running()) finishCurrent(server, story);
    }

    private static boolean installBattle(ServerPlayer player, boolean defeat) {
        MinecraftServer server = player.level().getServer();
        StoryState state = StoryState.get(server);
        BattleCheckpoint saved = state.battle();
        if (saved == null && state.afterBattle() == null) {
            for (var candidate : state.additionalBattles()) {
                if (PatrolGroup.valid(state, candidate)) {
                    state.setBattle(candidate);
                    saved = candidate;
                    break;
                }
                state.removeAdditional(candidate.map(), candidate.event());
            }
        }
        boolean resolved = saved == null && !defeat;
        if (resolved) saved = state.afterBattle();
        if (saved == null) return false;
        MapLayout layout = mapOf(player);
        if (layout == null || (!resolved && layout.mapId() != saved.arena())) return false;
        if (dev.bs2mc.data.Bs2Game.files() == null) return false;
        if (StoryData.troop(saved.troop()) == null) {
            LOGGER.warn("BS2 story: missing troop {}. No outcome awarded.", saved.troop());
            state.setBattle(null);
            return false;
        }
        var host = new ServerHost(server, saved.source());
        current = resolved ? Interpreter.resumeOutcome(host, saved, saved.root())
                : Interpreter.resumeBattle(host, saved, saved.root());
        if (current == null) {
            LOGGER.warn("BS2 story: incompatible battle checkpoint on map {}, event {}. No outcome awarded.", saved.map(), saved.event());
            state.setBattle(null);
            return false;
        }
        if (defeat && !current.resumeDefeat()) {
            current = null;
            return false;
        }
        owner = player.getUUID();
        currentEvent = saved.event() == 0 ? 0 : ((long) saved.map() << 32) | saved.event();
        Menus.closeHeroes(server);
        versionAtStart = state.version();
        autorunKey = null;
        shown = null;
        if (defeat || resolved || !PatrolGroup.valid(state, saved)) state.clearAdditional();
        LOGGER.info("BS2 story: resuming {}troop {} at {}", resolved ? "outcome of " : "", saved.troop(), current.where());
        return true;
    }

    /** Pause if the party left during an award or fade. Do not transfer an empty party. */
    private static boolean resumePrologue(MinecraftServer server, StoryState story) {
        if (current != null && canAnswer(ownerPlayer(server))) return true;
        var reader = party(server).stream().filter(StoryRunner::canAnswer).findFirst().orElse(null);
        if (reader == null) return false;
        if (current != null) {
            // The usual handover below resends any unanswered question with a fresh prompt.
            if (!current.awaiting()) owner = reader.getUUID();
            return true;
        }
        var saved = story.prologue();
        String scene = saved.description();
        current = saved.resume(new ServerHost(server, saved.page()));
        if (current == null) {
            LOGGER.warn("BS2 story: incompatible {} checkpoint {}/e{}p{}", scene, saved.map(), saved.event(), saved.page());
            story.checkpointPrologue(null);
            return false;
        }
        currentEvent = saved.event() == 0 ? 0 : ((long) saved.map() << 32) | saved.event();
        owner = reader.getUUID();
        var sourceEvent = saved.event() == 0 ? null : StoryData.event(saved.map(), saved.event());
        if (sourceEvent != null && saved.page() >= 0 && saved.page() < sourceEvent.pages().size())
            scene(server, sceneMode(saved.map(), saved.event(), sourceEvent.pages().get(saved.page()).list()));
        Menus.closeHeroes(server);
        versionAtStart = story.version();
        autorunKey = saved.event() == 0 && saved.page() != 288 ? "c" + saved.page() : null;
        shown = null;
        if (saved.inAbyssBlackout()) screen(server, "fade", new int[] {0, 0}, "", false);
        LOGGER.info("BS2 story: resuming {} at {}", scene, current.where());
        return true;
    }

    /** Every server tick. */
    public static void tick(MinecraftServer server) {
        if (StoryBattle.unloaded()) {
            StoryBattle.abandonAll();
            patrols.clear();
            battleCell.clear();
            current = null;
            runningWipe = null;
            currentEvent = 0;
            owner = null;
            shown = null;
            windowOpen = false;
            sendAll(server, StoryPayload.closed());
            EventMotion.unlockAll();
        }
        StoryState story = StoryState.get(server);
        if (!StoryBattle.active() || PartyDeath.wipePending()) finishBattleTone(server);
        if (telescope.interrupted(story, telescope.active() ? partyMap(server) : 0)
                || telescope.active() && (PartyDeath.wipePending() || !canAnswer(ownerPlayer(server))))
            closeTelescope(server, story);
        // Do this even if a backstab prompt has no living reader. Only one 603 may run.
        if (PartyDeath.wipePending()) {
            patrols.abandon(story);
            if (current == null || PatrolGroup.valid(story, story.battle())) return;
        }
        if (story.prologue() != null && !resumePrologue(server, story)) return;
        if (current == null && story.pendingEncounter()) {
            for (ServerPlayer player : party(server)) recoverBattle(player);
            if (current == null) return;
        }
        int map = partyMap(server);
        story.visitMap(map);
        // Do not run down the route timeout, change floors or transfer an empty lift.
        if (map == 0 && PlayerRoute.riding()) return;
        StoryAudio.tick(server, map);
        if (current == null) PlayerRoute.idleLift(map, story);
        PlayerRoute.tick(server);
        if (server.getTickCount() % 20 == 7) bonfiresLit(server);
        animationTick(server);
        undark(server);
        parallel(server);
        if (telescope.active() && current == null) {
            if (telescope.showingPortrait()) {
                // Run the original update only when the clock changes the face. Input closes the dedicated layer.
                if (telescope.needsRefresh(story)) {
                    var event = StoryData.event(160, 10);
                    start(server, ownerPlayer(server), 160, event, story.page(160, event), "e160:10:0");
                }
                return;
            }
            // e43p0 polls Cancel. Hold the view without spending the autorun or replaying picture 1.
            if (story.sw(394)) {
                var event = StoryData.event(9, 43);
                start(server, ownerPlayer(server), 9, event, story.page(9, event), "e9:43:1");
            }
            return;
        }
        if (current == null) {
            List<ServerPlayer> party = party(server);
            PendingCommons.Request next = party.isEmpty() ? null : pendingCommons.poll();
            StoryData.Common common = next == null ? null : StoryData.common(next.id());
            if (common != null) {
                ServerPlayer who = next.who() == null ? null : server.getPlayerList().getPlayer(next.who());
                // Only interruptForWipe queues an ownerless CE11. A 603 branch runs inside the original story.
                boolean wipe = next.who() == null && next.id() == PartyDeath.DEATH_EVENT;
                if (Interpreter.personalUse(next.itemId(), next.id()) && (!canAnswer(who) || !party.contains(who))) return;
                startCommon(server, who != null && party.contains(who) ? who : party.getFirst(), common, null, wipe, next.entry());
                if (current != null) current.sourceItem(next.itemId(), next.id());
                return;
            }
            autorun(server);
            return;
        }
        // No transfer until there is a living party to move.
        if ((runningWipe != null || story.afterBattle() != null) && party(server).isEmpty()) return;
        current.checkBuyer(canAnswer(ownerPlayer(server)));
        // the one who answers left: another of the party takes over (the window comes to them)
        if (current.awaiting() && !canAnswer(ownerPlayer(server))) {
            ServerPlayer previous = ownerPlayer(server);
            if (previous != null) sendOne(previous, StoryPayload.closed());
            owner = null;
            ServerPlayer next = party(server).stream().filter(StoryRunner::canAnswer).findFirst().orElse(null);
            if (next == null) return; // keep the interpreter and the unanswered message until someone returns
            owner = next.getUUID();
            if (shown != null) {
                shown = shown.forReader(false, ++nextPrompt);
                sendAll(server, shown);
            }
        }
        patrols.tick();
        // answer() checkpoints a submitted reply. An unchanged prompt cannot advance its frame.
        boolean waiting = shown != null && current.awaiting() && !current.fighting();
        current.tick();
        if (current.running() && !patrols.restored(story) && !story.sw(6) && fieldEncounter(current.mapId))
            restorePatrols(server, story);
        story.checkpointOutcome(current);
        if (!waiting || !current.awaiting()) story.checkpointPrologue(current);
        if (runningWipe != null) {
            runningWipe.checkpoint(current);
            if (!current.running()) runningWipe = null;
        }
        // (a story that has stood on one command for a minute, and does not wait for an answer: in the log)
        String w = current == null ? null : current.where();
        if (w != null && w.equals(lastWhere) && !current.awaiting()) {
            ++sameFor;
            // a wait for a move route that has not ended in 20 s: the story goes on without it (a stuck story blocks
            // every exit, door and talk on the server); a minute on anything else - in the log, and `/bs2 story`
            if (sameFor == 400 && current.unstick()) LOGGER.warn("BS2 story: waited 20 s for a move route at {} - going on", w);
            if (sameFor == 1200) LOGGER.warn("BS2 story: stuck for a minute at {}", w);
        } else {
            lastWhere = w;
            sameFor = 0;
        }
        // read, and no other message came after it (a wait, a battle, a transfer...): the window goes meanwhile
        if (windowOpen && shown == null && current.running() && !current.awaiting()) {
            windowOpen = false;
            sendAll(server, StoryPayload.closed());
        }
        if (!current.running()) finishCurrent(server, story);
    }

    private static void restorePatrols(MinecraftServer server, StoryState state) {
        for (var saved : state.additionalBattles()) {
            if (patrols.contains(saved.map(), saved.event())) continue;
            var event = saved.map() == current.mapId && PatrolGroup.valid(state, saved)
                    ? Interpreter.resumeBattle(new ServerHost(server, saved.source()), saved, saved.root()) : null;
            if (event != null) {
                patrols.add(event);
                EventMotion.lock(saved.map(), saved.event(), null);
                LOGGER.info("BS2 story: resuming patrol {} at {}", saved.troop(), event.where());
            } else {
                LOGGER.warn("BS2 story: skipping incompatible patrol {} on {} without rewards", saved.event(), saved.map());
                state.removeAdditional(saved.map(), saved.event());
            }
        }
    }

    private static void finishCurrent(MinecraftServer server, StoryState s) {
        scene(server, 0);
        travelFor = null;
        windowOpen = false;
        if (!patrols.empty()) {
            EventMotion.unlock(current.mapId, current.eventId);
            current = patrols.promote(s);
            currentEvent = ((long) current.mapId << 32) | current.eventId;
            shown = null;
            sendAll(server, StoryPayload.closed());
            return;
        }
        if (PlayerRoute.riding()) PlayerRoute.idleLift(current.mapId, s);
        if (autorunKey != null && s.version() == versionAtStart) spent.add(autorunKey + "@" + s.version());
        if (current.skipped() > 0) LOGGER.debug("BS2 story: {} commands passed over (not ported yet)", current.skipped());
        battleCell.clear();
        current = null;
        currentEvent = 0;
        shown = null;
        EventMotion.unlockAll();
        sendAll(server, StoryPayload.closed());
    }

    // 261/e15 is the only parallel map page that asks direct questions. Give it
    // the normal reader, handoff and save path after the transfer from 180 ends.
    static boolean ownsDialogue(int map, StoryData.Event e, StoryData.Page p) {
        return map == 261 && e.id() == 15 && p.trigger() == 4 && p == e.pages().getFirst();
    }

    /** An autorun page on the party's map, or a common event whose switch is on, starts by itself. */
    private static void autorun(MinecraftServer server) {
        List<ServerPlayer> party = party(server);
        if (party.isEmpty()) return;
        int mapId = partyMap(server);
        StoryState s = StoryState.get(server);
        if (mapId > 0) for (StoryData.Event e : StoryData.events(mapId)) {
            StoryData.Page p = s.page(mapId, e);
            if (p == null || (p.trigger() != 3 && !ownsDialogue(mapId, e, p)) || empty(p)) continue;
            if (PrologueCheckpoint.abyss(mapId, e.id())) continue; // started by touch behind the tree
            String key = "e" + mapId + ":" + e.id() + ":" + e.pages().indexOf(p);
            if (spent.contains(key + "@" + s.version())) continue;
            start(server, party.getFirst(), mapId, e, p, key);
            return;
        }
        for (StoryData.Common ce : StoryData.commons()) {
            if (ce == null || ce.trigger() != 1 || !s.sw(ce.switchId()) || ce.list().size() <= 1) continue;
            String key = "c" + ce.id();
            if (spent.contains(key + "@" + s.version())) continue;
            startCommon(server, party.getFirst(), ce, key, false, null);
            return;
        }
    }

    /** A player's answer to the message on their screen. Only the one who answers is heard. */
    public static void answer(ServerPlayer player, StoryInputPayload reply) {
        if (current == null || !current.awaiting() || shown == null || !shown.accepts(reply)) return;
        if (!canAnswer(player) || player != ownerPlayer(player.level().getServer())) return;
        shown = null;
        if (reply.text().isEmpty()) current.answer(reply.choice());
        else current.answerText(reply.text());
        var story = StoryState.get(player.level().getServer());
        story.checkpointOutcome(current);
        story.checkpointPrologue(current);
    }

    /**
     * Whether someone of the party holds the game's button {@code b}: the arrows are where their keys move them on the
     * map (W/A/S/D turned by the way they look: "down" is walking south, as the game's map is drawn), A (Shift, the
     * game's dash) is sprinting or sneaking, C (the action key) jumping.
     */
    static boolean pressed(MinecraftServer server, int b) {
        for (ServerPlayer p : party(server)) {
            var in = p.getLastClientInput();
            if (b == 11 && (in.sprint() || in.shift())) return true;
            if (b == 13 && in.jump()) return true;
            if (b != 2 && b != 4 && b != 6 && b != 8) continue;
            double yaw = Math.toRadians(p.getYRot());
            double fw = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0), side = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
            if (fw == 0 && side == 0) continue;
            double mx = -Math.sin(yaw) * fw + Math.cos(yaw) * side, mz = Math.cos(yaw) * fw + Math.sin(yaw) * side;
            int dir = Math.abs(mz) >= Math.abs(mx) ? (mz > 0 ? 2 : 8) : (mx > 0 ? 6 : 4);
            if (dir == b) return true;
        }
        return false;
    }

    /** Every few ticks per player: the "[R] examine" hint, when what is in front of them changes. */
    public static void hint(ServerPlayer player) {
        boolean show = false;
        if (!player.isSpectator() && player.level().dimension() == MapWorld.WONDERLAND) {
            if (!busy()) show = facing(player) != null;
            else if (canAnswer(player) && current != null && fieldEncounter(current.mapId) && !PlayerRoute.active()) {
                var target = facing(player);
                var state = StoryState.get(player.level().getServer());
                if (target != null && target.map == current.mapId && ordinaryEncounter(state, target.map)
                        && patrols.canEscape(state)) {
                    int dest = EscapeDoor.exit(target.map, target.event.id(), target.page,
                            player.getDirection() == net.minecraft.core.Direction.NORTH);
                    show = EscapeDoor.pondSlide(target.map, target.event.id(), target.page) != null
                            && PlayerRoute.pondApproach(mapOf(player), player.position())
                            || dest > 0 && dest != target.map || PickupGlow.matches(MapEvents.live(target.map, target.event.id()))
                            && FieldPickup.available(state, target.map, target.event, target.page);
                }
            }
        }
        Boolean was = hint.put(player.getUUID(), show);
        if (was == null || was != show) PacketDistributor.sendToPlayer(player, new StoryHintPayload(show));
    }

    // ---- animations (Show Animation 212): their sounds at their frames, their pictures (AnimEntity) on the target ----

    private static void showBalloon(MinecraftServer server, int map, int event, int target, int icon) {
        if (target < 0) screen(server, "balloon", new int[] {icon}, "", false);
        else MapEvents.balloon(map, target == 0 ? event : target, icon);
    }

    private static List<?> animations;
    private record AnimationSound(long tick, RObject se, AnimEntity effect) {}
    private static final List<AnimationSound> animationSounds = new java.util.ArrayList<>();

    /** /bs2 dev anim: an animation on the player (event -1) or on an event of the party's map. */
    public static int debugAnimation(MinecraftServer server, int animationId, int event) {
        return animation(server, event, animationId, partyMap(server), Math.max(event, 0));
    }

    private static RObject animationData(int animationId) {
        if (animationId <= 0) return null;
        if (animations == null) {
            animations = List.of();
            try {
                var f = dev.bs2mc.data.Bs2Game.files();
                if (f != null && f.loadData("Animations") instanceof List<?> l) animations = l;
            } catch (Exception e) {
                LOGGER.warn("BS2: no animations: {}", e.toString());
            }
        }
        return animationId < animations.size() && animations.get(animationId) instanceof RObject a ? a : null;
    }

    private static void scheduleSounds(MinecraftServer server, RObject a, AnimEntity effect) {
        long now = server.getTickCount();
        int rate = effect == null ? AnimEntity.NORMAL_RATE : effect.rate();
        for (Object t : a.list("timings")) {
            if (!(t instanceof RObject tm) || tm.o("se") == null || tm.o("se").s("name").isEmpty()) continue;
            animationSounds.add(new AnimationSound(now + tm.i("frame") * (long) rate / 3, tm.o("se"), effect));
        }
    }

    /** One world effect per target. Only the first target of a group plays the party-wide SE track. */
    public static boolean animateSkill(Entity target, int animationId, boolean sound) {
        return animateSkill(target, animationId, sound, AnimEntity.NORMAL_RATE);
    }

    /** VR damage.js playerHitEnemy plays the blade's frames and sound cues at double speed. */
    public static boolean animateWeaponArt(Entity target, int animationId) {
        return animateSkill(target, animationId, true, AnimEntity.BLADE_RATE);
    }

    private static boolean animateSkill(Entity target, int animationId, boolean sound, int rate) {
        if (target == null || target.isRemoved() || !(target.level() instanceof ServerLevel level)) return false;
        RObject a = animationData(animationId);
        if (a == null) return false;
        var effect = new AnimEntity(dev.bs2mc.Bs2Mc.ANIM.get(), level);
        effect.set(animationId, target instanceof ServerPlayer ? 0.45F : 1.0F, animationLife(a, rate), rate);
        effect.follow(target, a.i("position"));
        if (!level.addFreshEntity(effect)) return false;
        if (sound) scheduleSounds(level.getServer(), a, effect);
        return true;
    }

    private static int animationLife(RObject a, int rate) {
        return Math.max(1, a.i("frame_max") * rate / 3);
    }

    static int animation(MinecraftServer server, int target, int animationId, int mapId, int eventId) {
        RObject a = animationData(animationId);
        if (a == null) return 0;
        scheduleSounds(server, a, null);
        // where: before the player's eyes (small), or on the event - its picture if it is out, else its cell - at the
        // height of a person (1.6 m), its head or feet as the animation says (screen.js animAnchor)
        ServerLevel w = server.getLevel(MapWorld.WONDERLAND);
        ServerPlayer p = heroPlayer(server);
        // The viewer can move and turn during 212. Use the same tracked anchor as
        // skills, keeping screen effects and the two fixed stage columns in world space.
        int life = animationLife(a, AnimEntity.NORMAL_RATE);
        int id = target == 0 ? eventId : target;
        Entity actor = target < 0 ? p : MapEvents.live(mapId, id);
        if (w != null && actor != null && actor.level() == w && a.i("position") != 3
                && (target < 0 || animationId != 57 && animationId != 65)
                && animateSkill(actor, animationId, false)) return life;
        net.minecraft.world.phys.Vec3 at = null;
        float size = 1.0F;
        double h = 1.6 / 0.75;
        if (target < 0 && p != null) {
            at = p.getEyePosition().add(p.getViewVector(1.0F).scale(1.7)).add(0, -0.33, 0);
            size = 0.45F;
        } else if (w != null) {
            if (actor != null) at = actor.position();
            else {
                int[] c = EventMotion.cell(mapId, id);
                StoryData.Event e = StoryData.event(mapId, id);
                if (c == null && e != null) c = new int[] {e.x(), e.y()};
                for (MapLayout m : MapPlacements.get(w).maps())
                    if (m.mapId() == mapId && c != null) {
                        int top = m.top(c[0], c[1]);
                        at = new net.minecraft.world.phys.Vec3(m.ox() + c[0] * MapLayout.BLOCKS + 1.0,
                                top == MapLayout.NO_TOP ? m.oy() : top + 1, m.oz() + c[1] * MapLayout.BLOCKS + 1.0);
                    }
            }
            if (at != null) at = at.add(0, h / 2 + (a.i("position") == 0 ? h / 2 : a.i("position") == 2 ? -h / 2 : 0), 0);
        }
        if (at != null && w != null && p != null && p.level() == w) {
            var anim = new dev.bs2mc.entity.AnimEntity(dev.bs2mc.Bs2Mc.ANIM.get(), w);
            anim.setPos(at.x, at.y, at.z);
            anim.set(animationId, size, life, AnimEntity.NORMAL_RATE);
            w.addFreshEntity(anim);
        }
        return life;
    }

    private static void animationTick(MinecraftServer server) {
        if (animationSounds.isEmpty()) return;
        long now = server.getTickCount();
        for (var it = animationSounds.iterator(); it.hasNext(); ) {
            AnimationSound t = it.next();
            if (t.effect() != null && t.effect().isRemoved()) {
                it.remove();
                continue;
            }
            if (t.tick() > now) continue;
            it.remove();
            StoryAudio.play(server, "se", t.se(), 0);
        }
    }

    // ---- the hero of the story (dev.bs2mc.rpg.Hero) ----------------------------------------------------------------

    /** Whose hero the story changes: the player running it, else the first of the party. */
    static ServerPlayer heroPlayer(MinecraftServer server) {
        ServerPlayer who = owner == null ? null : server.getPlayerList().getPlayer(owner);
        if (who != null) return who;
        List<ServerPlayer> party = party(server);
        return party.isEmpty() ? null : party.getFirst();
    }

    /**
     * The game's screen effect scripts (ろかん's): the drifting mist (rich_fog_start / _stop), the film noise
     * (start_noise / end_noise) - kept in the story's flags - and the flash of noise (brain_noise_start). True: it was one.
     */
    public static boolean effects(MinecraftServer server, String code) {
        String c = code.trim();
        var forsaken = java.util.regex.Pattern.compile("remove_spirit\\((\\d+)\\)|Spirits\\.remove_partner\\(\\s*\\d+\\s*,\\s*(\\d+)\\s*\\)").matcher(c);
        while (forsaken.find())                              // (a covenant the story ends: nobody is pledged to it any more)
            dev.bs2mc.rpg.Hero.forsake(server, Integer.parseInt(forsaken.group(1) != null ? forsaken.group(1) : forsaken.group(2)));
        var added = java.util.regex.Pattern.compile("add_spirit\\((\\d+)\\)").matcher(c);
        if (added.find()) {                                  // (the party's flags first, then the covenant passed on)
            Scripts.run(StoryState.get(server), c);
            dev.bs2mc.rpg.Hero.spiritAdded(server, Integer.parseInt(added.group(1)));
            return true;
        }
        StoryState s = StoryState.get(server);
        switch (c) {
            case "rich_fog_start", "rich_fog_stop" -> {
                s.setFlag("fog", c.endsWith("start") ? "1" : null);
                screen(server, "fog", new int[] {c.endsWith("start") ? 1 : 0}, "", false);
            }
            case "start_noise", "end_noise" -> {
                s.setFlag("noise", c.startsWith("start") ? "1" : null);
                screen(server, "noise", new int[] {c.startsWith("start") ? 1 : 0}, "", false);
            }
            case "brain_noise_start" -> screen(server, "brain", new int[] {15}, "", false);
            default -> { return false; }
        }
        return true;
    }

    /** A player comes into the world: the lasting screen effects as they stand. */
    public static void effectsTo(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE)) return;   // (test players)
        StoryState s = StoryState.get(p.level().getServer());
        for (String k : new String[] {"fog", "noise"})
            PacketDistributor.sendToPlayer(p, new dev.bs2mc.net.ScreenPayload(k, List.of(s.flag(k) != null ? 1 : 0), "", false));
        if (!readsStory(p)) return;
        PacketDistributor.sendToPlayer(p, new dev.bs2mc.net.ScreenPayload("scene", List.of(sceneMode), "", false));
        var prologue = s.prologue();
        boolean death = PartyDeath.Rest.get(p.level().getServer()).awaitingFadeIn(s.afterBattle());
        if (death || prologue != null && prologue.inAbyssBlackout()) {
            if (death && !PartyDeath.wipePending()) dark = true; // undark if the saved event is incompatible
            PacketDistributor.sendToPlayer(p, new dev.bs2mc.net.ScreenPayload("fade", List.of(0, 0), "", false));
        } else if (abyssFallStarted >= 0) {
            int elapsed = Math.min(ABYSS_FALL_TICKS, p.level().getServer().getTickCount() - abyssFallStarted);
            PacketDistributor.sendToPlayer(p, new dev.bs2mc.net.ScreenPayload("abyss_fall", List.of(ABYSS_FALL_TICKS, elapsed), "", false));
        }
    }

    /** The game's weather (236) as the server's: 0 clear, 1 rain, 2 storm, 3 snow (rain: snow where the biome is cold). */
    static void weather(MinecraftServer server, int type) {
        int forever = 1_000_000;
        if (type == 0) server.setWeatherParameters(forever, 0, false, false);
        else server.setWeatherParameters(0, forever, true, type == 2);
    }

    // Command 311 can leave the actor at one RPG HP for a scripted death
    // check (CE56). One Minecraft health point would read back as 32/638.
    static float scriptHealth(float current, float maxHealth, int maxHp, int delta, boolean canKill) {
        float capacity = Math.max(1, maxHp);
        float health = Math.min(maxHealth, current + delta / capacity * maxHealth);
        return canKill ? health : Math.max(maxHealth / capacity, health);
    }

    private static int equippedSlot(MinecraftServer server, int slot) {
        if (slot < 0 || slot >= dev.bs2mc.rpg.Hero.SLOTS) return 0;
        ServerPlayer player = heroPlayer(server);
        return player == null ? 0 : dev.bs2mc.rpg.Hero.of(player).equip(slot);
    }

    static void heroChange(ServerPlayer p, String what, int p0, int p1) {
        switch (what) {
            case "party" -> { if (p1 == 0 && p0 > 1) dev.bs2mc.rpg.Hero.becomeActor(p, p0); }   // (removing: nothing)
            case "exp" -> dev.bs2mc.rpg.Hero.gainExp(p, p0);
            case "level" -> dev.bs2mc.rpg.Hero.addLevel(p, p0);
            case "equip" -> dev.bs2mc.rpg.Hero.equip(p, p0, p1);
            case "param" -> dev.bs2mc.rpg.Hero.addParam(p, p0, p1);
            case "mp" -> dev.bs2mc.rpg.Hero.addMp(p, p0);
            case "learn", "forget" -> dev.bs2mc.rpg.Hero.learn(p, p0, what.equals("learn"));
            case "hp" -> {                                   // the hero's HP: a share of the player's health
                float hp = scriptHealth(p.getHealth(), p.getMaxHealth(), dev.bs2mc.rpg.Hero.params(p)[0], p0, p1 != 0);
                if (hp <= 0) p.hurtServer((ServerLevel) p.level(), p.damageSources().generic(), Float.MAX_VALUE);
                else p.setHealth(hp);
            }
            case "state" -> {
                var st = dev.bs2mc.data.Bs2Game.state(p1);
                if (st == null) return;
                if (p0 == 0) dev.bs2mc.combat.PlayerStates.add((ServerLevel) p.level(), p, st, p.getRandom());
                else dev.bs2mc.combat.PlayerStates.remove(p, p1, p.level().getGameTime());
            }
            default -> {}
        }
    }

    static int gameData(MinecraftServer server, int type, int p1, int p2, int mapId, int eventId) {
        ServerPlayer p = heroPlayer(server);
        switch (type) {
            case 3 -> {                                      // the hero: level, EXP, HP, MP, parameters
                if (p == null) return 0;
                var d = dev.bs2mc.rpg.Hero.of(p);
                int[] ps = dev.bs2mc.rpg.Hero.params(p);
                return switch (p2) {
                    case 0 -> d.level();
                    case 1 -> d.exp();
                    case 2 -> dev.bs2mc.rpg.Hero.hp(p);
                    case 3 -> ps[1];
                    default -> p2 - 4 < 8 ? ps[p2 - 4] : 0;
                };
            }
            case 5 -> {                                      // a character's place
                if (p1 < 0) {
                    MapLayout m = p == null ? null : mapOf(p);
                    if (m == null) return 0;
                    if (p2 == 0) return m.cellX(p.getBlockX());
                    if (p2 == 1) return m.cellY(p.getBlockZ());
                    return PlayerRoute.dirOf(p.getYRot());
                }
                int id = p1 == 0 ? eventId : p1;
                int[] c = EventMotion.cell(mapId, id);
                StoryData.Event e = StoryData.event(mapId, id);
                if (c == null && e != null) c = new int[] {e.x(), e.y()};
                if (p2 == 2) {                               // its direction: as it moved, else its page's
                    int d = EventMotion.dir(mapId, id);
                    if (d == 0 && e != null) { var pg = StoryState.get(server).page(mapId, e); d = pg == null ? 2 : pg.direction(); }
                    return d;
                }
                return c == null ? 0 : p2 == 0 ? c[0] : p2 == 1 ? c[1] : 2;
            }
            case 7 -> {
                return switch (p1) {
                    case 0 -> partyMap(server);
                    case 1 -> Math.max(1, party(server).size());
                    case 2 -> p == null ? 0 : dev.bs2mc.rpg.Hero.of(p).gold();
                    default -> 0;
                };
            }
            default -> {
                return 0;
            }
        }
    }


    // ---- the party -----------------------------------------------------------------------------------------------

    private static List<ServerPlayer> party(MinecraftServer server) {
        ServerLevel w = server.getLevel(MapWorld.WONDERLAND);
        return w == null ? List.of() : w.players().stream().filter(p -> !p.isSpectator()).toList();
    }

    /** The map the party is on (that of the first player on one), or 0. */
    private static int partyMap(MinecraftServer server) {
        for (ServerPlayer p : party(server)) {
            MapLayout m = mapOf(p);
            if (m != null) return m.mapId();
        }
        return 0;
    }

    private static MapLayout mapOf(ServerPlayer p) {
        if (p.level().dimension() != MapWorld.WONDERLAND) return null;
        for (MapLayout m : MapPlacements.get((ServerLevel) p.level()).maps())
            if (m.covers(p.getBlockX(), p.getBlockZ())) return m;
        return null;
    }

    private static ServerPlayer ownerPlayer(MinecraftServer server) {
        return owner == null ? null : server.getPlayerList().getPlayer(owner);
    }

    private static boolean canAnswer(ServerPlayer p) {
        return p != null && p.level().dimension() == MapWorld.WONDERLAND && p.isAlive()
                && !p.isSpectator() && !PartyDeath.ghost(p) && !PartyDeath.downed(p);
    }

    // A fallen party member follows the story, but never owns input. Vanilla spectators stay outside it.
    private static boolean readsStory(ServerPlayer p) {
        return p.level().dimension() == MapWorld.WONDERLAND && (!p.isSpectator() || PartyDeath.ghost(p));
    }

    /** A new reader sees the unfinished message. With no owner the next tick assigns one and sends it once. */
    public static void joined(ServerPlayer p) {
        if (shown == null || current == null || !current.awaiting() || !readsStory(p)) return;
        if (canAnswer(ownerPlayer(p.level().getServer()))) sendOne(p, shown);
    }

    private static void sendOne(ServerPlayer p, StoryPayload base) {
        if (p.connection.hasChannel(StoryPayload.TYPE)) {
            if (base == shown && faceAlice) AliceView.turn(p, mapOf(p));
            else if (base == shown && !base.adult() && canAnswer(p)) SpeakerView.turn(p, current, base.face());
            PacketDistributor.sendToPlayer(p, reader(base, p.getUUID().equals(owner) && canAnswer(p),
                    () -> dev.bs2mc.rpg.Hero.of(p).gold()));
        }
    }

    // VX opens the gold window on \$. Keep the original prompt for a possible owner handoff.
    static StoryPayload reader(StoryPayload base, boolean answer, java.util.function.IntSupplier balance) {
        if (!answer || !base.text().contains("\\$")) return base.forReader(answer, base.prompt());
        String text = base.text().replace("\\$", "") + "\n\\C[6]Души  " + balance.getAsInt() + "\\C[0]";
        return new StoryPayload(base.face(), base.faceIndex(), base.position(), text, base.choices(),
                base.cancelType(), !base.close(), base.close(), base.adult(), base.prompt());
    }

    private static void sendAll(MinecraftServer server, StoryPayload base) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (readsStory(p)) sendOne(p, base);
    }

    // ---- the bonfires: the game's bonfire event, the travel list --------------------------------------------------

    /** The travel list open (for the player who runs the event), null: none. */
    private static ServerPlayer travelFor; // the connection that opened the list, never a later login
    private static final PendingCommons pendingCommons = new PendingCommons();

    /** Reserve all event effects together, before the item is spent or any other effect is applied. */
    public static boolean queueItem(ServerPlayer player, List<Integer> ids, int itemId) {
        if (!canAnswer(player) || GuideWorld.active(player)) return false;
        MinecraftServer server = player.level().getServer();
        if (server.getPlayerList().getPlayer(player.getUUID()) != player) return false;
        boolean running = telescope.active() || current != null || PartyDeath.wipePending() || StoryState.get(server).pendingEncounter()
                || StoryState.get(server).prologue() != null;
        return pendingCommons.item(ids, player.getUUID(), running, id -> {
            StoryData.Common ce = StoryData.common(id);
            return ce != null && !ce.list().isEmpty();
        }, itemId);
    }

    // A wipe skips 274/e4's shared return tail. Drop its transient selection
    // and overlays without awarding a viewing or changing the death fade.
    static void interruptCinema(Interpreter.Host host, int mapId, int eventId) {
        if (mapId != 274 || eventId != 4) return;
        var state = host.state();
        if (state.flag("noise") != null) host.script("end_noise", mapId, eventId);
        for (int n = 1; n <= 4; n++) host.screen("erase", new int[]{n}, "");
        host.screen("tone", new int[5], "");
        for (int sw = 646; sw <= 648; sw++) state.setSw(sw, false);
    }

    /** Only the game's party wipe can interrupt the current event. */
    static boolean interruptForWipe(MinecraftServer server, int id) {
        StoryData.Common ce = StoryData.common(id);
        if (ce == null || ce.list().isEmpty()) return false;
        StoryBattle.abandonAll();
        if (current != null) interruptCinema(new ParallelHost(server), current.mapId, current.eventId);
        scene(server, 0);
        patrols.abandon(StoryState.get(server));
        StoryState.get(server).setBattle(null);
        StoryState.get(server).checkpointPrologue(null);
        battleCell.clear();
        current = null;
        currentEvent = 0;
        owner = null;
        shown = null;
        windowOpen = false;
        abyssFallStarted = -1;
        travelFor = null;
        PlayerRoute.reset();
        EventMotion.unlockAll();
        sendAll(server, StoryPayload.closed());
        runningWipe = null;
        PartyDeath.Rest.get(server).queued(ce);
        pendingCommons.wipe(id);
        LOGGER.info("BS2 story: common event {} ({}) to run", id, ce.name());
        return true;
    }

    /** Called on the first login after a server stop, without repeating revival or dropping souls. */
    static void resumeWipe() {
        pendingCommons.wipe(PartyDeath.DEATH_EVENT);
    }

    /** Opens the travel list for the owner of the running event; what the event waits on: the list closed. */
    private static java.util.function.BooleanSupplier openTravel(MinecraftServer server) {
        ServerPlayer who = owner == null ? null : server.getPlayerList().getPlayer(owner);
        if (who == null) return null;
        StoryState s = StoryState.get(server);
        List<dev.bs2mc.net.TravelPayload.Entry> entries = new java.util.ArrayList<>();
        for (Bonfires.Bonfire b : Bonfires.all())
            if (b.shown(s)) entries.add(new dev.bs2mc.net.TravelPayload.Entry(b.index(), b.name(), b.desc1(), b.desc2(), b.pickable(s)));
        if (entries.isEmpty()) {
            LOGGER.info("BS2 story: no bonfire to travel to (lit ones: none, or the game's list not found)");
            return null;
        }
        travelFor = who;
        // (the message window would stand over the list)
        windowOpen = false;
        sendAll(server, StoryPayload.closed());
        PacketDistributor.sendToPlayer(who, new dev.bs2mc.net.TravelPayload(List.copyOf(entries)));
        return () -> {
            if (travelFor != who) return true;
            if (ownerPlayer(server) == who && canAnswer(who) && canUseBonfire(who)) return false;
            travelFor = null;
            return true;
        };
    }

    /** The bonfire picked (-1: none): the whole party goes there (CLAUDE.md 9.4), its common events run after. */
    public static void pickTravel(ServerPlayer player, int index) {
        if (travelFor != player) return;
        travelFor = null;
        if (index < 0 || current == null || current.fighting() || !canAnswer(player) || !canUseBonfire(player)) return;
        MinecraftServer server = player.level().getServer();
        if (ownerPlayer(server) != player) return;
        StoryState s = StoryState.get(server);
        for (Bonfires.Bonfire b : Bonfires.all()) {
            if (b.index() != index || !b.shown(s) || !b.pickable(s)) continue;
            try {
                MapWorld.transfer(server, b.mapId(), b.x(), b.y(), b.dir());
                pendingCommons.travel(b.commons(), player.getUUID());
            } catch (IOException e) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("command.bs2mc.no_map", e.getMessage()));
            }
            return;
        }
    }

    private static boolean canUseBonfire(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !PartyDeath.downed(player) && !PartyDeath.ghost(player)
                && !PartyDeath.wipePending() && !dev.bs2mc.combat.PlayerCombat.hunted(player);
    }

    /** The block and examine key both start the active page. Only calling CE1 actually rests. */
    public static void bonfire(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        if (GuideWorld.active(player) || busy() || !canUseBonfire(player) || !(player.level() instanceof ServerLevel lvl)) return;
        if (lvl.dimension() != MapWorld.WONDERLAND) {
            dev.bs2mc.block.BonfireBlock.rest(lvl, pos, player);
            return;
        }
        StoryState s = StoryState.get(lvl.getServer());
        for (MapLayout m : MapPlacements.get(lvl).maps()) {
            if (!m.covers(pos.getX(), pos.getZ())) continue;
            int cx = m.cellX(pos.getX()), cy = m.cellY(pos.getZ());
            StoryData.Event best = null;
            int bestD = 3;
            for (StoryData.Event e : StoryData.events(m.mapId())) {
                if (!Bonfires.is(e)) continue;
                int d = Math.abs(e.x() - cx) + Math.abs(e.y() - cy);
                if (d < bestD) { bestD = d; best = e; }
            }
            if (best == null) {
                // Maps built from JSON alone have blocks but no game event.
                if (!knows(m.mapId())) dev.bs2mc.block.BonfireBlock.rest(lvl, pos, player);
                return;
            }
            StoryData.Page p = s.page(m.mapId(), best);
            if (p != null && !empty(p)) start(lvl.getServer(), player, m.mapId(), best, p, null);
            return;
        }
    }

    /** The bonfire blocks of the party's map burn as the game's bonfire events do (lit: their burning page). */
    private static void bonfiresLit(MinecraftServer server) {
        ServerLevel lvl = server.getLevel(MapWorld.WONDERLAND);
        int mapId = partyMap(server);
        if (lvl == null || mapId <= 0) return;
        StoryState s = StoryState.get(server);
        for (MapLayout m : MapPlacements.get(lvl).maps()) {
            if (m.mapId() != mapId) continue;
            for (StoryData.Event e : StoryData.events(mapId)) {
                if (!Bonfires.is(e)) continue;
                int top = m.top(e.x(), e.y());
                if (top == MapLayout.NO_TOP) continue;
                net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(m.ox() + e.x() * MapLayout.BLOCKS, top + 1, m.oz() + e.y() * MapLayout.BLOCKS);
                var st = lvl.getBlockState(pos);
                if (!(st.getBlock() instanceof dev.bs2mc.block.BonfireBlock)) continue;
                boolean lit = Bonfires.lit(s, mapId, e);
                if (st.getValue(dev.bs2mc.block.BonfireBlock.LIT) == lit) continue;
                lvl.setBlock(pos, st.setValue(dev.bs2mc.block.BonfireBlock.LIT, lit), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                // just lit: what it is for (the game says it in its tutorial; here, once, on the action bar)
                if (lit) for (ServerPlayer pl : lvl.players())
                    pl.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.bs2mc.bonfire_how"), true);
            }
        }
    }

    /** The screen faded to black by the story; ticks since nothing of the story has run. */
    private static boolean dark;
    private static int idleDark;

    private static void finishBattleTone(MinecraftServer server) {
        int[] original = battleTone.finish();
        if (original != null) screen(server, "tone", original, "", false);
    }

    /** Sends a screen effect to everyone in Wonderland. */
    static void screen(MinecraftServer server, String op, int[] args, String name, boolean adult) {
        if (op.equals("fade")) dark = args[0] == 0;
        if (op.equals("tone")) battleTone.map(args);
        if (op.equals("battle_tone")) {
            op = "tone";
            args = battleTone.show(args);
        }
        ServerLevel w = server.getLevel(MapWorld.WONDERLAND);
        if (w == null) return;
        List<Integer> list = new java.util.ArrayList<>();
        for (int a : args) list.add(a);
        dev.bs2mc.net.ScreenPayload p = new dev.bs2mc.net.ScreenPayload(op, List.copyOf(list), name == null ? "" : name, adult);
        for (ServerPlayer pl : w.players())
            if (pl.connection != null && pl.connection.hasChannel(dev.bs2mc.net.ScreenPayload.TYPE)) PacketDistributor.sendToPlayer(pl, p);
    }

    /**
     * The screen left black with no story running for a second (a fade-in the mod does not reach yet - a scene it
     * passes over): it comes back, the world must stay playable.
     */
    private static void undark(MinecraftServer server) {
        if (!dark || current != null) { idleDark = 0; return; }
        if (++idleDark < 20) return;
        idleDark = 0;
        screen(server, "fade", new int[] {255, 10}, "", false);
    }

    /** A parallel page's: as the story's, but no messages (passed over) and no fights. */
    private record ParallelHost(MinecraftServer server) implements Interpreter.Host {
        @Override
        public boolean pressed(int b) {
            return StoryRunner.pressed(server, b);
        }

        @Override
        public java.util.function.BooleanSupplier script(String code, int mapId, int eventId) {
            if (effects(server, code)) return null;
            return Scripts.run(state(), code);
        }

        @Override
        public boolean wears(char kind, int id) {
            return party(server).stream().anyMatch(p -> dev.bs2mc.rpg.Hero.wears(p, kind, id));
        }

        @Override
        public void weather(int type, int power, int ticks) {
            StoryRunner.weather(server, type);
        }

        @Override
        public StoryState state() {
            return StoryState.get(server);
        }

        @Override
        public void placeEvent(int eventId, int x, int y, int dir, int mapId) {
            StoryData.Event e = StoryData.event(mapId, eventId);
            if (e != null) EventMotion.place(mapId, e, StoryState.get(server).page(mapId, e), x, y, dir);
        }

        @Override
        public int animation(int target, int animationId, int mapId, int eventId) {
            return StoryRunner.animation(server, target, animationId, mapId, eventId);
        }

        @Override
        public int gold() {
            ServerPlayer p = heroPlayer(server);
            return p == null ? 0 : dev.bs2mc.rpg.Hero.of(p).gold();
        }

        @Override
        public void addGold(int n) {
            ServerPlayer p = heroPlayer(server);
            if (p != null) dev.bs2mc.rpg.Hero.addGold(p, n);
        }

        // CE346 removes states from actor 111, not from the player who started a scene.
        @Override
        public void actorEffect(int actor, String what, int p0, int p1) {
            if (actor == 0 || actorCondition(actor, 0, 0)) hero(what, p0, p1);
        }

        @Override
        public int equipped(int slot) { return equippedSlot(server, slot); }

        @Override
        public void hero(String what, int p0, int p1) {
            ServerPlayer p = heroPlayer(server);
            if (p != null) heroChange(p, what, p0, p1);
        }

        @Override
        public boolean actorCondition(int actor, int test, int value) {
            ServerPlayer p = owner == null ? heroPlayer(server) : ownerPlayer(server);
            return p != null && dev.bs2mc.rpg.Hero.actorCondition(p, actor, test, value);
        }

        @Override
        public void senChanged(int value, int delta) {
            StoryAudio.senChanged(server, value, delta);
        }

        @Override
        public int actorMaxLevel(int id) {
            return dev.bs2mc.rpg.Hero.maxLevel(id);
        }

        @Override public int currentMap() { return partyMap(server); }

        @Override
        public int gameData(int type, int p1, int p2, int mapId, int eventId) {
            return StoryRunner.gameData(server, type, p1, p2, mapId, eventId);
        }

        @Override
        public void message(String face, int faceIndex, int position, String text, List<String> choices, int cancelType) {}

        @Override
        public void invasion(String text) {
            String line = text.replace("\\C[2]", "").replace("\\C[0]", "").replace('\n', ' ').strip();
            var alert = net.minecraft.network.chat.Component.literal(line).withStyle(net.minecraft.ChatFormatting.RED);
            for (var p : server.getPlayerList().getPlayers()) if (readsStory(p)) {
                p.sendSystemMessage(alert, true);
                p.sendSystemMessage(alert);
            }
        }

        @Override
        public void transfer(int mapId, int x, int y, int dir) {
            new ServerHost(server).transfer(mapId, x, y, dir);
        }

        @Override
        public java.util.function.BooleanSupplier route(int target, dev.bs2mc.data.RObject route, int mapId, int eventId) {
            return new ServerHost(server).route(target, route, mapId, eventId);
        }

        @Override
        public void audio(String kind, dev.bs2mc.data.RObject file, int fade) {
            StoryAudio.play(server, kind, file, fade);
        }

        @Override
        public void screen(String op, int[] args, String name) {
            StoryRunner.screen(server, op, args, name, false);
        }

        @Override
        public void balloon(int target, int id, int mapId, int eventId) {
            StoryRunner.showBalloon(server, mapId, eventId, target, id);
        }
    }

    private record ServerHost(MinecraftServer server, int source, boolean wipe, MapEvents.Notice notice,
                              PendingCommons.Entry entry) implements Interpreter.Host {
        ServerHost(MinecraftServer server, int source, boolean wipe, MapEvents.Notice notice) {
            this(server, source, wipe, notice, null);
        }

        ServerHost(MinecraftServer server, int source, boolean wipe) {
            this(server, source, wipe, null);
        }

        ServerHost(MinecraftServer server, int source) {
            this(server, source, false);
        }

        ServerHost(MinecraftServer server) {
            this(server, -1);
        }

        @Override
        public boolean wears(char kind, int id) {
            return party(server).stream().anyMatch(p -> dev.bs2mc.rpg.Hero.wears(p, kind, id));
        }

        @Override
        public void weather(int type, int power, int ticks) {
            StoryRunner.weather(server, type);
        }

        @Override
        public StoryState state() {
            return StoryState.get(server);
        }

        @Override
        public void placeEvent(int eventId, int x, int y, int dir, int mapId) {
            StoryData.Event e = StoryData.event(mapId, eventId);
            if (e != null) EventMotion.place(mapId, e, StoryState.get(server).page(mapId, e), x, y, dir);
        }

        @Override
        public int animation(int target, int animationId, int mapId, int eventId) {
            return StoryRunner.animation(server, target, animationId, mapId, eventId);
        }

        @Override
        public int gold() {
            ServerPlayer p = heroPlayer(server);
            return p == null ? 0 : dev.bs2mc.rpg.Hero.of(p).gold();
        }

        @Override
        public void addGold(int n) {
            ServerPlayer p = heroPlayer(server);
            if (p != null) dev.bs2mc.rpg.Hero.addGold(p, n);
        }

        @Override
        public int equipped(int slot) { return equippedSlot(server, slot); }

        @Override
        public void hero(String what, int p0, int p1) {
            ServerPlayer p = heroPlayer(server);
            if (p != null) heroChange(p, what, p0, p1);
        }

        @Override
        public boolean protectsFall() {
            ServerPlayer p = ownerPlayer(server);
            return p != null && dev.bs2mc.combat.PlaytestMode.active(p);
        }

        @Override
        public boolean actorCondition(int actor, int test, int value) {
            ServerPlayer p = owner == null ? heroPlayer(server) : ownerPlayer(server);
            return p != null && dev.bs2mc.rpg.Hero.actorCondition(p, actor, test, value);
        }

        @Override
        public void senChanged(int value, int delta) {
            StoryAudio.senChanged(server, value, delta);
        }

        @Override
        public int actorMaxLevel(int id) {
            return dev.bs2mc.rpg.Hero.maxLevel(id);
        }

        @Override public int currentMap() { return partyMap(server); }

        @Override
        public int gameData(int type, int p1, int p2, int mapId, int eventId) {
            return StoryRunner.gameData(server, type, p1, p2, mapId, eventId);
        }

        @Override
        public boolean battleLine(String text) {
            if (current == null || !current.fighting()) return false;
            for (var reader : party(server))
                reader.sendSystemMessage(net.minecraft.network.chat.Component.literal(text));
            return true;
        }

        @Override
        public void backstab(String text) {
            for (var reader : party(server))
                reader.sendSystemMessage(net.minecraft.network.chat.Component.literal(text));
        }

        @Override
        public void message(String face, int faceIndex, int position, String text, List<String> choices, int cancelType) {
            shown = new StoryPayload(face, faceIndex, position, text, choices, cancelType, false, false, current != null && current.adult(), ++nextPrompt);
            faceAlice = AliceView.reveal(current, source);
            windowOpen = true;
            sendAll(server, shown);
        }

        @Override
        public boolean rest() {
            ServerPlayer p = ownerPlayer(server);
            if (!canAnswer(p) || !canUseBonfire(p)) return false;
            dev.bs2mc.block.BonfireBlock.rest((ServerLevel) p.level(), p.blockPosition(), p, false);
            return true;
        }

        @Override
        public boolean returnToBonfire() {
            return wipe && PartyDeath.toRest(server);
        }

        @Override
        public boolean chargeDeathGold() {
            return !wipe && !"none".equals(dev.bs2mc.Bs2Config.deathPenalty());
        }

        @Override
        public void transfer(int mapId, int x, int y, int dir) {
            // (to "map 0": by variables the game had not set yet - the death event's last bonfire before any; the
            // party's bonfire, if someone rested, else they stay)
            if (mapId <= 0) { PartyDeath.toRest(server); return; }
            try {
                if (mapId == PrologueCheckpoint.ABYSS_MAP && current != null && current.mapId == 98) {
                    ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
                    MapLayout map = level == null ? null : MapWorld.ensure(level, mapId);
                    // Everyone sees the collapse from the same safe cell after stepping back.
                    if (map != null) dev.bs2mc.map.DreamMeadow.collapse(level, false);
                    x = 11;
                    y = 13;
                }
                // 154/e5 cuts to the opening bookcase. The original overhead viewpoint
                // is on the roof in 3D. Watch 155/e7 from the stairs until e66 returns us.
                if (current != null && current.mapId == 154 && current.eventId == 5
                        && mapId == 155 && x == 31 && y == 3) {
                    MapWorld.transfer(server, mapId, 31, 8, 8, -40);
                } else if (current != null && current.mapId == 149 && current.eventId == 3
                        && mapId == 156 && x == 31 && y == 63 && dir == 0) {
                    // A diagonal approach to the Dean's door otherwise faces the near wall
                    // in the one-cell aisle. Its only exit is due north.
                    MapWorld.transfer(server, mapId, x, y, 8, 0);
                } else MapWorld.transfer(server, mapId, x, y, dir);
                if (mapId == 1 && current != null && (current.mapId == 110 || current.mapId == 99)) {
                    // The skip bypasses the abyss page's cleanup. Keep the original fade-in.
                    effects(server, "rich_fog_stop");
                    effects(server, "end_noise");
                    StoryRunner.screen(server, "tone", new int[] {0, 0, 0, 0, 0}, "", false);
                }
            } catch (IOException e) {
                LOGGER.warn("BS2 story: no map {} to go to: {}", mapId, e.getMessage());
            }
        }

        @Override
        public Interpreter.Battle battle(int troopId, boolean canEscape, boolean canLose, boolean boss, int mapId, int eventId) {
            ServerPlayer who = owner == null ? null : server.getPlayerList().getPlayer(owner);
            if (who == null) who = party(server).stream().findFirst().orElse(null);
            MapLayout m = who == null ? null : mapOf(who);
            if (m == null) return null;
            StoryData.Troop troop = StoryData.troop(troopId);
            if (troop == null) return () -> 0;                      // (no such troop: as the game, nothing to fight)
            LOGGER.info("BS2 story: battle with troop {} ({}){}", troopId, troop.name(), boss ? ", a boss" : "");
            if (state().battle() == null) state().setBattle(current.checkpoint(m.mapId(), source, troopId));
            StoryBattle b = StoryBattle.start(who, m, troop, StoryData.event(m.mapId(), eventId), canEscape, canLose, boss, this);
            if (b != null) {
                scene(server, 0);
                if (notice != null && m.mapId() == mapId)
                    b.investigate(notice.forBattle(who.getUUID(), who.level().getGameTime()));
                if (patrols.empty()) StoryAudio.battleStarts(server, troop);
            } else if (patrols.contains(mapId, eventId)) state().removeAdditional(mapId, eventId);
            else state().setBattle(null);
            return b;
        }

        @Override
        public void battleOver(int result, int map, int event) {
            if (!StoryBattle.active()) finishBattleTone(server);
            boolean background = patrols.contains(map, event);
            var saved = state().battleFor(map, event);
            if (saved != null && PatrolGroup.valid(state(), saved))
                PerformanceLog.record("story_patrol", "map=%d event=%d troop=%d result=%d", map, event, saved.troop(), result);
            var forms = background ? PatrolGroup.finish(state(), map, event, result) : state().finishBattle(result);
            if (!forms.isEmpty()) {
                boolean doubled = party(server).stream().anyMatch(dev.bs2mc.rpg.Skills::doubleDrops);
                StoryBattle.grantDrops(this, forms, doubled, server.overworld().getRandom()::nextDouble);
            }
            if (patrols.empty()) StoryAudio.battleOver(server, result);
        }

        @Override
        public void recover(int actorId) {
            for (ServerPlayer p : party(server)) {
                p.setHealth(p.getMaxHealth());
                p.clearFire();
                dev.bs2mc.combat.PlayerStates.clear(p);
                dev.bs2mc.combat.PlayerCombat.refill(p);
                dev.bs2mc.rpg.Hero.recover(p);              // (MP too)
            }
        }

        @Override
        public void gameOver() {
            PartyDeath.gameOver(server);
        }

        @Override
        public void gameOverAfterLoss() {
            PartyDeath.gameOverAfterLoss(server);
        }

        @Override
        public boolean prologueFallDone() {
            int now = server.getTickCount();
            if (abyssFallStarted < 0) {
                abyssFallStarted = now;
                var level = server.getLevel(MapWorld.WONDERLAND);
                if (level != null) dev.bs2mc.map.DreamMeadow.collapse(level, true);
                StoryRunner.screen(server, "abyss_fall", new int[] {ABYSS_FALL_TICKS, 0}, "", false);
            }
            if (now - abyssFallStarted < ABYSS_FALL_TICKS) return false;
            abyssFallStarted = -1;
            return true;
        }

        @Override
        public void screen(String op, int[] args, String name) {
            // The first roll of 17/e4 takes place against the cliff. Look across the crater
            // once, before the remaining colours, leaving mouse control with the player.
            if (current != null && current.mapId == 17 && current.eventId == 4 && op.equals("tone")
                    && args.length >= 3 && args[0] == 119 && args[1] == -187 && args[2] == -170) {
                for (var reader : party(server)) {
                    var m = mapOf(reader);
                    if (m != null && m.mapId() == 17) reader.lookAt(
                            net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                            new net.minecraft.world.phys.Vec3(m.ox()+20, m.oy(), m.oz()+30));
                }
            }
            if (op.equals("tone") && current != null && current.fighting()) {
                StoryRunner.screen(server, "battle_tone", args, name, false);
            } else if (current != null && op.equals("pic") && (current.mapId == 160 || current.mapId == 76)) {
                int token = telescope.portrait(current.mapId, current.eventId, args[0]);
                if (token != 0) {
                    int[] view = java.util.Arrays.copyOf(args, 10);
                    view[9] = token;
                    StoryRunner.screen(server, "portrait", view, name, false);
                } else if (!(current.mapId == 160 && current.eventId == 10)) {
                    // A cancel may arrive between starting the clock refresh and executing it.
                    StoryRunner.screen(server, op, args, name, current.adult());
                }
            } else if (current != null && current.mapId == 9 && current.eventId == 25 && op.equals("pic") && args[0] == 1) {
                int[] view = java.util.Arrays.copyOf(args, 10);
                view[9] = telescope.open();
                StoryRunner.screen(server, "telescope", view, name, false);
            } else if (current != null && current.mapId == 9 && current.eventId == 43 && op.equals("erase") && args[0] == 1) {
                // Keep the original fade and transfer. Only the telescope owns this overlay.
                closeTelescope(server, state());
            } else StoryRunner.screen(server, op, args, name, current != null && current.adult());
        }

        @Override
        public java.util.function.BooleanSupplier script(String code, int mapId, int eventId) {
            if (effects(server, code)) return null;
            if (code.contains("Scene_ShortMove")) return openTravel(server);
            if (code.contains("Scene_ItemSynthesis")) {           // the weapon upgrades: the synthesis screen
                ServerPlayer who = heroPlayer(server);
                if (who == null) return null;
                windowOpen = false;
                sendAll(server, StoryPayload.closed());
                return dev.bs2mc.rpg.Synthesis.open(who);
            }
            return Scripts.run(state(), code);
        }

        @Override
        public java.util.function.BooleanSupplier shop(List<int[]> goods, boolean purchaseOnly) {
            ServerPlayer who = heroPlayer(server);
            if (who == null) return null;
            windowOpen = false;                              // (the message window would stand over the shop)
            sendAll(server, StoryPayload.closed());
            Interpreter event = current;
            return Menus.openShop(who, goods, purchaseOnly,
                    () -> event == current && canAnswer(who) && who == heroPlayer(server));
        }

        @Override
        public boolean pressed(int b) {
            return StoryRunner.pressed(server, b);
        }

        @Override
        public void itemUsed(int id, int count) {
            for (var reader : party(server)) dev.bs2mc.rpg.Hero.itemUsed(reader, 'i', id, count);
        }

        @Override
        public void info(char kind, int id, int n) {
            if (n == 0) return;
            String key = (kind == 'g' ? "GOLD" : kind == 'w' ? "WEAPON" : kind == 'a' ? "ARMOR" : "ITEM") + (n > 0 ? "_TEXT_ADD" : "_TEXT_REMOVE");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(key + "\\s*=\\s*\"([^\"]*)\"").matcher(GameScripts.find("CUSTOM_GET_WINDOW"));
            String head = m.find() ? m.group(1) : (n > 0 ? "+" : "-");
            String what;
            if (kind == 'g') what = String.valueOf(Math.abs(n));
            else {
                var item = dev.bs2mc.rpg.Hero.dbItem(kind, id);
                what = (item == null ? "#" + id : item.s("name")) + (Math.abs(n) > 1 ? " ×" + Math.abs(n) : "");
            }
            net.minecraft.network.chat.Component line = net.minecraft.network.chat.Component.literal(head + "  ").withStyle(net.minecraft.ChatFormatting.GOLD)
                    .append(net.minecraft.network.chat.Component.literal(what).withStyle(net.minecraft.ChatFormatting.WHITE));
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.sendSystemMessage(line, true);                 // over the hotbar, as the game's line on the map
                p.sendSystemMessage(line);                       // and in the chat, to read again
            }
        }

        @Override
        public String playerName() {
            ServerPlayer who = owner == null ? null : server.getPlayerList().getPlayer(owner);
            return who == null ? "" : who.getGameProfile().name();
        }

        @Override
        public void balloon(int target, int id, int mapId, int eventId) {
            StoryRunner.showBalloon(server, mapId, eventId, target, id);
        }

        @Override
        public void audio(String kind, dev.bs2mc.data.RObject file, int fade) {
            StoryAudio.play(server, kind, file, fade);
        }

        @Override
        public java.util.function.BooleanSupplier route(int target, dev.bs2mc.data.RObject route, int mapId, int eventId) {
            int id = target == 0 ? eventId : target;
            if (target < 0) {                                        // the hero: the party steps together
                int on = mapId > 0 ? mapId : partyMap(server);
                return on > 0 ? PlayerRoute.start(server, on, route, eventId, entry) : null;
            }
            if (mapId <= 0) return null;
            StoryData.Event e = StoryData.event(mapId, id);
            if (e == null) return null;
            return EventMotion.start(mapId, e, StoryState.get(server).page(mapId, e), route);
        }

        @Override
        public void note(String s) {
            if (noted.add(s)) LOGGER.info("BS2 story: {}", s);
        }
    }
}
