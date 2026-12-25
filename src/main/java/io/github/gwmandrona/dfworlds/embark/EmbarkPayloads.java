package io.github.gwmandrona.dfworlds.embark;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other while a player makes a new character. */
public final class EmbarkPayloads {
	private static final int LARGEST = 1 << 20;

	private EmbarkPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(Offer.TYPE, Offer.CODEC, LARGEST);
		PayloadTypeRegistry.clientboundPlay().register(Done.TYPE, Done.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Introduce.TYPE, Introduce.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SetOut.TYPE, SetOut.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AskIntroduction.TYPE, AskIntroduction.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/**
	 * Asks the player to choose.
	 *
	 * @param setting the world they are about to enter
	 * @param problem why the last choice did not work, or an empty string
	 * @param names   a name to suggest, by the civilization of the character, and at -1 for everyone else
	 */
	public record Offer(Setting setting, List<People> peoples, String problem, Map<Integer, String> names) implements CustomPacketPayload {
		public static final Type<Offer> TYPE = EmbarkPayloads.type("embark_offer");
		public static final StreamCodec<FriendlyByteBuf, Offer> CODEC = StreamCodec.of((buffer, offer) -> {
			Setting setting = offer.setting;
			buffer.writeUtf(setting.world());
			buffer.writeVarInt(setting.year());
			buffer.writeVarInt(setting.towns());
			buffer.writeVarInt(setting.ruins());
			buffer.writeVarInt(setting.beasts());
			Payloads.writeList(buffer, offer.peoples, (b, people) -> {
				b.writeVarInt(people.civId());
				b.writeUtf(people.name());
				b.writeUtf(people.race());
				Payloads.writeList(b, people.enemies(), FriendlyByteBuf::writeUtf);
				Payloads.writeList(b, people.homes(), (h, home) -> {
					h.writeVarInt(home.siteId());
					h.writeUtf(home.name());
					h.writeUtf(home.type());
					h.writeVarInt(home.people());
					h.writeInt(home.x());
					h.writeInt(home.z());
					h.writeUtf(home.about());
					h.writeUtf(home.story());
				});
			});
			buffer.writeUtf(offer.problem);
			Payloads.writeList(buffer, List.copyOf(offer.names.entrySet()), (b, name) -> {
				b.writeInt(name.getKey());
				b.writeUtf(name.getValue());
			});
		}, buffer -> new Offer(new Setting(buffer.readUtf(), buffer.readVarInt(), buffer.readVarInt(),
			buffer.readVarInt(), buffer.readVarInt()), Payloads.readList(buffer, b -> new People(b.readVarInt(), b.readUtf(), b.readUtf(),
			Payloads.readList(b, FriendlyByteBuf::readUtf), Payloads.readList(b, h -> new People.Home(h.readVarInt(), h.readUtf(), h.readUtf(),
				h.readVarInt(), h.readInt(), h.readInt(), h.readUtf(), h.readUtf())))), buffer.readUtf(),
			Payloads.readList(buffer, b -> Map.entry(b.readInt(), b.readUtf())).stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue))));

		@Override
		public Type<Offer> type() {
			return TYPE;
		}
	}

	/** The character is made, and the screen can close. */
	public record Done() implements CustomPacketPayload {
		public static final Type<Done> TYPE = EmbarkPayloads.type("embark_done");
		public static final StreamCodec<FriendlyByteBuf, Done> CODEC = StreamCodec.unit(new Done());

		@Override
		public Type<Done> type() {
			return TYPE;
		}
	}

	/** The player opened the journal's page of first steps. */
	public record AskIntroduction() implements CustomPacketPayload {
		public static final Type<AskIntroduction> TYPE = EmbarkPayloads.type("ask_introduction");
		public static final StreamCodec<FriendlyByteBuf, AskIntroduction> CODEC = StreamCodec.unit(new AskIntroduction());

		@Override
		public Type<AskIntroduction> type() {
			return TYPE;
		}
	}

	/** Who the player is and what to try first, as it stands now. */
	public record Introduce(Introduction introduction) implements CustomPacketPayload {
		public static final Type<Introduce> TYPE = EmbarkPayloads.type("introduction");
		public static final StreamCodec<FriendlyByteBuf, Introduce> CODEC = StreamCodec.of((buffer, introduce) -> {
			Payloads.writeList(buffer, introduce.introduction.past(), FriendlyByteBuf::writeUtf);
			Payloads.writeList(buffer, introduce.introduction.steps(), (b, step) -> {
				b.writeUtf(step.title());
				b.writeUtf(step.how());
				b.writeBoolean(step.done());
			});
		}, buffer -> new Introduce(new Introduction(Payloads.readList(buffer, FriendlyByteBuf::readUtf),
			Payloads.readList(buffer, b -> new Introduction.Step(b.readUtf(), b.readUtf(), b.readBoolean())))));

		@Override
		public Type<Introduce> type() {
			return TYPE;
		}
	}

	/**
	 * @param siteId the hometown, or -1 for an outsider
	 * @param name   what the character is called, or an empty string for the suggested name
	 */
	public record SetOut(int siteId, Loadout loadout, String name) implements CustomPacketPayload {
		public static final Type<SetOut> TYPE = EmbarkPayloads.type("embark_set_out");
		public static final StreamCodec<FriendlyByteBuf, SetOut> CODEC = StreamCodec.of((buffer, choice) -> {
			buffer.writeInt(choice.siteId);
			write(buffer, choice.loadout.skills());
			write(buffer, choice.loadout.goods());
			buffer.writeUtf(choice.name);
		}, buffer -> new SetOut(buffer.readInt(), new Loadout(read(buffer, Skill.class), read(buffer, Good.class)), buffer.readUtf()));

		@Override
		public Type<SetOut> type() {
			return TYPE;
		}
	}

	private static <K extends Enum<K>> void write(FriendlyByteBuf buffer, Map<K, Integer> amounts) {
		buffer.writeVarInt(amounts.size());
		amounts.forEach((key, amount) -> {
			buffer.writeEnum(key);
			buffer.writeVarInt(amount);
		});
	}

	private static <K extends Enum<K>> Map<K, Integer> read(FriendlyByteBuf buffer, Class<K> type) {
		Map<K, Integer> amounts = new EnumMap<>(type);
		int size = Math.min(buffer.readVarInt(), type.getEnumConstants().length);
		for (int i = 0; i < size; i++) {
			amounts.put(buffer.readEnum(type), buffer.readVarInt());
		}
		return amounts;
	}
}
