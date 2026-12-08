package dev.e3ddd.gustline.registry;

import dev.e3ddd.gustline.Gustline;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public final class GustlineBlockTags {
	/** Sand, gravel and similarly loose materials (strength 8+). */
	public static final TagKey<Block> WIND_LOOSE = TagKey.create(Registries.BLOCK, Gustline.id("wind_loose"));
	/** Dirt, grass, clay and other weak natural materials (strength 9+). */
	public static final TagKey<Block> WIND_WEAK = TagKey.create(Registries.BLOCK, Gustline.id("wind_weak"));
	public static final TagKey<Block> WIND_LEAVES = TagKey.create(Registries.BLOCK, Gustline.id("wind_leaves"));
	/** Wooden planks and similar (strength 10, occasional). */
	public static final TagKey<Block> WIND_PLANKS = TagKey.create(Registries.BLOCK, Gustline.id("wind_planks"));
	/** Stone, cobble, brick, concrete, metal — never destroyed by wind. */
	public static final TagKey<Block> WIND_IMMUNE = TagKey.create(Registries.BLOCK, Gustline.id("wind_immune"));

	private GustlineBlockTags() {
	}
}
