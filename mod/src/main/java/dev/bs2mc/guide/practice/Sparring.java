package dev.bs2mc.guide.practice;

import dev.bs2mc.Bs2Mc;
import dev.bs2mc.combat.AttackCue;
import dev.bs2mc.combat.AttackZone;
import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.TelegraphData;
import dev.bs2mc.entity.Bs2Enemy;
import dev.bs2mc.guide.lessons.DoorCrossing;
import dev.bs2mc.item.KnightSwordItem;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.rpg.Skills;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.EntitySpawnReason;
import java.util.ArrayList;
import java.util.List;

public final class Sparring {
    private final List<Bs2Enemy> foes = new ArrayList<>();
    private final int lesson;
    private final boolean mannequin;
    private final double exit;
    private final DoorCrossing passage = new DoorCrossing();
    private boolean waitingForSword;
    private int age;
    private int mp;
    private float hp;
    private boolean dodged;
    private boolean chased;
    private AttackZone zone;
    private String reason;

    public Sparring(ServerPlayer p, int lesson, double exit, int practice) {
        mannequin = lesson == 19 && practice == 0;
        this.exit = exit;
        this.lesson = lesson;
        mp = Hero.mp(p);
        if (lesson >= 7) waitingForSword = !selectSword(p);
        spawn(p,false);
        if (lesson == 13 || lesson == 19 && practice == 2) spawn(p,true);
    }

