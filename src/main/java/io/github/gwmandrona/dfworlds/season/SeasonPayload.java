package io.github.gwmandrona.dfworlds.season;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Tells a player's game what time of the year it is.
 *
 * @param on       false if the land should look as it always does in Minecraft
 * @param half     0 for the first half of the season, and 1 for the second
 * @param hard     true in a hard winter
 * @param festival the name of the festival in the town that the player is in, or an empty string
 */
public record SeasonPayload(boolean on, Season season, int half, boolean hard, String festival) implements CustomPacketPayload {
	public static final SeasonPayload NONE = new SeasonPayload(false, Season.SUMMER, 0, false, "");
	public static final Type<SeasonPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "season"));
	private static final StreamCodec<FriendlyByteBuf, SeasonPayload> CODEC = StreamCodec.of((buffer, now) -> {
		buffer.writeBoolean(now.on);
		buffer.writeEnum(now.season);
		buffer.writeByte(now.half);
		buffer.writeBoolean(now.hard);
		buffer.writeUtf(now.festival);
	}, buffer -> new SeasonPayload(buffer.readBoolean(), buffer.readEnum(Season.class), buffer.readByte(), buffer.readBoolean(), buffer.readUtf()));

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
	}

	@Override
	public Type<SeasonPayload> type() {
		return TYPE;
	}
}
