package dev.e3ddd.gustline.network;

import dev.e3ddd.gustline.Gustline;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SirenUpdatePayload(BlockPos pos, float volume, boolean enabled) implements CustomPacketPayload {
	public static final Type<SirenUpdatePayload> TYPE = new Type<>(Gustline.id("siren_update"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SirenUpdatePayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, SirenUpdatePayload::pos,
			ByteBufCodecs.FLOAT, SirenUpdatePayload::volume,
			ByteBufCodecs.BOOL, SirenUpdatePayload::enabled,
			SirenUpdatePayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