    // Hero.tick supplies the physical guard item. Equipping a hero weapon does not select
    // its vanilla slot, so the previously selected flask can leave the main hand empty.
    private static boolean selectSword(ServerPlayer p) {
        var inventory = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (!(inventory.getItem(i).getItem() instanceof KnightSwordItem)) continue;
            if (i != inventory.getSelectedSlot()) {
                inventory.setSelectedSlot(i);
                p.connection.send(new ClientboundSetHeldSlotPacket(i));
            }
            return true;
        }
        return false;
    }

    static int opponent(int lesson) {
        // E13 rejects states 7 and 8. E14 can be interrupted during either guard or a swing.
        return lesson == 11 ? 14 : 13;
    }

    // Every sparring start faces west. North is the pupil's right, but
    // directly north lies the key bench. Keep both foes three blocks away.
    static Vec3 offset(boolean flank) {
        return flank ? new Vec3(-2.4,0,-1.8) : new Vec3(-3,0,0);
    }

    private void spawn(ServerPlayer p, boolean flank) {
        var level = (ServerLevel) p.level();
        var enemy = Bs2Mc.ENEMY.get().create(level, EntitySpawnReason.EVENT);
        if (enemy == null) return;
        boolean dummy = lesson < 11 || lesson == 18 || mannequin;
        Vec3 delta = offset(flank);
        float facing = (float) Math.toDegrees(Math.atan2(delta.x, -delta.z));
        enemy.snapTo(p.position().add(delta),lesson == 12 ? 90 : facing,0);
        enemy.setEnemy(opponent(lesson),true);
        // A lethal interrupt normally clears STAGGER on death before the next player tick.
        if (lesson == 11) enemy.eventState(10,true);
        enemy.onStoryDeath(() -> {},true); // never save or grant souls, EXP or drops
        // A normal patrol acquires a visible player even behind it on the first tick.
        // Hold this opening pose briefly, then let the existing patrol AI take over.
        enemy.setNoAi(dummy || lesson == 12);
        enemy.setInvulnerable(lesson == 2 || lesson == 9 || lesson == 10 || lesson == 18);
        if (lesson == 12 || lesson == 14) enemy.setPatrol(true);
        if (lesson != 12 && (!dummy || lesson == 2)) enemy.setTarget(p);
        if (level.addFreshEntity(enemy)) {
            foes.add(enemy);
            hp = enemy.getHealth();
        }
    }

    public void clear() {
        foes.forEach(Bs2Enemy::discard);
        foes.clear();
    }

    public String reason() { return reason; }

    public boolean tick(ServerPlayer p) {
        if (foes.isEmpty()) {
            reason = "retry";
            return false;
        }
        if (waitingForSword && selectSword(p)) waitingForSword = false;
        var foe = foes.getFirst();
        var level = (ServerLevel) p.level();
        age++;
        boolean hit = foe.getHealth() < hp;
        int before = mp;
        hp = foe.getHealth();
        if (lesson == 6 || lesson == 7 || lesson == 12) mp = Hero.mp(p);
        int cost = before - mp;
        // In the group exercise the first kill is progress. The other foe can still be defeated.
        if (!foe.isAlive() && (lesson != 13 || foes.size() != 2)) reason = "retry";
        return switch (lesson) {
            case 2 -> p.isSprinting() && PlayerCombat.stamina(p) < 1 && foe.getTarget() == p;
            case 6,7 -> {
                var skill = Skills.raw(lesson == 6 ? 132 : 117);
                boolean spent = skill != null && cost > 0 && cost == skill.i("mp_cost")
                        && (lesson != 7 || Skills.cooling(p,117) > 0);
                if (hit && !spent && foe.isAlive()) reason = "plain";
                if (hit && spent) level.sendParticles(ParticleTypes.FLAME,foe.getX(),foe.getY()+1,
                        foe.getZ(),15,.3,.5,.3,.03);
                yield hit && spent;
            }
            case 8 -> hit;
            case 9,10,18 -> practiceBlow(p,level,foe);
            case 11 -> {
                if (foe.isAlive()) reason = foe.breakOpen() ? "break" : null;
                yield foe.phase() == Bs2Enemy.Phase.STAGGER;
            }
            case 12 -> {
                if (age == 100 || hit) foe.setNoAi(false);
                if (foe.getTarget() != null && !hit) {
                    chased = true;
                    reason = "seen";
                }
                yield hit && !chased && cost == 0 && p.getX() > foe.getX();
            }
            case 13 -> foes.size() == 2 && foes.stream().noneMatch(Bs2Enemy::isAlive);
            case 14 -> {
                chased |= foe.getTarget() == p;
                yield chased && foe.isAlive() && passage.crossed(p.getX() - exit,p.getZ() - .5);
            }
            default -> false;
        };
    }

    /** The same hit resolver as a live swing. Zero base damage lets the pupil retry indefinitely. */
    private boolean practiceBlow(ServerPlayer p, ServerLevel level, Bs2Enemy source) {
        int t = age % 80;
        long now = level.getGameTime();
        if (t == 20) {
            dodged = false;
            reason = null;
            zone = AttackZone.circle(p.getX(),p.getZ(),1.6);
            AttackCue.start(level,source,TelegraphData.of(zone,p.getY(),lesson != 18,false,now,now+40));
        }
        if (t < 20 || t > 60) return false;
        dodged |= PlayerCombat.invincible(p,now);
        if (t % 4 == 0) {
            for (int i = 0; i < 20; i++) {
                double angle = Math.PI * i / 10;
                level.sendParticles(lesson == 18 ? ParticleTypes.WITCH : ParticleTypes.FLAME,
                        zone.x()+zone.radius()*Math.cos(angle),p.getY()+.1,
                        zone.z()+zone.radius()*Math.sin(angle),1,0,0,0,0);
            }
        }
        if (t == 54) reason = lesson == 9 ? "guard" : "now";
        if (t != 60 || PlayerCombat.loading(p)) return false;
        if (!PlayerCombat.inZone(zone,p)) {
            reason = "outside";
            return lesson == 18 || lesson == 10 && dodged;
        }
        var result = PlayerCombat.takeBlow(level,p,source,0,lesson != 18,false);
        reason = lesson == 9 ? PlayerCombat.stamina(p) <= PlayerCombat.EMPTY_STAMINA
                ? "empty" : "face" : dodged ? "early" : "late";
        return switch (lesson) {
            case 9 -> result == PlayerCombat.Outcome.PERFECT || result == PlayerCombat.Outcome.GUARDED;
            case 10 -> result == PlayerCombat.Outcome.EVADED;
            default -> result == PlayerCombat.Outcome.PERFECT || result == PlayerCombat.Outcome.EVADED;
        };
    }
}
