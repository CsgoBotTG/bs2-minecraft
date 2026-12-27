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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import org.slf4j.Logger;

/** One map and everything baked from it. An evicted map remains usable by in-flight chunk builders. */
public final class ClientVox {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int RECENT_MAPS = 3;
    private static final Identifier BLOCK_ATLAS = Identifier.withDefaultNamespace("textures/atlas/blocks.png");
    private static volatile LoadingCache<Integer, Optional<ClientVox>> maps;

    record Region(TextureAtlasSprite sprite, TileCache.Slot slot) {
        float u(float local) { return sprite.getU(slot == null ? local : slot.u(local)); }
        float v(float local) { return sprite.getV(slot == null ? local : slot.v(local)); }
    }
    private static Map<String, TileCache.Slot> layout = Map.of(), pending = Map.of();

    /** A chunk builder may finish after F3+T. Its file must use one matching set of slots and sprites. */
    private record Pictures(Map<String, TileCache.Slot> slots, Map<Identifier, TextureAtlasSprite> sprites) {
        Region find(String tile) {
            var slot = slots.get(tile + ".png");
            String name = slot == null ? tile : slot.sheet();
            var sprite = sprites.get(Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "block/vox/" + name));
            return sprite == null ? null : new Region(sprite, slot);
        }
    }

    final VoxMap map;
    final ParkGround ground;
    final LightMath.Solid occluders;
    final WardLight ward;
    final RegionLight regionLight;
    final LanternLight lanterns;
    final Region[] sprites;
    final VoxParts<BlockStateModelPart> parts;

    static synchronized void prepare(Map<String, TileCache.Slot> next) {
        pending = next;
    }

    /** Minecraft replaces the contents of the same TextureAtlas object on resource reload. */
    static synchronized void stitched(TextureAtlasStitchedEvent event) {
        if (!BLOCK_ATLAS.equals(event.getAtlas().location())) return;
        layout = pending;
        maps = null;
        TileModel.clearSheets();
    }

    private ClientVox(VoxMap map, Pictures pictures) {
        this.map = map;
        occluders = Bs2ClientConfig.REGION_LIGHT.get() && CornerShade.applies(map.mapId) ? map::isSolid : null;
        ground = ParkGround.create(map);
        ward = WardLight.create(map);
        regionLight = RegionLight.create(map);
        lanterns = LanternLight.create(map);
        parts = new VoxParts<>(map.faces, map.free);
        sprites = new Region[map.sprites.length];
        for (int k = 0; k < sprites.length; k++) sprites[k] = pictures.find(map.sprites[k]);
    }

    /** Optional frame effects must never wait for disk IO or compete with the chunk builder. */
    static ClientVox loaded(int id) {
        var current = maps;
        if (current == null) return null;
        var ready = current.getIfPresent(id);
        return ready == null ? null : ready.orElse(null);
    }

    static ClientVox get(int id) {
        var current = maps;
        if (current == null) current = forAtlas();
        return current.getUnchecked(id).orElse(null);
    }

    /** One concurrent load per key, without holding the atlas-switch lock during disk IO or baking. */
    private static synchronized LoadingCache<Integer, Optional<ClientVox>> forAtlas() {
        if (maps == null) {
            var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
            var pictures = new Pictures(layout, atlas.getTextures());
            maps = CacheBuilder.newBuilder().maximumSize(RECENT_MAPS)
                    .build(CacheLoader.from((Integer id) -> load(id, pictures)));
        }
        return maps;
    }

    private static Optional<ClientVox> load(int id, Pictures pictures) {
        Path file = VoxMap.fileOf(MapBuilder.mapsDir(), id);
        if (!Files.exists(file)) {
            LOGGER.warn("BS2: no {} on this computer: run tools/voxelize-map.mjs {}", file, id);
            return Optional.empty();
        }
        try {
            return Optional.of(new ClientVox(VoxMap.load(file), pictures));
        } catch (Exception e) {
            LOGGER.error("BS2: could not read {}", file, e);
            return Optional.empty();
        }
    }

    /** A resource reload or a new connection may have different maps under the same numbers. */
    public static synchronized void clear() {
        maps = null;
    }
}
