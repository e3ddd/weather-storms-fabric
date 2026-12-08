package dev.e3ddd.gustline.network;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.storm.RadarMode;
import dev.e3ddd.gustline.storm.StormCell;
import dev.e3ddd.gustline.storm.StormField;
import dev.e3ddd.gustline.storm.StormKind;
import dev.e3ddd.gustline.storm.TwisterBlip;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

public record OpenRadarPayload(
		int mode,
		int originX,
		int originZ,
		float windX,
		float windZ,
		int windStrength,
		float gust,
		List<StormCell> cells,
		List<TwisterBlip> twisters,
		boolean openScreen
) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OpenRadarPayload> TYPE = new CustomPacketPayload.Type<>(Gustline.id("open_radar"));
	public static final double RADAR_RANGE = 256.0;

	private static final StreamCodec<RegistryFriendlyByteBuf, StormCell> CELL_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, cell -> cell.x,
			ByteBufCodecs.DOUBLE, cell -> cell.z,
			ByteBufCodecs.FLOAT, cell -> cell.radius,
			ByteBufCodecs.VAR_INT, cell -> cell.kind.ordinal(),
			ByteBufCodecs.VAR_INT, cell -> cell.life,
			StormCell::new
	);

	private static final StreamCodec<RegistryFriendlyByteBuf, TwisterBlip> TWISTER_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, TwisterBlip::x,
			ByteBufCodecs.DOUBLE, TwisterBlip::z,
			ByteBufCodecs.DOUBLE, TwisterBlip::vx,
			ByteBufCodecs.DOUBLE, TwisterBlip::vz,
			ByteBufCodecs.VAR_INT, TwisterBlip::size,
			ByteBufCodecs.BOOL, TwisterBlip::predicted,
			TwisterBlip::new
	);

	private static final StreamCodec<RegistryFriendlyByteBuf, List<StormCell>> CELLS_CODEC = CELL_CODEC.apply(ByteBufCodecs.list());
	private static final StreamCodec<RegistryFriendlyByteBuf, List<TwisterBlip>> TWISTERS_CODEC = TWISTER_CODEC.apply(ByteBufCodecs.list());

	public static final StreamCodec<RegistryFriendlyByteBuf, OpenRadarPayload> CODEC = StreamCodec.of(
			(buf, payload) -> {
				ByteBufCodecs.VAR_INT.encode(buf, payload.mode());
				ByteBufCodecs.VAR_INT.encode(buf, payload.originX());
				ByteBufCodecs.VAR_INT.encode(buf, payload.originZ());
				ByteBufCodecs.FLOAT.encode(buf, payload.windX());
				ByteBufCodecs.FLOAT.encode(buf, payload.windZ());
				ByteBufCodecs.VAR_INT.encode(buf, payload.windStrength());
				ByteBufCodecs.FLOAT.encode(buf, payload.gust());
				CELLS_CODEC.encode(buf, payload.cells());
				TWISTERS_CODEC.encode(buf, payload.twisters());
				buf.writeBoolean(payload.openScreen());
			},
			buf -> new OpenRadarPayload(
					ByteBufCodecs.VAR_INT.decode(buf),
					ByteBufCodecs.VAR_INT.decode(buf),
					ByteBufCodecs.VAR_INT.decode(buf),
					ByteBufCodecs.FLOAT.decode(buf),
					ByteBufCodecs.FLOAT.decode(buf),
					ByteBufCodecs.VAR_INT.decode(buf),
					ByteBufCodecs.FLOAT.decode(buf),
					CELLS_CODEC.decode(buf),
					TWISTERS_CODEC.decode(buf),
					buf.readBoolean()
			)
	);

	public static OpenRadarPayload from(ServerLevel level, StormField field, RadarMode mode, BlockPos origin, boolean openScreen) {
		List<StormCell> cells = new ArrayList<>();
		for (StormCell cell : field.cells()) {
			double dx = cell.x - origin.getX();
			double dz = cell.z - origin.getZ();
			if (dx * dx + dz * dz <= RADAR_RANGE * RADAR_RANGE) {
				cells.add(new StormCell(cell.x, cell.z, cell.radius, cell.kind, cell.life));
			}
		}
		List<TwisterBlip> twisters = new ArrayList<>();
		for (var track : field.tracks()) {
			double dx = track.x - origin.getX();
			double dz = track.z - origin.getZ();
			if (dx * dx + dz * dz > RADAR_RANGE * RADAR_RANGE) {
				continue;
			}
			twisters.add(new TwisterBlip(
					track.x,
					track.z,
					field.windX(),
					field.windZ(),
					track.size,
					track.isPredicted()
			));
		}
		return new OpenRadarPayload(
				mode.ordinal(),
				origin.getX(),
				origin.getZ(),
				field.windX(),
				field.windZ(),
				field.windStrength(),
				field.gustIntensity(),
				cells,
				twisters,
				openScreen
		);
	}

	public RadarMode radarMode() {
		return RadarMode.byOrdinal(this.mode);
	}

	public StormKind dominantStormKind() {
		StormKind best = StormKind.RAIN;
		int score = -1;
		for (StormCell cell : this.cells) {
			int s = switch (cell.kind) {
				case BLIZZARD, SANDSTORM, WINDSTORM -> 3;
				case THUNDER -> 2;
				case RAIN -> 1;
			};
			if (s > score) {
				score = s;
				best = cell.kind;
			}
		}
		return best;
	}

	public float estimatedWindSpeed() {
		return this.windStrength * 3.4f + this.gust * 8.0f;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
