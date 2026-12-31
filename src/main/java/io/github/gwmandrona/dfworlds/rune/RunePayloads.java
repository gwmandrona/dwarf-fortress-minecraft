package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.ui.Payloads;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What the client and server say to each other about runes. A client only ever hears of what its player knows. */
public final class RunePayloads {
	private RunePayloads() {}

	public enum Page { CARVE, RUNES, STONES, RULES }

	public enum Deed {
		/** Asks for the notes. */
		NOTES,
		/** Numbers are the inlay, and then the runes. */
		CARVE, SCRAPE,
		/** A rune and what it may mean, or -1. */
		PENCIL,
		/** The runes of an inscription in the notes. */
		ALOUD
	}

	public record Act(Deed deed, Optional<BlockPos> stone, List<Integer> numbers) implements CustomPacketPayload {
		public static final Type<Act> TYPE = new Type<>(Runes.id("rune_act"));
		private static final int MOST = 8;
		public static final StreamCodec<FriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeEnum(act.deed);
			buffer.writeOptional(act.stone, (b, pos) -> b.writeBlockPos(pos));
			Payloads.writeList(buffer, act.numbers, FriendlyByteBuf::writeVarInt);
		}, buffer -> new Act(buffer.readEnum(Deed.class), buffer.readOptional(b -> b.readBlockPos()), Payloads.readList(buffer, FriendlyByteBuf::readVarInt)));

		public Act {
			numbers = List.copyOf(numbers.subList(0, Math.min(MOST, numbers.size())));
		}

		@Override
		public Type<Act> type() { return TYPE; }
	}

	/**
	 * What a player knows.
	 *
	 * @param candidates for each sign what it can still mean, as bits. 0 if the player has never seen it.
	 * @param pencil     for each sign what they think it means, or -1
	 * @param direction  empty if they do not know it. Otherwise {@link Script#outwardFirst()}.
	 * @param rules      sentences about what they found out besides that
	 * @param feuds      for each power what it hates, or -1
	 * @param room       how many runes they can put on one thing
	 */
	public record Known(List<String> names, List<Integer> candidates, List<Integer> pencil, Optional<Boolean> direction, List<String> rules, List<Integer> feuds, List<Clue> clues, int room) implements CustomPacketPayload {
		public static final Type<Known> TYPE = new Type<>(Runes.id("runes_known"));
		public static final StreamCodec<FriendlyByteBuf, Known> CODEC = StreamCodec.of((buffer, known) -> {
			Payloads.writeList(buffer, known.names, FriendlyByteBuf::writeUtf);
			Payloads.writeList(buffer, known.candidates, FriendlyByteBuf::writeVarInt);
			Payloads.writeList(buffer, known.pencil, FriendlyByteBuf::writeVarInt);
			buffer.writeOptional(known.direction, FriendlyByteBuf::writeBoolean);
			Payloads.writeList(buffer, known.rules, FriendlyByteBuf::writeUtf);
			Payloads.writeList(buffer, known.feuds, FriendlyByteBuf::writeVarInt);
			Payloads.writeList(buffer, known.clues, (b, clue) -> {
				b.writeUtf(clue.title());
				Payloads.writeList(b, clue.signs(), FriendlyByteBuf::writeVarInt);
				Payloads.writeList(b, clue.named().stream().map(Sense::ordinal).toList(), FriendlyByteBuf::writeVarInt);
				b.writeUtf(clue.words());
			});
			buffer.writeVarInt(known.room);
		}, buffer -> new Known(Payloads.readList(buffer, FriendlyByteBuf::readUtf), Payloads.readList(buffer, FriendlyByteBuf::readVarInt), Payloads.readList(buffer, FriendlyByteBuf::readVarInt), buffer.readOptional(FriendlyByteBuf::readBoolean),
			Payloads.readList(buffer, FriendlyByteBuf::readUtf), Payloads.readList(buffer, FriendlyByteBuf::readVarInt), Payloads.readList(buffer, b -> new Clue(b.readUtf(), Payloads.readList(b, FriendlyByteBuf::readVarInt),
				Payloads.readList(b, FriendlyByteBuf::readVarInt).stream().map(n -> Sense.values()[n]).toList(), b.readUtf())), buffer.readVarInt()));

		static Known of(Script script, Cipher cipher, int room) {
			List<Integer> candidates = new ArrayList<>(), pencil = new ArrayList<>(), feuds = new ArrayList<>();
			for (int sign = 0; sign < Script.SIGNS; sign++) {
				candidates.add(cipher.seen().contains(sign) ? cipher.candidates(sign).stream().mapToInt(s -> 1 << s.ordinal()).sum() : 0);
				pencil.add(cipher.pencilled(sign) == null ? -1 : cipher.pencilled(sign).ordinal());
			}
			List<String> rules = new ArrayList<>();
			if (cipher.knowsDirection()) rules.add(Runebook.direction(script));
			for (Sense power : Sense.of(Sense.Kind.POWER)) {
				Sense foe = script.foe(power);
				feuds.add(cipher.knowsFeud(power) ? foe.ordinal() : -1);
				if (cipher.knowsFeud(power) && power.ordinal() < foe.ordinal()) rules.add(power.title() + " and " + foe.word() + " hate each other.");
			}
			for (Sense power : Sense.of(Sense.Kind.POWER)) if (cipher.knowsToll(power)) rules.add("Unpaid, " + power.word() + " takes " + script.toll(power).word() + ".");
			for (Great word : cipher.words()) rules.add(word.title() + ": " + word.words() + ".");
			return new Known(IntStream.range(0, Script.SIGNS).mapToObj(sign -> cipher.seen().contains(sign) ? script.name(sign) : "").toList(), candidates, pencil, cipher.knowsDirection() ? Optional.of(script.outwardFirst()) : Optional.empty(), rules, feuds, cipher.clues(), room);
		}

		public boolean isSeen(int sign) { return candidates.get(sign) != 0; }

		public List<Sense> candidatesOf(int sign) { return java.util.Arrays.stream(Sense.values()).filter(s -> (candidates.get(sign) & 1 << s.ordinal()) != 0).toList(); }

		/** Null if it is not certain. */
		public Sense known(int sign) { return Integer.bitCount(candidates.get(sign)) == 1 ? candidatesOf(sign).getFirst() : null; }

		/** What the player thinks it means, or null. */
		public Sense guess(int sign) { return pencil.get(sign) < 0 ? null : Sense.values()[pencil.get(sign)]; }

		public boolean knowsAll(List<Integer> signs) { return signs.stream().allMatch(s -> known(s) != null); }

		@Override
		public Type<Known> type() { return TYPE; }
	}

	/**
	 * Opens the screen, or tells an open one what is on the bench.
	 *
	 * @param stone where the runestone is, if it is one
	 * @param thing what can be carved, or nothing
	 * @param signs what is carved into it
	 * @param word  what happened last
	 */
	public record Show(Page page, Optional<BlockPos> stone, ItemStack thing, List<Integer> signs, String word) implements CustomPacketPayload {
		public static final Type<Show> TYPE = new Type<>(Runes.id("runes_show"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> {
			buffer.writeEnum(show.page);
			buffer.writeOptional(show.stone, (b, pos) -> b.writeBlockPos(pos));
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, show.thing);
			Payloads.writeList(buffer, show.signs, FriendlyByteBuf::writeVarInt);
			buffer.writeUtf(show.word);
		}, buffer -> new Show(buffer.readEnum(Page.class), buffer.readOptional(b -> b.readBlockPos()), ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), Payloads.readList(buffer, FriendlyByteBuf::readVarInt), buffer.readUtf()));

		@Override
		public Type<Show> type() { return TYPE; }
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Known.TYPE, Known.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (act, context) -> Workbench.act(context.player(), act));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> send(handler.player)));
	}

	static boolean canShow(ServerPlayer player) { return ServerPlayNetworking.canSend(player, Show.TYPE); }

	static void send(ServerPlayer player) {
		if (canShow(player)) ServerPlayNetworking.send(player, Known.of(Runes.script(player.level()), Runebook.of(player), Workbench.room(player)));
	}

	/** Opens the notes. */
	static void show(ServerPlayer player, Page page) {
		send(player);
		if (canShow(player)) ServerPlayNetworking.send(player, new Show(page, Optional.empty(), ItemStack.EMPTY, List.of(), ""));
	}
}
