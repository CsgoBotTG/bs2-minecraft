package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A restart point, not a second copy of the game's scripts. The bottom frame belongs to page "source"
 * of the map event (or common event "source" when event is zero). Callers wait just past command 117.
 * In "battle" the top frame waits on 301. In "after_battle" the caller has selected a result, possibly in CE11.
 * The arena can differ from the map where the event began.
 */
public record BattleCheckpoint(int arena, int map, int event, int source, int troop, List<Cursor> frames,
                               int adultDepth, int adultIndent, List<Integer> defeated, List<Integer> revealed) {
    public record Cursor(int index, int layout, Map<Integer, Integer> branches, Map<Integer, Integer> jumps) {
        private static final Codec<Map<Integer, Integer>> TABLE = Codec.unboundedMap(
                Codec.STRING.comapFlatMap(key -> {
                    try { return DataResult.success(Integer.parseInt(key)); }
                    catch (NumberFormatException e) { return DataResult.error(() -> "Bad command index " + key); }
                }, Object::toString), Codec.INT);
        static final Codec<Cursor> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("index").forGetter(Cursor::index),
                Codec.INT.fieldOf("layout").forGetter(Cursor::layout),
                TABLE.fieldOf("branches").forGetter(Cursor::branches),
                TABLE.fieldOf("jumps").forGetter(Cursor::jumps)
        ).apply(i, Cursor::new));

        // Only the script structure matters here. Translated text may change independently of command positions.
        static int layout(List<StoryData.Cmd> commands) {
            int hash = 1;
            for (var c : commands) {
                hash = 31 * hash + c.code();
                hash = 31 * hash + c.indent();
                if (c.code() == 117 || c.code() == 301) hash = 31 * hash + c.params().hashCode();
            }
            return hash;
        }
    }

    static final Codec<BattleCheckpoint> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("arena").forGetter(BattleCheckpoint::arena),
            Codec.INT.fieldOf("map").forGetter(BattleCheckpoint::map),
            Codec.INT.fieldOf("event").forGetter(BattleCheckpoint::event),
            Codec.INT.fieldOf("source").forGetter(BattleCheckpoint::source),
            Codec.INT.fieldOf("troop").forGetter(BattleCheckpoint::troop),
            Cursor.CODEC.listOf().fieldOf("frames").forGetter(BattleCheckpoint::frames),
            Codec.INT.fieldOf("adult_depth").forGetter(BattleCheckpoint::adultDepth),
            Codec.INT.fieldOf("adult_indent").forGetter(BattleCheckpoint::adultIndent),
            Codec.INT.listOf().fieldOf("defeated").forGetter(BattleCheckpoint::defeated),
            Codec.INT.listOf().fieldOf("revealed").forGetter(BattleCheckpoint::revealed)
    ).apply(i, BattleCheckpoint::new));

    BattleCheckpoint defeated(int member) {
        var dead = new ArrayList<>(defeated);
        dead.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, List.copyOf(dead), revealed);
    }

    BattleCheckpoint revealed(int member) {
        var appeared = new ArrayList<>(revealed);
        appeared.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated, List.copyOf(appeared));
    }

    List<StoryData.Cmd> root() {
        if (event == 0) {
            StoryData.Common ce = StoryData.common(source);
            return ce == null ? List.of() : ce.list();
        }
        StoryData.Event e = StoryData.event(map, event);
        return e == null || source < 0 || source >= e.pages().size() ? List.of() : e.pages().get(source).list();
    }
}
