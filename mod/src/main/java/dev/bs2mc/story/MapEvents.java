package dev.bs2mc.story;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.diagnostics.PerformanceLog;
import dev.bs2mc.entity.MapEventEntity;
import dev.bs2mc.map.MapBuilder;
import dev.bs2mc.map.MapLayout;
import dev.bs2mc.map.MapPlacements;
import dev.bs2mc.map.MapWorld;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;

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
    record Place(int id, double x, double y, double z, int mode, float yaw, float scale) {}

    private static final Map<Integer, List<Place>> PLACES = new ConcurrentHashMap<>();
    private static final Map<Long, MapEventEntity> LIVE = new HashMap<>();
    private static final java.util.regex.Pattern DOOR = java.util.regex.Pattern.compile("door|扉|ドア", java.util.regex.Pattern.CASE_INSENSITIVE);

    private MapEvents() {}

    private static Set<Integer> partyMaps = Set.of();

    public static void reset() {
        PLACES.clear();
        for (MapEventEntity e : LIVE.values()) if (!e.isRemoved()) e.discard();     // (a new game: set up again)
        LIVE.clear();
        LIGHTS.clear();
        NOTICED.clear();
        blockedBy = null;
        blockedSymbols.clear();
        partyMaps = Set.of();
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
        for (int old : partyMaps) if (!maps.contains(old)) EventMotion.forget(old);
        partyMaps = maps;
        for (int mapId : maps) {
            MapLayout m = byId.get(mapId);
            List<int[]> cells = new ArrayList<>();
            for (ServerPlayer p : level.players())
                if (m.covers(p.getBlockX(), p.getBlockZ()) && !p.isSpectator()) cells.add(new int[] {m.cellX(p.getBlockX()), m.cellY(p.getBlockZ())});
            EventMotion.tick(mapId, state, cells);
            for (int[] t : EventMotion.TOUCHED) StoryRunner.touchedBy(level, m, t[1], t[2], t[3]);
            EventMotion.TOUCHED.clear();
            if (server.getTickCount() % 4 == 0) symbols(level, m, state);
            for (Place pl : places(mapId)) {
                StoryData.Event e = StoryData.event(mapId, pl.id());
                if (e == null) continue;
                long key = ((long) mapId << 32) | pl.id();
                MapEventEntity ent = LIVE.get(key);
                StoryData.Page page = state.page(mapId, e);
                EventMotion.State st = EventMotion.of(mapId, e, page);
                // 7/e1 reveals a figure every two ticks. A periodic refresh alone would group them together.
                boolean falling = mapId == 1 && e.id() == 8 && st.cellY() > e.y() && !state.sw(27);
                boolean flying = flyover(mapId, e.id()) && page != null && page.priority() == 2;
                if (!refresh && !st.appearanceDirty && !falling && !flying) {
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
                ent.place(away && pl.mode() == MapEventEntity.PLANE && !DOOR.matcher(page == null ? "" : page.characterName()).find()
                        ? MapEventEntity.BILLBOARD : pl.mode(), flying ? pl.scale() * 1.35F : pl.scale());
                String sheet = st.graphic != null ? st.graphic : page == null ? "" : page.characterName();
                int index = st.graphic != null ? st.graphicIndex : page == null ? 0 : page.characterIndex();
                if (StoryRunner.battling(mapId, pl.id())) ent.setCustomName(null);   // (in its fight: the enemies stand for it)
                // (a boss fight: its arena hides the map's other figures, as the VR mod's - the boss's own picture
                // was standing twice, as an event and as the enemy; doors stay)
                boolean arena = StoryBattle.bossOn(mapId) && !sheet.isEmpty() && !DOOR.matcher(sheet).find();
                boolean hidden = page == null || arena || StoryRunner.battling(mapId, pl.id()) || Symbols.beaten(e, page) || st.transparent || (st.graphic == null && page.tileId() > 0) || sheet.isEmpty();
                ent.patrol(!hidden && PatrolGroup.accepts(mapId, e.id(), page));
                light(level, key, ent, !hidden && emitsLight(sheet, index, st.dir));
                if (hidden) ent.show("", 0, 2, 1, false);
                else {
                    boolean moving = page.moveType() > 0 || st.cellX() != e.x() || st.cellY() != e.y();
                    boolean body = !moving && floorBody(mapId, e.id(), sheet, index, pl.mode());
                    if (body) ent.place(MapEventEntity.LYING, pl.scale());
                    if (flying) {
                        // Left-facing white wing against the night sky, including the first frame.
                        ent.show(sheet, index, 4, wingPattern(flightSteps(e, st)), false);
                        ent.look(page.priority(), st.through, true, true);
                        continue;
                    }
                    ent.show(sheet, index, st.dir, page.pattern(), blocksPassage(mapId, e.id(), body, page, st.through));
                    ent.look(page.priority(), st.through, moving, page.directionFix() && (!moving || drop != null) && st.graphic == null,
                            body || !moving && (CORPSE_NAME.matcher(e.name()).find() || CORPSE_NAME.matcher(sheet).find()),
                            page.priority() == 0 && page.trigger() == 0 && NOTE_SHEET.matcher(sheet).find()
                                    && page.list().stream().anyMatch(c -> c.code() == 101));
                }
            }
        }
    }

    static boolean blocksPassage(int map, int id, boolean floorBody, StoryData.Page page, boolean through) {
        if (page == null || through || page.priority() != 1 || page.trigger() != 0) return false;
        String sheet = page.characterName();
        int index = page.characterIndex();
        if (sheet.equals("死体・血・サイン") && (index == 1 || index == 2)) return false;
        if (!floorBody) return true;
        return (map == 1 && id == 9) || (map == 51 && id == 44);
    }

    // A mixed sheet: index 0 is a body, 1 blood and 2 a message. The feeding scenes have
    // separate, solid actors (e.g. 51/e9 + e11). The falling soldier's e8 must also stay upright.
    static boolean floorBody(int map, int id, String sheet, int index, int mode) {
        if (mode == MapEventEntity.PLANE || (map != 1 && map != 51 && map != 52 && map != 2)) return false;
        if (map == 1 && id == 9) return sheet.equals("Damage2") || sheet.equals("!Map1_a");
        return sheet.equals("Damage2") || sheet.equals("Damage3")
                || (index == 0 && sheet.equals("死体・血・サイン"));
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

    /** A light block (invisible, no collision) where a fire of the game burns; taken away when it goes out. */
    private static void light(ServerLevel level, long key, MapEventEntity ent, boolean on) {
        net.minecraft.core.BlockPos was = LIGHTS.get(key);
        net.minecraft.core.BlockPos at = null;
        if (on) {
            net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(ent.getX(), ent.getY() + 0.5, ent.getZ());
            for (int k = 0; k < 3 && at == null; k++, b = b.above()) {
                var bs = level.getBlockState(b);
                if (bs.isAir() || bs.is(net.minecraft.world.level.block.Blocks.LIGHT)) at = b;
            }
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

    public static boolean strike(ServerPlayer player, MapEventEntity sprite) {
        int id = sprite.eventId;
        if (sprite.mapId != 51 || sprite != live(51, id) || !sprite.isPickable()
                || player.level() != sprite.level() || player.isSpectator() || player.isCreative()
                || StoryRunner.battling(51, id) || !player.isWithinEntityInteractionRange(sprite, 0)
                || !player.hasLineOfSight(sprite)) return false;
        long key = ((long) 51 << 32) | id;
        var event = StoryData.event(51, id);
        if (event == null || NOTICED.containsKey(key)) return false;
        var page = StoryState.get(player.level().getServer()).page(51, event);
        if (!PatrolGroup.accepts(51, id, page) || !behind(sprite.dir(),
                player.getX() - sprite.getX(), player.getZ() - sprite.getZ())) return false;
        if (!StoryRunner.strikePatrol(player, event, page)) return false;
        sprite.patrol(false);
        return true;
    }

    /** Balloon icon {@code id} over event {@code eventId} of map {@code mapId}, if it stands there as an entity. */
    static void balloon(int mapId, int eventId, int id) {
        MapEventEntity ent = LIVE.get(((long) mapId << 32) | eventId);
        if (ent != null && !ent.isRemoved()) ent.balloon(id);
    }

    /** A roaming monster that noticed a player: who, and the ticks left before its fight begins. */
    private record Notice(java.util.UUID player, int left) {}

    private static final Map<Long, Notice> NOTICED = new HashMap<>();
    // Diagnostics only. One sample per visible contender per encounter, never a new notice.
    private static BattleCheckpoint blockedBy;
    private static final Set<Long> blockedSymbols = new HashSet<>();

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
        for (Place pl : places(mapId)) {
            StoryData.Event e = StoryData.event(mapId, pl.id());
            if (e == null) continue;
            long key = ((long) mapId << 32) | pl.id();
            StoryData.Page page = state.page(mapId, e);
            EventMotion.State st = EventMotion.of(mapId, e, page);
            int id = Symbols.symbolId(page);
            MapEventEntity ent = LIVE.get(key);
            if (id < 0 || ent == null || ent.isRemoved()) {
                EventMotion.wander(mapId, e.id(), 0, 0);
                NOTICED.remove(key);
                continue;
            }
            Symbols.Setting set = Symbols.setting(id);
            Notice n = NOTICED.get(key);
            if (n != null) {
                if (n.left() > 4) { NOTICED.put(key, new Notice(n.player(), n.left() - 4)); continue; }
                NOTICED.remove(key);
                ent.setCustomName(null);
                ServerPlayer who = level.getServer().getPlayerList().getPlayer(n.player());
                if (who == null || !who.isAlive() || who.level() != level || !m.covers(who.getBlockX(), who.getBlockZ())
                        || !StoryRunner.engage(who, mapId, e, page)) EventMotion.unlock(mapId, e.id());
                continue;
            }
            EventMotion.wander(mapId, e.id(), set.speedBefore(), set.idleMode() == 0 ? Math.max(1, set.freqBefore()) : 0);
            boolean busy = StoryRunner.busy() && !StoryRunner.canJoin(state, mapId, e, page);
            if (busy && (active == null || active.arena() != mapId || active.map() != mapId
                    || state.battleFor(mapId, e.id()) != null || blockedSymbols.contains(key))) continue;
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || !p.isAlive() || !m.covers(p.getBlockX(), p.getBlockZ())) continue;
                int px = m.cellX(p.getBlockX()), py = m.cellY(p.getBlockZ());
                int steps = Math.abs(px - st.cellX()) + Math.abs(py - st.cellY());
                if (steps > (p.isSprinting() ? set.dashRange() : set.range())) continue;
                net.minecraft.world.phys.Vec3 from = ent.position().add(0, 1.2, 0);
                // Give a quiet approach from behind a melee window. Contact still starts the event.
                if (mapId == 51 && p.isShiftKeyDown() && !p.isSprinting() && PatrolGroup.accepts(mapId, e.id(), page)
                        && behind(st.dir, p.getX() - ent.getX(), p.getZ() - ent.getZ()) && steps > 0) continue;
                if (level.clip(new net.minecraft.world.level.ClipContext(from, p.getEyePosition(), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, ent)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                if (busy) {
                    blockedSymbols.add(key);
                    PerformanceLog.record("symbol_blocked",
                            "map=%d event=%d cell=%d,%d player_cell=%d,%d steps=%d range=%d active=%d troop=%d tick=%d",
                            mapId, e.id(), st.cellX(), st.cellY(), px, py, steps, p.isSprinting() ? set.dashRange() : set.range(),
                            active.event(), active.troop(), level.getServer().getTickCount());
                    break;
                }
                EventMotion.lock(mapId, e.id(), new int[] {px, py});
                if (set.balloon() > 0) {
                    ent.balloon(set.balloon());
                    level.playSound(null, ent.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(),
                            net.minecraft.sounds.SoundSource.HOSTILE, 0.6F, 1.6F);
                }
                NOTICED.put(key, new Notice(p.getUUID(), 12));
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

    /** The entity where the event is now: its place, moved by as many cells as the event went (on that cell's floor). */
    private static void moveTo(MapEventEntity ent, MapLayout m, Place pl, StoryData.Event e, EventMotion.State st) {
        double x = m.ox() + pl.x() + (st.x - e.x()) * MapLayout.BLOCKS, z = m.oz() + pl.z() + (st.y - e.y()) * MapLayout.BLOCKS;
        double y = m.oy() + pl.y();
        if (flyover(m.mapId(), e.id())) {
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

    /** Where map {@code mapId}'s living events stand (empty when it was voxelized before they were written). */
    static List<Place> places(int mapId) {
        return PLACES.computeIfAbsent(mapId, id -> {
            Path f = MapBuilder.mapsDir().resolve(String.format("Map%03d_events.json", id));
            List<Place> out = new ArrayList<>();
            if (!Files.exists(f)) return out;
            try {
                JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
                for (JsonElement el : o.getAsJsonArray("events")) {
                    JsonObject e = el.getAsJsonObject();
                    out.add(new Place(e.get("id").getAsInt(), e.get("x").getAsDouble(), e.get("y").getAsDouble(), e.get("z").getAsDouble(),
                            e.get("mode").getAsInt(), e.get("yaw").getAsFloat(), e.get("scale").getAsFloat()));
                }
            } catch (Exception ex) {
                com.mojang.logging.LogUtils.getLogger().warn("BS2: bad {}: {}", f, ex.toString());
            }
            return out;
        });
    }
}
