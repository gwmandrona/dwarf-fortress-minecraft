package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.property.Valuation.Reason;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about land and houses. The server sends everything again after each deal. */
public final class PropertyPayloads {
	private static final int LONGEST = 64;

	private PropertyPayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Outline.TYPE, Outline.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/** What can be done about a piece of land or a house. */
	public enum Verb {
		BUY, SELL, BUILD, RANSOM,
		/** Outlines it in the world for a while. */
		SHOW
	}

	/** @param problem why it cannot be done now, or an empty string */
	public record Choice(Verb verb, int copper, String problem) {
	}

	/**
	 * Land or a house on the list. Its middle is in blocks from the centre of the town.
	 *
	 * @param own     true if it belongs to the player already
	 * @param about   where it is, and anything else worth knowing
	 * @param base    in copper, before the reasons
	 * @param reasons why it costs more or less
	 */
	public record Lot(String id, boolean own, Holding.Kind kind, String about, int x, int z, int reachX, int reachZ, int base, List<Reason> reasons, List<Choice> choices) {
	}

	/** Something that stands in town, for the map. */
	public record Building(int x, int z, int reachX, int reachZ, boolean isHome) {
	}

	/**
	 * Everything on the screen.
	 *
	 * @param seller the entity id of whoever the player talks to
	 * @param title  the name of the town
	 * @param note   who sells here, and how the town fares
	 * @param answer to what the player just did, or an empty string
	 * @param wall   blocks from the centre to the wall, or 0 if there is none
	 * @param youX   where the player stands, from the centre
	 */
	public record Show(int seller, String title, String note, String answer, int wall, int youX, int youZ, List<Building> buildings, List<Lot> lots) implements CustomPacketPayload {
		public static final Type<Show> TYPE = PropertyPayloads.type("property");
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> {
			buffer.writeVarInt(show.seller);
			buffer.writeUtf(show.title);
			buffer.writeUtf(show.note);
			buffer.writeUtf(show.answer);
			buffer.writeVarInt(show.wall);
			buffer.writeInt(show.youX);
			buffer.writeInt(show.youZ);
			Payloads.writeList(buffer, show.buildings, (b, building) -> {
				b.writeShort(building.x);
				b.writeShort(building.z);
				b.writeVarInt(building.reachX);
				b.writeVarInt(building.reachZ);
				b.writeBoolean(building.isHome);
			});
			Payloads.writeList(buffer, show.lots, (b, lot) -> {
				b.writeUtf(lot.id);
				b.writeBoolean(lot.own);
				b.writeEnum(lot.kind);
				b.writeUtf(lot.about);
				b.writeShort(lot.x);
				b.writeShort(lot.z);
				b.writeVarInt(lot.reachX);
				b.writeVarInt(lot.reachZ);
				b.writeVarInt(lot.base);
				Payloads.writeList(b, lot.reasons, (c, reason) -> {
					c.writeUtf(reason.words());
					c.writeInt(reason.percent());
				});
				Payloads.writeList(b, lot.choices, (c, choice) -> {
					c.writeEnum(choice.verb);
					c.writeVarInt(choice.copper);
					c.writeUtf(choice.problem);
				});
			});
		}, buffer -> new Show(buffer.readVarInt(), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), buffer.readVarInt(), buffer.readInt(), buffer.readInt(),
			Payloads.readList(buffer, b -> new Building(b.readShort(), b.readShort(), b.readVarInt(), b.readVarInt(), b.readBoolean())),
			Payloads.readList(buffer, b -> new Lot(b.readUtf(), b.readBoolean(), b.readEnum(Holding.Kind.class), b.readUtf(), b.readShort(), b.readShort(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
				Payloads.readList(b, c -> new Reason(c.readUtf(), c.readInt())),
				Payloads.readList(b, c -> new Choice(c.readEnum(Verb.class), c.readVarInt(), c.readUtf()))))));

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}

	/** An area to outline in the world for a while. @param own true if it is the player's */
	public record Outline(boolean own, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) implements CustomPacketPayload {
		public static final Type<Outline> TYPE = PropertyPayloads.type("property_outline");
		public static final StreamCodec<FriendlyByteBuf, Outline> CODEC = StreamCodec.of((buffer, o) -> {
			buffer.writeBoolean(o.own);
			for (int each : new int[]{o.minX, o.minY, o.minZ, o.maxX, o.maxY, o.maxZ}) {
				buffer.writeInt(each);
			}
		}, buffer -> new Outline(buffer.readBoolean(), buffer.readInt(), buffer.readInt(), buffer.readInt(), buffer.readInt(), buffer.readInt(), buffer.readInt()));

		@Override
		public Type<Outline> type() {
			return TYPE;
		}
	}

	/** @param copper what the player saw. If it is no longer true, nothing happens. */
	public record Act(int seller, String lot, Verb verb, int copper) implements CustomPacketPayload {
		public static final Type<Act> TYPE = PropertyPayloads.type("property_act");
		public static final StreamCodec<FriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeVarInt(act.seller);
			buffer.writeUtf(act.lot, LONGEST);
			buffer.writeEnum(act.verb);
			buffer.writeVarInt(act.copper);
		}, buffer -> new Act(buffer.readVarInt(), buffer.readUtf(LONGEST), buffer.readEnum(Verb.class), buffer.readVarInt()));

		@Override
		public Type<Act> type() {
			return TYPE;
		}
	}
}
