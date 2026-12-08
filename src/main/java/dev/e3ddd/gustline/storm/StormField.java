package dev.e3ddd.gustline.storm;

import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.entity.MeteoriteEntity;
import dev.e3ddd.gustline.entity.TwisterEntity;
import dev.e3ddd.gustline.network.StormSyncPayload;
import dev.e3ddd.gustline.registry.GustlineEntities;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

public final class StormField extends SavedData {
	private static final SavedData.Factory<StormField> FACTORY = new SavedData.Factory<>(StormField::new, StormField::load, null);

	private static final int MIN_CALM_TICKS = 20 * 60 * 2;
	private static final int MAX_CALM_TICKS = 20 * 60 * 5;
	private static final int MIN_STORM_LIFE = 20 * 90;
	private static final int MAX_STORM_LIFE = 20 * 180;
	private static final double FAR_STORM_MIN = 180.0;
	private static final double FAR_STORM_MAX = 420.0;

	private final List<StormCell> cells = new ArrayList<>();
	private final List<TwisterTrack> tracks = new ArrayList<>();
	private float windX;
	private float windZ;
	private float targetX;
	private float targetZ;
	private int windStrength = 2;
	private int targetStrength = 2;
	private float gustIntensity;
	private float targetGust;
	private int retarget = 20 * 90;
	private int nextStormIn;
	private int tornadoSpawnCooldown;
	private boolean skyRain;
	private boolean skyThunder;

	public StormField() {
		this.windX = 0.08f;
		this.windZ = 0.02f;
		this.targetX = this.windX;
		this.targetZ = this.windZ;
		this.nextStormIn = MIN_CALM_TICKS + (int) (Math.random() * (MAX_CALM_TICKS - MIN_CALM_TICKS));
	}

	private StormField(float windX, float windZ, int windStrength, float gust, List<StormCell> cells, int nextStormIn) {
		this.windX = windX;
		this.windZ = windZ;
		this.targetX = windX;
		this.targetZ = windZ;
		this.windStrength = Mth.clamp(windStrength, 1, 10);
		this.targetStrength = this.windStrength;
		this.gustIntensity = Mth.clamp(gust, 0.0f, 1.0f);
		this.targetGust = this.gustIntensity;
		this.cells.addAll(cells);
		this.nextStormIn = nextStormIn;
	}

	private static StormField load(CompoundTag tag, HolderLookup.Provider lookup) {
		StormField field = new StormField(
				tag.getFloat("wind_x"),
				tag.getFloat("wind_z"),
				tag.contains("wind_strength") ? tag.getInt("wind_strength") : 2,
				tag.contains("gust") ? tag.getFloat("gust") : 0.0f,
				List.of(),
				tag.contains("next_storm_in") ? tag.getInt("next_storm_in") : MIN_CALM_TICKS
		);
		ListTag list = tag.getList("cells", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			CompoundTag cell = list.getCompound(i);
			field.cells.add(new StormCell(
					cell.getDouble("x"),
					cell.getDouble("z"),
					cell.getFloat("radius"),
					cell.getInt("kind"),
					cell.getInt("life")
			));
		}
		ListTag trackList = tag.getList("tracks", Tag.TAG_COMPOUND);
		for (int i = 0; i < trackList.size(); i++) {
			CompoundTag entry = trackList.getCompound(i);
			field.tracks.add(new TwisterTrack(
					entry.hasUUID("id") ? entry.getUUID("id") : UUID.randomUUID(),
					entry.getDouble("x"),
					entry.getDouble("z"),
					entry.getInt("size"),
					entry.getInt("life"),
					entry.getInt("form_in"),
					entry.getBoolean("active")
			));
		}
		return field;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		tag.putFloat("wind_x", this.windX);
		tag.putFloat("wind_z", this.windZ);
		tag.putInt("wind_strength", this.windStrength);
		tag.putFloat("gust", this.gustIntensity);
		tag.putInt("next_storm_in", this.nextStormIn);
		ListTag list = new ListTag();
		for (StormCell cell : this.cells) {
			CompoundTag entry = new CompoundTag();
			entry.putDouble("x", cell.x);
			entry.putDouble("z", cell.z);
			entry.putFloat("radius", cell.radius);
			entry.putInt("kind", cell.kind.ordinal());
			entry.putInt("life", cell.life);
			list.add(entry);
		}
		tag.put("cells", list);
		ListTag trackList = new ListTag();
		for (TwisterTrack track : this.tracks) {
			CompoundTag entry = new CompoundTag();
			entry.putUUID("id", track.id);
			entry.putDouble("x", track.x);
			entry.putDouble("z", track.z);
			entry.putInt("size", track.size);
			entry.putInt("life", track.life);
			entry.putInt("form_in", track.formIn);
			entry.putBoolean("active", track.active);
			trackList.add(entry);
		}
		tag.put("tracks", trackList);
		return tag;
	}

