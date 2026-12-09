package dev.bs2mc.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.Identifier;

/** What the renderer needs of one enemy for one frame (copied from the entity before drawing). */
public class Bs2EnemyRenderState extends EntityRenderState {
    public Identifier texture = MissingTextureAtlasSprite.getLocation();
    public float width = 1.0F;
    public float height = 2.0F;
    public boolean hurt;
    /** The fight's phase (Bs2Enemy.Phase): a wind-up glows red, a Break reels it in gold, a guard is blue. */
    public dev.bs2mc.entity.Bs2Enemy.Phase phase = dev.bs2mc.entity.Bs2Enemy.Phase.CHASE;
    /** The blow's area on the floor (shape 0: none). */
    public final Telegraph.State telegraph = new Telegraph.State();
    /** Seconds of world time, for pulsing. */
    public float time;
    /** 0 while alive, then 0..1 over the death animation. */
    public float dying;
}
