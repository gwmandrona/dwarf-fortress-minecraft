package io.github.gwmandrona.dfworlds.sound;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the server tells the client about sounds. The client makes them itself. */
public final class SoundPayloads {
	private SoundPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Sing.TYPE, Sing.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Hush.TYPE, Hush.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Horn.TYPE, Horn.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Around.TYPE, Around.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	private static void write(FriendlyByteBuf buffer, Surroundings.Band band) {
		buffer.writeUtf(band.race());
		buffer.writeInt(band.civilization());
	}

	private static Surroundings.Band readBand(FriendlyByteBuf buffer) {
		return new Surroundings.Band(buffer.readUtf(), buffer.readInt());
	}

	/** Someone begins to sing the song with this number. */
	public record Sing(int singer, Surroundings.Band band, long number) implements CustomPacketPayload {
		public static final Type<Sing> TYPE = SoundPayloads.type("sing");
		public static final StreamCodec<FriendlyByteBuf, Sing> CODEC = StreamCodec.of((buffer, sing) -> {
			buffer.writeVarInt(sing.singer);
			write(buffer, sing.band);
			buffer.writeLong(sing.number);
		}, buffer -> new Sing(buffer.readVarInt(), readBand(buffer), buffer.readLong()));

		@Override
		public Type<Sing> type() {
			return TYPE;
		}
	}

	/** They stop before the song is over. */
	public record Hush(int singer) implements CustomPacketPayload {
		public static final Type<Hush> TYPE = SoundPayloads.type("hush");
		public static final StreamCodec<FriendlyByteBuf, Hush> CODEC = StreamCodec.of((buffer, hush) -> buffer.writeVarInt(hush.singer), buffer -> new Hush(buffer.readVarInt()));

		@Override
		public Type<Hush> type() {
			return TYPE;
		}
	}

	public record Horn(BlockPos pos, Surroundings.Band band, HornCall call) implements CustomPacketPayload {
		public static final Type<Horn> TYPE = SoundPayloads.type("horn");
		public static final StreamCodec<FriendlyByteBuf, Horn> CODEC = StreamCodec.of((buffer, horn) -> {
			buffer.writeBlockPos(horn.pos);
			write(buffer, horn.band);
			buffer.writeEnum(horn.call);
		}, buffer -> new Horn(buffer.readBlockPos(), readBand(buffer), buffer.readEnum(HornCall.class)));

		@Override
		public Type<Horn> type() {
			return TYPE;
		}
	}

	/** What can be heard around the player. Sent whenever that changes. */
	public record Around(Surroundings now) implements CustomPacketPayload {
		public static final Type<Around> TYPE = SoundPayloads.type("around");
		public static final StreamCodec<FriendlyByteBuf, Around> CODEC = StreamCodec.of((buffer, around) -> {
			buffer.writeEnum(around.now.kind());
			Payloads.writeList(buffer, around.now.spots(), (to, spot) -> {
				to.writeEnum(spot.what());
				to.writeInt(spot.x());
				to.writeInt(spot.y());
				to.writeInt(spot.z());
			});
			buffer.writeBoolean(around.now.foes().isPresent());
			around.now.foes().ifPresent(foes -> write(buffer, foes));
		}, buffer -> new Around(new Surroundings(buffer.readEnum(Surroundings.Kind.class),
			Payloads.readList(buffer, from -> new Surroundings.Spot(from.readEnum(Ambience.class), from.readInt(), from.readInt(), from.readInt())),
			buffer.readBoolean() ? Optional.of(readBand(buffer)) : Optional.empty())));

		@Override
		public Type<Around> type() {
			return TYPE;
		}
	}
}
