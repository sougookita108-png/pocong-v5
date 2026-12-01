package id.yudistira.pocong;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Paket server -> client untuk memicu jumpscare layar penuh. variant: 0 = biasa, 1 = saat tidur. */
public record JumpscarePayload(int variant) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<JumpscarePayload> TYPE =
			new CustomPacketPayload.Type<>(PocongMod.id("jumpscare"));

	public static final StreamCodec<RegistryFriendlyByteBuf, JumpscarePayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, JumpscarePayload::variant, JumpscarePayload::new);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
