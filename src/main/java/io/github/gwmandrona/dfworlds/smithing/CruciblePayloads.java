package io.github.gwmandrona.dfworlds.smithing;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** What the client and server say to each other about alloys. A client only ever hears of what its player knows. */
public final class CruciblePayloads {
	private CruciblePayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Pot.TYPE, Pot.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Known.TYPE, Known.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}

	public enum Deed {
		/** Puts in what is in this slot of the pack. */
		PUT,
		/** Takes out what is in this place. */
		TAKE_OUT, MELT, LEAVE,
		/** Asks for the notes, away from any crucible. */
		NOTES
	}

	public record Act(BlockPos pos, Deed deed, int number) implements CustomPacketPayload {
		public static final Type<Act> TYPE = new Type<>(Metals.id("crucible_act"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeBlockPos(act.pos);
			buffer.writeEnum(act.deed);
			buffer.writeVarInt(act.number);
		}, buffer -> new Act(buffer.readBlockPos(), buffer.readEnum(Deed.class), buffer.readVarInt()));

		@Override
		public Type<Act> type() {
			return TYPE;
		}
	}

	/**
	 * What a crucible looks like now.
	 *
	 * @param things   the hard metal, the two soft ones, and what was made
	 * @param progress from 0 to 1
	 * @param word     what happened last
	 * @param hunch    what the player can expect of what is in it
	 * @param warns    true if they know that it will come to nothing
	 * @param opens    true if the player just came to it
	 */
	public record Pot(BlockPos pos, List<ItemStack> things, boolean melts, float progress, boolean hot, String word, String hunch, boolean warns, boolean opens) implements CustomPacketPayload {
		public static final Type<Pot> TYPE = new Type<>(Metals.id("crucible"));
		private static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> STACKS = ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list());
		public static final StreamCodec<RegistryFriendlyByteBuf, Pot> CODEC = StreamCodec.of((buffer, pot) -> {
			buffer.writeBlockPos(pot.pos);
			STACKS.encode(buffer, pot.things);
			buffer.writeBoolean(pot.melts);
			buffer.writeFloat(pot.progress);
			buffer.writeBoolean(pot.hot);
			buffer.writeUtf(pot.word);
			buffer.writeUtf(pot.hunch);
			buffer.writeBoolean(pot.warns);
			buffer.writeBoolean(pot.opens);
		}, buffer -> new Pot(buffer.readBlockPos(), STACKS.decode(buffer), buffer.readBoolean(), buffer.readFloat(), buffer.readBoolean(), buffer.readUtf(), buffer.readUtf(), buffer.readBoolean(), buffer.readBoolean()));

		@Override
		public Type<Pot> type() {
			return TYPE;
		}
	}

	/**
	 * What a player knows about the metals of this world.
	 *
	 * @param traits    the trait of each soft metal, or -1
	 * @param distances how far apart each two stand, or 0, row by row
	 * @param made      the names of alloys, the oldest first
	 */
	public record Known(List<Integer> traits, List<Integer> distances, List<String> made, boolean opens) implements CustomPacketPayload {
		public static final Type<Known> TYPE = new Type<>(Metals.id("metal_notes"));
		private static final StreamCodec<ByteBuf, List<Integer>> NUMBERS = ByteBufCodecs.BYTE.map(Byte::intValue, Integer::byteValue).apply(ByteBufCodecs.list());
		private static final StreamCodec<ByteBuf, List<String>> NAMES = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
		public static final StreamCodec<RegistryFriendlyByteBuf, Known> CODEC = StreamCodec.of((buffer, known) -> {
			NUMBERS.encode(buffer, known.traits);
			NUMBERS.encode(buffer, known.distances);
			NAMES.encode(buffer, known.made);
			buffer.writeBoolean(known.opens);
		}, buffer -> new Known(NUMBERS.decode(buffer), NUMBERS.decode(buffer), NAMES.decode(buffer), buffer.readBoolean()));

		static Known of(Ring ring, Assay assay, boolean opens) {
			List<Integer> traits = new ArrayList<>(), distances = new ArrayList<>();
			for (Addition a : Addition.values()) {
				traits.add(assay.knowsTrait(a) ? ring.trait(a).ordinal() : -1);
				for (Addition b : Addition.values()) {
					distances.add(assay.distance(a, b));
				}
			}
			return new Known(traits, distances, assay.made(), opens);
		}

		public Trait trait(Addition addition) {
			int trait = traits.get(addition.ordinal());
			return trait < 0 ? null : Trait.values()[trait];
		}

		public int distance(Addition a, Addition b) {
			return distances.get(a.ordinal() * Addition.values().length + b.ordinal());
		}

		@Override
		public Type<Known> type() {
			return TYPE;
		}
	}
}
