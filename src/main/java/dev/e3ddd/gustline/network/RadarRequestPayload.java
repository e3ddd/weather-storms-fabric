package dev.e3ddd.gustline.network;

import dev.e3ddd.gustline.Gustline;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RadarRequestPayload(int mode, int originX, int originZ) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RadarRequestPayload> TYPE = new CustomPacketPayload.Type<>(Gustline.id("radar_request"));

	public static final StreamCodec<RegistryFriendlyByteBuf, RadarRequestPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, RadarRequestPayload::mode,
			ByteBufCodecs.VAR_INT, RadarRequestPayload::originX,
			ByteBufCodecs.VAR_INT, RadarRequestPayload::originZ,
			RadarRequestPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
