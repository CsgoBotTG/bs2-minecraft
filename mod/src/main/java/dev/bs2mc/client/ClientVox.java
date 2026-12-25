package dev.bs2mc.client;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.mojang.logging.LogUtils;
import dev.bs2mc.Bs2Mc;
import dev.bs2mc.map.MapBuilder;
import dev.bs2mc.map.VoxMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

/** One map and everything baked from it. An evicted map remains usable by in-flight chunk builders. */
public final class ClientVox {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int RECENT_MAPS = 3;
    private record Store(TextureAtlas atlas, LoadingCache<Integer, Optional<ClientVox>> maps) {}
    private static volatile Store store;

    record Region(TextureAtlasSprite sprite, TileCache.Slot slot) {
        float u(float local) { return sprite.getU(slot == null ? local : slot.u(local)); }
        float v(float local) { return sprite.getV(slot == null ? local : slot.v(local)); }
    }
    private static volatile Map<String, TileCache.Slot> layout = Map.of();

    final VoxMap map;
    final ParkGround ground;
    final WardLight ward;
    final RegionLight regionLight;
    final LanternLight lanterns;
    final Region[] sprites;
    final Map<Long, Optional<BlockStateModelPart>> parts = new ConcurrentHashMap<>();

    static synchronized void install(Map<String, TileCache.Slot> next) {
        layout = next;
        clear();
    }

    private ClientVox(VoxMap map, TextureAtlas atlas) {
        this.map = map;
        ground = ParkGround.create(map);
        ward = WardLight.create(map);
        regionLight = RegionLight.create(map);
        lanterns = LanternLight.create(map);
        map.looks();
        var slots = layout;
        sprites = new Region[map.sprites.length];
        for (int k = 0; k < sprites.length; k++) {
            var slot = slots.get(map.sprites[k] + ".png");
            String name = slot == null ? map.sprites[k] : slot.sheet();
            TextureAtlasSprite s = atlas.getSprite(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "block/vox/" + name));
            sprites[k] = s == atlas.missingSprite() ? null : new Region(s, slot);
        }
    }

    /** Optional frame effects must never wait for disk IO or compete with the chunk builder. */
    static ClientVox loaded(int id) {
        Store current = store;
        if (current == null) return null;
        var ready = current.maps.getIfPresent(id);
        return ready == null ? null : ready.orElse(null);
    }

    static ClientVox get(int id, TextureAtlas atlas) {
        Store current = store;
        if (current == null || current.atlas != atlas) current = forAtlas(atlas);
        return current.maps.getUnchecked(id).orElse(null);
    }

    /** One concurrent load per key, without holding the atlas-switch lock during disk IO or baking. */
    private static synchronized Store forAtlas(TextureAtlas atlas) {
        if (store == null || store.atlas != atlas) {
            store = new Store(atlas, CacheBuilder.newBuilder().maximumSize(RECENT_MAPS)
                    .build(CacheLoader.from((Integer id) -> load(id, atlas))));
        }
        return store;
    }

    private static Optional<ClientVox> load(int id, TextureAtlas atlas) {
        Path file = VoxMap.fileOf(MapBuilder.mapsDir(), id);
        if (!Files.exists(file)) {
            LOGGER.warn("BS2: no {} on this computer: run tools/voxelize-map.mjs {}", file, id);
            return Optional.empty();
        }
        try {
            return Optional.of(new ClientVox(VoxMap.load(file), atlas));
        } catch (Exception e) {
            LOGGER.error("BS2: could not read {}", file, e);
            return Optional.empty();
        }
    }

    /** A resource reload or a new connection may have different maps under the same numbers. */
    public static synchronized void clear() {
        store = null;
    }
}
