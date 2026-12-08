package dev.e3ddd.gustline.network;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.storm.StormCell;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

public record StormSyncPayload(
		float windX,
		float windZ,
		int windStrength,
		float gust,
		List<StormCell> cells
) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<StormSyncPayload> TYPE = new CustomPacketPayload.Type<>(Gustline.id("storm_sync"));

	private static final StreamCodec<RegistryFriendlyByteBuf, StormCell> CELL_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, cell -> cell.x,
			ByteBufCodecs.DOUBLE, cell -> cell.z,
			ByteBufCodecs.FLOAT, cell -> cell.radius,
			ByteBufCodecs.VAR_INT, cell -> cell.kind.ordinal(),
			ByteBufCodecs.VAR_INT, cell -> cell.life,
			StormCell::new
	);

	public static final StreamCodec<RegistryFriendlyByteBuf, StormSyncPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, StormSyncPayload::windX,
			ByteBufCodecs.FLOAT, StormSyncPayload::windZ,
			ByteBufCodecs.VAR_INT, StormSyncPayload::windStrength,
			ByteBufCodecs.FLOAT, StormSyncPayload::gust,
			CELL_CODEC.apply(ByteBufCodecs.list()), StormSyncPayload::cells,
			StormSyncPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
