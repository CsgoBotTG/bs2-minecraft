package dev.bs2mc.client;

import com.mojang.logging.LogUtils;
import dev.bs2mc.map.MapBuilder;
import dev.bs2mc.map.VoxMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;

/**
 * Client side: the {@link VoxMap}s of the maps built from the VR mod's scene, read from this computer's maps folder
 * (the same files the server built them from: tools/voxelize-map.mjs, run on the player's computer). Read once each.
 */
public final class ClientVox {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<Integer, Optional<VoxMap>> MAPS = new ConcurrentHashMap<>();

    private ClientVox() {}

    /** Map {@code mapId}'s blocks, or null when this computer has no .vox for it (its blocks then show stone). */
    public static VoxMap get(int mapId) {
        return MAPS.computeIfAbsent(mapId, id -> {
            Path file = VoxMap.fileOf(MapBuilder.mapsDir(), id);
            if (!Files.exists(file)) {
                LOGGER.warn("BS2: no {} on this computer: run tools/voxelize-map.mjs {}", file, id);
                return Optional.empty();
            }
            try {
                VoxMap v = VoxMap.load(file);
                v.looks();                              // (indexed here, once, not in a chunk builder's thread later)
                return Optional.of(v);
            } catch (Exception e) {
                LOGGER.error("BS2: could not read {}", file, e);
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** Forget what was read (F3+T: the files may have been made again). */
    public static void clear() {
        MAPS.clear();
    }
}
