package dev.e3ddd.gustline.registry;

import dev.e3ddd.gustline.Gustline;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class GustlineItemGroups {
	public static final CreativeModeTab GUSTLINE = Registry.register(
			BuiltInRegistries.CREATIVE_MODE_TAB,
			Gustline.id("gustline"),
			FabricItemGroup.builder()
					.title(Component.translatable("itemGroup.gustline"))
					.icon(() -> new ItemStack(GustlineBlocks.STORM_RADAR_ITEM))
					.displayItems((params, entries) -> {
						entries.accept(GustlineBlocks.STORM_RADAR_ITEM);
						entries.accept(GustlineBlocks.TWISTER_RADAR_ITEM);
						entries.accept(GustlineBlocks.RADAR_MONITOR_ITEM);
						entries.accept(GustlineBlocks.TORNADO_SIREN_ITEM);
						entries.accept(GustlineItems.STORM_WHISTLE);
						entries.accept(GustlineItems.PORTABLE_TORNADO_DETECTOR);
					})
					.build()
	);

	private GustlineItemGroups() {
	}

	public static void initialize() {
	}
}
