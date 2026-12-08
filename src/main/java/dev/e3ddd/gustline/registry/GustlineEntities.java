package dev.e3ddd.gustline.registry;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.entity.FallingTreeEntity;
import dev.e3ddd.gustline.entity.MeteoriteEntity;
import dev.e3ddd.gustline.entity.TwisterEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class GustlineEntities {
	public static final EntityType<TwisterEntity> TWISTER = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Gustline.id("twister"),
			EntityType.Builder.<TwisterEntity>of(TwisterEntity::new, MobCategory.MISC)
					.sized(2.5f, 12.0f)
					.clientTrackingRange(160)
					.updateInterval(1)
					.fireImmune()
					.build("twister")
	);

	public static final EntityType<MeteoriteEntity> METEORITE = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Gustline.id("meteorite"),
			EntityType.Builder.<MeteoriteEntity>of(MeteoriteEntity::new, MobCategory.MISC)
					.sized(1.6f, 1.6f)
					.clientTrackingRange(192)
					.updateInterval(1)
					.fireImmune()
					.build("meteorite")
	);

	public static final EntityType<FallingTreeEntity> FALLING_TREE = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Gustline.id("falling_tree"),
			EntityType.Builder.<FallingTreeEntity>of(FallingTreeEntity::new, MobCategory.MISC)
					.sized(1.0f, 1.0f)
					.clientTrackingRange(128)
					.updateInterval(1)
					.fireImmune()
					.build("falling_tree")
	);

	private GustlineEntities() {
	}

	public static void initialize() {
	}
}
