package io.github.gwmandrona.dfworlds.doom;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Tells a player's game how the great threat looks from here.
 *
 * @param title what it is called, or an empty string while there is none. The journal has a page about it then.
 * @param color of the haze over its places
 * @param thick how thick the haze is, 0 to 100
 */
public record DoomSky(String title, int color, int thick) implements CustomPacketPayload {
	public static final DoomSky CLEAR = new DoomSky("", 0, 0);
	public static final Type<DoomSky> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "threat_sky"));
	private static final StreamCodec<FriendlyByteBuf, DoomSky> CODEC = StreamCodec.of((buffer, sky) -> {
		buffer.writeUtf(sky.title);
		buffer.writeInt(sky.color);
		buffer.writeVarInt(sky.thick);
	}, buffer -> new DoomSky(buffer.readUtf(), buffer.readInt(), buffer.readVarInt()));

	static void register() { PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC); }

	@Override
	public Type<DoomSky> type() { return TYPE; }
}
