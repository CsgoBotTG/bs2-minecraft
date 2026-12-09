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
    /** 0 while alive, then 0..1 over the death animation. */
    public float dying;
}
