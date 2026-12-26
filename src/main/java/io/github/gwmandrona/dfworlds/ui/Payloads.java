package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.society.Lineage;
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
		PayloadTypeRegistry.serverboundPlay().register(Order.TYPE, Order.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SaveMarker.TYPE, SaveMarker.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RemoveMarker.TYPE, RemoveMarker.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Talk.TYPE, Talk.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Marks.TYPE, Marks.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Nearby.TYPE, Nearby.CODEC);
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

	/**
	 * What the compass points to.
	 *
	 * @param world tells the worlds of one server apart, or is empty in a level that was not made from an export
	 */
	public record Marks(String world, List<CompassMark> marks) implements CustomPacketPayload {
		/** The name of every world that has a compass but no map, because all of it is under one roof. */
		public static final String UNMAPPED = "underworld";
		public static final Type<Marks> TYPE = Payloads.type("compass");
		public static final StreamCodec<FriendlyByteBuf, Marks> CODEC = StreamCodec.of((buffer, marks) -> {
			buffer.writeUtf(marks.world);
			writeList(buffer, marks.marks, (b, mark) -> {
				b.writeUtf(mark.name());
				b.writeInt(mark.rgb());
				b.writeInt(mark.x());
				b.writeInt(mark.y());
				b.writeInt(mark.z());
			});
		}, buffer -> new Marks(buffer.readUtf(),
			readList(buffer, b -> new CompassMark(b.readUtf(), b.readInt(), b.readInt(), b.readInt(), b.readInt()))));

		@Override
		public Type<Marks> type() {
			return TYPE;
		}
	}

	/** Who is near the player. Sent whenever that changes. */
	public record Nearby(List<Sighting> sightings) implements CustomPacketPayload {
		public static final Type<Nearby> TYPE = Payloads.type("nearby");
		public static final StreamCodec<FriendlyByteBuf, Nearby> CODEC = StreamCodec.of(
			(buffer, nearby) -> writeList(buffer, nearby.sightings, (b, sighting) -> {
				b.writeVarInt(sighting.entityId());
				b.writeEnum(sighting.kind());
			}), buffer -> new Nearby(readList(buffer, b -> new Sighting(b.readVarInt(), b.readEnum(Sighting.Kind.class)))));

		@Override
		public Type<Nearby> type() {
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

	/** The player tells a companion what to do. The journal is sent again in answer. */
	public record Order(int figureId, AdventurerView.Order order) implements CustomPacketPayload {
		public static final Type<Order> TYPE = Payloads.type("order");
		public static final StreamCodec<FriendlyByteBuf, Order> CODEC = StreamCodec.of((buffer, order) -> {
			buffer.writeVarInt(order.figureId);
			buffer.writeEnum(order.order);
		}, buffer -> new Order(buffer.readVarInt(), buffer.readEnum(AdventurerView.Order.class)));

		@Override
		public Type<Order> type() {
			return TYPE;
		}
	}

	/** The player added or changed a marker on the map. The server picks its height, and sends the journal again in answer. */
	public record SaveMarker(MapMarker marker) implements CustomPacketPayload {
		public static final Type<SaveMarker> TYPE = Payloads.type("save_marker");
		public static final StreamCodec<FriendlyByteBuf, SaveMarker> CODEC = StreamCodec.of((buffer, save) -> write(buffer, save.marker), buffer -> new SaveMarker(readMarker(buffer)));

		@Override
		public Type<SaveMarker> type() {
			return TYPE;
		}
	}

	/** The player took a marker off the map. The journal is sent again in answer. */
	public record RemoveMarker(int id) implements CustomPacketPayload {
		public static final Type<RemoveMarker> TYPE = Payloads.type("remove_marker");
		public static final StreamCodec<FriendlyByteBuf, RemoveMarker> CODEC = StreamCodec.of((buffer, remove) -> buffer.writeVarInt(remove.id), buffer -> new RemoveMarker(buffer.readVarInt()));

		@Override
		public Type<RemoveMarker> type() {
			return TYPE;
		}
	}

	private static void write(FriendlyByteBuf buffer, MapMarker marker) {
		buffer.writeInt(marker.id());
		buffer.writeUtf(marker.name());
		buffer.writeInt(marker.x());
		buffer.writeInt(marker.y());
		buffer.writeInt(marker.z());
		buffer.writeEnum(marker.color());
		buffer.writeBoolean(marker.followed());
	}

	private static MapMarker readMarker(FriendlyByteBuf buffer) {
		return new MapMarker(buffer.readInt(), buffer.readUtf(), buffer.readInt(), buffer.readInt(), buffer.readInt(),
			buffer.readEnum(MapMarker.Color.class), buffer.readBoolean());
	}

	private static void write(FriendlyByteBuf buffer, SkillSheet skills) {
		for (Skill skill : Skill.values()) {
			buffer.writeVarInt(skills.experience(skill));
		}
	}

	private static SkillSheet readSkills(FriendlyByteBuf buffer) {
		Map<Skill, Integer> skills = new EnumMap<>(Skill.class);
		for (Skill skill : Skill.values()) {
			skills.put(skill, buffer.readVarInt());
		}
		return new SkillSheet(skills);
	}

	private static void write(FriendlyByteBuf buffer, AdventurerView view) {
		buffer.writeUtf(view.name());
		buffer.writeUtf(view.origin());
		buffer.writeVarInt(view.year());
		buffer.writeUtf(view.place());
		write(buffer, view.skills());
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
		writeList(buffer, view.party(), (b, c) -> {
			b.writeVarInt(c.figureId());
			b.writeInt(c.entityId());
			b.writeUtf(c.name());
			b.writeUtf(c.people());
			b.writeEnum(c.reach());
			b.writeBoolean(c.waiting());
			b.writeFloat(c.health());
			b.writeFloat(c.maxHealth());
			b.writeVarInt(c.armor());
			b.writeUtf(c.direction());
			write(b, c.skills());
			writeList(b, c.gear(), (each, gear) -> {
				each.writeUtf(gear.item());
				each.writeUtf(gear.name());
				each.writeBoolean(gear.lent());
			});
			b.writeUtf(c.wounds());
		});
		writeList(buffer, view.markers(), Payloads::write);
		write(buffer, view.borders());
		writeList(buffer, view.people(), (b, p) -> {
			b.writeVarInt(p.figureId());
			b.writeInt(p.entityId());
			b.writeUtf(p.name());
			b.writeUtf(p.people());
			b.writeUtf(p.direction());
			b.writeBoolean(p.alive());
			b.writeUtf(p.mood());
			b.writeByte(p.friendship());
			b.writeUtf(p.met());
			b.writeUtf(p.likes());
			writeList(b, p.ties(), FriendlyByteBuf::writeUtf);
			writeList(b, p.memories(), FriendlyByteBuf::writeUtf);
			b.writeUtf(p.age());
			writeList(b, p.family(), (each, relative) -> {
				each.writeByte(relative.generation());
				each.writeUtf(relative.name());
				each.writeUtf(relative.relation());
				each.writeUtf(relative.detail());
				each.writeBoolean(relative.alive());
			});
		});
		AdventurerView.Inquiry inquiry = view.inquiry();
		buffer.writeBoolean(inquiry != null);
		if (inquiry != null) {
			buffer.writeUtf(inquiry.title());
			writeList(buffer, inquiry.links(), FriendlyByteBuf::writeUtf);
			buffer.writeUtf(inquiry.wanted());
			buffer.writeUtf(inquiry.town());
			buffer.writeUtf(inquiry.direction());
			writeList(buffer, inquiry.clues(), FriendlyByteBuf::writeUtf);
			buffer.writeVarInt(inquiry.asked());
			buffer.writeVarInt(inquiry.people());
			buffer.writeUtf(inquiry.motive());
		}
	}

	private static AdventurerView read(FriendlyByteBuf buffer) {
		String name = buffer.readUtf();
		String origin = buffer.readUtf();
		int year = buffer.readVarInt();
		String place = buffer.readUtf();
		return new AdventurerView(name, origin, year, place, readSkills(buffer),
			readList(buffer, b -> new AdventurerView.Civilization(b.readUtf(), b.readUtf(), b.readByte())),
			readList(buffer, b -> new AdventurerView.Promise(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(),
				b.readEnum(AdventurerView.State.class), b.readInt(), b.readUtf())),
			readList(buffer, b -> new AdventurerView.Place(b.readInt(), b.readUtf(), b.readUtf(), b.readUtf(), b.readBoolean(),
				b.readBoolean(), b.readInt(), b.readInt(), b.readUtf(), readList(b, FriendlyByteBuf::readUtf))),
			readList(buffer, b -> new AdventurerView.Companion(b.readVarInt(), b.readInt(), b.readUtf(), b.readUtf(),
				b.readEnum(AdventurerView.Reach.class), b.readBoolean(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readUtf(),
				readSkills(b), readList(b, each -> new AdventurerView.Gear(each.readUtf(), each.readUtf(), each.readBoolean())), b.readUtf())),
			readList(buffer, Payloads::readMarker),
			readBorders(buffer),
			readList(buffer, b -> new AdventurerView.Person(b.readVarInt(), b.readInt(), b.readUtf(), b.readUtf(), b.readUtf(), b.readBoolean(),
				b.readUtf(), b.readByte(), b.readUtf(), b.readUtf(), readList(b, FriendlyByteBuf::readUtf), readList(b, FriendlyByteBuf::readUtf), b.readUtf(),
				readList(b, each -> new Lineage.Relative(each.readByte(), each.readUtf(), each.readUtf(), each.readUtf(), each.readBoolean())))),
			buffer.readBoolean() ? new AdventurerView.Inquiry(buffer.readUtf(), readList(buffer, FriendlyByteBuf::readUtf), buffer.readUtf(), buffer.readUtf(),
				buffer.readUtf(), readList(buffer, FriendlyByteBuf::readUtf), buffer.readVarInt(), buffer.readVarInt(), buffer.readUtf()) : null);
	}

	static void write(FriendlyByteBuf buffer, Borders borders) {
		buffer.writeVarInt(borders.width());
		buffer.writeVarInt(borders.height());
		writeList(buffer, borders.realms(), (b, realm) -> {
			b.writeUtf(realm.name());
			b.writeInt(realm.rgb());
		});
		// Shifted by one, because a small number takes one byte and -1 takes five.
		writeList(buffer, borders.runs(), (b, run) -> b.writeVarInt(run + 1));
	}

	static Borders readBorders(FriendlyByteBuf buffer) {
		return new Borders(buffer.readVarInt(), buffer.readVarInt(), readList(buffer, b -> new Borders.Realm(b.readUtf(), b.readInt())),
			readList(buffer, b -> b.readVarInt() - 1));
	}

	public static <T> void writeList(FriendlyByteBuf buffer, List<T> items, BiConsumer<FriendlyByteBuf, T> writer) {
		buffer.writeVarInt(items.size());
		items.forEach(item -> writer.accept(buffer, item));
	}

	public static <T> List<T> readList(FriendlyByteBuf buffer, Function<FriendlyByteBuf, T> reader) {
		int size = buffer.readVarInt();
		List<T> items = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			items.add(reader.apply(buffer));
		}
		return items;
	}
}
