package dev.e3ddd.gustline.network;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.block.SirenBlock;
import dev.e3ddd.gustline.block.SirenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;

public record OpenSirenPayload(
		BlockPos pos,
		float volume,
		boolean enabled,
		boolean alarming,
		boolean powered,
		int detectionRadius
) implements CustomPacketPayload {
	public static final Type<OpenSirenPayload> TYPE = new Type<>(Gustline.id("open_siren"));

	public static final StreamCodec<RegistryFriendlyByteBuf, OpenSirenPayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, OpenSirenPayload::pos,
			ByteBufCodecs.FLOAT, OpenSirenPayload::volume,
			ByteBufCodecs.BOOL, OpenSirenPayload::enabled,
			ByteBufCodecs.BOOL, OpenSirenPayload::alarming,
			ByteBufCodecs.BOOL, OpenSirenPayload::powered,
			ByteBufCodecs.VAR_INT, OpenSirenPayload::detectionRadius,
			OpenSirenPayload::new
	);

	public static OpenSirenPayload from(SirenBlockEntity siren) {
		boolean powered = siren.getBlockState().getValue(SirenBlock.POWERED);
		return new OpenSirenPayload(
				siren.getBlockPos(),
				Mth.clamp(siren.getVolume(), 0.0f, 1.0f),
				siren.isEnabled(),
				siren.isAlarming(),
				powered,
				(int) Math.round(GustlineConfig.sirenDetectionRadius)
		);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
