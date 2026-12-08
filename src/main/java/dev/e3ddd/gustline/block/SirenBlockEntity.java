package dev.e3ddd.gustline.block;

import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.registry.GustlineBlockEntities;
import dev.e3ddd.gustline.storm.StormField;
import dev.e3ddd.gustline.storm.TwisterTrack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class SirenBlockEntity extends BlockEntity {
	private boolean enabled = true;
	private float volume = 1.0f;
	private boolean alarming;
	private int clearTicks;
	private float headAngle;
	private float flashPhase;
	private boolean applyingAlarm;
	private boolean previousPowered;
	private boolean previousPoweredKnown;

	public SirenBlockEntity(BlockPos pos, BlockState state) {
		super(GustlineBlockEntities.SIREN, pos, state);
	}

	public boolean isAlarming() {
		return this.alarming;
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	public float getVolume() {
		return this.volume;
	}

	public boolean isApplyingAlarm() {
		return this.applyingAlarm;
	}

	public float headAngle(float partialTick) {
		return this.headAngle + (this.alarming ? partialTick * 1.8f : 0.0f);
	}

	public float flashBrightness(float partialTick) {
		if (!this.alarming) {
			return 0.0f;
		}
		return 0.35f + 0.65f * (0.5f + 0.5f * Mth.sin((this.flashPhase + partialTick) * 0.55f));
	}

	public void applySettings(float volume, boolean enabled) {
		this.volume = Mth.clamp(volume, 0.0f, 1.0f);
		boolean wasEnabled = this.enabled;
		this.enabled = enabled;
		if (!enabled) {
			this.setAlarming(false);
			this.clearTicks = 0;
		} else if (!wasEnabled) {
			this.clearTicks = 0;
		}
		this.setChanged();
		this.sync();
	}

	public void onRedstoneChanged(boolean powered) {
		if (this.applyingAlarm) {
			return;
		}
		// Avoid false rising edges on chunk load / first sample
		if (!this.previousPoweredKnown) {
			this.previousPowered = powered;
			this.previousPoweredKnown = true;
			this.setChanged();
			return;
		}
		if (powered && !this.previousPowered) {
			this.applySettings(this.volume, !this.enabled);
		}
		if (this.previousPowered != powered) {
			this.previousPowered = powered;
			this.setChanged();
		}
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, SirenBlockEntity siren) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}
		if (!siren.previousPoweredKnown) {
			siren.previousPowered = state.getValue(SirenBlock.POWERED);
			siren.previousPoweredKnown = true;
			siren.setChanged();
		}
		long gameTime = serverLevel.getGameTime();
		if (gameTime % Math.max(1, GustlineConfig.sirenCheckIntervalTicks) != 0) {
			return;
		}
		siren.evaluateAlarm();
	}

	private void evaluateAlarm() {
		if (this.level == null || this.level.isClientSide) {
			return;
		}
		if (!this.enabled) {
			this.setAlarming(false);
			this.clearTicks = 0;
			return;
		}

		ServerLevel serverLevel = (ServerLevel) this.level;
		int delayTicks = Math.max(0, GustlineConfig.sirenDeactivationDelaySeconds) * 20;
		int step = Math.max(1, GustlineConfig.sirenCheckIntervalTicks);
		boolean threat = this.detectThreat(serverLevel);
		if (threat) {
			this.clearTicks = 0;
			this.setAlarming(true);
		} else if (this.alarming) {
			this.clearTicks += step;
			if (this.clearTicks >= delayTicks) {
				this.setAlarming(false);
				this.clearTicks = 0;
			}
		}
	}

	public static void clientTick(Level level, BlockPos pos, BlockState state, SirenBlockEntity siren) {
		siren.alarming = state.getValue(SirenBlock.ALARMING);
		if (siren.alarming) {
			siren.headAngle = (siren.headAngle + 1.8f) % 360.0f;
			siren.flashPhase += 1.0f;
		} else {
			siren.flashPhase = 0.0f;
		}
	}

	private boolean detectThreat(ServerLevel level) {
		StormField field = StormField.get(level);
		double sx = this.worldPosition.getX() + 0.5;
		double sz = this.worldPosition.getZ() + 0.5;
		double maxRange = GustlineConfig.sirenDetectionRadius;
		double danger = GustlineConfig.sirenDangerRadius;
		double maxSq = maxRange * maxRange;

		for (TwisterTrack track : field.tracks()) {
			double tx = track.x;
			double tz = track.z;
			double vx = field.windX();
			double vz = field.windZ();
			var entity = level.getEntity(track.id);
			if (entity != null) {
				var vel = entity.getDeltaMovement();
				if (vel.horizontalDistanceSqr() > 1.0e-6) {
					vx = vel.x;
					vz = vel.z;
				}
				tx = entity.getX();
				tz = entity.getZ();
			}
			if (threatensSiren(sx, sz, tx, tz, vx, vz, maxSq, danger)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Always alarm within danger radius. Between danger and max range, only if approaching
	 * and predicted path intersects the danger disk.
	 */
	static boolean threatensSiren(double sx, double sz, double tx, double tz, double vx, double vz, double maxSq, double danger) {
		double dx = tx - sx;
		double dz = tz - sz;
		double distSq = dx * dx + dz * dz;
		if (distSq > maxSq) {
			return false;
		}
		double dist = Math.sqrt(distSq);
		if (dist <= danger) {
			return true;
		}
		double speedSq = vx * vx + vz * vz;
		if (speedSq < 1.0e-8) {
			return false;
		}
		// Approaching the siren?
		double toSirenX = sx - tx;
		double toSirenZ = sz - tz;
		double approach = vx * toSirenX + vz * toSirenZ;
		if (approach <= 0.0) {
			return false;
		}
		return trajectoryIntersectsDisk(tx, tz, vx, vz, sx, sz, danger);
	}

	static boolean trajectoryIntersectsDisk(double tx, double tz, double vx, double vz, double sx, double sz, double radius) {
		double ox = tx - sx;
		double oz = tz - sz;
		double a = vx * vx + vz * vz;
		if (a < 1.0e-8) {
			return ox * ox + oz * oz <= radius * radius;
		}
		// Closest approach time along ray t >= 0
		double t = -(ox * vx + oz * vz) / a;
		if (t < 0.0) {
			return false;
		}
		double cx = ox + vx * t;
		double cz = oz + vz * t;
		return cx * cx + cz * cz <= radius * radius;
	}

	private void setAlarming(boolean value) {
		if (this.alarming == value) {
			if (this.level != null) {
				BlockState state = this.getBlockState();
				if (state.getValue(SirenBlock.ALARMING) != value) {
					this.applyingAlarm = true;
					try {
						this.level.setBlock(this.worldPosition, state.setValue(SirenBlock.ALARMING, value), Block.UPDATE_ALL);
					} finally {
						this.applyingAlarm = false;
					}
				}
			}
			return;
		}
		this.alarming = value;
		this.setChanged();
		if (this.level != null) {
			BlockState state = this.getBlockState();
			if (state.getValue(SirenBlock.ALARMING) != value) {
				this.applyingAlarm = true;
				try {
					this.level.setBlock(this.worldPosition, state.setValue(SirenBlock.ALARMING, value), Block.UPDATE_ALL);
				} finally {
					this.applyingAlarm = false;
				}
			} else {
				this.sync();
			}
		}
	}

	private void sync() {
		if (this.level instanceof ServerLevel serverLevel) {
			BlockState state = this.getBlockState();
			serverLevel.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		if (tag.contains("enabled")) {
			this.enabled = tag.getBoolean("enabled");
		} else {
			this.enabled = !tag.contains("auto_detect") || tag.getBoolean("auto_detect");
		}
		this.volume = tag.contains("volume") ? Mth.clamp(tag.getFloat("volume"), 0.0f, 1.0f) : 1.0f;
		this.alarming = tag.getBoolean("alarming");
		this.clearTicks = tag.getInt("clear_ticks");
		this.headAngle = tag.getFloat("head_angle");
		if (tag.contains("prev_powered")) {
			this.previousPowered = tag.getBoolean("prev_powered");
			this.previousPoweredKnown = true;
		} else {
			this.previousPoweredKnown = false;
		}
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putBoolean("enabled", this.enabled);
		tag.putBoolean("auto_detect", this.enabled);
		tag.putFloat("volume", this.volume);
		tag.putBoolean("alarming", this.alarming);
		tag.putInt("clear_ticks", this.clearTicks);
		tag.putFloat("head_angle", this.headAngle);
		if (this.previousPoweredKnown) {
			tag.putBoolean("prev_powered", this.previousPowered);
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		this.saveAdditional(tag, registries);
		return tag;
	}

	@Nullable
	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
