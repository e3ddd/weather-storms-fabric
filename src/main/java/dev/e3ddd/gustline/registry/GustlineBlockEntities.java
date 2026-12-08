package dev.e3ddd.gustline.registry;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.block.RadarBlockEntity;
import dev.e3ddd.gustline.block.RadarMonitorBlockEntity;
import dev.e3ddd.gustline.block.SirenBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class GustlineBlockEntities {
	public static final BlockEntityType<RadarBlockEntity> RADAR = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Gustline.id("radar"),
			BlockEntityType.Builder.of(RadarBlockEntity::new, GustlineBlocks.STORM_RADAR, GustlineBlocks.TWISTER_RADAR).build(null)
	);

	public static final BlockEntityType<SirenBlockEntity> SIREN = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Gustline.id("tornado_siren"),
			BlockEntityType.Builder.of(SirenBlockEntity::new, GustlineBlocks.TORNADO_SIREN).build(null)
	);

	public static final BlockEntityType<RadarMonitorBlockEntity> RADAR_MONITOR = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Gustline.id("radar_monitor"),
			BlockEntityType.Builder.of(RadarMonitorBlockEntity::new, GustlineBlocks.RADAR_MONITOR).build(null)
	);

	private GustlineBlockEntities() {
	}

	public static void initialize() {
	}
}
