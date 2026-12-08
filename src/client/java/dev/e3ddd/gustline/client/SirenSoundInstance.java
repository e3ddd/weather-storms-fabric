package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.block.SirenBlockEntity;
import dev.e3ddd.gustline.registry.GustlineSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;

public class SirenSoundInstance extends AbstractTickableSoundInstance {
	private final SirenBlockEntity siren;
	private int age;
	private boolean stopping;
	private float envelope;

	public SirenSoundInstance(SirenBlockEntity siren) {
		super(GustlineSounds.TORNADO_SIREN, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
		this.siren = siren;
		this.looping = true;
		this.delay = 0;
		this.attenuation = Attenuation.NONE;
		this.relative = false;
		this.x = siren.getBlockPos().getX() + 0.5;
		this.y = siren.getBlockPos().getY() + 1.0;
		this.z = siren.getBlockPos().getZ() + 0.5;
		this.volume = 0.0f;
		this.pitch = 0.85f;
	}

	@Override
	public void tick() {
		BlockEntity be = this.siren;
		if (be.isRemoved() || be.getLevel() == null) {
			this.stopping = true;
			this.envelope = 0.0f;
			this.stop();
			return;
		}
		this.x = be.getBlockPos().getX() + 0.5;
		this.y = be.getBlockPos().getY() + 1.0;
		this.z = be.getBlockPos().getZ() + 0.5;

		boolean wantPlay = this.siren.isAlarming() && !this.stopping;
		float target = wantPlay ? 1.0f : 0.0f;
		this.envelope = Mth.lerp(0.07f, this.envelope, target);
		if (!wantPlay && this.envelope < 0.02f) {
			this.stop();
			return;
		}

		this.age++;
		float sweep = 0.5f + 0.5f * Mth.sin(this.age * 0.045f);
		this.pitch = 0.78f + sweep * 0.42f;

		float distAtten = 1.0f;
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			double dist = Math.sqrt(player.distanceToSqr(this.x, this.y, this.z));
			double radius = Math.max(1.0, GustlineConfig.sirenSoundRadius);
			if (dist >= radius) {
				distAtten = 0.0f;
			} else {
				float t = (float) (1.0 - dist / radius);
				// Smooth falloff: loud near the block, quieter toward radius edge
				distAtten = t * t * (3.0f - 2.0f * t);
			}
		}
		float localVolume = this.siren.getVolume();
		this.volume = this.envelope * GustlineConfig.sirenVolume * localVolume * distAtten;
	}

	public void beginShutdown() {
		this.stopping = true;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}
}
