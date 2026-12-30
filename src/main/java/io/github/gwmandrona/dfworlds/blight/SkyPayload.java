package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Tells a player's game what the sky does over cursed land.
 *
 * @param rain  the color of what falls, or {@link #DRY}
 * @param murks the clouds around
 */
public record SkyPayload(int rain, List<Murk> murks) implements CustomPacketPayload {
	public static final int DRY = -1;
	public static final SkyPayload CLEAR = new SkyPayload(DRY, List.of());
	public static final Type<SkyPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "cursed_sky"));
	private static final StreamCodec<FriendlyByteBuf, SkyPayload> CODEC = StreamCodec.of((buffer, sky) -> {
		buffer.writeInt(sky.rain);
		buffer.writeVarInt(sky.murks.size());
		sky.murks.forEach(murk -> murk.write(buffer));
	}, buffer -> {
		int rain = buffer.readInt();
		List<Murk> murks = new ArrayList<>();
		for (int left = buffer.readVarInt(); left > 0; left--) murks.add(Murk.read(buffer));
		return new SkyPayload(rain, List.copyOf(murks));
	});

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
	}

	@Override
	public Type<SkyPayload> type() {
		return TYPE;
	}
}
