package dev.e3ddd.gustline.storm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;

public enum StormKind {
	RAIN,
	THUNDER,
	BLIZZARD,
	SANDSTORM,
	WINDSTORM;

	public static StormKind byOrdinal(int ordinal) {
		StormKind[] values = values();
		if (ordinal < 0 || ordinal >= values.length) {
			return RAIN;
		}
		return values[ordinal];
	}

	public boolean isSevere() {
		return this == BLIZZARD || this == SANDSTORM || this == WINDSTORM;
	}

	public static StormKind severeForBiome(Holder<Biome> biome, BlockPos pos) {
		Biome value = biome.value();
		float temp = value.getBaseTemperature();
		boolean snowy = temp <= 0.15f
				|| value.getPrecipitationAt(pos) == Biome.Precipitation.SNOW
				|| (biome.is(BiomeTags.IS_TAIGA) && temp < 0.3f);
		boolean desert = biome.is(BiomeTags.IS_BADLANDS) || temp >= 1.0f;
		if (snowy) {
			return BLIZZARD;
		}
		if (desert) {
			return SANDSTORM;
		}
		return WINDSTORM;
	}
}
