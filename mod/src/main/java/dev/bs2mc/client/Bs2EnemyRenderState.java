package dev.bs2mc.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.Identifier;

/** What the renderer needs of one enemy for one frame (copied from the entity before drawing). */
public class Bs2EnemyRenderState extends EntityRenderState {
    public Identifier texture = MissingTextureAtlasSprite.getLocation();
    public float width = 1.0F;
    public float height = 2.0F;
    EnemyArt art;
    float headYaw;
    int headTint, footTint;
    public boolean hurt;
    public float recoil;
    /** Signed gait swing, driven by distance travelled with vanilla's smoothed speed envelope. */
    float step, passing;
    /** The fight's phase (Bs2Enemy.Phase): a wind-up shows a warning above the sprite, a Break reels it in gold, a guard is blue. */
    public dev.bs2mc.entity.Bs2Enemy.Phase phase = dev.bs2mc.entity.Bs2Enemy.Phase.CHASE;
    /** The blow's area on the floor (shape 0: none). */
    public final Telegraph.State telegraph = new Telegraph.State();
    /** A boss's move: its areas still to come. */
    public final java.util.List<Telegraph.State> parts = new java.util.ArrayList<>();
    /** Health 0..1, and whether to show the bar over it (hurt, not a boss - a boss has its bar at the top). */
    public float health = 1F;
    public boolean showBar;
    /** What is left of the groggy gauge, 0-1; -1 when the enemy has none. */
    public float groggy = -1F;
    public boolean boss;
    /** A boss fight's fog: radius (0: none) and middle, in the world. */
    public float arenaR;
    public double arenaX, arenaY, arenaZ;
    /** Damage numbers in the air: text, how far up they flew (0..1), colour. */
    public final java.util.List<Popup> popups = new java.util.ArrayList<>();

    public record Popup(String text, float age, int color, boolean left) {}

    /** Seconds of world time, for pulsing. */
    public float time;
    /** 0 while alive, then 0..1 over the death animation. */
    public float dying;
}
