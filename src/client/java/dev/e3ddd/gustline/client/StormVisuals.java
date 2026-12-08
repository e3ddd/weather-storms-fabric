package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.entity.MeteoriteEntity;
import dev.e3ddd.gustline.entity.TwisterEntity;
import dev.e3ddd.gustline.storm.StormCell;
import dev.e3ddd.gustline.storm.StormKind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class StormVisuals {
	private static final int MAX_METEOR_PARTICLES_PER_TICK = 96;
	private static int meteorParticleBudget;

	private StormVisuals() {
	}

	public static void tick(Minecraft client) {
		if (client.level == null || client.player == null || client.isPaused()) {
			return;
		}
		meteorParticleBudget = MAX_METEOR_PARTICLES_PER_TICK;
		Vec3 player = client.player.position();
		float exposure = StormAtmosphere.exposure();
		boolean inside = false;
		for (StormCell cell : ClientStormView.cells()) {
			double dx = player.x - cell.x;
			double dz = player.z - cell.z;
			double reach = cell.radius + 8.0;
			if (dx * dx + dz * dz > reach * reach) {
				continue;
			}
			if (cell.contains(player.x, player.z)) {
				inside = true;
			}
			var random = client.level.getRandom();
			// Local precip only when exposed; outdoor storm remains visible via distant clouds.
			int localCount = Math.round(22 * exposure);
			for (int i = 0; i < localCount; i++) {
				double x = player.x + (random.nextDouble() - 0.5) * 28.0;
				double z = player.z + (random.nextDouble() - 0.5) * 28.0;
				if (!cell.contains(x, z)) {
					continue;
				}
				double y = player.y + 6.0 + random.nextDouble() * 8.0;
				if (cell.kind == StormKind.BLIZZARD) {
					client.level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, ClientStormView.windX() * 2.5, -0.05, ClientStormView.windZ() * 2.5);
				} else if (cell.kind == StormKind.SANDSTORM) {
					client.level.addParticle(
							new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()),
							x, y, z, ClientStormView.windX() * 2.2, 0.0, ClientStormView.windZ() * 2.2
					);
				} else {
					client.level.addParticle(ParticleTypes.RAIN, x, y, z, ClientStormView.windX() * 0.9, -0.65, ClientStormView.windZ() * 0.9);
				}
				if (cell.kind == StormKind.THUNDER && random.nextFloat() < 0.12f) {
					client.level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0.0, 0.0, 0.0);
				}
			}
			// Outdoor storm remains visible through openings even when sheltered.
			if (dx * dx + dz * dz < 160.0 * 160.0) {
				for (int i = 0; i < 4; i++) {
					double angle = random.nextDouble() * Math.PI * 2.0;
					double distance = cell.radius * (0.35 + random.nextDouble() * 0.5);
					client.level.addParticle(
							ParticleTypes.CLOUD,
							cell.x + Math.cos(angle) * distance,
							player.y + 18.0 + random.nextDouble() * 4.0,
							cell.z + Math.sin(angle) * distance,
							ClientStormView.windX() * 0.2,
							0.01,
							ClientStormView.windZ() * 0.2
					);
				}
			}
		}
		if (inside && client.player.tickCount % 35 == 0) {
			client.level.playLocalSound(player.x, player.y, player.z, SoundEvents.WEATHER_RAIN, SoundSource.WEATHER, 0.22f, 1.0f, false);
		}
		AABB search = client.player.getBoundingBox().inflate(180.0);
		for (TwisterEntity twister : client.level.getEntitiesOfClass(TwisterEntity.class, search)) {
			renderTwister(client, twister);
		}
		for (MeteoriteEntity meteorite : client.level.getEntitiesOfClass(MeteoriteEntity.class, search)) {
			renderMeteorite(client, meteorite, player);
		}
	}

	private static void renderTwister(Minecraft client, TwisterEntity twister) {
		if (twister.tickCount % 40 != 0) {
			return;
		}
		int size = twister.getSize();
		client.level.playLocalSound(
				twister.getX(),
				twister.getY() + twister.funnelHeight() * 0.35,
				twister.getZ(),
				SoundEvents.BREEZE_IDLE_AIR,
				SoundSource.WEATHER,
				0.35f + size * 0.03f,
				1.0f,
				false
		);
	}

	private static void renderMeteorite(Minecraft client, MeteoriteEntity meteorite, Vec3 player) {
		double dist = player.distanceTo(meteorite.position());
		if (dist > 160.0) {
			return;
		}
		RandomSource random = client.level.getRandom();
		float scale = meteorite.visualScale();
		Vec3 vel = meteorite.getDeltaMovement();
		if (vel.lengthSqr() < 1.0e-6) {
			vel = new Vec3(meteorite.getX() - meteorite.xo, meteorite.getY() - meteorite.yo, meteorite.getZ() - meteorite.zo);
		}
		double speed = vel.length();
		if (speed < 1.0e-4) {
			vel = new Vec3(0.0, -1.0, 0.0);
			speed = 1.0;
		}
		Vec3 back = vel.scale(-1.0 / speed);
		Vec3 side = back.cross(new Vec3(0.0, 1.0, 0.0));
		if (side.lengthSqr() < 1.0e-6) {
			side = back.cross(new Vec3(1.0, 0.0, 0.0));
		}
		side = side.normalize();
		Vec3 up = side.cross(back).normalize();

		int lod = dist > 96.0 ? 0 : dist > 48.0 ? 1 : 2;
		float trailLen = (float) Mth.clamp(speed * (4.5 + meteorite.getSize() * 0.35), 3.5, 14.0);
		int fireCount = switch (lod) {
			case 0 -> 2;
			case 1 -> 5;
			default -> 8 + meteorite.getSize() / 2;
		};
		int smokeCount = switch (lod) {
			case 0 -> 1;
			case 1 -> 3;
			default -> 5 + meteorite.getSize() / 3;
		};
		int sparkCount = lod == 2 ? 2 + meteorite.getSize() / 4 : lod == 1 ? 1 : 0;

		double mx = meteorite.getX();
		double my = meteorite.getY() + scale * 0.15;
		double mz = meteorite.getZ();
		float phase = (meteorite.tickCount + meteorite.getId() * 0.37f) * 0.17f;

		for (int i = 0; i < fireCount && meteorParticleBudget > 0; i++) {
			float t = (i + random.nextFloat()) / Math.max(1, fireCount);
			float along = t * trailLen * (0.55f + 0.2f * Mth.sin(phase + i));
			double jx = (random.nextDouble() - 0.5) * scale * (0.15 + t * 0.45);
			double jy = (random.nextDouble() - 0.5) * scale * (0.15 + t * 0.35);
			double ox = mx + back.x * along + side.x * jx + up.x * jy;
			double oy = my + back.y * along + side.y * jx + up.y * jy;
			double oz = mz + back.z * along + side.z * jx + up.z * jy;
			ParticleOptions type = t < 0.25f ? ParticleTypes.END_ROD : t < 0.55f ? ParticleTypes.FLAME : ParticleTypes.LAVA;
			double drift = 0.015 + t * 0.03;
			emit(client, type, ox, oy, oz, back.x * drift, back.y * drift * 0.4, back.z * drift);
		}

		for (int i = 0; i < smokeCount && meteorParticleBudget > 0; i++) {
			float t = 0.35f + (i + random.nextFloat()) / Math.max(1, smokeCount) * 0.9f;
			float along = t * trailLen * (0.85f + 0.25f * Mth.sin(phase * 0.7f + i * 1.3f));
			double spread = scale * (0.25 + t * 0.9) * (0.7 + random.nextDouble() * 0.6);
			double jx = (random.nextDouble() - 0.5) * spread;
			double jy = (random.nextDouble() - 0.5) * spread * 0.7;
			double ox = mx + back.x * along + side.x * jx + up.x * jy;
			double oy = my + back.y * along + side.y * jx + up.y * jy + t * 0.35;
			double oz = mz + back.z * along + side.z * jx + up.z * jy;
			ParticleOptions smoke = t < 0.55f ? ParticleTypes.LARGE_SMOKE : ParticleTypes.CAMPFIRE_SIGNAL_SMOKE;
			double rise = 0.02 + random.nextDouble() * 0.04 + t * 0.02;
			double driftX = ClientStormView.windX() * 0.08 + (random.nextDouble() - 0.5) * 0.03;
			double driftZ = ClientStormView.windZ() * 0.08 + (random.nextDouble() - 0.5) * 0.03;
			emit(client, smoke, ox, oy, oz, driftX, rise, driftZ);
		}

		for (int i = 0; i < sparkCount && meteorParticleBudget > 0; i++) {
			double jx = (random.nextDouble() - 0.5) * scale * 0.7;
			double jy = (random.nextDouble() - 0.5) * scale * 0.7;
			double jz = (random.nextDouble() - 0.5) * scale * 0.7;
			emit(
					client,
					random.nextBoolean() ? ParticleTypes.LAVA : ParticleTypes.FLAME,
					mx + jx,
					my + jy,
					mz + jz,
					back.x * 0.05 + (random.nextDouble() - 0.5) * 0.08,
					back.y * 0.03 + random.nextDouble() * 0.05,
					back.z * 0.05 + (random.nextDouble() - 0.5) * 0.08
			);
			if (lod == 2 && meteorParticleBudget > 0 && random.nextFloat() < 0.45f) {
				emit(
						client,
						ParticleTypes.WHITE_ASH,
						mx + jx * 0.5,
						my + jy * 0.5,
						mz + jz * 0.5,
						(random.nextDouble() - 0.5) * 0.04,
						0.02 + random.nextDouble() * 0.03,
						(random.nextDouble() - 0.5) * 0.04
				);
			}
		}

		if (meteorite.tickCount % 5 == 0 && dist < 72.0) {
			client.level.playLocalSound(
					mx,
					my,
					mz,
					SoundEvents.FIRE_AMBIENT,
					SoundSource.WEATHER,
					0.45f + meteorite.getSize() * 0.04f,
					0.65f + random.nextFloat() * 0.2f,
					false
			);
		}
	}

	private static void emit(Minecraft client, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		if (meteorParticleBudget <= 0) {
			return;
		}
		meteorParticleBudget--;
		client.level.addParticle(type, x, y, z, vx, vy, vz);
	}
}
