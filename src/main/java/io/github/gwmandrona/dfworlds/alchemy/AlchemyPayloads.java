package io.github.gwmandrona.dfworlds.alchemy;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What the client and server say to each other about alchemy. A client only ever hears of what its player knows. */
public final class AlchemyPayloads {
	private AlchemyPayloads() {}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Still.TYPE, Still.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Known.TYPE, Known.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}

	/** Something that the player does at the alembic, or with their notes. */
	public enum Deed {
		/** Puts in one of what is in this slot of the pack. */
		PUT,
		/** Takes out a substance by its place, or with {@link Rules#MOST} what it is boiled with. */
		TAKE_OUT,
		LIGHT, BELLOWS, DAMPER, COLLECT,
		/** Tastes what is in this slot of the pack. */
		TASTE,
		/** Pencils in which essence an item could have, or rubs it out with -1. */
		GUESS,
		/** Puts in the same as in this trial. */
		REPEAT, LEAVE,
		/** Asks for the notes, away from any alembic. */
		NOTES
	}

	/** @param item only for guesses */
	public record Act(BlockPos pos, Deed deed, int number, String item) implements CustomPacketPayload {
		public static final Type<Act> TYPE = new Type<>(Alchemy.id("alchemy_act"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeBlockPos(act.pos);
			buffer.writeEnum(act.deed);
			buffer.writeVarInt(act.number + 1);
			buffer.writeUtf(act.item, 100);
		}, buffer -> new Act(buffer.readBlockPos(), buffer.readEnum(Deed.class), buffer.readVarInt() - 1, buffer.readUtf(100)));

		@Override
		public Type<Act> type() { return TYPE; }
	}

	/**
	 * What an alembic looks like now.
	 *
	 * @param heat    and fire from 0 to 100
	 * @param work    how much is done, from 0 to 1
	 * @param right   how hot it has to be, or -1 as long as the player does not know
	 * @param width   how far it may be off
	 * @param first   the essence whose smoke is strongest, or -1
	 * @param word    what happened last
	 * @param hunch   what the player can expect of what is in it, or an empty string
	 * @param opens   true if the player just came to it
	 */
	public record Still(BlockPos pos, ItemStack base, List<ItemStack> parts, ItemStack made, boolean lit, float fire, float heat, float work, Fire.Look look, int right, float width, int first, int second,
			String word, String hunch, boolean sure, boolean opens) implements CustomPacketPayload {
		public static final Type<Still> TYPE = new Type<>(Alchemy.id("alembic"));
		private static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> STACKS = ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list());
		public static final StreamCodec<RegistryFriendlyByteBuf, Still> CODEC = StreamCodec.of((buffer, s) -> {
			buffer.writeBlockPos(s.pos);
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, s.base);
			STACKS.encode(buffer, s.parts);
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, s.made);
			buffer.writeBoolean(s.lit);
			buffer.writeFloat(s.fire);
			buffer.writeFloat(s.heat);
			buffer.writeFloat(s.work);
			buffer.writeEnum(s.look);
			buffer.writeByte(s.right);
			buffer.writeFloat(s.width);
			buffer.writeByte(s.first);
			buffer.writeByte(s.second);
			buffer.writeUtf(s.word);
			buffer.writeUtf(s.hunch);
			buffer.writeBoolean(s.sure);
			buffer.writeBoolean(s.opens);
		}, b -> new Still(b.readBlockPos(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), STACKS.decode(b), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readBoolean(), b.readFloat(), b.readFloat(), b.readFloat(),
			b.readEnum(Fire.Look.class), b.readByte(), b.readFloat(), b.readByte(), b.readByte(), b.readUtf(), b.readUtf(), b.readBoolean(), b.readBoolean()));

		@Override
		public Type<Still> type() { return TYPE; }
	}

	/** An essence as far as the player knows it. The numbers are -1 for what they do not know. */
	public record Lore(String name, int color, int virtue, int temper, int opposite, int heat) {}

	/**
	 * A player's notes.
	 *
	 * @param natures the essence of each family, or -1
	 * @param held    the essence of each substance that they know
	 * @param tastes  how often they still can taste something today
	 * @param opens   true if they want to read them now
	 */
	public record Known(List<Lore> essences, List<Integer> natures, Map<String, Integer> held, Map<String, Integer> guesses, List<Trial> trials, int tastes, boolean opens) implements CustomPacketPayload {
		public static final Type<Known> TYPE = new Type<>(Alchemy.id("alchemy_notes"));
		private static final StreamCodec<ByteBuf, Integer> SMALL = ByteBufCodecs.BYTE.map(Byte::intValue, Integer::byteValue);
		private static final StreamCodec<ByteBuf, List<Lore>> LORE = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Lore::name, ByteBufCodecs.INT, Lore::color, SMALL, Lore::virtue, SMALL, Lore::temper, SMALL, Lore::opposite, SMALL, Lore::heat, Lore::new).apply(ByteBufCodecs.list());
		private static final StreamCodec<ByteBuf, List<Integer>> NUMBERS = SMALL.apply(ByteBufCodecs.list());
		private static final StreamCodec<ByteBuf, Map<String, Integer>> BY_ITEM = ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, SMALL);
		private static final StreamCodec<ByteBuf, List<Trial>> TRIALS = ByteBufCodecs.STRING_UTF8.map(text -> Trial.read(text).orElseThrow(), Trial::write).apply(ByteBufCodecs.list());
		public static final StreamCodec<RegistryFriendlyByteBuf, Known> CODEC = StreamCodec.of((buffer, k) -> {
			LORE.encode(buffer, k.essences);
			NUMBERS.encode(buffer, k.natures);
			BY_ITEM.encode(buffer, k.held);
			BY_ITEM.encode(buffer, k.guesses);
			TRIALS.encode(buffer, k.trials);
			buffer.writeVarInt(k.tastes);
			buffer.writeBoolean(k.opens);
		}, buffer -> new Known(LORE.decode(buffer), NUMBERS.decode(buffer), BY_ITEM.decode(buffer), BY_ITEM.decode(buffer), TRIALS.decode(buffer), buffer.readVarInt(), buffer.readBoolean()));

		@Override
		public Type<Known> type() { return TYPE; }
	}

	private static Known known(ServerPlayer player, boolean opens) {
		Rules rules = Alchemy.rules(player.level());
		Notes notes = Notebook.of(player);
		List<Lore> essences = new java.util.ArrayList<>();
		for (int e = 0; e < Rules.ESSENCES; e++) {
			essences.add(new Lore(rules.essence(e).name(), rules.essence(e).color(), notes.knows(Notes.Kind.VIRTUE, e) ? rules.virtue(e).ordinal() : -1, notes.knows(Notes.Kind.TEMPER, e) ? rules.temper(e).ordinal() : -1,
				notes.knows(Notes.Kind.OPPOSITE, e) ? rules.opposite(e) : -1, notes.knows(Notes.Kind.HEAT, e) ? rules.heat(e) : -1));
		}
		Map<String, Integer> held = new HashMap<>();
		for (Substance s : Substance.ALL) if (notes.knows(Notes.Fact.of(s))) held.put(s.item(), rules.essence(s));
		return new Known(essences, java.util.Arrays.stream(Family.values()).map(f -> notes.knows(Notes.Fact.of(f)) ? rules.nature(f) : -1).toList(), held, notes.guesses(), notes.trials(), Workbench.tastesLeft(player, notes), opens);
	}

	static void sendNotes(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, Known.TYPE)) ServerPlayNetworking.send(player, known(player, false));
	}

	/** Opens the notes on the player's screen. */
	static void showNotes(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, Known.TYPE)) ServerPlayNetworking.send(player, known(player, true));
	}
}
