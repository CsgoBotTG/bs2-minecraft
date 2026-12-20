package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.entity.EnemyAfflictions;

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
                               List<Integer> dropForms, List<Magic> magic, List<Integer> revived) {
    public BattleCheckpoint(int arena, int map, int event, int source, int troop, List<Cursor> frames,
                            int adultDepth, int adultIndent, List<Integer> defeated, List<Integer> revealed,
                            List<Integer> dropForms) {
        this(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated, revealed, dropForms, List.of(), List.of());
    }

    /** Two copies of the same enemy can have different MP and poison timers. */
    public record Magic(int member, int form, int mp, EnemyAfflictions.Saved states) {
        static final Codec<Magic> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("member").forGetter(Magic::member),
                Codec.INT.fieldOf("form").forGetter(Magic::form),
                Codec.INT.fieldOf("mp").forGetter(Magic::mp),
                EnemyAfflictions.Saved.CODEC.optionalFieldOf("states", EnemyAfflictions.Saved.EMPTY).forGetter(Magic::states)
        ).apply(i, Magic::new));
    }

    BattleCheckpoint withMagic(Magic updated) {
        if (defeated.contains(updated.member())) return this;
        var entries = new ArrayList<>(magic);
        entries.removeIf(entry -> entry.member() == updated.member());
        entries.add(updated);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated, revealed,
                dropForms, List.copyOf(entries), revived);
    }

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
            Codec.INT.listOf().optionalFieldOf("drop_forms", List.of()).forGetter(BattleCheckpoint::dropForms),
            Magic.CODEC.listOf().optionalFieldOf("magic", List.of()).forGetter(BattleCheckpoint::magic),
            Codec.INT.listOf().optionalFieldOf("revived", List.of()).forGetter(BattleCheckpoint::revived)
    ).apply(i, BattleCheckpoint::new));

    // A member can change form (T174, 185 → 184). Two members can also die in the same form.
    BattleCheckpoint defeated(int member, int enemyId) {
        if (defeated.contains(member)) return this;
        var forms = new ArrayList<>(dropForms);
        forms.add(enemyId);
        var dead = new ArrayList<>(defeated);
        dead.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, List.copyOf(dead), revealed,
                List.copyOf(forms), magic.stream().filter(entry -> entry.member() != member).toList(), revived);
    }

    // Old checkpoints may have a prefix of defeated slots recorded before drop_forms existed.
    private int dropIndex(int member) {
        return defeated.indexOf(member) - (defeated.size() - dropForms.size());
    }

    int fallenForm(int member, int fallback) {
        int index = dropIndex(member);
        return index < 0 ? fallback : dropForms.get(index);
    }

    /** 334 removes the pending item roll. Souls and EXP were already awarded at the first death. */
    BattleCheckpoint revive(int member) {
        if (!defeated.contains(member)) return this;
        var dead = new ArrayList<>(defeated);
        dead.remove(Integer.valueOf(member));
        var forms = new ArrayList<>(dropForms);
        int index = dropIndex(member);
        if (index >= 0) forms.remove(index);
        var paid = new ArrayList<>(revived);
        if (!paid.contains(member)) paid.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent,
                List.copyOf(dead), revealed, List.copyOf(forms), magic, List.copyOf(paid));
    }

    BattleCheckpoint revealed(int member) {
        var appeared = new ArrayList<>(revealed);
        appeared.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated,
                List.copyOf(appeared), dropForms, magic, revived);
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
