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
                               int adultDepth, int adultIndent, List<Integer> defeated, List<Integer> revealed,
                               List<Integer> dropForms) {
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
            Codec.INT.listOf().fieldOf("revealed").forGetter(BattleCheckpoint::revealed),
            Codec.INT.listOf().optionalFieldOf("drop_forms", List.of()).forGetter(BattleCheckpoint::dropForms)
    ).apply(i, BattleCheckpoint::new));

    // A member can change form (T174, 185 → 184). Two members can also die in the same form.
    BattleCheckpoint defeated(int member, int enemyId) {
        if (defeated.contains(member)) return this;
        var forms = new ArrayList<>(dropForms);
        forms.add(enemyId);
        var dead = new ArrayList<>(defeated);
        dead.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, List.copyOf(dead), revealed,
                List.copyOf(forms));
    }

    BattleCheckpoint revealed(int member) {
        var appeared = new ArrayList<>(revealed);
        appeared.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated,
                List.copyOf(appeared), dropForms);
    }

    /** A direct 301 with a simple 603 → CE11 branch. A nested interpreter or menu needs other state. */
    boolean endsInDeathEvent() {
        if (frames.size() != 1) return false;
        var commands = root();
        int at = frames.getFirst().index();
        if (at < 0 || at >= commands.size()) return false;
        var fight = commands.get(at);
        if (fight.code() != 301 || fight.i(0) != 0 || fight.i(1) != troop || !fight.b(3)) return false;
        for (int k = at + 1; k + 3 < commands.size(); k++) {
            var branch = commands.get(k);
            if (branch.indent() != fight.indent()) continue;
            if (branch.code() == 604) return false;
            if (branch.code() != 603) continue;
            var call = commands.get(k + 1);
            return call.code() == 117 && call.i(0) == PartyDeath.DEATH_EVENT
                    && commands.get(k + 2).code() == 0 && commands.get(k + 3).code() == 604;
        }
        return false;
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
