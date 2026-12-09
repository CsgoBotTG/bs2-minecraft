package dev.bs2mc.map;

import com.mojang.serialization.Codec;
import dev.bs2mc.Bs2Mc;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The maps built in a level (SavedData: kept with the world), which clients are told about. */
public class MapPlacements extends SavedData {
    public static final Codec<MapPlacements> CODEC = MapLayout.CODEC.listOf().xmap(MapPlacements::new, p -> p.maps);
    public static final SavedDataType<MapPlacements> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "maps"), MapPlacements::new, CODEC);

    private final List<MapLayout> maps;

    public MapPlacements() {
        this(List.of());
    }

    private MapPlacements(List<MapLayout> maps) {
        this.maps = new ArrayList<>(maps);
    }

    public static MapPlacements get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public List<MapLayout> maps() {
        return List.copyOf(maps);
    }

    /** A map built here; one it overlaps is forgotten (built over). */
    public void add(MapLayout m) {
        maps.removeIf(o -> o.ox() < m.ox() + m.width() * MapLayout.BLOCKS && m.ox() < o.ox() + o.width() * MapLayout.BLOCKS
                && o.oz() < m.oz() + m.height() * MapLayout.BLOCKS && m.oz() < o.oz() + o.height() * MapLayout.BLOCKS);
        maps.add(m);
        setDirty();
    }
}
