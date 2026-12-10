package dev.bs2mc.story;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.map.MapLayout;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A battle an event started (Battle Processing, 301), fought in the world as the VR mod fights it: the troop's members
 * come out as enemies - at the event, when it stands near the player and shows someone, otherwise a few steps ahead
 * of the player - side by side across the player's view, in the troop's order from left to right. Hidden members
 * (that come out later in the game's battle events) stay out for now. It is won when they are all down, lost when
 * the whole party is, escaped (where allowed) when the party is far from where it began.
 */
final class StoryBattle implements Interpreter.Battle {
    /** Blocks from the place of the battle the party must be, all of it, to have escaped. */
    static final double ESCAPE = 28.0;

    private final ServerLevel level;
    private final List<Bs2Enemy> enemies = new ArrayList<>();
    private final Vec3 anchor;
    private final boolean canEscape, canLose;
    /** Grows with every wipe of the party (PartyDeath): a battle begun before one is lost. */
    private static int wipes;
    private final int wipesAtStart = wipes;

    /** A battle that may be lost took the last wipe (its event goes on with its lose branch: nobody is sent away). */
    private static boolean lostOnPurpose;

    static boolean takeLostOnPurpose() {
        boolean was = lostOnPurpose;
        lostOnPurpose = false;
        return was;
    }

    static void wiped() {
        lostOnPurpose = false;
        wipes++;
    }
    private int result = -1;

    private StoryBattle(ServerLevel level, Vec3 anchor, boolean canEscape, boolean canLose) {
        this.level = level;
        this.anchor = anchor;
        this.canEscape = canEscape;
        this.canLose = canLose;
    }

    /** Puts troop {@code troop} into the world before {@code who}; null when there is no such troop. */
    static StoryBattle start(ServerPlayer who, MapLayout m, StoryData.Troop troop, StoryData.Event event,
                             boolean canEscape, boolean canLose, boolean boss) {
        if (troop == null || who == null) return null;
        ServerLevel level = (ServerLevel) who.level();
        Vec3 eye = who.position().add(0, 1.0, 0);
        Vec3 ahead = Vec3.directionFromRotation(0, who.getYRot());
        Vec3 anchor;
        StoryData.Page shown = event == null ? null : StoryState.get(level.getServer()).page(m.mapId(), event);
        int[] cell = event == null ? null : EventMotion.cell(m.mapId(), event.id());     // (where it walked to)
        int ex = event == null ? 0 : cell != null ? cell[0] : event.x(), ey = event == null ? 0 : cell != null ? cell[1] : event.y();
        if (event != null && shown != null && !shown.characterName().isEmpty()
                && Math.hypot(ex - m.cellX(who.getBlockX()), ey - m.cellY(who.getBlockZ())) < 9) {
            int top = m.top(Math.clamp(ex, 0, m.width() - 1), Math.clamp(ey, 0, m.height() - 1));
            anchor = new Vec3(m.ox() + ex * MapLayout.BLOCKS + 1.0, top == MapLayout.NO_TOP ? who.getY() : top + 1.0,
                    m.oz() + ey * MapLayout.BLOCKS + 1.0);
        } else {
            // 3.2 tiles ahead, no farther than the player can see that way (a fight begun facing a wall is laid before it)
            double d = 6.4;
            while (d > 1.2) {
                Vec3 to = eye.add(ahead.scale(d));
                if (level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS) break;
                d -= 0.4;
            }
            anchor = who.position().add(ahead.scale(d));
        }
        StoryBattle b = new StoryBattle(level, anchor, canEscape, canLose);
        List<StoryData.Member> members = troop.members().stream().filter(x -> !x.hidden())
                .sorted(Comparator.comparingInt(StoryData.Member::x)).toList();
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);       // to the player's right... as seen by them: left to right
        for (int k = 0; k < members.size(); k++) {
            Bs2Enemy e = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.EVENT);
            if (e == null) continue;
            double lateral = (k - (members.size() - 1) / 2.0) * 2.2;
            Vec3 at = anchor.add(side.scale(-lateral));
            // (its place beside the anchor is past a wall: the anchor)
            if (level.clip(new ClipContext(anchor.add(0, 1, 0), at.add(0, 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)).getType() != HitResult.Type.MISS)
                at = anchor;
            float yaw = who.getYRot() + 180.0F;
            e.snapTo(at.x, at.y, at.z, yaw, 0.0F);
            e.setEnemy(members.get(k).enemyId(), true);
            e.setBoss(boss || troop.ownMusic());
            e.setPersistenceRequired();
            level.addFreshEntity(e);
            b.enemies.add(e);
        }
        return b;
    }

    @Override
    public int result() {
        if (result >= 0) return result;
        if (enemies.stream().allMatch(e -> e.isRemoved() || !e.isAlive())) return result = 0;
        List<ServerPlayer> party = level.players().stream().filter(p -> !p.isSpectator()).toList();
        if (wipes != wipesAtStart || (!party.isEmpty() && party.stream().allMatch(p -> p.isDeadOrDying()))) {
            end();
            if (canLose) lostOnPurpose = true;
            return result = canLose ? 2 : 3;
        }
        if (canEscape && !party.isEmpty() && party.stream().allMatch(p -> p.position().distanceTo(anchor) > ESCAPE)) {
            end();
            return result = 1;
        }
        return -1;
    }

    /** The enemies still standing leave (lost or escaped: the event's branch says what happens next). */
    private void end() {
        for (Bs2Enemy e : enemies) if (!e.isRemoved()) e.discard();
    }
}
