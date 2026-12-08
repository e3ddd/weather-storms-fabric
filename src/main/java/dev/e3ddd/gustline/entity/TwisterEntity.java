package dev.e3ddd.gustline.entity;

import dev.e3ddd.gustline.storm.StormField;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class TwisterEntity extends Entity {
	private static final EntityDataAccessor<Integer> SIZE = SynchedEntityData.defineId(TwisterEntity.class, EntityDataSerializers.INT);

	private int life = 20 * 45;
	private int maxLife = 20 * 45;
	private UUID trackId;
	private final Map<UUID, DebrisOrbit> orbits = new HashMap<>();
	private boolean released;

	public TwisterEntity(EntityType<? extends TwisterEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SIZE, 3);
	}

	public int getSize() {
		return Mth.clamp(this.entityData.get(SIZE), 1, 10);
	}

	public void setSize(int size) {
		int clamped = Mth.clamp(size, 1, 10);
		this.entityData.set(SIZE, clamped);
		this.maxLife = 20 * (28 + clamped * 5);
		this.life = this.maxLife;
	}

	public int remainingLife() {
		return this.life;
	}

	public void setRemainingLife(int life) {
		this.life = Math.max(0, life);
	}

	public void setTrackId(UUID trackId) {
		this.trackId = trackId;
	}

	public UUID trackId() {
		return this.trackId;
	}

	public float clientLife01(float fallbackMax) {
		float max = this.maxLife > 0 ? this.maxLife : fallbackMax;
		return Mth.clamp(1.0f - (this.tickCount / Math.max(1.0f, max)), 0.0f, 1.0f);
	}

	public double funnelHeight() {
		int size = this.getSize();
		return 8.0 + (size - 1) * (72.0 / 9.0);
	}

	public double topRadius() {
		int size = this.getSize();
		return 2.0 + (size - 1) * (18.0 / 9.0);
	}

	public double baseRadius() {
		return 0.55 + this.getSize() * 0.22;
	}

	public double suckRange() {
		return this.topRadius() + 2.0;
	}

	public double suckStrength() {
		return 0.045 + this.getSize() * 0.028;
	}

	public int maxDebris() {
		return 8 + this.getSize() * 7;
	}

	public float maxHardness() {
		return 3.5f + this.getSize() * 1.35f;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		if (--this.life <= 0) {
			this.releaseDebris(level);
			this.discard();
			return;
		}
		StormField field = StormField.get(level);
		double wobble = this.tickCount * 0.05;
		double moveScale = 0.03 + this.getSize() * 0.004;
		double dx = field.windX() + Math.cos(wobble) * moveScale;
		double dz = field.windZ() + Math.sin(wobble) * moveScale;
		double x = this.getX() + dx;
		double z = this.getZ() + dz;
		double y = this.getY();
		if (level.hasChunkAt(this.blockPosition())) {
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
			if (ground > level.getMinBuildHeight()) {
				y = Mth.lerp(0.15, this.getY(), ground);
			}
		}
		this.setPos(x, y, z);
		this.pull(level);
		this.tearBlocks(level);
		this.orbitDebris(level);
		this.flingDebris(level);
	}

	private void pull(ServerLevel level) {
		double range = this.suckRange();
		double strengthBase = this.suckStrength() * 1.35;
		Vec3 center = this.position();
		float damage = 3.0f + this.getSize() * 0.45f;
		double hurtRadius = 2.4 + this.getSize() * 0.2;
		for (Entity entity : level.getEntities(this, this.getBoundingBox().inflate(range, this.funnelHeight() * 0.5, range), Entity::isAlive)) {
			if (entity instanceof FallingBlockEntity) {
				continue;
			}
			if (!(entity instanceof LivingEntity living) || entity.isSpectator()) {
				continue;
			}
			if (living instanceof Player player && player.isCreative()) {
				continue;
			}
			Vec3 offset = center.subtract(living.position());
			double distance = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
			if (distance > range || distance < 0.2) {
				continue;
			}
			double strength = strengthBase * (1.0 - distance / range);
			double tangentialX = -offset.z / distance * strength * 0.8;
			double tangentialZ = offset.x / distance * strength * 0.8;
			Vec3 pull = new Vec3(offset.x / distance * strength + tangentialX, 0.06 + this.getSize() * 0.01, offset.z / distance * strength + tangentialZ);
			living.setDeltaMovement(living.getDeltaMovement().add(pull));
			living.hurtMarked = true;
			if (distance < hurtRadius && this.tickCount % 10 == 0) {
				living.hurt(level.damageSources().generic(), damage);
			}
		}
	}

	private void tearBlocks(ServerLevel level) {
		this.pruneOrbits(level);
		int max = this.maxDebris();
		int size = this.getSize();
		int interval = Math.max(1, 3 - size / 4);
		if (this.orbits.size() >= max || this.tickCount % interval != 0) {
			return;
		}
		var random = level.getRandom();
		int attempts = Math.min(2 + size / 2, max - this.orbits.size());
		double tearRadius = this.baseRadius() + 1.5 + size * 0.7;
		float hardnessLimit = this.maxHardness();
		double height = this.funnelHeight();
		for (int attempt = 0; attempt < attempts; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double distance = random.nextDouble() * tearRadius;
			int x = Mth.floor(this.getX() + Math.cos(angle) * distance);
			int z = Mth.floor(this.getZ() + Math.sin(angle) * distance);
			if (!level.hasChunk(x >> 4, z >> 4)) {
				continue;
			}
			int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
			BlockPos pos = new BlockPos(x, surface - random.nextInt(1 + Math.min(2, size / 4)), z);
			if (!level.isInWorldBounds(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
				continue;
			}
			float hardness = state.getDestroySpeed(level, pos);
			if (hardness < 0.0f || hardness > hardnessLimit) {
				continue;
			}
			FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state);
			falling.setNoGravity(true);
			falling.noPhysics = true;
			falling.dropItem = true;
			falling.time = 1;
			falling.setHurtsEntities(1.4f + size * 0.2f, 6 + size);
			falling.setDeltaMovement(
					(this.getX() - falling.getX()) * 0.05,
					0.55 + random.nextDouble() * (0.35 + size * 0.04),
					(this.getZ() - falling.getZ()) * 0.05
			);
			falling.hurtMarked = true;
			falling.hasImpulse = true;
			this.orbits.put(falling.getUUID(), new DebrisOrbit(
					angle,
					random.nextDouble() * this.topRadius() * 0.2,
					1.5 + random.nextDouble() * Math.min(10.0, height * 0.35),
					0.07 + random.nextDouble() * (0.05 + size * 0.004),
					20 + random.nextInt(25 + size * 2)
			));
		}
	}

	private void orbitDebris(ServerLevel level) {
		this.pruneOrbits(level);
		double heightLimit = Math.min(12.0, this.funnelHeight() * 0.4);
		double top = this.topRadius();
		double base = this.baseRadius();
		Iterator<Map.Entry<UUID, DebrisOrbit>> iterator = this.orbits.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, DebrisOrbit> entry = iterator.next();
			Entity entity = level.getEntity(entry.getKey());
			if (!(entity instanceof FallingBlockEntity falling)) {
				iterator.remove();
				continue;
			}
			DebrisOrbit orbit = entry.getValue();
			if (--orbit.life <= 0) {
				this.scatterBlock(level, falling, orbit.angle);
				iterator.remove();
				continue;
			}
			orbit.angle += orbit.spin;
			orbit.height = Mth.clamp(orbit.height + (orbit.targetHeight - orbit.height) * 0.05, 1.0, heightLimit);
			double t = orbit.height / Math.max(1.0, heightLimit);
			double radius = base + t * (top * 0.55 - base) + orbit.radiusBias;
			double targetX = this.getX() + Math.cos(orbit.angle) * radius;
			double targetY = this.getY() + orbit.height;
			double targetZ = this.getZ() + Math.sin(orbit.angle) * radius;
			double tangentialX = -Math.sin(orbit.angle) * radius * orbit.spin;
			double tangentialZ = Math.cos(orbit.angle) * radius * orbit.spin;
			Vec3 current = falling.getDeltaMovement();
			falling.setNoGravity(true);
			falling.noPhysics = true;
			falling.dropItem = true;
			falling.time = 1;
			falling.setDeltaMovement(
					Mth.lerp(0.2, current.x, (targetX - falling.getX()) * 0.12 + tangentialX),
					Mth.lerp(0.2, current.y, (targetY - falling.getY()) * 0.1),
					Mth.lerp(0.2, current.z, (targetZ - falling.getZ()) * 0.12 + tangentialZ)
			);
			falling.hurtMarked = true;
			falling.hasImpulse = true;
		}
	}

	private void flingDebris(ServerLevel level) {
		int size = this.getSize();
		int interval = Math.max(6, 14 - size);
		if (this.tickCount % interval != 0 || this.orbits.isEmpty()) {
			return;
		}
		var random = level.getRandom();
		int count = 2 + random.nextInt(1 + size / 3);
		Iterator<Map.Entry<UUID, DebrisOrbit>> iterator = this.orbits.entrySet().iterator();
		while (iterator.hasNext() && count-- > 0) {
			Map.Entry<UUID, DebrisOrbit> entry = iterator.next();
			Entity entity = level.getEntity(entry.getKey());
			iterator.remove();
			if (entity instanceof FallingBlockEntity falling) {
				this.scatterBlock(level, falling, entry.getValue().angle);
			}
		}
	}

	private void scatterBlock(ServerLevel level, FallingBlockEntity falling, double preferredAngle) {
		var random = level.getRandom();
		int size = this.getSize();
		falling.setNoGravity(false);
		falling.noPhysics = false;
		falling.dropItem = true;
		falling.time = 1;
		double angle = preferredAngle + (random.nextDouble() - 0.5) * 1.2;
		double speed = 0.55 + size * 0.1 + random.nextDouble() * (0.55 + size * 0.06);
		double up = 0.55 + size * 0.05 + random.nextDouble() * 0.55;
		falling.setDeltaMovement(Math.cos(angle) * speed, up, Math.sin(angle) * speed);
		falling.hurtMarked = true;
		falling.hasImpulse = true;
	}

	private void releaseDebris(ServerLevel level) {
		if (this.released) {
			return;
		}
		this.released = true;
		var random = level.getRandom();
		Set<FallingBlockEntity> debris = new HashSet<>();
		for (UUID id : List.copyOf(this.orbits.keySet())) {
			Entity entity = level.getEntity(id);
			if (entity instanceof FallingBlockEntity falling) {
				debris.add(falling);
			}
		}
		AABB box = this.getBoundingBox().inflate(this.topRadius() + 10.0, this.funnelHeight() + 10.0, this.topRadius() + 10.0);
		debris.addAll(level.getEntitiesOfClass(FallingBlockEntity.class, box, Entity::isAlive));
		for (FallingBlockEntity falling : debris) {
			this.scatterBlock(level, falling, random.nextDouble() * Math.PI * 2.0);
		}
		this.orbits.clear();
	}

	@Override
	public void remove(RemovalReason reason) {
		if (this.level() instanceof ServerLevel level && !this.released) {
			this.releaseDebris(level);
		}
		super.remove(reason);
	}

	private void pruneOrbits(ServerLevel level) {
		this.orbits.entrySet().removeIf(entry -> {
			Entity entity = level.getEntity(entry.getKey());
			return !(entity instanceof FallingBlockEntity falling) || !falling.isAlive();
		});
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag input) {
		this.setSize(input.contains("size") ? input.getInt("size") : 3);
		this.life = input.getInt("life");
		if (this.life <= 0) {
			this.life = 20 * (28 + this.getSize() * 5);
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag output) {
		output.putInt("size", this.getSize());
		output.putInt("life", this.life);
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	private static final class DebrisOrbit {
		private double angle;
		private final double radiusBias;
		private double height;
		private final double targetHeight;
		private final double spin;
		private int life;

		private DebrisOrbit(double angle, double radiusBias, double height, double spin, int life) {
			this.angle = angle;
			this.radiusBias = radiusBias;
			this.height = height * 0.35;
			this.targetHeight = height;
			this.spin = spin;
			this.life = life;
		}
	}
}