	public static StormField get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, "gustline_storm_field");
	}

	public float windX() {
		return this.windX;
	}

	public float windZ() {
		return this.windZ;
	}

	public int windStrength() {
		return this.windStrength;
	}

	public float gustIntensity() {
		return this.gustIntensity;
	}

	/** Approximate m/s-style readout for radar UI. */
	public float estimatedWindSpeed() {
		return this.windStrength * 3.4f + this.gustIntensity * 8.0f;
	}

	public void setWindStrength(int strength) {
		this.windStrength = Mth.clamp(strength, 1, 10);
		this.targetStrength = this.windStrength;
		this.retuneWindVector();
		this.setDirty();
	}

	public List<StormCell> cells() {
		return this.cells;
	}

	public List<TwisterTrack> tracks() {
		return this.tracks;
	}

	public void tick(ServerLevel level) {
		this.tickWind(level);
		boolean hadCells = !this.cells.isEmpty();
		this.cells.removeIf(cell -> {
			cell.x += this.windX;
			cell.z += this.windZ;
			cell.life--;
			if (cell.life > 0) {
				this.affect(level, cell);
			}
			return cell.life <= 0;
		});
		if (hadCells && this.cells.isEmpty()) {
			WindDamage.clearPending();
			if (this.tracks.isEmpty()) {
				this.scheduleNextStorm(level);
			}
		}
		this.tickTracks(level);
		this.trySpawn(level);
		this.applySky(level);
		WindDamage.tick(level, this);
		if (this.tornadoSpawnCooldown > 0) {
			this.tornadoSpawnCooldown--;
		}
		if (level.getGameTime() % 20 == 0) {
			this.sync(level);
			this.setDirty();
		}
	}

	public void spawnCell(ServerLevel level, double x, double z, StormKind kind, int life, float radius) {
		if (this.cells.size() >= 4) {
			this.cells.removeFirst();
		}
		this.cells.add(new StormCell(x, z, radius, kind, life));
		if (kind == StormKind.THUNDER) {
			int formIn = 20 * (20 + level.getRandom().nextInt(50));
			this.scheduleTwister(level, x, z, 0, formIn);
		}
		this.setDirty();
		this.sync(level);
		this.applySky(level);
	}

	public int clear(ServerLevel level) {
		int removed = this.cells.size() + this.tracks.size();
		this.cells.clear();
		for (TwisterTrack track : List.copyOf(this.tracks)) {
			Entity entity = level.getEntity(track.id);
			if (entity != null) {
				entity.discard();
			}
		}
		this.tracks.clear();
		for (ServerPlayer player : level.players()) {
			AABB box = player.getBoundingBox().inflate(512);
			for (TwisterEntity twister : level.getEntitiesOfClass(TwisterEntity.class, box)) {
				twister.discard();
				removed++;
			}
			for (MeteoriteEntity meteorite : level.getEntitiesOfClass(MeteoriteEntity.class, box)) {
				meteorite.discard();
				removed++;
			}
		}
		// Stop environmental destruction immediately; leave in-flight FallingTreeEntity animations alone.
		this.windStrength = 2;
		this.targetStrength = 2;
		this.targetGust = 0.0f;
		this.gustIntensity = 0.0f;
		this.tornadoSpawnCooldown = 0;
		WindDamage.clearPending();
		this.scheduleNextStorm(level);
		this.setDirty();
		this.sync(level);
		this.applySky(level);
		return removed;
	}

	public TwisterEntity spawnTwister(ServerLevel level, double x, double z) {
		return this.spawnTwister(level, x, z, randomTwisterSize(level));
	}

	public TwisterEntity spawnTwister(ServerLevel level, double x, double z, int size) {
		TwisterTrack track = this.scheduleTwister(level, x, z, size, 0);
		return this.materializeTwister(level, track);
	}

	public TwisterTrack scheduleTwister(ServerLevel level, double x, double z, int size, int formIn) {
		int resolvedSize = size <= 0 ? randomTwisterSize(level) : Mth.clamp(size, 1, 10);
		int life = 20 * (28 + resolvedSize * 5);
		TwisterTrack track = new TwisterTrack(UUID.randomUUID(), x, z, resolvedSize, life, Math.max(0, formIn), formIn <= 0);
		this.tracks.add(track);
		this.setDirty();
		if (track.active) {
			return track;
		}
		return track;
	}

	public void removeTrack(UUID id) {
		this.tracks.removeIf(track -> track.id.equals(id));
		this.setDirty();
	}

	public TwisterTrack findTrack(UUID id) {
		for (TwisterTrack track : this.tracks) {
			if (track.id.equals(id)) {
				return track;
			}
		}
		return null;
	}

	private void tickTracks(ServerLevel level) {
		Iterator<TwisterTrack> iterator = this.tracks.iterator();
		while (iterator.hasNext()) {
			TwisterTrack track = iterator.next();
			Entity existing = level.getEntity(track.id);
			if (existing instanceof TwisterEntity twister && twister.isAlive()) {
				track.x = twister.getX();
				track.z = twister.getZ();
				track.life = twister.remainingLife();
				track.active = true;
				track.formIn = 0;
				if (track.life <= 0) {
					iterator.remove();
				}
				continue;
			}

			double wobble = level.getGameTime() * 0.05;
			double moveScale = 0.03 + track.size * 0.004;
			track.x += this.windX + Math.cos(wobble) * moveScale;
			track.z += this.windZ + Math.sin(wobble) * moveScale;

			if (track.formIn > 0) {
				track.formIn--;
				if (track.formIn <= 0) {
					track.active = true;
					track.formIn = 0;
				}
			} else {
				track.active = true;
				track.life--;
				if (track.life <= 0) {
					iterator.remove();
					continue;
				}
			}

			if (track.active) {
				this.materializeTwister(level, track);
			}
		}
	}

	private TwisterEntity materializeTwister(ServerLevel level, TwisterTrack track) {
		if (!track.active) {
			return null;
		}
		Entity existing = level.getEntity(track.id);
		if (existing instanceof TwisterEntity twister) {
			return twister;
		}
		int blockX = Mth.floor(track.x);
		int blockZ = Mth.floor(track.z);
		BlockPos column = new BlockPos(blockX, 64, blockZ);
		if (!level.hasChunkAt(column)) {
			return null;
		}
		level.getChunk(blockX >> 4, blockZ >> 4);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ);
		if (y <= level.getMinBuildHeight()) {
			y = 80;
		}
		TwisterEntity twister = GustlineEntities.TWISTER.create(level);
		if (twister == null) {
			return null;
		}
		twister.setUUID(track.id);
		twister.setTrackId(track.id);
		twister.setSize(track.size);
		twister.setRemainingLife(track.life);
		twister.moveTo(track.x, y, track.z, 0.0f, 0.0f);
		level.addFreshEntity(twister);
		float volume = 2.5f + track.size * 0.25f;
		level.playSound(null, track.x, y, track.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, volume, Math.max(0.45f, 0.85f - track.size * 0.03f));
		return twister;
	}

	private static int randomTwisterSize(ServerLevel level) {
		float roll = level.getRandom().nextFloat();
		if (roll < 0.45f) {
			return 1 + level.getRandom().nextInt(3);
		}
		if (roll < 0.8f) {
			return 4 + level.getRandom().nextInt(3);
		}
		if (roll < 0.95f) {
			return 7 + level.getRandom().nextInt(2);
		}
		return 9 + level.getRandom().nextInt(2);
	}

	public MeteoriteEntity spawnMeteorite(ServerLevel level, double x, double z) {
		return this.spawnMeteorite(level, x, z, randomMeteoriteSize(level));
	}

	public MeteoriteEntity spawnMeteorite(ServerLevel level, double x, double z, int size) {
		int blockX = Mth.floor(x);
		int blockZ = Mth.floor(z);
		if (!level.hasChunkAt(new BlockPos(blockX, 64, blockZ))) {
			return null;
		}
		level.getChunk(blockX >> 4, blockZ >> 4);
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ);
		if (ground <= level.getMinBuildHeight()) {
			ground = 80;
		}
		MeteoriteEntity meteorite = GustlineEntities.METEORITE.create(level);
		if (meteorite == null) {
			return null;
		}
		meteorite.setSize(size);
		var random = level.getRandom();
		double spawnY = ground + 70.0 + size * 4.5 + random.nextDouble() * 30.0;
		double heading = random.nextDouble() * Math.PI * 2.0;
		double tilt = Math.toRadians(26.0 + random.nextDouble() * 20.0);
		double speed = 0.95 + size * 0.028 + random.nextDouble() * 0.2;
		double horizontal = Math.sin(tilt) * speed;
		double vertical = -Math.cos(tilt) * speed;
		double vx = Math.cos(heading) * horizontal;
		double vz = Math.sin(heading) * horizontal;
		double fallDistance = Math.max(8.0, spawnY - ground);
		double flightTicks = fallDistance / Math.max(0.15, -vertical);
		double spawnX = x - vx * flightTicks;
		double spawnZ = z - vz * flightTicks;
		meteorite.moveTo(spawnX, spawnY, spawnZ, (float) Math.toDegrees(heading), (float) -Math.toDegrees(tilt));
		meteorite.setDeltaMovement(vx, vertical, vz);
		level.addFreshEntity(meteorite);
		level.playSound(null, spawnX, spawnY, spawnZ, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.WEATHER, 2.0f + size * 0.12f, Math.max(0.35f, 0.75f - size * 0.015f));
		return meteorite;
	}

	private static int randomMeteoriteSize(ServerLevel level) {
		float roll = level.getRandom().nextFloat();
		if (roll < 0.12f) {
			return 1 + level.getRandom().nextInt(4);
		}
		if (roll < 0.72f) {
			return 5 + level.getRandom().nextInt(6);
		}
		if (roll < 0.90f) {
			return 11 + level.getRandom().nextInt(4);
		}
		if (roll < 0.98f) {
			return 15 + level.getRandom().nextInt(3);
		}
		return 18 + level.getRandom().nextInt(3);
	}

	private void tickWind(ServerLevel level) {
		if (--this.retarget <= 0) {
			this.retarget = 20 * 90;
			double angle = level.getRandom().nextDouble() * Math.PI * 2.0;
			boolean severe = this.cells.stream().anyMatch(c -> c.kind.isSevere() || c.kind == StormKind.THUNDER);
			this.targetStrength = severe
					? 5 + level.getRandom().nextInt(6)
					: 1 + level.getRandom().nextInt(4);
			this.targetGust = severe ? 0.35f + level.getRandom().nextFloat() * 0.55f : level.getRandom().nextFloat() * 0.25f;
			float speed = 0.03f + this.targetStrength * 0.012f + this.targetGust * 0.04f;
			this.targetX = (float) Math.cos(angle) * speed;
			this.targetZ = (float) Math.sin(angle) * speed;
		}
		this.windX += (this.targetX - this.windX) * 0.01f;
		this.windZ += (this.targetZ - this.windZ) * 0.01f;
		if (this.windStrength < this.targetStrength) {
			this.windStrength++;
		} else if (this.windStrength > this.targetStrength && level.getGameTime() % 40 == 0) {
			this.windStrength--;
		}
		this.windStrength = Mth.clamp(this.windStrength, 1, 10);
		this.gustIntensity += (this.targetGust - this.gustIntensity) * 0.02f;
	}

	private void retuneWindVector() {
		float len = Mth.sqrt(this.windX * this.windX + this.windZ * this.windZ);
		float nx = len > 1.0e-4f ? this.windX / len : 1.0f;
		float nz = len > 1.0e-4f ? this.windZ / len : 0.0f;
		float speed = 0.03f + this.windStrength * 0.012f + this.gustIntensity * 0.04f;
		this.windX = nx * speed;
		this.windZ = nz * speed;
		this.targetX = this.windX;
		this.targetZ = this.windZ;
	}

	private void affect(ServerLevel level, StormCell cell) {
		for (ServerPlayer player : level.players()) {
			if (player.isOnFire() && cell.contains(player.getX(), player.getZ())) {
				player.clearFire();
			}
		}
		if (cell.kind.isSevere() && this.windStrength < 6 && level.getGameTime() % 40 == 0) {
			this.targetStrength = Math.max(this.targetStrength, 6 + level.getRandom().nextInt(3));
			this.targetGust = Math.max(this.targetGust, 0.4f);
		}
		this.tryNaturalTornado(level, cell);
		if (cell.kind != StormKind.THUNDER) {
			return;
		}
		int strikeInterval = Math.max(12, 90 - this.windStrength * 7);
		float strikeChance = 0.35f + this.windStrength * 0.055f;
		if (level.getGameTime() % strikeInterval == 0 && level.getRandom().nextFloat() < strikeChance) {
			this.strike(level, cell);
		}
		if (level.getGameTime() % (20 * 40) == 0 && level.getRandom().nextFloat() < 0.1f) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2.0;
			double distance = Math.sqrt(level.getRandom().nextDouble()) * cell.radius;
			this.spawnMeteorite(level, cell.x + Math.cos(angle) * distance, cell.z + Math.sin(angle) * distance);
		}
	}

	private void tryNaturalTornado(ServerLevel level, StormCell cell) {
		if (this.tornadoSpawnCooldown > 0) {
			return;
		}
		long time = level.getGameTime();
		if (time % Math.max(10, GustlineConfig.tornadoCheckIntervalTicks) != 0) {
			return;
		}
		int cellTracks = 0;
		for (TwisterTrack track : this.tracks) {
			double dx = track.x - cell.x;
			double dz = track.z - cell.z;
			if (dx * dx + dz * dz <= (cell.radius + 16.0) * (cell.radius + 16.0)) {
				cellTracks++;
			}
		}
		if (cellTracks >= GustlineConfig.tornadoMaxPerCell) {
			return;
		}
		float mult = tornadoSpawnMultiplier(cell);
		float chance = GustlineConfig.tornadoBaseChance * mult;
		if (level.getRandom().nextFloat() > Math.min(0.85f, chance)) {
			return;
		}
		// Prefer stronger (inner) regions of the cell.
		double angle = level.getRandom().nextDouble() * Math.PI * 2.0;
		double distance = Math.sqrt(level.getRandom().nextDouble()) * cell.radius * 0.72;
		double x = cell.x + Math.cos(angle) * distance;
		double z = cell.z + Math.sin(angle) * distance;
		if (this.hasTrackNear(x, z, GustlineConfig.tornadoMinSeparation)) {
			return;
		}
		int size = randomTwisterSizeForStrength(level, this.windStrength);
		int formIn = 20 * (4 + level.getRandom().nextInt(18));
		this.scheduleTwister(level, x, z, size, formIn);
		this.tornadoSpawnCooldown = GustlineConfig.tornadoSpawnCooldownTicks;
		this.setDirty();
	}

	private float tornadoSpawnMultiplier(StormCell cell) {
		float weather = GustlineConfig.tornadoMultClear;
		if (cell.kind == StormKind.THUNDER) {
			weather = GustlineConfig.tornadoMultThunder;
		} else if (cell.kind == StormKind.RAIN || cell.kind.isSevere()) {
			weather = GustlineConfig.tornadoMultRain;
			if (cell.kind.isSevere()) {
				weather = Math.max(weather, GustlineConfig.tornadoMultThunder * 0.75f);
			}
		}
		float strength = switch (this.windStrength) {
			case 1, 2, 3 -> GustlineConfig.tornadoMultStrengthLow;
			case 4, 5, 6 -> GustlineConfig.tornadoMultStrengthMid;
			case 7, 8 -> GustlineConfig.tornadoMultStrengthHigh;
			case 9 -> GustlineConfig.tornadoMultStrength9;
			default -> GustlineConfig.tornadoMultStrength10;
		};
		return Math.max(weather, strength);
	}

	private static int randomTwisterSizeForStrength(ServerLevel level, int strength) {
		float roll = level.getRandom().nextFloat();
		float bias = strength / 10.0f;
		if (roll < 0.50f - bias * 0.22f) {
			return 1 + level.getRandom().nextInt(3);
		}
		if (roll < 0.82f - bias * 0.12f) {
			return 4 + level.getRandom().nextInt(3);
		}
		if (roll < 0.95f - bias * 0.05f) {
			return 7 + level.getRandom().nextInt(2);
		}
		return 9 + level.getRandom().nextInt(2);
	}

	private boolean hasTrackNear(double x, double z, double range) {
		double rangeSq = range * range;
		for (TwisterTrack track : this.tracks) {
			double dx = track.x - x;
			double dz = track.z - z;
			if (dx * dx + dz * dz <= rangeSq) {
				return true;
			}
		}
		return false;
	}

	private void strike(ServerLevel level, StormCell cell) {
		double angle = level.getRandom().nextDouble() * Math.PI * 2.0;
		double distance = Math.sqrt(level.getRandom().nextDouble()) * cell.radius;
		int x = Mth.floor(cell.x + Math.cos(angle) * distance);
		int z = Mth.floor(cell.z + Math.sin(angle) * distance);
		BlockPos column = new BlockPos(x, 0, z);
		if (!level.hasChunkAt(column)) {
			return;
		}
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
		LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
		if (bolt == null) {
			return;
		}
		bolt.moveTo(x + 0.5, y, z + 0.5, 0.0f, 0.0f);
		level.addFreshEntity(bolt);
	}

	private void trySpawn(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.players().isEmpty()) {
			return;
		}
		if (!this.cells.isEmpty()) {
			return;
		}
		if (--this.nextStormIn > 0) {
			return;
		}
		this.spawnNear(level);
	}

	private void spawnNear(ServerLevel level) {
		ServerPlayer player = level.players().get(level.getRandom().nextInt(level.players().size()));
		double angle = Math.atan2(-this.windZ, -this.windX);
		if (this.windX * this.windX + this.windZ * this.windZ < 1.0e-4) {
			angle = level.getRandom().nextDouble() * Math.PI * 2.0;
		}
		angle += (level.getRandom().nextDouble() - 0.5) * 0.8;
		double distance = FAR_STORM_MIN + level.getRandom().nextDouble() * (FAR_STORM_MAX - FAR_STORM_MIN);
		double x = player.getX() + Math.cos(angle) * distance;
		double z = player.getZ() + Math.sin(angle) * distance;
		BlockPos sample = new BlockPos(Mth.floor(x), 80, Mth.floor(z));
		if (level.hasChunkAt(sample)) {
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, sample.getX(), sample.getZ());
			sample = new BlockPos(sample.getX(), Math.max(y, 64), sample.getZ());
		}
		var biome = level.getBiome(sample);
		float roll = level.getRandom().nextFloat();
		StormKind kind;
		if (roll < 0.28f) {
			kind = StormKind.severeForBiome(biome, sample);
			this.targetStrength = Math.max(this.targetStrength, 6 + level.getRandom().nextInt(5));
			this.targetGust = Math.max(this.targetGust, 0.45f);
		} else if (roll < 0.55f) {
			kind = StormKind.THUNDER;
		} else {
			kind = StormKind.RAIN;
		}
		int life = MIN_STORM_LIFE + level.getRandom().nextInt(MAX_STORM_LIFE - MIN_STORM_LIFE + 1);
		float radius = 36.0f + level.getRandom().nextFloat() * 20.0f;
		this.spawnCell(level, x, z, kind, life, radius);
	}

	private void scheduleNextStorm(ServerLevel level) {
		this.nextStormIn = MIN_CALM_TICKS + level.getRandom().nextInt(MAX_CALM_TICKS - MIN_CALM_TICKS + 1);
		this.setDirty();
	}

	private void applySky(ServerLevel level) {
		boolean rain = !this.cells.isEmpty();
		boolean thunder = false;
		for (StormCell cell : this.cells) {
			if (cell.kind == StormKind.THUNDER) {
				thunder = true;
				break;
			}
		}
		if (!thunder) {
			for (TwisterTrack track : this.tracks) {
				if (track.active || track.formIn > 0) {
					thunder = true;
					break;
				}
			}
		}
		if (rain == this.skyRain && thunder == this.skyThunder && (!rain || level.getGameTime() % 200 != 0)) {
			return;
		}
		this.skyRain = rain;
		this.skyThunder = thunder;
		level.setWeatherParameters(0, rain ? 24000 : 0, rain, thunder);
		float rainLevel = rain ? 1.0f : 0.0f;
		float thunderLevel = thunder ? 1.0f : 0.0f;
		for (ServerPlayer player : level.players()) {
			player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rainLevel));
			player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunderLevel));
		}
	}

	private void sync(ServerLevel level) {
		StormSyncPayload payload = new StormSyncPayload(
				this.windX,
				this.windZ,
				this.windStrength,
				this.gustIntensity,
				List.copyOf(this.cells)
		);
		for (ServerPlayer player : level.players()) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}
