package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Skill;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the server tells the client for the screen during play. */
public final class HudPayloads {
	private HudPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Now.TYPE, Now.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Learned.TYPE, Learned.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Arrived.TYPE, Arrived.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/** How things stand. Sent whenever that changes. */
	public record Now(HudView view) implements CustomPacketPayload {
		public static final Type<Now> TYPE = HudPayloads.type("hud");
		public static final StreamCodec<FriendlyByteBuf, Now> CODEC = StreamCodec.of((buffer, now) -> write(buffer, now.view), buffer -> new Now(read(buffer)));

		@Override
		public Type<Now> type() {
			return TYPE;
		}
	}

	/**
	 * The player practiced a skill, and has this much experience in it now.
	 *
	 * @param promoted true if that brought them to the next rank
	 */
	public record Learned(Skill skill, int experience, boolean promoted) implements CustomPacketPayload {
		public static final Type<Learned> TYPE = HudPayloads.type("learned");
		public static final StreamCodec<FriendlyByteBuf, Learned> CODEC = StreamCodec.of((buffer, learned) -> {
			buffer.writeEnum(learned.skill);
			buffer.writeVarInt(learned.experience);
			buffer.writeBoolean(learned.promoted);
		}, buffer -> new Learned(buffer.readEnum(Skill.class), buffer.readVarInt(), buffer.readBoolean()));

		@Override
		public Type<Learned> type() {
			return TYPE;
		}
	}

	/** The player has come to a place. */
	public record Arrived(String name, String about) implements CustomPacketPayload {
		public static final Type<Arrived> TYPE = HudPayloads.type("arrived");
		public static final StreamCodec<FriendlyByteBuf, Arrived> CODEC = StreamCodec.of((buffer, arrived) -> {
			buffer.writeUtf(arrived.name);
			buffer.writeUtf(arrived.about);
		}, buffer -> new Arrived(buffer.readUtf(), buffer.readUtf()));

		@Override
		public Type<Arrived> type() {
			return TYPE;
		}
	}

	private static void write(FriendlyByteBuf buffer, HudView view) {
		HudView.Place place = view.place();
		buffer.writeUtf(place.name());
		buffer.writeUtf(place.about());
		buffer.writeUtf(place.standing());
		buffer.writeEnum(place.mood());
		buffer.writeUtf(place.season());
		Payloads.writeList(buffer, view.conditions(), (b, condition) -> {
			b.writeUtf(condition.title());
			b.writeUtf(condition.detail());
			b.writeEnum(condition.mood());
		});
		Payloads.writeList(buffer, view.goals(), (b, goal) -> {
			b.writeUtf(goal.title());
			b.writeBoolean(goal.done());
			b.writeBoolean(goal.known());
			b.writeInt(goal.x());
			b.writeInt(goal.z());
		});
		Payloads.writeList(buffer, view.party(), (b, mate) -> {
			b.writeInt(mate.entityId());
			b.writeUtf(mate.name());
			b.writeFloat(mate.health());
			b.writeFloat(mate.maxHealth());
			b.writeBoolean(mate.waiting());
			b.writeBoolean(mate.hurt());
		});
		buffer.writeUtf(view.followers());
	}

	private static HudView read(FriendlyByteBuf buffer) {
		return new HudView(new HudView.Place(buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), buffer.readEnum(HudView.Mood.class), buffer.readUtf()),
			Payloads.readList(buffer, b -> new HudView.Condition(b.readUtf(), b.readUtf(), b.readEnum(HudView.Mood.class))),
			Payloads.readList(buffer, b -> new HudView.Goal(b.readUtf(), b.readBoolean(), b.readBoolean(), b.readInt(), b.readInt())),
			Payloads.readList(buffer, b -> new HudView.Mate(b.readInt(), b.readUtf(), b.readFloat(), b.readFloat(), b.readBoolean(), b.readBoolean())),
			buffer.readUtf());
	}
}
