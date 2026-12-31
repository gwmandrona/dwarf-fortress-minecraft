package io.github.gwmandrona.dfworlds.fighting;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** What the client and server say to each other about moves and styles. */
public final class FightingPayloads {
	private static final float STEP = 0.04F;

	private FightingPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Focus.TYPE, Focus.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Known.TYPE, Known.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Call.TYPE, Call.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Cue.TYPE, Cue.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Use.TYPE, Use.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Choose.TYPE, Choose.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Use.TYPE, (use, context) -> Techniques.request(context.player(), use.other()));
		ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (ask, context) -> show(context.player(), true));
		ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE, (choose, context) -> choose(context.player(), choose));
	}

	/** A player wants to use the first or the other move. */
	public record Use(boolean other) implements CustomPacketPayload {
		public static final Type<Use> TYPE = new Type<>(Fighting.id("use_move"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Use::other, Use::new);

		@Override
		public Type<Use> type() {
			return TYPE;
		}
	}

	/** Which of the three places of a weapon something goes to. */
	public enum Place { FIRST, SECOND, STANCE }

	/** @param what number of the move or stance, or -1 for nothing */
	public record Choose(Weapon weapon, Place place, int what) implements CustomPacketPayload {
		public static final Type<Choose> TYPE = new Type<>(Fighting.id("choose_move"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.of((buffer, choose) -> {
			buffer.writeEnum(choose.weapon);
			buffer.writeEnum(choose.place);
			buffer.writeVarInt(choose.what + 1);
		}, buffer -> new Choose(buffer.readEnum(Weapon.class), buffer.readEnum(Place.class), buffer.readVarInt() - 1));

		@Override
		public Type<Choose> type() {
			return TYPE;
		}
	}

	/** The player wants to see the page. */
	public record Ask() implements CustomPacketPayload {
		public static final Type<Ask> TYPE = new Type<>(Fighting.id("ask_moves"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	public record Focus(float focus) implements CustomPacketPayload {
		public static final Type<Focus> TYPE = new Type<>(Fighting.id("focus"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Focus> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Focus::focus, Focus::new);

		@Override
		public Type<Focus> type() {
			return TYPE;
		}
	}

	/** A few words by the crosshair. */
	public record Call(String words, int color) implements CustomPacketPayload {
		public static final Type<Call> TYPE = new Type<>(Fighting.id("call"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Call> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Call::words, ByteBufCodecs.INT, Call::color, Call::new);

		@Override
		public Type<Call> type() {
			return TYPE;
		}
	}

	/**
	 * An enemy is about to use a move.
	 *
	 * @param advice true if the player still has to learn what the sign means
	 */
	public record Cue(int entity, Sign sign, String move, int ticks, boolean advice) implements CustomPacketPayload {
		public static final Type<Cue> TYPE = new Type<>(Fighting.id("cue"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Cue> CODEC = StreamCodec.of((buffer, cue) -> {
			buffer.writeVarInt(cue.entity);
			buffer.writeEnum(cue.sign);
			buffer.writeUtf(cue.move);
			buffer.writeVarInt(cue.ticks);
			buffer.writeBoolean(cue.advice);
		}, buffer -> new Cue(buffer.readVarInt(), buffer.readEnum(Sign.class), buffer.readUtf(), buffer.readVarInt(), buffer.readBoolean()));

		@Override
		public Type<Cue> type() {
			return TYPE;
		}
	}

	/**
	 * A style that the player has heard of.
	 *
	 * @param founder  their name
	 * @param people   such as "dwarves"
	 * @param where    where it is taught, and how to get there
	 * @param teacher  who teaches it now, or an empty string
	 * @param lessons  how many the player had
	 * @param task     what comes next
	 * @param ready    true if the next lesson is waiting
	 */
	public record Style(String title, Weapon weapon, Move first, Stance stance, Move second, String founder, String people, String where, String teacher, String tale, int lessons, String task, boolean ready) {
		private static final StreamCodec<RegistryFriendlyByteBuf, Style> CODEC = StreamCodec.of((buffer, s) -> {
			buffer.writeUtf(s.title);
			buffer.writeEnum(s.weapon);
			buffer.writeEnum(s.first);
			buffer.writeEnum(s.stance);
			buffer.writeEnum(s.second);
			buffer.writeUtf(s.founder);
			buffer.writeUtf(s.people);
			buffer.writeUtf(s.where);
			buffer.writeUtf(s.teacher);
			buffer.writeUtf(s.tale);
			buffer.writeVarInt(s.lessons);
			buffer.writeUtf(s.task);
			buffer.writeBoolean(s.ready);
		}, b -> new Style(b.readUtf(), b.readEnum(Weapon.class), b.readEnum(Move.class), b.readEnum(Stance.class), b.readEnum(Move.class), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readUtf(), b.readBoolean()));
	}

	/** Everything on the page. @param opens true if the player wants to see it now */
	public record Known(Training training, List<Style> styles, boolean opens) implements CustomPacketPayload {
		public static final Type<Known> TYPE = new Type<>(Fighting.id("moves"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Known> CODEC = StreamCodec.composite(ByteBufCodecs.fromCodecWithRegistries(Fighting.CODEC), Known::training,
			Style.CODEC.apply(ByteBufCodecs.list()), Known::styles, ByteBufCodecs.BOOL, Known::opens, Known::new);

		@Override
		public Type<Known> type() {
			return TYPE;
		}
	}

	private static void choose(ServerPlayer player, Choose choose) {
		int what = choose.what();
		Fighting.change(player, training -> {
			if (choose.place() == Place.STANCE) {
				if (what < Stance.values().length) {
					training.choose(choose.weapon(), what < 0 ? null : Stance.values()[what]);
				}
			} else if (what < Move.values().length) {
				training.choose(choose.weapon(), choose.place() == Place.SECOND, what < 0 ? null : Move.values()[what]);
			}
		});
	}

	static void show(ServerPlayer player, boolean opens) {
		if (ServerPlayNetworking.canSend(player, Known.TYPE)) {
			ServerPlayNetworking.send(player, new Known(Fighting.of(player), Masters.styles(player), opens));
			Combatants.of(player).untold = false;
		}
	}

	/** Called every tick. */
	static void tell(ServerPlayer player, Combatants.State state) {
		if (state.untold && player.tickCount % 5 == 0) {
			show(player, false);
		}
		if (Math.abs(state.focus - state.told) >= STEP || state.told != state.focus && state.focus % 1 == 0) {
			state.told = state.focus;
			if (ServerPlayNetworking.canSend(player, Focus.TYPE)) {
				ServerPlayNetworking.send(player, new Focus(state.focus));
			}
		}
	}

	static void call(ServerPlayer player, String words, int color) {
		if (ServerPlayNetworking.canSend(player, Call.TYPE)) {
			ServerPlayNetworking.send(player, new Call(words, color));
		}
	}

	static void cue(ServerPlayer player, Entity foe, Move move, int ticks) {
		if (ServerPlayNetworking.canSend(player, Cue.TYPE)) {
			ServerPlayNetworking.send(player, new Cue(foe.getId(), move.sign(), move.title(), ticks, Fighting.peek(player).needsAdvice(move.sign())));
		}
	}
}
