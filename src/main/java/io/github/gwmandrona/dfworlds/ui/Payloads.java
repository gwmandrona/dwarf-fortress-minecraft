package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about the journal and conversations. */
public final class Payloads {
	private static final int LARGEST = 4 << 20;

	private Payloads() {
	}

	static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Open.TYPE, Open.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Reply.TYPE, Reply.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Talk.TYPE, Talk.CODEC);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Contents.TYPE, Contents.CODEC, LARGEST);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Sketch.TYPE, Sketch.CODEC, LARGEST);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/** The player wants to read their journal. {@code needsMap} is false once the client has the world map. */
	public record Open(boolean needsMap) implements CustomPacketPayload {
		public static final Type<Open> TYPE = Payloads.type("open_journal");
		public static final StreamCodec<FriendlyByteBuf, Open> CODEC =
			StreamCodec.of((buffer, open) -> buffer.writeBoolean(open.needsMap), buffer -> new Open(buffer.readBoolean()));

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	public record Contents(AdventurerView view) implements CustomPacketPayload {
		public static final Type<Contents> TYPE = Payloads.type("journal");
		public static final StreamCodec<FriendlyByteBuf, Contents> CODEC =
			StreamCodec.of((buffer, contents) -> write(buffer, contents.view), buffer -> new Contents(read(buffer)));

		@Override
		public Type<Contents> type() {
			return TYPE;
		}
	}

	/** The world map, packed by {@link WorldSketch#pack()}. */
	public record Sketch(byte[] packed) implements CustomPacketPayload {
		public static final Type<Sketch> TYPE = Payloads.type("world_map");
		public static final StreamCodec<FriendlyByteBuf, Sketch> CODEC =
			StreamCodec.of((buffer, sketch) -> buffer.writeByteArray(sketch.packed), buffer -> new Sketch(buffer.readByteArray(LARGEST)));

		@Override
		public Type<Sketch> type() {
			return TYPE;
		}
	}

	/** Someone speaks. */
	public record Talk(TalkView view) implements CustomPacketPayload {
		public static final Type<Talk> TYPE = Payloads.type("talk");
		public static final StreamCodec<FriendlyByteBuf, Talk> CODEC = StreamCodec.of((buffer, talk) -> {
			TalkView view = talk.view;
			buffer.writeVarInt(view.entityId());
			buffer.writeUtf(view.speaker());
			buffer.writeUtf(view.role());
			buffer.writeUtf(view.words());
			writeList(buffer, view.replies(), (b, reply) -> {
				b.writeUtf(reply.id());
				b.writeUtf(reply.text());
			});
		}, buffer -> new Talk(new TalkView(buffer.readVarInt(), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(),
			readList(buffer, b -> new TalkView.Reply(b.readUtf(), b.readUtf())))));

		@Override
		public Type<Talk> type() {
			return TYPE;
		}
	}

	/** The player picks a reply from {@link TalkView#replies()}. */
	public record Reply(int entityId, String id) implements CustomPacketPayload {
		public static final Type<Reply> TYPE = Payloads.type("reply");
		public static final StreamCodec<FriendlyByteBuf, Reply> CODEC = StreamCodec.of((buffer, reply) -> {
			buffer.writeVarInt(reply.entityId);
			buffer.writeUtf(reply.id);
		}, buffer -> new Reply(buffer.readVarInt(), buffer.readUtf()));

		@Override
		public Type<Reply> type() {
			return TYPE;
		}
	}

	private static void write(FriendlyByteBuf buffer, AdventurerView view) {
		buffer.writeUtf(view.name());
		buffer.writeVarInt(view.year());
		buffer.writeUtf(view.place());
		for (Skill skill : Skill.values()) {
			buffer.writeVarInt(view.skills().experience(skill));
		}
		writeList(buffer, view.civilizations(), (b, c) -> {
			b.writeUtf(c.name());
			b.writeUtf(c.people());
			b.writeByte(c.score());
		});
		writeList(buffer, view.promises(), (b, p) -> {
			b.writeUtf(p.title());
			b.writeUtf(p.giver());
			b.writeUtf(p.giverPlace());
			b.writeUtf(p.plea());
			b.writeEnum(p.state());
			b.writeInt(p.placeId());
			b.writeUtf(p.direction());
		});
		writeList(buffer, view.places(), (b, p) -> {
			b.writeInt(p.id());
			b.writeUtf(p.name());
			b.writeUtf(p.type());
			b.writeUtf(p.fate());
			b.writeBoolean(p.ruined());
			b.writeBoolean(p.visited());
			b.writeInt(p.x());
			b.writeInt(p.z());
			b.writeUtf(p.direction());
			writeList(b, p.known(), FriendlyByteBuf::writeUtf);
		});
	}

	private static AdventurerView read(FriendlyByteBuf buffer) {
		String name = buffer.readUtf();
		int year = buffer.readVarInt();
		String place = buffer.readUtf();
		Map<Skill, Integer> skills = new EnumMap<>(Skill.class);
		for (Skill skill : Skill.values()) {
			skills.put(skill, buffer.readVarInt());
		}
		return new AdventurerView(name, year, place, new SkillSheet(skills),
			readList(buffer, b -> new AdventurerView.Civilization(b.readUtf(), b.readUtf(), b.readByte())),
			readList(buffer, b -> new AdventurerView.Promise(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(),
				b.readEnum(AdventurerView.State.class), b.readInt(), b.readUtf())),
			readList(buffer, b -> new AdventurerView.Place(b.readInt(), b.readUtf(), b.readUtf(), b.readUtf(), b.readBoolean(),
				b.readBoolean(), b.readInt(), b.readInt(), b.readUtf(), readList(b, FriendlyByteBuf::readUtf))));
	}

	private static <T> void writeList(FriendlyByteBuf buffer, List<T> items, BiConsumer<FriendlyByteBuf, T> writer) {
		buffer.writeVarInt(items.size());
		items.forEach(item -> writer.accept(buffer, item));
	}

	private static <T> List<T> readList(FriendlyByteBuf buffer, Function<FriendlyByteBuf, T> reader) {
		int size = buffer.readVarInt();
		List<T> items = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			items.add(reader.apply(buffer));
		}
		return items;
	}
}
