package dev.bs2mc.block;

import net.minecraft.world.level.block.Block;

/**
 * A block of a map built from the game (1 tile = 2×2 of them). It is plain stone to the game's rules; what it looks
 * like - a quarter of the tiles of its map cell, from the player's own copy of BLACK SOULS II - the client works out
 * from its position ({@code client.TileModel}), so the world keeps no picture and no block entity for it.
 */
public class TileBlock extends Block {
    public TileBlock(Properties properties) {
        super(properties);
    }
}
