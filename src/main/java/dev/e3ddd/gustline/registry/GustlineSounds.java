package dev.e3ddd.gustline.registry;

import dev.e3ddd.gustline.Gustline;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

public final class GustlineSounds {
	public static final SoundEvent TORNADO_SIREN = register("block.tornado_siren");

	private GustlineSounds() {
	}

	private static SoundEvent register(String path) {
		var id = Gustline.id(path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void initialize() {
	}
}
