package dev.bs2mc.guide.yard;

import dev.bs2mc.combat.PlayerCombat;
import dev.bs2mc.combat.PlayerStates;
import dev.bs2mc.guide.lessons.KeyLesson;
import dev.bs2mc.map.MapWorld;
import dev.bs2mc.rpg.Hero;
import dev.bs2mc.rpg.Menus;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;

/** Server-thread only. Entry is gated by world mode in the login and input handlers. */
public final class GuideYard {
    private GuideYard() {}
    private static final String MARKS = "bs2_guide_marks";
    private static final Map<ServerPlayer, Visit> visits = new HashMap<>();

    // Stop at the near face. The wool, doors and bench can be solid targets themselves.
    static boolean visible(BlockGetter level, Vec3 eye, Vec3 look, AABB box) {
        if (box.contains(eye)) return true;
        var end = box.clip(eye,eye.add(look.scale(5)));
        return end.isPresent() && level.clip(new ClipContext(eye,end.get(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }

    private static final class Visit {
        final Court court;
        final ArmorStand keeper;
        int id;
        int step;
        int quiet;
        boolean done;
        KeyLesson door;
        ItemEntity key;
        Exercises exercise;

        Visit(Court court) {
            this.court = court;
            keeper = court.keeper();
        }

        void clear() {
            if (key != null) key.discard();
            key = null;
            if (exercise != null) exercise.clear();
            exercise = null;
            step = quiet = 0;
            done = false;
        }

        boolean aims(ServerPlayer p, int x, int y, int z, double height) {
            var corner = court.at(x,y,z);
            var box = new AABB(corner.getX(), corner.getY(), corner.getZ(),
                    corner.getX()+1,corner.getY()+height,corner.getZ()+1).inflate(0.08);
            return visible(court.level(),p.getEyePosition(),p.getLookAngle(),box);
        }

        void say(ServerPlayer p, String message, String key) {
            if (!message.equals("locked") && !message.equals("wrong")
                    && !dev.bs2mc.guide.world.GuideWorld.hints(p)) return;
            p.sendSystemMessage(Component.translatable("guide.bs2mc.yard." + message, Component.keybind(key)), true);
        }

        void finish(ServerPlayer p) {
            done = true;
            if (exercise != null) exercise.clear();
            mark(p,id);
            p.sendSystemMessage(Component.translatable("guide.bs2mc.yard.done",
                    Component.translatable("guide.bs2mc.lesson." + id)), true);
        }
    }

    static void mark(Player pupil, int id) {
        pupil.getPersistentData().putInt(MARKS, marks(pupil) | (1 << id));
    }

    public static int marks(Player p) { return p.getPersistentData().getIntOr(MARKS,0); }
    public static int current(ServerPlayer p) { return visits.containsKey(p) ? visits.get(p).id : 0; }

    public static void join(ServerPlayer p, int plot) {
        leave(p);
        var world = p.level().getServer().getLevel(MapWorld.WONDERLAND);
        if (world == null) return;
        var court = new Court(world, Math.multiplyExact(plot,128));
        court.build();
        visits.put(p,new Visit(court));
        select(p,0);
    }

    public static void leave(ServerPlayer p) {
        var visit = visits.remove(p);
        if (visit != null) {
            visit.clear();
            visit.keeper.discard();
            Menus.leave(p);
        }
    }

    static void restore(ServerPlayer p) {
        PlayerStates.clear(p);
        PlayerCombat.refill(p);
        Hero.refill(p);
        p.setHealth(p.getMaxHealth());
        p.clearFire();
    }

    public static void home(ServerPlayer p) { select(p,0); }
    public static void retry(ServerPlayer p) { select(p,current(p)); }

    public static void select(ServerPlayer p, int id) {
        var v = visits.get(p);
        if (v == null || id < 0 || id > 19) return;
        v.clear();
        Menus.leave(p);
        v.id = id;
        Court c = v.court;
        c.move(p,0,0,180);
        restore(p);
        if (id == 14) c.escapeExit();
        else c.door(id != 0,id != 0);
        if (id == 0) {
            v.door = new KeyLesson();
            v.key = c.key();
        } else if (id == 1) c.move(p,0,5,0);
        else if (id == 17) {
            c.move(p,2,-2,0);
            Hero.spendFlask(p);
        } else v.exercise = new Exercises(p,c,id);
    }

    public static boolean examine(ServerPlayer p) {
        var v = visits.get(p);
        if (v == null || v.done) return false;
        Court c = v.court;
        if (v.exercise != null) return v.exercise.examine(p);
        if (v.id == 0) {
            if (v.aims(p,-1,0,-3,1.65) && v.door.pickUp()) {
                v.key.discard();
                c.door(true,false);
                c.level().playSound(null,c.at(-1,1,-3),SoundEvents.EXPERIENCE_ORB_PICKUP,SoundSource.PLAYERS,1,1);
            } else if (v.aims(p,0,0,-4,2.6)) {
                if (v.door.unlock()) {
                    c.door(true,true);
                    c.level().playSound(null,c.at(0,0,-4),SoundEvents.IRON_DOOR_OPEN,SoundSource.BLOCKS,1,1);
                } else if (v.door.stage() == KeyLesson.Stage.BENCH) {
                    v.say(p,"locked","key.bs2mc.talk");
                    v.quiet = 35;
                }
            } else return false;
        } else if (v.id == 1) {
            if (v.aims(p,0,0,8,2)) v.step = 1;
            else if (v.step == 1 && v.aims(p,-1,0,8,1)) {
                v.say(p,"wrong","key.bs2mc.talk");
                v.quiet = 35;
            } else if (v.step == 1 && v.aims(p,1,0,8,1)) v.finish(p);
            else return false;
        } else if (v.id == 17) {
            if (v.step == 0 && v.aims(p,2,0,1,1)) {
                restore(p);
                c.move(p,-2,-5,180);
                v.step = 1;
            } else if (v.step == 1 && v.aims(p,-2,0,-8,1)) {
                c.move(p,0,0,180);
                restore(p);
                v.finish(p);
            } else return false;
        } else return false;
        return true;
    }

    public static void tick(ServerPlayer p) {
        var v = visits.get(p);
        if (v == null || !p.isAlive()) return;
        MapWorld.adventureFood(p,true);
        var c = v.court;
        double dx = p.getX() - c.x() - .5, dz = p.getZ() - .5;
        if (p.level()!=c.level() || !c.contains(p.getX(),p.getY(),p.getZ())) {
            retry(p);
            return;
        }
        if (v.done) return;
        if (v.exercise != null) {
            if (v.exercise.tick(p)) v.finish(p);
            return;
        }
        if (v.id == 0 && v.door.throughDoor(dx,dz)) {
            c.move(p,0,3,180);
            v.finish(p);
            return;
        }
        if (v.quiet > 0) { v.quiet--; return; }
        if (p.tickCount % 10 != 0) return;
        if (v.id == 0) {
            String hint = switch (v.door.stage()) {
                case BENCH -> v.aims(p,-1,0,-3,1.65) ? "pick" : "bench";
                case CARRIED -> "unlock";
                case OPEN, RETURNED -> "open";
            };
            v.say(p,hint,"key.bs2mc.talk");
        } else if (v.id == 1) v.say(p,v.step == 0 ? "talk" : "answer","key.bs2mc.talk");
        else if (v.id == 17) v.say(p,v.step == 0 ? "rest" : "back","key.bs2mc.talk");
    }
}
