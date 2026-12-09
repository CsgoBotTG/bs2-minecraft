package dev.bs2mc.entity;

import dev.bs2mc.data.Bs2Game;
import dev.bs2mc.data.EnemyData;
import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.Pictures;
import java.io.IOException;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * An enemy of BLACK SOULS II (any of the 601 in Enemies.rvdata2): a monster that clients draw as a flat picture
 * from Graphics/Battlers, always turned to the viewer - a "billboard", as in the VR mod.
 *
 * The server picks the enemy ({@link #setEnemy}); its id, picture and size reach the clients through
 * synched data (values Minecraft copies from the server's entity to every client's copy of it).
 * Each client then loads the picture from its own copy of the game.
 */
public class Bs2Enemy extends Monster {
    /** The VR mod builds 1 tile = 1.5 m; this mod 1 tile = 2 blocks. */
    public static final float BLOCKS_PER_METER = 2.0F / 1.5F;
    /**
     * Until the combat port (CLAUDE.md §9.6-9.7, own HP bar and damage numbers) the game's numbers become
     * Minecraft's at this rate: the Headless Hollow's 180 HP are 18 Minecraft health (9 hearts).
     */
    public static final double STAT_SCALE = 0.1;

    private static final EntityDataAccessor<Integer> ENEMY_ID = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> BATTLER = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> HUE = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.INT);
    /** The picture's size in the world, in blocks. */
    private static final EntityDataAccessor<Float> PICTURE_W = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> PICTURE_H = SynchedEntityData.defineId(Bs2Enemy.class, EntityDataSerializers.FLOAT);

    public Bs2Enemy(EntityType<? extends Bs2Enemy> type, Level level) {
        super(type, level);
    }

    /** Defaults before {@link #setEnemy}: a man-sized monster. */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.23)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    /** AI: goals with priorities (lower runs first). Walk to the nearest player and hit; wander otherwise. */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ENEMY_ID, 0);
        builder.define(BATTLER, "");
        builder.define(HUE, 0);
        builder.define(PICTURE_W, 1.0F * BLOCKS_PER_METER);
        builder.define(PICTURE_H, 1.8F * BLOCKS_PER_METER);
    }

    /**
     * Server side: become enemy {@code id} of the game's database - its name, picture, size and (scaled) stats.
     *
     * @param heal set health to the new maximum (false when loading a saved enemy, which keeps its wounds)
     * @return false when the game is not available or has no such enemy (the id is kept anyway)
     */
    public boolean setEnemy(int id, boolean heal) {
        this.entityData.set(ENEMY_ID, id);
        EnemyData e = Bs2Game.enemy(id);
        if (e == null) return false;
        if (!e.name().isEmpty()) this.setCustomName(Component.literal(e.name()));
        this.entityData.set(BATTLER, e.battlerName());
        this.entityData.set(HUE, e.battlerHue());
        float[] size = billboardSize(e.battlerName());
        this.entityData.set(PICTURE_W, size[0]);
        this.entityData.set(PICTURE_H, size[1]);
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(1.0, e.mhp() * STAT_SCALE));
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(e.atk() * STAT_SCALE);
        this.getAttribute(Attributes.ARMOR).setBaseValue(Math.min(30.0, e.def() * STAT_SCALE));
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.2 + Math.min(e.agi(), 200) / 2000.0);
        if (heal) this.setHealth(this.getMaxHealth());
        this.refreshDimensions();
        return true;
    }

    /**
     * The picture's size in blocks, as the VR mod sizes it (combat/common.js): height = pixels / 105 metres,
     * kept within 0.9-4.2 m, width by the picture's proportions. The server reads only the PNG header.
     */
    static float[] billboardSize(String battler) {
        float w = 1.0F, h = 1.8F;                          // no picture: the VR mod's default
        GameFiles files = Bs2Game.files();
        String path = files == null ? null : files.find("Graphics/Battlers", battler, ".png");
        if (path != null) {
            try {
                int[] px = Pictures.pngSize(files.read(path));
                if (px != null && px[0] > 0 && px[1] > 0) {
                    h = Mth.clamp(px[1] / 105.0F, 0.9F, 4.2F);
                    w = h * px[0] / px[1];
                }
            } catch (IOException ignored) {
                // unreadable picture: keep the default size
            }
        }
        return new float[] {w * BLOCKS_PER_METER, h * BLOCKS_PER_METER};
    }

    public int enemyId() { return this.entityData.get(ENEMY_ID); }
    public String battler() { return this.entityData.get(BATTLER); }
    public int hue() { return this.entityData.get(HUE); }
    public float pictureWidth() { return this.entityData.get(PICTURE_W); }
    public float pictureHeight() { return this.entityData.get(PICTURE_H); }

    /**
     * The hitbox: as tall as the picture, narrower than it (arms, wings and weapons stick out of the body;
     * the VR mod's body is ~80% of the drawn figure, the figure ~70% of the picture).
     */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        float h = pictureHeight();
        float w = Mth.clamp(pictureWidth() * 0.56F, 0.6F, 3.0F);
        return EntityDimensions.scalable(w, h).withEyeHeight(h * 0.85F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        if (PICTURE_W.equals(accessor) || PICTURE_H.equals(accessor)) this.refreshDimensions();
        super.onSyncedDataUpdated(accessor);
    }

    /** BS2's enemies stand where the map puts them: they never despawn. */
    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("EnemyId", enemyId());
        output.putString("Battler", battler());
        output.putInt("BattlerHue", hue());
        output.putFloat("PictureW", pictureWidth());
        output.putFloat("PictureH", pictureHeight());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(BATTLER, input.getStringOr("Battler", ""));
        this.entityData.set(HUE, input.getIntOr("BattlerHue", 0));
        this.entityData.set(PICTURE_W, input.getFloatOr("PictureW", pictureWidth()));
        this.entityData.set(PICTURE_H, input.getFloatOr("PictureH", pictureHeight()));
        int id = input.getIntOr("EnemyId", 0);
        if (!setEnemy(id, false)) this.entityData.set(ENEMY_ID, id);   // no game here: keep what was saved
    }
}
