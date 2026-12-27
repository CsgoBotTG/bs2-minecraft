package dev.bs2mc.guide.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.Bs2Mc;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One immutable mode per save. Stable plot numbers survive disconnects and a reversed login order. */
final class GuideSave extends SavedData {
    static final Codec<GuideSave> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("training").forGetter((GuideSave s) -> s.training),
            Codec.STRING.listOf().fieldOf("plots").forGetter((GuideSave s) -> List.copyOf(s.plots))
    ).apply(i, GuideSave::new));
    static final SavedDataType<GuideSave> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Bs2Mc.MODID, "guide"), () -> new GuideSave(false, List.of()), CODEC);

    final boolean training;
    private final List<String> plots;

    GuideSave(boolean training, List<String> plots) {
        this.training = training;
        this.plots = new ArrayList<>(plots);
    }

    int plot(UUID player) {
        if (!training) throw new IllegalStateException("No training yard in a campaign");
        String key = player.toString();
        int index = plots.indexOf(key);
        if (index >= 0) return index;
        plots.add(key);
        setDirty();
        return plots.size() - 1;
    }
}
