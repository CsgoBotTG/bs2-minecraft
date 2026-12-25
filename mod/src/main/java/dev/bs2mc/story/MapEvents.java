package dev.bs2mc.story;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.entity.TeaCat;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapBuilder;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapPlacements;
import dev.bs2mc.map.MapWorld;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The living events of the maps the party is on, as entities ({@link MapEventEntity}): where they stand comes from
 * the voxelizer ({@code MapNNN_events.json}: the VR mod's places for them), what they show from the page that is on
 * now. Apply page and route appearance changes immediately. Twice a second restore missing entities
 * after chunk unloads. They are not saved.
 */
public final class MapEvents {
    public static final double TORCH_Y = 8.25, TORCH_Z = 24.08;
    record Place(int id, double x, double y, double z, int mode, float yaw, float scale) {}

    private static final Map<Integer, List<Place>> PLACES = new ConcurrentHashMap<>();
    private static final Map<Long, MapEventEntity> LIVE = new HashMap<>();
    private static final java.util.regex.Pattern DOOR = java.util.regex.Pattern.compile("door|扉|ドア", java.util.regex.Pattern.CASE_INSENSITIVE);

    private MapEvents() {}

    private static Set<Integer> partyMaps = Set.of();
    private static final Set<Integer> arenas = new HashSet<>();

    public static void reset() {
        PLACES.clear();
        for (MapEventEntity e : LIVE.values()) if (!e.isRemoved()) e.discard();     // (a new game: set up again)
        LIVE.clear();
        LIGHTS.clear();
        SYMBOL_EVENTS.clear();
        NOTICED.clear();
        blockedBy = null;
        blockedSymbols.clear();
        partyMaps = Set.of();
        arenas.clear();
        EventMotion.reset();
    }

    public static void tick(MinecraftServer server) {
        ServerLevel level = server.getLevel(MapWorld.WONDERLAND);
        if (level == null || level.players().isEmpty()) return;
        boolean refresh = server.getTickCount() % 10 == 0;
        Set<Integer> maps = new HashSet<>();
        List<MapLayout> built = MapPlacements.get(level).maps();
        Map<Integer, MapLayout> byId = new HashMap<>();
        for (MapLayout m : built) byId.put(m.mapId(), m);
        for (ServerPlayer p : level.players())
            for (MapLayout m : built) if (m.covers(p.getBlockX(), p.getBlockZ())) maps.add(m.mapId());
        StoryState state = StoryState.get(server);
        // maps the party left: their events go back to their places (as the game sets a map up again)
        for (int old : partyMaps) if (!maps.contains(old)) {
            EventMotion.forget(old);
            arenas.remove(old);
            NOTICED.keySet().removeIf(key -> (int) (key >> 32) == old);
        }
        partyMaps = maps;
        for (int mapId : maps) {
            MapLayout m = byId.get(mapId);
            List<int[]> cells = new ArrayList<>();
            for (ServerPlayer p : level.players())
                if (m.covers(p.getBlockX(), p.getBlockZ()) && !p.isSpectator()) cells.add(new int[] {m.cellX(p.getBlockX()), m.cellY(p.getBlockZ())});
            EventMotion.tick(mapId, state, cells);
            for (int[] t : EventMotion.TOUCHED) StoryRunner.touchedBy(level, m, t[1], t[2], t[3]);
            EventMotion.TOUCHED.clear();
            // 175/e6 starts the boss fight on a different event from the field sprite (e5).
            // Hide the cast before the first attack and restore it as soon as the fight ends.
            boolean boss = StoryBattle.bossOn(mapId);
            boolean changed = boss ? arenas.add(mapId) : arenas.remove(mapId);
            for (Place pl : places(mapId)) {
                StoryData.Event e = StoryData.event(mapId, pl.id());
                if (e == null) continue;
                if (mapId == 154 && e.id() == 10) pl = libraryPickup(m, pl, e);
                // 34/e84 is on the intermediate landing, not at the foot of the wall.
                boolean ledgePickup = mapId == 34 && e.id() == 84 && m.top(e.x(), e.y()) != MapLayout.NO_TOP;
                if (ledgePickup) pl = new Place(pl.id(), (e.x() + 0.5) * MapLayout.BLOCKS,
                        m.top(e.x(), e.y()) + 1.02 - m.oy(), (e.y() + 0.5) * MapLayout.BLOCKS,
                        pl.mode(), pl.yaw(), pl.scale());
                long key = ((long) mapId << 32) | pl.id();
                MapEventEntity ent = LIVE.get(key);
                StoryData.Page page = state.page(mapId, e);
                EventMotion.State st = EventMotion.of(mapId, e, page);
                // 7/e1 reveals a figure every two ticks. A periodic refresh alone would group them together.
                boolean falling = mapId == 1 && e.id() == 8 && st.cellY() > e.y() && !state.sw(27);
                boolean flying = flyover(mapId, e.id()) && page != null && page.priority() == 2;
                if (!refresh && !changed && !st.appearanceDirty && !falling && !flying) {
                    if (ent == null || ent.isRemoved()) continue;
                    ent.opacity(st.transparent ? 0 : st.opacity);
                    if (st.moving() || st.jumpPeak > 0 || st.cellX() != e.x() || st.cellY() != e.y()) moveTo(ent, m, pl, e, st);
                    continue;
                }
                if (ent == null || ent.isRemoved()) {
                    ent = Bs2Mc.MAP_EVENT.get().create(level, EntitySpawnReason.EVENT);
                    if (ent == null) continue;
                    ent.snapTo(m.ox() + pl.x(), m.oy() + pl.y(), m.oz() + pl.z(), pl.yaw(), 0.0F);
                    ent.place(pl.mode(), pl.scale());
                    ent.mapId = mapId;
                    ent.eventId = pl.id();
                    level.addFreshEntity(ent);
                    LIVE.put(key, ent);
                }
                st.appearanceDirty = false;
                Place drop = falling ? soldier(pl, e, st.y) : null;
                if (drop != null) ent.setPos(m.ox() + drop.x(), m.oy() + drop.y(), m.oz() + drop.z());
                else moveTo(ent, m, pl, e, st);
                // Keep 2/e87 hidden while the parallel page waits for the transfer fade.
                ent.opacity(st.transparent || (flying && st.route == null) ? 0 : st.opacity);
                // (off its own cell - the beast stepping out of Lutwidge's mirror - it stands as a figure, not flat on the
                // wall it was drawn on)
                boolean away = st.cellX() != e.x() || st.cellY() != e.y();
                int mode = away && pl.mode() == MapEventEntity.PLANE && !DOOR.matcher(page == null ? "" : page.characterName()).find()
                        ? MapEventEntity.BILLBOARD : pl.mode();
                String sheet = st.graphic != null ? st.graphic : page == null ? "" : page.characterName();
                int index = st.graphic != null ? st.graphicIndex : page == null ? 0 : page.characterIndex();
                if (StoryRunner.battling(mapId, pl.id())) ent.setCustomName(null);   // (in its fight: the enemies stand for it)
                // (a boss fight: its arena hides the map's other figures, as the VR mod's - the boss's own picture
                // was standing twice, as an event and as the enemy; doors stay)
                boolean arena = boss && !sheet.isEmpty() && !DOOR.matcher(sheet).find();
                boolean hidden = page == null || arena || StoryRunner.battling(mapId, pl.id()) || Symbols.beaten(e, page) || st.transparent || (st.graphic == null && page.tileId() > 0) || sheet.isEmpty();
                boolean moving = away || page != null && page.moveType() > 0;
                boolean body = !hidden && !moving && floorBody(mapId, e.id(), sheet, index, mode);
                float scale = pl.scale();
                if (flying) scale *= 1.35F;
                else if (!hidden && !body && mode == MapEventEntity.BILLBOARD)
                    scale *= dev.bs2mc.entity.SpriteScale.fieldScale(sheet, index);
                ent.place(body ? MapEventEntity.LYING : mode, scale);
                boolean strikeable = !hidden && PatrolGroup.strikeable(mapId, e.id(), page);
                ent.patrol(strikeable);
                ent.patrolArt(!hidden && !body && !flying && mode == MapEventEntity.BILLBOARD && st.graphic == null
                        ? patrolArt(page, strikeable) : 0);
                light(level, key, ent, !hidden && emitsLight(sheet, index, st.dir));
                if (hidden) ent.show("", 0, 2, 1, false);
                else {
                    if (flying) {
                        // Left-facing white wing against the night sky, including the first frame.
                        ent.show(sheet, index, 4, wingPattern(flightSteps(e, st)), false);
                        ent.look(page.priority(), st.through, true, true);
                        continue;
                    }
                    boolean solid = !ledgePickup && blocksPassage(mapId, page, st.through, sheet, index)
                            && (moving || !oysterWall(mapId,e.id(),mode,sheet,index));
                    ent.show(sheet, index, st.dir, page.pattern(), solid);
                    ent.look(page.priority(), st.through, moving, page.directionFix() && (!moving || drop != null) && st.graphic == null,
                            body || !moving && (CORPSE_NAME.matcher(e.name()).find() || CORPSE_NAME.matcher(sheet).find()),
                            page.priority() == 0 && page.trigger() == 0 && NOTE_SHEET.matcher(sheet).find()
                                    && page.list().stream().anyMatch(c -> c.code() == 101));
                }
            }
            // A dodge takes just four ticks. Sample the current positions on every one of them.
            symbols(level, m, state);
        }
    }

    // Use the first visible member of a known encounter. Do not roll a troop, reveal a hidden
    // reinforcement, change a disguised event, or decide the outcome of a conditional page.
    static int patrolArt(StoryData.Page page, boolean strikeable) {
        if (page == null || page.characterName().isEmpty() || page.characterName().startsWith("!")
                || !strikeable && !(EscapeDoor.ordinary(page) && Symbols.symbolId(page) >= 0)) return 0;
        int art = 0;
        for (var c : page.list()) {
            if (c.code() != 301) continue;
            if (c.i(0) != 0) return 0;
            var troop = StoryData.troop(c.i(1));
            if (troop == null || troop.ownMusic()) return 0;
            int first = 0;
            for (var member : troop.members()) if (!member.hidden()) {
                first = member.enemyId();
                break;
            }
            if (first == 0 || art != 0 && first != art) return 0;
            art = first;
        }
        return art;
    }

    // 117/e59 sits in the solid wall at (11,59). Its picture faces the one-cell lane
    // on row 58. A second, full-width box centred on the drawing seals that lane.
    static boolean oysterWall(int map, int event, int mode, String sheet, int index) {
        return map == 117 && event == 59 && mode == MapEventEntity.PLANE && index == 0
                && (sheet.equals("!Other_illust_5") || sheet.equals("触手"));
    }

    static boolean blocksPassage(StoryData.Page page, boolean through, String sheet, int index) {
        return blocksPassage(0, page, through, sheet, index);
    }

    static boolean blocksPassage(int mapId, StoryData.Page page, boolean through, String sheet, int index) {
        if (page == null || through || sheet.isEmpty() || page.priority() != 1) return false;
        if (page.trigger() != 0) return MapBuilder.dungeonGate(mapId, page);
        // 5/e120 sits in the only gap between two scaffolds. Its sparkle is a pickup,
        // not a character-sized wall. Keep action priority and all pickup commands.
        if (mapId == 5 && sheet.equals("!Flame") && index == 6 && sheet.equals(page.characterName())
                && index == page.characterIndex() && loosePickup(page)) return false;
        // A route can replace the page graphic. Blood and messages remain walkable even at character priority.
        return !sheet.equals("死体・血・サイン") || index == 0;
    }

    private static boolean loosePickup(StoryData.Page page) {
        var list = page.list();
        if (list.size() != 3 || list.get(2).code() != 0) return false;
        var flag = list.get(0).code() == 123 ? list.get(0) : list.get(1);
        var give = list.get(0).code() == 123 ? list.get(1) : list.get(0);
        return flag.code() == 123 && "A".equals(flag.s(0)) && flag.i(1) == 0
                && give.code() >= 126 && give.code() <= 128 && give.i(0) > 0
                && give.i(1) == 0 && give.i(2) == 0 && give.i(3) > 0;
    }

    // Only the surveyed static drawings. Feeding scenes and the falling actor keep their own poses.
    static boolean floorBody(int map, int id, String sheet, int index, int mode) {
        if (mode == MapEventEntity.PLANE) return false;
        if (dev.bs2mc.entity.BodyFootprint.debris(map, id, sheet, index)) return true;
        if (map == 1 && id == 9) return sheet.equals("Damage2") || sheet.equals("!Map1_a");
        // Searchable remains only. 153/e35 belongs to Jack's opening route.
        if (map == 153 && id == 21) return sheet.equals("Damage4") && index == 3;
        if (map == 159 && id == 7) return sheet.equals("Damage3") && index == 5;
        if (map == 25 && id == 26 || map == 157 && id == 63)
            return sheet.equals("死体・血・サイン") && index == 0;
        // The ward uses the same sheets for bodies and signs. At 67/e65 an upright body
        // made the four-block parapet beside the patient reachable from its top.
        if (map == 66 && id == 39) return sheet.equals("Damage2") && index == 3;
        if (map == 66 && id == 41 || map == 67 && (id >= 16 && id <= 19 || id == 65 || id == 86 || id == 89)
                || map == 69 && id == 55) return sheet.equals("死体・血・サイン") && index == 0;
        return switch (map) {
            case 2, 3, 4, 5, 6, 8, 45, 51, 52, 56, 131, 161 ->
                    sheet.equals("Damage1") || sheet.equals("Damage2") || sheet.equals("Damage3")
                    || (index == 0 && sheet.equals("死体・血・サイン"))
                    || (index == 4 && sheet.equals("犬死体"));
            default -> false;
        };
    }

    /** A dead body by its event's name or its sheet's (死体 corpse, 遺体, 骸 bones, Damage sheets: the fallen). */
    private static final java.util.regex.Pattern CORPSE_NAME = java.util.regex.Pattern.compile("死体|遺体|骸|首無し|Damage\\d|corpse", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Fires of the game (bonfires, torches, lamps, a fireplace): they light what is round them, warm. */
    private static final java.util.regex.Pattern LIGHT_SHEET = java.util.regex.Pattern.compile("篝火|Flame|灯|燭|fireplace|[Tt]orch|[Cc]andle");
    private static final Map<Long, net.minecraft.core.BlockPos> LIGHTS = new HashMap<>();
    private static final int LIGHT_LEVEL = 13;

    static boolean emitsLight(String sheet, int index, int direction) {
        // The torch on the bonfire sheet has alternate lit and unlit rows.
        if (sheet.contains("篝火") && index == 0) return direction == 2 || direction == 6;
        return LIGHT_SHEET.matcher(sheet).find() && !(sheet.contains("Flame") && index >= 6);
    }

    private static boolean libraryLamp(MapEventEntity ent) {
        return ent.mapId == 101 && ent.eventId >= 21 && ent.eventId <= 30;
    }

    /** A light block (invisible, no collision) where a fire of the game burns; taken away when it goes out. */
    private static void light(ServerLevel level, long key, MapEventEntity ent, boolean on) {
        net.minecraft.core.BlockPos was = LIGHTS.get(key);
        net.minecraft.core.BlockPos at = null;
        if (on) {
            net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(ent.getX(), ent.getY() + (libraryLamp(ent) ? 2.25 : 0.5), ent.getZ());
            for (int k = 0; k < 3 && at == null; k++, b = b.above()) {
                var bs = level.getBlockState(b);
                if (bs.isAir() || bs.is(net.minecraft.world.level.block.Blocks.LIGHT)) at = b;
            }
        }
        if (!on && was == null && libraryLamp(ent)) {
            // Light blocks survive a restart, the in-memory ownership table does not.
            var saved = net.minecraft.core.BlockPos.containing(ent.getX(), ent.getY() + 2.25, ent.getZ());
            if (level.getBlockState(saved).is(net.minecraft.world.level.block.Blocks.LIGHT)) was = saved;
        }
        if (java.util.Objects.equals(was, at)) return;
        if (was != null && level.getBlockState(was).is(net.minecraft.world.level.block.Blocks.LIGHT))
            level.setBlock(was, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        if (at != null) {
            level.setBlock(at, net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, LIGHT_LEVEL), 2);
            LIGHTS.put(key, at);
        } else LIGHTS.remove(key);
    }

    /** Writing on the floor: blood, signs. */
    private static final java.util.regex.Pattern NOTE_SHEET = java.util.regex.Pattern.compile("血|サイン|sign", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** The entity standing for event {@code eventId} of map {@code mapId}, or null (no picture, not near anyone). */
    public static MapEventEntity live(int mapId, int eventId) {
        MapEventEntity ent = LIVE.get(((long) mapId << 32) | eventId);
        return ent == null || ent.isRemoved() ? null : ent;
    }

    static boolean behind(int direction, double dx, double dz) {
        return switch (direction) {
            case 2 -> -dz > Math.abs(dx);
            case 4 -> dx > Math.abs(dz);
            case 6 -> -dx > Math.abs(dz);
            case 8 -> dz > Math.abs(dx);
            default -> false;
        };
    }

    static boolean strikeVisible(ServerPlayer player, MapEventEntity sprite) {
        return player.hasLineOfSight(sprite) && MapEventEntity.doorDistance(player.level(), player.getEyePosition(),
                sprite.getEyePosition(), sprite) == Double.POSITIVE_INFINITY;
    }

    public static boolean strike(ServerPlayer player, MapEventEntity sprite) {
        int map = sprite.mapId, id = sprite.eventId;
        if (sprite != live(map, id) || !sprite.isPickable()
                || player.level() != sprite.level() || player.isSpectator() || player.isCreative()
                || StoryRunner.battling(map, id) || !player.isWithinEntityInteractionRange(sprite, 0)
                || !strikeVisible(player, sprite)) return false;
        long key = ((long) map << 32) | id;
        var event = StoryData.event(map, id);
        if (event == null) return false;
        var page = StoryState.get(player.level().getServer()).page(map, event);
        if (!PatrolGroup.strikeable(map, id, page)) return false;
        boolean surprise = !NOTICED.containsKey(key) && behind(sprite.dir(),
                player.getX() - sprite.getX(), player.getZ() - sprite.getZ());
        if (!StoryRunner.strikePatrol(player, map, event, page, surprise ? sprite.dir() : 0)) return false;
        NOTICED.remove(key);
        sprite.patrol(false);
        return true;
    }

    /** Balloon icon {@code id} over event {@code eventId} of map {@code mapId}, if it stands there as an entity. */
    static void balloon(int mapId, int eventId, int id) {
        MapEventEntity ent = LIVE.get(((long) mapId << 32) | eventId);
        if (ent != null && !ent.isRemoved()) ent.balloon(id);
    }

    /** One patrol's alert. No movement behind cover goes into the search point. */
    record Notice(java.util.UUID player, long readyAt, Vec3 lastSeen) {
        Notice track(Vec3 feet, boolean visible) {
            return visible ? new Notice(player, readyAt, feet) : this;
        }

        Vec3 forBattle(java.util.UUID owner, long now) {
            // Ordinary alerts start immediately. Exclusive pages still wait for the interpreter tick.
            return player.equals(owner) && now >= readyAt && now <= readyAt + 1 ? lastSeen : null;
        }
    }

    private static final Map<Integer, List<StoryData.Event>> SYMBOL_EVENTS = new HashMap<>();
    private static final Map<Long, Notice> NOTICED = new HashMap<>();
    // Diagnostics only. One sample per visible contender per encounter, never a new notice.
    private static BattleCheckpoint blockedBy;
    private static final Set<Long> blockedSymbols = new HashSet<>();

    // Only the candidate list is stable. The active page can change on any tick.
    private static List<StoryData.Event> symbolEvents(int map) {
        return SYMBOL_EVENTS.computeIfAbsent(map, id -> {
            List<StoryData.Event> events = new ArrayList<>();
            for (Place place : places(id)) {
                var e = StoryData.event(id, place.id());
                if (e != null && e.pages().stream().anyMatch(p -> Symbols.symbolId(p) >= 0)) events.add(e);
            }
            return events;
        });
    }

    static int noticeRange(Symbols.Setting set, boolean sprint, boolean dodge, boolean sneakingBehind) {
        if (sprint || dodge) return set.dashRange();
        // A quiet approach leaves a melee window until contact.
        return sneakingBehind ? 0 : set.range();
    }

    private static boolean sees(ServerLevel level, MapEventEntity ent, Vec3 eye) {
        Vec3 from = ent.position().add(0, 1.2, 0);
        if (level.clip(new ClipContext(from, eye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ent))
                .getType() != HitResult.Type.MISS) return false;
        // Closed doors are event planes and do not participate in the block ray.
        return MapEventEntity.doorDistance(level, from, eye, ent) == Double.POSITIVE_INFINITY;
    }

    record Sighting(int x, int y, int steps, int range, Vec3 feet) {}

    // Check the current position first, then the latest visible point on a batched dash.
    static Sighting sighting(MapLayout m, int ex, int ey, Symbols.Setting set, boolean sprint, boolean dodge,
                             int dir, Vec3 patrol, boolean sneak, Vec3 end, List<Vec3> crossed,
                             java.util.function.Predicate<Vec3> visible) {
        for (int i = crossed.size(); i >= 0; i--) {
            Vec3 at = i == crossed.size() ? end : crossed.get(i);
            int x = m.cellX((int) Math.floor(at.x)), y = m.cellY((int) Math.floor(at.z));
            int steps = Math.abs(x - ex) + Math.abs(y - ey);
            if (steps > Math.max(set.range(), set.dashRange())) continue;
            boolean quiet = sneak && behind(dir, at.x - patrol.x, at.z - patrol.z);
            int range = noticeRange(set, sprint, dodge, quiet);
            if (steps <= range && visible.test(at)) return new Sighting(x, y, steps, range, at);
        }
        return null;
    }

    /**
     * The roaming monsters of map {@code m} (Symbols): they wander or stand as their setting says; one that a player comes
     * near enough to (nearer when walking than when running - the original's two distances, in cells) and sees shows its
     * balloon "!", turns to them, and a moment later its event runs: its fight begins where it stands.
     */
    private static void symbols(ServerLevel level, MapLayout m, StoryState state) {
        int mapId = m.mapId();
        BattleCheckpoint active = PerformanceLog.active() ? state.battle() : null;
        if (blockedBy != active) {
            blockedBy = active;
            blockedSymbols.clear();
        }
        long now = level.getGameTime();
        for (StoryData.Event e : symbolEvents(mapId)) {
            long key = ((long) mapId << 32) | e.id();
            StoryData.Page page = state.page(mapId, e);
            EventMotion.State st = EventMotion.of(mapId, e, page);
            int id = Symbols.symbolId(page);
            MapEventEntity ent = LIVE.get(key);
            boolean fighting = state.battleFor(mapId, e.id()) != null;
            if (id < 0 || ent == null || ent.isRemoved() || fighting) {
                EventMotion.wander(mapId, e.id(), 0, 0);
                if (NOTICED.remove(key) != null && !fighting) EventMotion.unlock(mapId, e.id());
                continue;
            }
            Symbols.Setting set = Symbols.setting(id);
            Notice n = NOTICED.get(key);
            if (n != null) {
                ServerPlayer who = level.getServer().getPlayerList().getPlayer(n.player());
                // No map ticks while the level is empty. Don't revive an expired warning on reconnect.
                boolean present = now <= n.readyAt() && who != null && who.isAlive() && !who.isSpectator() && !PartyDeath.downed(who)
                        && who.level() == level && m.covers(who.getBlockX(), who.getBlockZ());
                if (present && who.onGround() && !who.position().equals(n.lastSeen()))
                    n = n.track(who.position(), sees(level, ent, who.getEyePosition()));
                if (present && now < n.readyAt()) {
                    NOTICED.put(key, n);
                    continue;
                }
                NOTICED.remove(key);
                ent.setCustomName(null);
                if (!present || !StoryRunner.engage(who, mapId, e, page, -1, n)) EventMotion.unlock(mapId, e.id());
                st.appearanceDirty = true;
                continue;
            }
            EventMotion.wander(mapId, e.id(), set.speedBefore(), set.idleMode() == 0 ? Math.max(1, set.freqBefore()) : 0);
            // Like VR updateSymbols, use the current cell, not the far end of a step in progress.
            int ex = (int) Math.round(st.x), ey = (int) Math.round(st.y);
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || !p.isAlive() || PartyDeath.downed(p) || !m.covers(p.getBlockX(), p.getBlockZ())) continue;
                var crossed = MapWorld.crossed(p);
                int distance = Math.abs(m.cellX(p.getBlockX()) - ex) + Math.abs(m.cellY(p.getBlockZ()) - ey);
                if (crossed.isEmpty() && distance > Math.max(set.range(), set.dashRange())) continue;
                boolean busy = StoryRunner.busy() && !StoryRunner.canJoin(state, mapId, e, page);
                if (busy && (active == null || active.arena() != mapId || active.map() != mapId || blockedSymbols.contains(key))) break;
                boolean dodge = PlayerCombat.invincible(p, now);
                var seen = sighting(m, ex, ey, set, p.isSprinting(), dodge, st.dir, ent.position(),
                        p.isShiftKeyDown() && ent.isPickable(), p.position(), crossed,
                        feet -> sees(level, ent, feet.add(0, p.getEyeHeight(), 0)));
                if (seen == null) continue;
                int px = seen.x(), py = seen.y(), steps = seen.steps(), range = seen.range();
                if (busy) {
                    blockedSymbols.add(key);
                    PerformanceLog.record("symbol_blocked",
                            "map=%d event=%d cell=%d,%d player_cell=%d,%d steps=%d range=%d active=%d troop=%d tick=%d",
                            mapId, e.id(), ex, ey, px, py, steps, range,
                            active.event(), active.troop(), level.getServer().getTickCount());
                    break;
                }
                PerformanceLog.record("symbol_notice",
                        "map=%d event=%d cell=%d,%d player_cell=%d,%d steps=%d range=%d sprint=%s dodge=%s tick=%d crossed=%s",
                        mapId, e.id(), ex, ey, px, py, steps, range, p.isSprinting(), dodge, now, !seen.feet().equals(p.position()));
                EventMotion.lock(mapId, e.id(), new int[] {px, py});
                st.appearanceDirty = true;
                if (set.balloon() > 0) {
                    ent.balloon(set.balloon());
                    level.playSound(null, ent.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(),
                            net.minecraft.sounds.SoundSource.HOSTILE, 0.6F, 1.6F);
                }
                NOTICED.put(key, new Notice(p.getUUID(), now + 12,
                        p.onGround() && Math.abs(seen.feet().y - (m.top(px, py) + 1.0)) < 0.1 ? seen.feet() : null));
                break;
            }
        }
    }

    // 1/e6p2 moves e8 down the shaft seen from the side. In 3D the intermediate rows are behind the
    // wall with no floor. Keep all ten script steps, but show the drop vertically over the landing (e9).
    private static Place soldier(Place start, StoryData.Event e, double row) {
        var body = StoryData.event(1, 9);
        if (body != null && body.y() > e.y()) {
            for (Place end : places(1)) if (end.id() == body.id())
                return dropAt(start, end, (row - e.y()) / (body.y() - e.y()));
        }
        return null;
    }

    static Place dropAt(Place start, Place end, double progress) {
        double y = start.y() + Math.clamp(progress, 0, 1) * (end.y() - start.y());
        return new Place(start.id(), end.x(), y, end.z(), MapEventEntity.BILLBOARD, start.yaw(), start.scale());
    }

    static boolean flyover(int map, int event) {
        return map == 2 && event == 87;
    }

    // 2/e88 command 4 is north. The route runs from (55,31) to (55,15), at constant X.
    static double flightSteps(StoryData.Event e, EventMotion.State st) {
        return Math.clamp(e.y() - st.y, 0, 16);
    }

    // One beat per four steps between the original wing sounds, VX patterns 0,1,2,1.
    static int wingPattern(double steps) {
        int phase = (int) steps % 4;
        return phase == 3 ? 1 : phase;
    }

    // Seen from 70,26: emerge from behind the right wall, crest the street, sink behind the left roof.
    static Place flightAt(Place pl, double steps) {
        double t = steps / 16;
        double x = 70.5 * MapLayout.BLOCKS + 8 - steps;
        double z = 22.75 * MapLayout.BLOCKS - 9 * t;
        double y = pl.y() + 4 * Math.sin(Math.PI * t) - 3 * (1 - t) * (1 - t);
        return new Place(pl.id(), x, y, z, MapEventEntity.BILLBOARD, pl.yaw(), pl.scale());
    }

    // 43/e10 sends e5 south eight times, slowing down over the last four steps.
    // The projected VX path crosses the parapet at z=28..30, four blocks high.
    static Place nestApproach(Place pl, double steps) {
        double t = Math.clamp(steps / 8, 0, 1);
        double z = pl.z() + 16 * (1 - Math.pow(1 - t, 3));
        double altitude = 10 * (1 - t) * (1 + t);
        return new Place(pl.id(), pl.x(), pl.y() + altitude, z, pl.mode(), pl.yaw(), pl.scale());
    }

    /** The entity where the event is now: its place, moved by as many cells as the event went (on that cell's floor). */
    private static void moveTo(MapEventEntity ent, MapLayout m, Place pl, StoryData.Event e, EventMotion.State st) {
        double x = m.ox() + pl.x() + (st.x - e.x()) * MapLayout.BLOCKS, z = m.oz() + pl.z() + (st.y - e.y()) * MapLayout.BLOCKS;
        double y = m.oy() + pl.y();
        // The original basin extends north of the event. Keep 5/e86 one cell south clear.
        if (m.mapId() == 5 && e.id() == 3) z -= 2;
        // The seated doll clears the counter. Its posed frame drops 0.15 onto the cushion.
        if (m.mapId() == 12 && e.id() == 7 && st.cellX() == 14 && st.cellY() == 9
                && st.page != null && st.page.characterName().equals("人形") && st.page.characterIndex() == 6
                && st.graphic == null) y += 1;
        if (m.mapId() == 43 && e.id() == 5 && e.y() == 7 && st.y <= 15 && st.x == e.x()
                && st.page != null && st.page.characterName().equals("$ジャブジャブ")) {
            Place flight = nestApproach(pl, st.y - e.y());
            y = m.oy() + flight.y();
            z = m.oz() + flight.z();
        } else if (flyover(m.mapId(), e.id())) {
            Place flight = flightAt(pl, flightSteps(e, st));
            x = m.ox() + flight.x();
            y = m.oy() + flight.y();
            z = m.oz() + flight.z();
        } else if (st.cellX() != e.x() || st.cellY() != e.y()) {
            // (off its own cell: in the middle of where it is now, not as far off it as its place on a wall was)
            x = m.ox() + (st.x + 0.5) * MapLayout.BLOCKS;
            z = m.oz() + (st.y + 0.5) * MapLayout.BLOCKS;
            int top = m.top(Math.clamp(st.cellX(), 0, m.width() - 1), Math.clamp(st.cellY(), 0, m.height() - 1));
            if (top != MapLayout.NO_TOP) y = top + 1.0;
        }
        y += st.jumpHeight() * MapLayout.BLOCKS;
        if (Math.abs(ent.getX() - x) > 1e-3 || Math.abs(ent.getY() - y) > 1e-3 || Math.abs(ent.getZ() - z) > 1e-3) ent.setPos(x, y, z);
    }

    /** Older exports skipped all bonfire graphics, including the ten progress lamps on this wall. */
    static void libraryTorches(List<Place> out) {
        for (int id = 21; id <= 30; id++) {
            var e = StoryData.event(101, id);
            if (e == null || e.x() != id - 4 || e.y() != 8 || e.pages().size() != 2
                    || !e.pages().getFirst().characterName().equals("!_篝火")) continue;
            int torch = id;
            out.removeIf(place -> place.id() == torch);
            // Wall face at z=24. Keep the flames below the cornice and the holders clear of the shelves.
            out.add(new Place(id, 2 * e.x() + 1, TORCH_Y, TORCH_Z, MapEventEntity.PLANE, 0, 1.6F));
        }
    }

    /** Two cells across a westbound passage. The generic south-facing placement leaves the
     * southern edge of e39 open, letting the player walk around it onto e32 before meeting Nod. */
    static void archiveGate(List<Place> out) {
        for (int id : new int[]{38, 39}) {
            var e = StoryData.event(152, id);
            if (e == null || e.pages().isEmpty() || !e.pages().getFirst().characterName().equals("!Doorh3k")) continue;
            out.removeIf(place -> place.id() == id);
            out.add(new Place(id, (e.x() + 0.5) * MapLayout.BLOCKS, 0, (e.y() + 0.5) * MapLayout.BLOCKS,
                    MapEventEntity.PLANE, -90, 1));
        }
    }

    // The old export puts 154/e10 on the west face of the desk, at floor level.
    // Only move the measured wall plane when the table is one block above the aisle.
    static Place libraryPickup(MapLayout m, Place place, StoryData.Event event) {
        if (m.mapId() != 154 || !m.vox() || place.id() != 10 || place.mode() != MapEventEntity.PLANE
                || place.x() != 63.95 || place.y() != 0 || place.z() != 73 || place.yaw() != 90
                || event.id() != 10 || event.x() != 32 || event.y() != 36 || event.pages().isEmpty()
                || m.top(32, 36) != m.oy() || m.top(31, 36) != m.oy() - 1) return place;
        var pickup = event.pages().getFirst();
        if (!pickup.characterName().equals("!Flame") || pickup.characterIndex() != 6) return place;
        return new Place(10, 65, 1.02, 73, MapEventEntity.BILLBOARD, 0, place.scale());
    }

    static Place teaPartyCat(Place place, StoryData.Event event) {
        if (place.id() != 45 || place.x() != 73 || place.y() != 2 || place.z() != 67
                || place.mode() != MapEventEntity.BILLBOARD || event == null || event.id() != 45
                || event.x() != 36 || event.y() != 33 || event.pages().isEmpty()
                || !event.pages().getFirst().characterName().equals(TeaCat.SHEET)) return place;
        var fork = TeaCat.PERCH;
        return new Place(place.id(), fork.x, fork.y, fork.z, place.mode(), place.yaw(), place.scale());
    }

    /** Where map {@code mapId}'s living events stand (empty when it was voxelized before they were written). */
    static List<Place> places(int mapId) {
        return PLACES.computeIfAbsent(mapId, id -> {
            Path f = MapBuilder.mapsDir().resolve(String.format("Map%03d_events.json", id));
            List<Place> out = new ArrayList<>();
            if (!Files.exists(f)) {
                if (id == 101) libraryTorches(out);
                if (id == 152) archiveGate(out);
                return out;
            }
            try {
                JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
                for (JsonElement el : o.getAsJsonArray("events")) {
                    JsonObject e = el.getAsJsonObject();
                    // Legacy exports of standee lights have null x/z. Do not lose later events.
                    if (e.get("x").isJsonNull() || e.get("z").isJsonNull()) continue;
                    // Normalize the VR-only character multiplier in existing exports.
                    float scale = e.get("scale").getAsFloat();
                    out.add(new Place(e.get("id").getAsInt(), e.get("x").getAsDouble(), e.get("y").getAsDouble(), e.get("z").getAsDouble(),
                            e.get("mode").getAsInt(), e.get("yaw").getAsFloat(), scale == 1.25F ? 1F : scale));
                }
            } catch (Exception ex) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: bad {}: {}", f, ex.toString());
            }
            if (id == 156) out.replaceAll(place -> place.id() == 45 ? teaPartyCat(place, StoryData.event(156, 45)) : place);
            if (id == 101) libraryTorches(out);
            if (id == 152) archiveGate(out);
            return out;
        });
    }
}
