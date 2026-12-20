package dev.bs2mc.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One of the game's events standing on a map (a person, a monster, a door, a chest...) as the page that is on now
 * shows it: its character sheet (Graphics/Characters), which of its characters, the way it faces, its pattern. The
 * server sets them ({@link dev.bs2mc.story.MapEvents}); each client draws the picture from its own copy of the game.
 * How it is drawn: {@link #BILLBOARD} turned to the camera (and showing the side the camera sees, as the VR mod's
 * people do), {@link #PLANE} upright, the way its yaw says (a door in its doorway, a thing on a wall), {@link #LYING}
 * flat on the floor. One in the way ("same as characters", not "through") cannot be walked through: a closed door
 * shuts its way. Not saved with the world: the server puts the events of the party's map back when they are gone.
 */
public class MapEventEntity extends Entity {
    public static final int BILLBOARD = 0, PLANE = 1, LYING = 2;

    private static final EntityDataAccessor<String> SHEET = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> INDEX = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DIR = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PATTERN = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> BALLOON = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.INT);
    /** Low byte: priority and pose flags. Next byte: fade amount (zero is the default, fully opaque). */
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SOLID = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.BOOLEAN);

    // A march sprite can represent several enemies. Never derive first-strike permission from its art.
    private static final EntityDataAccessor<Integer> ART = SynchedEntityData.defineId(MapEventEntity.class, EntityDataSerializers.INT);
    private static final int PATROL = 128;
    public int mapId, eventId;

    public MapEventEntity(EntityType<? extends MapEventEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(SHEET, "").define(INDEX, 0).define(DIR, 2).define(PATTERN, 1).define(MODE, BILLBOARD).define(SCALE, 1.0F).define(SOLID, false).define(BALLOON, 0).define(LOOK, 1).define(ART, 0);
    }

    /** What it shows (the page that is on; an empty sheet: nothing - no page is on, or it shows no picture). */
    public void show(String sheet, int index, int dir, int pattern, boolean solid) {
        if (!sheet.equals(entityData.get(SHEET))) entityData.set(SHEET, sheet);
        if (index != entityData.get(INDEX)) entityData.set(INDEX, index);
        if (dir != entityData.get(DIR)) entityData.set(DIR, dir);
        if (pattern != entityData.get(PATTERN)) entityData.set(PATTERN, pattern);
        boolean s = solid && !sheet.isEmpty();
        if (s != entityData.get(SOLID)) entityData.set(SOLID, s);
    }

    /** (server) The page's priority (0-2), whether it is "through", whether it moves about (wanders, is led by a route). */
    public void look(int priority, boolean through, boolean moving) {
        look(priority, through, moving, false);
    }

    /** ... and {@code posed}: a figure set in one pose (direction fixed, never moving: a corpse, someone slumped). */
    public void look(int priority, boolean through, boolean moving, boolean posed) {
        look(priority, through, moving, posed, false, false);
    }

    public int priority() { return entityData.get(LOOK) & 3; }
    public boolean through() { return (entityData.get(LOOK) & 4) != 0; }
    public boolean moving() { return (entityData.get(LOOK) & 8) != 0; }
    public boolean posed() { return (entityData.get(LOOK) & 16) != 0; }
    /** A dead body (the event is named so, or its sheet is one): drawn lying back on the floor, never standing in the air. */
    public boolean corpse() { return (entityData.get(LOOK) & 32) != 0; }

    /** Something to read lying on the floor (an action page that shows text): it glows. */
    public boolean note() { return (entityData.get(LOOK) & 64) != 0; }

    /** (server) ... and {@code corpse}, {@code note}. */
    public void look(int priority, boolean through, boolean moving, boolean posed, boolean corpse, boolean note) {
        int flags = (priority & 3) | (through ? 4 : 0) | (moving ? 8 : 0) | (posed ? 16 : 0) | (corpse ? 32 : 0) | (note ? 64 : 0);
        entityData.set(LOOK, (entityData.get(LOOK) & ~127) | flags);
    }

    public int opacity() { return 255 - ((entityData.get(LOOK) >>> 8) & 255); }

    public void opacity(int value) {
        if (value != opacity()) entityData.set(LOOK, (entityData.get(LOOK) & 255) | ((255 - value) << 8));
    }

    /** (server) Balloon icon {@code id} over it (Graphics/System/Balloon.png, row id-1) for its animation's time. */
    public void balloon(int id) {
        entityData.set(BALLOON, id);
        balloonTicks = 26;
    }

    private int balloonTicks;
    /** (client) The tick its balloon came, for the animation. */
    public int balloonStart;

    public int balloonId() { return entityData.get(BALLOON); }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && balloonTicks > 0 && --balloonTicks == 0) entityData.set(BALLOON, 0);
        // a message left on the floor (blood writing): faint red sparks rising off it, so it is seen from afar
        if (level().isClientSide() && note() && !sheet().isEmpty() && tickCount % 6 == 0) {
            var r = getRandom();
            level().addParticle(new net.minecraft.core.particles.DustParticleOptions(0xD01818, 0.9F),
                    getX() + (r.nextDouble() - 0.5) * 1.4, getY() + 0.1, getZ() + (r.nextDouble() - 0.5) * 1.4, 0.0, 0.04, 0.0);
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BALLOON.equals(key)) balloonStart = tickCount;
        if (MODE.equals(key) || ART.equals(key) || LOOK.equals(key) || SCALE.equals(key) || SOLID.equals(key) || SHEET.equals(key) || INDEX.equals(key)
                || DIR.equals(key) && sheet().equals("fountain2")
                || mode() == LYING && (DIR.equals(key) || PATTERN.equals(key))) refreshDimensions();
    }

    public BodyFootprint footprint() {
        return mode() == LYING && solid() ? BodyFootprint.frame(sheet(), index(), dir(), pattern()) : null;
    }

    @Override
    protected AABB makeBoundingBox(Vec3 position) {
        var body = footprint();
        if (body != null) return body.bounds(position, scale(), getYRot());
        AABB box = super.makeBoundingBox(position);
        // Approaching from a two-block stair still gives another 2.1 blocks of step assist.
        // Match blocked tiles without raising the examine or patrol hitboxes.
        if (mode() == BILLBOARD && solid() && !corpse() && !sheet().startsWith("!") && !isPickable()
                && fountain() == FountainKind.NONE)
            return box.setMaxY(Math.max(box.maxY, position.y + dev.bs2mc.map.MapBuilder.SHUT));
        return box;
    }

    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        if (fountain() == FountainKind.PARK)
            return net.minecraft.world.entity.EntityDimensions.fixed(FountainKind.PARK_DIAMETER, FountainKind.PARK_HEIGHT);
        var body = footprint();
        if (body != null) return net.minecraft.world.entity.EntityDimensions.fixed(body.span(scale()), BodyFootprint.HEIGHT);
        if (mode() == PLANE && SpriteScale.shortDoor(sheet()))
            return net.minecraft.world.entity.EntityDimensions.fixed(1.8F, SpriteScale.DOOR_HEIGHT);
        DoorFrame door = doorFrame();
        if (door != null) return net.minecraft.world.entity.EntityDimensions.fixed(door.width(scale()), door.height(scale()));
        if (mode() == BILLBOARD && (solid() || isPickable())) {
            float natural = SpriteScale.height(sheet(), index());
            if (patrolArt() > 0 && isPickable() && !solid()) {
                float h = SpriteScale.battleHeight(patrolArt(), natural);
                if (h > 0) return net.minecraft.world.entity.EntityDimensions.fixed(SpriteScale.patrolWidth(patrolArt(), h), h);
            }
            float height = natural * scale();
            if (height > 0) return net.minecraft.world.entity.EntityDimensions.fixed(1.8F, height);
        }
        // Include the pedestal so the normal two-block stair assist cannot walk through the statue.
        if (fountain() == FountainKind.LUTWIDGE) return net.minecraft.world.entity.EntityDimensions.fixed(5.32F, 2.4F);
        return super.getDimensions(pose);
    }

    public DoorFrame doorFrame() {
        return mode() == PLANE ? DoorFrame.of(sheet(), index()) : null;
    }

    public void place(int mode, float scale) {
        entityData.set(MODE, mode);
        entityData.set(SCALE, scale);
    }

    public FountainKind fountain() { return FountainKind.of(sheet(), index(), dir()); }

    public String sheet() { return entityData.get(SHEET); }
    public int index() { return entityData.get(INDEX); }
    public int dir() { return entityData.get(DIR); }
    public int pattern() { return entityData.get(PATTERN); }
    public int mode() { return entityData.get(MODE); }
    public float scale() { return entityData.get(SCALE); }
    public boolean solid() { return entityData.get(SOLID); }

    @Override
    public boolean canBeCollidedWith(@Nullable Entity other) {
        if (!solid()) return false;
        // Never give an unrecognised floor drawing the default upright collision box.
        return mode() != LYING || opacity() > 0 && footprint() != null;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    public void patrolArt(int id) { entityData.set(ART, id); }
    public int patrolArt() { return entityData.get(ART); }

    public void patrol(boolean active) {
        int flags = entityData.get(LOOK);
        entityData.set(LOOK, active ? flags | PATROL : flags & ~PATROL);
    }

    @Override
    public boolean isPickable() {
        return (entityData.get(LOOK) & PATROL) != 0 && !sheet().isEmpty() && opacity() > 0;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return damage > 0 && isPickable() && source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)
                && source.getDirectEntity() instanceof net.minecraft.server.level.ServerPlayer player
                && dev.bs2mc.story.MapEvents.strike(player, this);
    }

    /** The cell gates on 152 are exported as billboards. Their 205 route removes the solid flag. */
    public boolean blocksDoorRay() {
        return solid() && (mode() == PLANE
                || mode() == BILLBOARD && mapId == 152 && index() == 6 && sheet().equals("!Other3"));
    }

    /** Include closed event doors in a block ray. */
    public static double doorDistance(Level level, Vec3 from, Vec3 to) {
        return doorDistance(level, from, to, null);
    }

    public static double doorDistance(Level level, Vec3 from, Vec3 to, @Nullable MapEventEntity source) {
        double nearest = Double.POSITIVE_INFINITY;
        for (var door : level.getEntitiesOfClass(MapEventEntity.class, new AABB(from, to).inflate(0.01),
                e -> e != source && e.blocksDoorRay())) {
            var hit = door.getBoundingBox().clip(from, to);
            if (hit.isPresent()) nearest = Math.min(nearest, from.distanceTo(hit.get()));
        }
        return nearest;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
}
