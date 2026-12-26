package dev.bs2mc.client;

import dev.bs2mc.map.VoxMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** One record per visible block. The index is read-only once published to the chunk builders. */
final class VoxParts<T> {
    private final Long2ObjectOpenHashMap<Block<T>> blocks;

    VoxParts(List<VoxMap.Face> faces, List<VoxMap.Free> props) {
        // Boxed Long keys for (x,z,y) hash to (z,x^y), putting entire walls in tree bins.
        blocks = new Long2ObjectOpenHashMap<>(faces.size() + props.size());
        for (var face : faces)
            blocks.computeIfAbsent(VoxMap.key(face.x(), face.y(), face.z()), k -> new Block<>()).add(face);
        for (var prop : props)
            blocks.computeIfAbsent(VoxMap.key(prop.x(), prop.y(), prop.z()), k -> new Block<>()).add(prop);
    }

    VoxMap.Face face(long key, int dir) {
        var block = blocks.get(key);
        return block == null ? null : block.face(dir);
    }

    <C> T part(long key, C context, BiFunction<C, Block<T>, T> bake) {
        var block = blocks.get(key);
        if (block == null) return null;
        if (!block.baked) block.bake(context, bake);
        return block.part;
    }

    static final class Block<T> {
        // Most blocks expose just one face. Only corners need a direction table.
        private VoxMap.Face single;
        private VoxMap.Face[] faces;
        private List<VoxMap.Free> free = List.of();
        private T part;
        private volatile boolean baked;

        private void add(VoxMap.Face face) {
            if (face.dir() < 0 || face.dir() >= 6) throw new IllegalArgumentException("Invalid face: " + face.dir());
            if (faces == null) {
                if (single == null || single.dir() == face.dir()) {
                    single = face;
                    return;
                }
                faces = new VoxMap.Face[6];
                faces[single.dir()] = single;
                single = null;
            }
            faces[face.dir()] = face;
        }

        private void add(VoxMap.Free prop) {
            if (free.isEmpty()) free = new ArrayList<>(1);
            free.add(prop);
        }

        VoxMap.Face face(int dir) {
            if (faces != null) return faces[dir];
            return single != null && single.dir() == dir ? single : null;
        }

        VoxMap.Face onlyFace() { return single; }
        List<VoxMap.Free> free() { return free; }

        // Publish even an empty part. A thrown exception leaves the block available for retry.
        private synchronized <C> void bake(C context, BiFunction<C, Block<T>, T> factory) {
            if (baked) return;
            part = factory.apply(context, this);
            baked = true;
        }
    }
}
