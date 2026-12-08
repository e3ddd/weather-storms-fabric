package dev.e3ddd.gustline.network;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.entity.TwisterEntity;
import dev.e3ddd.gustline.storm.StormField;
import dev.e3ddd.gustline.storm.TwisterBlip;
import dev.e3ddd.gustline.storm.TwisterTrack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public record DetectorSyncPayload(double playerX, double playerZ, float yaw, List<TwisterBlip> twisters) implements CustomPacketPayload {
	public static final Type<DetectorSyncPayload> TYPE = new Type<>(Gustline.id("detector_sync"));

	private static final StreamCodec<RegistryFriendlyByteBuf, TwisterBlip> TWISTER_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, TwisterBlip::x,
			ByteBufCodecs.DOUBLE, TwisterBlip::z,
			ByteBufCodecs.DOUBLE, TwisterBlip::vx,
			ByteBufCodecs.DOUBLE, TwisterBlip::vz,
			ByteBufCodecs.VAR_INT, TwisterBlip::size,
			ByteBufCodecs.BOOL, TwisterBlip::predicted,
			TwisterBlip::new
	);

	private static final StreamCodec<RegistryFriendlyByteBuf, List<TwisterBlip>> LIST_CODEC = TWISTER_CODEC.apply(ByteBufCodecs.list());

	public static final StreamCodec<RegistryFriendlyByteBuf, DetectorSyncPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, DetectorSyncPayload::playerX,
			ByteBufCodecs.DOUBLE, DetectorSyncPayload::playerZ,
			ByteBufCodecs.FLOAT, DetectorSyncPayload::yaw,
			LIST_CODEC, DetectorSyncPayload::twisters,
			DetectorSyncPayload::new
	);

	public static DetectorSyncPayload from(ServerLevel level, ServerPlayer player) {
		StormField field = StormField.get(level);
		double range = GustlineConfig.portableDetectorRadius;
		double rangeSq = range * range;
		double px = player.getX();
		double pz = player.getZ();
		List<TwisterBlip> blips = new ArrayList<>();

		for (TwisterTrack track : field.tracks()) {
			double tx = track.x;
			double tz = track.z;
			double vx = field.windX();
			double vz = field.windZ();
			var entity = level.getEntity(track.id);
			if (entity instanceof TwisterEntity twister) {
				tx = twister.getX();
				tz = twister.getZ();
				Vec3 vel = twister.getDeltaMovement();
				if (vel.horizontalDistanceSqr() > 1.0e-6) {
					vx = vel.x;
					vz = vel.z;
				}
			}
			double dx = tx - px;
			double dz = tz - pz;
			if (dx * dx + dz * dz > rangeSq) {
				continue;
			}
			blips.add(new TwisterBlip(tx, tz, vx, vz, track.size, track.isPredicted()));
		}

		AABB box = player.getBoundingBox().inflate(range);
		for (TwisterEntity twister : level.getEntitiesOfClass(TwisterEntity.class, box)) {
			double dx = twister.getX() - px;
			double dz = twister.getZ() - pz;
			if (dx * dx + dz * dz > rangeSq) {
				continue;
			}
			boolean already = false;
			for (TwisterBlip blip : blips) {
				double bx = blip.x() - twister.getX();
				double bz = blip.z() - twister.getZ();
				if (bx * bx + bz * bz < 4.0) {
					already = true;
					break;
				}
			}
			if (already) {
				continue;
			}
			Vec3 vel = twister.getDeltaMovement();
			blips.add(new TwisterBlip(
					twister.getX(),
					twister.getZ(),
					vel.x,
					vel.z,
					twister.getSize(),
					false
			));
		}

		return new DetectorSyncPayload(px, pz, player.getYRot(), blips);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
