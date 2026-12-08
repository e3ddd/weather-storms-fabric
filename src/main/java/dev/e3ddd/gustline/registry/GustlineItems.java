package dev.e3ddd.gustline.registry;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.item.PortableTornadoDetectorItem;
import dev.e3ddd.gustline.item.StormWhistleItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

public final class GustlineItems {
	public static final Item STORM_WHISTLE = Registry.register(
			BuiltInRegistries.ITEM,
			Gustline.id("storm_whistle"),
			new StormWhistleItem(new Item.Properties().stacksTo(1))
	);

	public static final Item PORTABLE_TORNADO_DETECTOR = Registry.register(
			BuiltInRegistries.ITEM,
			Gustline.id("portable_tornado_detector"),
			new PortableTornadoDetectorItem(new Item.Properties().stacksTo(1))
	);

	private GustlineItems() {
	}

	public static void initialize() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(STORM_WHISTLE);
			entries.accept(PORTABLE_TORNADO_DETECTOR);
		});
	}
}
