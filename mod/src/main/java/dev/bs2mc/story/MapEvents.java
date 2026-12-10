package dev.bs2mc.story;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bs2mc.Bs2Mc;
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
 * now - so a door the story opens opens, someone the story sends away is gone. Checked twice a second; entities that
 * went (their chunk unloaded: they are not saved) are put back.
 */
public final class MapEvents {
    record Place(int id, double x, double y, double z, int mode, float yaw, float scale) {}

    private static final Map<Integer, List<Place>> PLACES = new ConcurrentHashMap<>();
    private static final Map<Long, MapEventEntity> LIVE = new HashMap<>();

    private MapEvents() {}

    private static Set<Integer> partyMaps = Set.of();

    public static void reset() {
        PLACES.clear();
        LIVE.clear();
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
            ServerPlayer near = level.players().stream().filter(p -> m.covers(p.getBlockX(), p.getBlockZ())).findFirst().orElse(null);
            EventMotion.tick(mapId, state, near == null ? null : new int[] {m.cellX(near.getBlockX()), m.cellY(near.getBlockZ())});
            for (Place pl : places(mapId)) {
                StoryData.Event e = StoryData.event(mapId, pl.id());
                if (e == null) continue;
                long key = ((long) mapId << 32) | pl.id();
                MapEventEntity ent = LIVE.get(key);
                if (!refresh && ent != null && !ent.isRemoved()) {   // between the checks: only the ones moving
                    StoryData.Page page = state.page(mapId, e);
                    EventMotion.State st = EventMotion.of(mapId, e, page);
                    if (st.x != st.cellX() || st.y != st.cellY() || st.cellX() != e.x() || st.cellY() != e.y()) moveTo(ent, m, pl, e, st);
                    continue;
                }
                if (!refresh) continue;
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
                StoryData.Page page = state.page(mapId, e);
                EventMotion.State st = EventMotion.of(mapId, e, page);
                moveTo(ent, m, pl, e, st);
                String sheet = st.graphic != null ? st.graphic : page == null ? "" : page.characterName();
                int index = st.graphic != null ? st.graphicIndex : page == null ? 0 : page.characterIndex();
                if (page == null || st.transparent || (st.graphic == null && page.tileId() > 0) || sheet.isEmpty()) ent.show("", 0, 2, 1, false);
                else ent.show(sheet, index, st.dir, page.pattern(), page.priority() == 1 && !st.through && page.trigger() == 0);
            }
        }
    }

    /** The entity where the event is now: its place, moved by as many cells as the event went (on that cell's floor). */
    private static void moveTo(MapEventEntity ent, MapLayout m, Place pl, StoryData.Event e, EventMotion.State st) {
        double x = m.ox() + pl.x() + (st.x - e.x()) * MapLayout.BLOCKS, z = m.oz() + pl.z() + (st.y - e.y()) * MapLayout.BLOCKS;
        double y = m.oy() + pl.y();
        if (st.cellX() != e.x() || st.cellY() != e.y()) {
            int top = m.top(Math.clamp(st.cellX(), 0, m.width() - 1), Math.clamp(st.cellY(), 0, m.height() - 1));
            if (top != MapLayout.NO_TOP) y = top + 1.0;
        }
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
