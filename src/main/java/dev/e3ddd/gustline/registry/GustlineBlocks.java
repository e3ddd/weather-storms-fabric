package dev.e3ddd.gustline.registry;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.block.RadarBlock;
import dev.e3ddd.gustline.block.RadarMonitorBlock;
import dev.e3ddd.gustline.block.SirenBlock;
import dev.e3ddd.gustline.storm.RadarMode;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class GustlineBlocks {
	public static final Block STORM_RADAR = Registry.register(
			BuiltInRegistries.BLOCK,
			Gustline.id("storm_radar"),
			new RadarBlock(
					RadarMode.STORM,
					BlockBehaviour.Properties.of()
							.mapColor(MapColor.COLOR_BLUE)
							.strength(2.5f)
							.sound(SoundType.METAL)
							.noOcclusion()
							.requiresCorrectToolForDrops()
			)
	);

	public static final Block TWISTER_RADAR = Registry.register(
			BuiltInRegistries.BLOCK,
			Gustline.id("twister_radar"),
			new RadarBlock(
					RadarMode.TWISTER,
					BlockBehaviour.Properties.of()
							.mapColor(MapColor.COLOR_LIGHT_GREEN)
							.strength(2.5f)
							.sound(SoundType.METAL)
							.noOcclusion()
							.requiresCorrectToolForDrops()
			)
	);

	public static final Item STORM_RADAR_ITEM = Registry.register(
			BuiltInRegistries.ITEM,
			Gustline.id("storm_radar"),
			new BlockItem(STORM_RADAR, new Item.Properties())
	);

	public static final Item TWISTER_RADAR_ITEM = Registry.register(
			BuiltInRegistries.ITEM,
			Gustline.id("twister_radar"),
			new BlockItem(TWISTER_RADAR, new Item.Properties())
	);

	public static final Block TORNADO_SIREN = Registry.register(
			BuiltInRegistries.BLOCK,
			Gustline.id("tornado_siren"),
			new SirenBlock(
					BlockBehaviour.Properties.of()
							.mapColor(MapColor.COLOR_RED)
							.strength(3.0f)
							.sound(SoundType.METAL)
							.noOcclusion()
							.lightLevel(state -> state.getValue(SirenBlock.ALARMING) ? 8 : 0)
							.requiresCorrectToolForDrops()
			)
	);

	public static final Item TORNADO_SIREN_ITEM = Registry.register(
			BuiltInRegistries.ITEM,
			Gustline.id("tornado_siren"),
			new BlockItem(TORNADO_SIREN, new Item.Properties())
	);

	public static final Block RADAR_MONITOR = Registry.register(
			BuiltInRegistries.BLOCK,
			Gustline.id("radar_monitor"),
			new RadarMonitorBlock(
					BlockBehaviour.Properties.of()
							.mapColor(MapColor.COLOR_BLACK)
							.strength(2.5f)
							.sound(SoundType.METAL)
							.requiresCorrectToolForDrops()
			)
	);

	public static final Item RADAR_MONITOR_ITEM = Registry.register(
			BuiltInRegistries.ITEM,
			Gustline.id("radar_monitor"),
			new BlockItem(RADAR_MONITOR, new Item.Properties())
	);

	private GustlineBlocks() {
	}

	public static void initialize() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> {
			entries.accept(STORM_RADAR_ITEM);
			entries.accept(TWISTER_RADAR_ITEM);
			entries.accept(TORNADO_SIREN_ITEM);
			entries.accept(RADAR_MONITOR_ITEM);
		});
	}
}
