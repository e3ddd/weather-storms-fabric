package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.block.SirenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public final class SirenSoundManager {
	private static final Map<BlockPos, SirenSoundInstance> ACTIVE = new HashMap<>();

	private SirenSoundManager() {
	}

	public static void tick(Minecraft client) {
		if (client.level == null) {
			stopAll();
			return;
		}
		Iterator<Map.Entry<BlockPos, SirenSoundInstance>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, SirenSoundInstance> entry = it.next();
			SirenSoundInstance sound = entry.getValue();
			if (sound.isStopped()) {
				it.remove();
			}
		}
	}

	public static void update(SirenBlockEntity siren) {
		Minecraft client = Minecraft.getInstance();
		if (client.getSoundManager() == null) {
			return;
		}
		BlockPos pos = siren.getBlockPos().immutable();
		SirenSoundInstance existing = ACTIVE.get(pos);
		if (siren.isAlarming()) {
			if (existing == null || existing.isStopped()) {
				SirenSoundInstance sound = new SirenSoundInstance(siren);
				ACTIVE.put(pos, sound);
				client.getSoundManager().play(sound);
			}
		} else if (existing != null && !existing.isStopped()) {
			existing.beginShutdown();
		}
	}

	public static void stopAt(BlockPos pos) {
		SirenSoundInstance sound = ACTIVE.remove(pos.immutable());
		if (sound != null) {
			sound.beginShutdown();
		}
	}

	public static void stopAll() {
		for (SirenSoundInstance sound : ACTIVE.values()) {
			sound.beginShutdown();
		}
		ACTIVE.clear();
	}
}
