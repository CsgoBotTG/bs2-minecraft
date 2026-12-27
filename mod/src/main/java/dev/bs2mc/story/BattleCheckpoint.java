package dev.bs2mc.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bs2mc.data.RObject;
import dev.bs2mc.entity.EnemyAfflictions;
import dev.bs2mc.entity.EnemyStatus;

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
                               List<Integer> dropForms, List<Magic> magic, List<Integer> revived, Round round) {
    public BattleCheckpoint(int arena, int map, int event, int source, int troop, List<Cursor> frames,
                            int adultDepth, int adultIndent, List<Integer> defeated, List<Integer> revealed,
                            List<Integer> dropForms) {
        this(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated, revealed, dropForms, List.of(), List.of(), Round.EMPTY);
    }

    /** Two copies of the same enemy can have different MP and poison timers. */
    public record Magic(int member, int form, int mp, EnemyAfflictions.Saved states, EnemyStatus status) {
        public Magic(int member, int form, int mp, EnemyAfflictions.Saved states) {
            this(member, form, mp, states, EnemyStatus.NONE);
        }

        // Old saves only identify the current form. Never apply their spells to another creature.
        boolean matches(int original) {
            return status.equals(EnemyStatus.NONE) ? original == form : status.matches(original);
        }

        static final Codec<Magic> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("member").forGetter(Magic::member),
                Codec.INT.fieldOf("form").forGetter(Magic::form),
                Codec.INT.fieldOf("mp").forGetter(Magic::mp),
                EnemyAfflictions.Saved.CODEC.optionalFieldOf("states", EnemyAfflictions.Saved.EMPTY).forGetter(Magic::states),
                EnemyStatus.CODEC.optionalFieldOf("status", EnemyStatus.NONE).forGetter(Magic::status)
        ).apply(i, Magic::new));
    }

    BattleCheckpoint withMagic(Magic updated) {
        if (defeated.contains(updated.member())) return this;
        var entries = new ArrayList<>(magic);
        entries.removeIf(entry -> entry.member() == updated.member());
        entries.add(updated);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated, revealed,
                dropForms, List.copyOf(entries), revived, round);
    }

    public record Cursor(int index, int layout, Map<Integer, Integer> branches, Map<Integer, Integer> jumps, int delay) {
        public Cursor(int index, int layout, Map<Integer, Integer> branches, Map<Integer, Integer> jumps) {
            this(index, layout, branches, jumps, 0);
        }

        private static final Codec<Map<Integer, Integer>> TABLE = Codec.unboundedMap(
                Codec.STRING.comapFlatMap(key -> {
                    try { return DataResult.success(Integer.parseInt(key)); }
                    catch (NumberFormatException e) { return DataResult.error(() -> "Bad command index " + key); }
                }, Object::toString), Codec.INT);
        static final Codec<Cursor> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("index").forGetter(Cursor::index),
                Codec.INT.fieldOf("layout").forGetter(Cursor::layout),
                TABLE.fieldOf("branches").forGetter(Cursor::branches),
                TABLE.fieldOf("jumps").forGetter(Cursor::jumps),
                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("delay", 0).forGetter(Cursor::delay)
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

    /** One stamp per page: once per fight, once per turn or once per second, according to span. */
    public record Round(int layout, int ticks, boolean turnEnd, List<Integer> stamps,
                        int page, List<Cursor> frames, int delay) {
        static final Round EMPTY = new Round(0, 0, false, List.of(), -1, List.of(), 0);
        static final Codec<Round> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("layout").forGetter(Round::layout),
                Codec.INT.fieldOf("ticks").forGetter(Round::ticks),
                Codec.BOOL.fieldOf("turn_end").forGetter(Round::turnEnd),
                Codec.INT.listOf().fieldOf("stamps").forGetter(Round::stamps),
                Codec.INT.fieldOf("page").forGetter(Round::page),
                Cursor.CODEC.listOf().fieldOf("frames").forGetter(Round::frames),
                Codec.INT.fieldOf("delay").forGetter(Round::delay)
        ).apply(i, Round::new));
    }

    /** If the troop script has changed, restart it with only legacy, same-form spell entries.
     * Otherwise writing a fresh cursor could make an obsolete transformation valid on the next load. */
    BattleCheckpoint restartPages() {
        var spells = magic.stream().map(m -> new Magic(m.member(), m.form(), m.mp(), m.states())).toList();
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated, revealed,
                dropForms, spells, revived, Round.EMPTY);
    }

    BattleCheckpoint withRound(Round next) {
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated, revealed,
                dropForms, magic, revived, next);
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
            Codec.INT.listOf().optionalFieldOf("revived", List.of()).forGetter(BattleCheckpoint::revived),
            Round.CODEC.optionalFieldOf("round", Round.EMPTY).forGetter(BattleCheckpoint::round)
    ).apply(i, BattleCheckpoint::new));

    // A member can change form (T174, 185 → 184). Two members can also die in the same form.
    BattleCheckpoint defeated(int member, int enemyId) {
        if (defeated.contains(member)) return this;
        var forms = new ArrayList<>(dropForms);
        forms.add(enemyId);
        var dead = new ArrayList<>(defeated);
        dead.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, List.copyOf(dead), revealed,
                List.copyOf(forms), magic.stream().filter(entry -> entry.member() != member).toList(), revived, round);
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
                List.copyOf(dead), revealed, List.copyOf(forms), magic, List.copyOf(paid), round);
    }

    BattleCheckpoint revealed(int member) {
        var appeared = new ArrayList<>(revealed);
        appeared.add(member);
        return new BattleCheckpoint(arena, map, event, source, troop, frames, adultDepth, adultIndent, defeated,
                List.copyOf(appeared), dropForms, magic, revived, round);
    }

    /** CE269 (CE296 on 408) owns the loss cleanup. A variable troop can change during cleanup, so only
     * accept it on pages with exactly one battle and a direct 603 branch calling it. */
    boolean chaosBattle() {
        if (map < 203 || map > 408 || event == 0) return false;
        int depth = -1, death = map == 408 ? 296 : 269;
        boolean loss = false, cleanup = false;
        for (var c : root()) {
            if (c.code() == 301) {
                boolean matches = c.i(0) == 1 || c.i(0) == 0 && c.i(1) == troop;
                if (depth >= 0 || !matches || !c.b(3)) return false;
                depth = c.indent();
            }
            if (c.indent() == depth) loss = c.code() == 603;
            if (loss && c.indent() == depth + 1 && c.code() == 117 && c.i(0) == death) cleanup = true;
        }
        return cleanup;
    }

    // The arena event ends with CE295. Its child frame, not the map, owns the 301.
    boolean chaosBoss() {
        if (map < 263 || map > 280 || event == 0 || frames.size() < 2) return false;
        var commands = root();
        int at = frames.getFirst().index() - 1;
        if (at < 0 || at != commands.size() - 2 || commands.getLast().code() != 0) return false;
        var call = commands.get(at);
        return call.code() == 117 && call.i(0) == 295 && call.indent() == 0;
    }

    /** After restoreStack validates the layouts, match only the current battle block.
     * CE295 shares a branch depth across 26 different troop selections. */
    boolean chaosBossOutcome() {
        if (!chaosBoss()) return false;
        var ce = StoryData.common(295);
        var frame = frames.get(1);
        if (ce == null || frame.index() <= 0 || frame.index() >= ce.list().size()) return false;
        for (int k = frame.index() - 1; k >= 0; k--) {
            var c = ce.list().get(k);
            if (c.code() == 604) return false;
            if (c.code() != 301) continue;
            int result = frame.branches().getOrDefault(c.indent(), -1);
            return c.i(0) == 0 && c.i(1) == troop && (result == 0 || result == 2 && c.b(3));
        }
        return false;
    }

    private int directBattle(List<StoryData.Cmd> commands) {
        if (frames.size() != 1) return -1;
        int at = frames.getFirst().index();
        if (at < 0 || at >= commands.size()) return -1;
        var fight = commands.get(at);
        return fight.code() == 301 && fight.i(0) == 0 && fight.i(1) == troop && fight.b(3) ? at : -1;
    }

    // CE52 shows the victory text before awarding a quest item. Some pages have
    // already hidden themselves, while 181/e11 hides only after the item and dialogue.
    boolean victoryContinuation() {
        if (event == 0 || frames.size() != 1) return false;
        var commands = root();
        int at = directBattle(commands);
        if (at < 0 || at + 1 >= commands.size() || commands.get(at + 1).code() != 601) return false;
        int depth = commands.get(at).indent();
        boolean victory = false;
        for (int k = at + 2; k + 1 < commands.size(); k++) {
            var call = commands.get(k);
            if (call.indent() <= depth) break;
            if (call.indent() != depth + 1) continue;
            // CE12 can precede the switch hiding the boss or clearing S7.
            // Pages with multiple battles need their own branch handling.
            if (victory && call.code() == 121)
                return commands.stream().filter(c -> c.code() == 301).count() == 1;
            if (call.code() != 117) continue;
            if (call.i(0) == 12) victory = true;
            if (call.i(0) != 52) continue;
            var item = commands.get(k + 1);
            return item.code() == 126 && item.i(1) == 0 && item.i(2) == 0 && item.i(3) == 1;
        }
        return npcDeparture(commands, at);
    }

    // A nightmare or NPC can still be approached while it fades. CE40 and the
    // inline 205 both yield after loot but before a shared or self switch commits.
    // Alternate choices may fight the same NPC. Validate the active branch at
    // the saved 301 and reject pages that can instead call a different troop.
    private static boolean npcDeparture(List<StoryData.Cmd> commands, int at) {
        int depth = commands.get(at).indent();
        boolean faded = false, hidden = false, loss = false, returnHome = false;
        for (int k = at + 2; k < commands.size(); k++) {
            var c = commands.get(k);
            if (c.indent() < depth) return false;
            if (c.indent() == depth) {
                if (c.code() == 604) return hidden && returnHome
                        && commands.stream().filter(step -> step.code() == 301)
                        .allMatch(step -> step.i(0) == 0 && step.i(1) == commands.get(at).i(1) && step.b(3));
                if (!hidden || (c.code() != 602 && c.code() != 603)) return false;
                loss = c.code() == 603;
                continue;
            }
            if (c.indent() != depth + 1) return false;
            switch (c.code()) {
                case 0, 101, 401, 122, 126, 127, 128, 132, 212, 250, 505 -> {}
                case 121, 123 -> {
                    if (!loss && faded && c.i(c.code() == 121 ? 2 : 1) == 0) hidden = true;
                }
                case 117 -> {
                    if (loss && (c.i(0) == PartyDeath.DEATH_EVENT || c.i(0) == 186)) returnHome = true;
                    else if (!loss && c.i(0) == 40) faded = true;
                    else if (c.i(0) != 51) return false;
                }
                case 205 -> {
                    if (loss || !fadeRoute(c)) return false;
                    faded = true;
                }
                case 355 -> {
                    if (!c.s(0).matches("\\$game_party\\.remove_spirit\\(\\d+\\)")) return false;
                }
                default -> { return false; }
            }
        }
        return false;
    }

    private static boolean fadeRoute(StoryData.Cmd cmd) {
        if (cmd.i(0) < 0 || cmd.params().size() < 2 || !(cmd.params().get(1) instanceof RObject route)
                || route.b("repeat") || !route.b("wait")) return false;
        boolean invisible = false;
        for (Object step : route.list("list")) {
            if (!(step instanceof RObject move)) return false;
            switch (move.i("code")) {
                case 0, 15, 37, 42 -> {}
                case 39 -> invisible = true;
                default -> { return false; }
            }
        }
        return invisible;
    }

    /** A direct 301 with a simple 603 → CE11 branch. A nested interpreter or menu needs other state. */
    boolean endsInDeathEvent() {
        var commands = root();
        int at = directBattle(commands);
        if (at < 0) return false;
        var fight = commands.get(at);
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
