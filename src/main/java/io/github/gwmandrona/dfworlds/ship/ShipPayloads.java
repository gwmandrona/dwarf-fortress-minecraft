package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What client and server tell each other about ships. Places on board are in the ship's coordinates. */
public final class ShipPayloads {
	private ShipPayloads() {}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	private static Vec3 readSpot(RegistryFriendlyByteBuf buffer) { return new Vec3(buffer.readFloat(), buffer.readFloat(), buffer.readFloat()); }

	private static void writeSpot(net.minecraft.network.FriendlyByteBuf buffer, Vec3 at) { buffer.writeFloat((float) at.x).writeFloat((float) at.y).writeFloat((float) at.z); }

	/** The client sees a ship and wants to know her blocks. */
	public record Ask(int ship) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = ShipPayloads.type("ship_ask");
		static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of((b, p) -> b.writeVarInt(p.ship), b -> new Ask(b.readVarInt()));

		@Override
		public Type<Ask> type() { return TYPE; }
	}

	/** All blocks of a ship. */
	public record Blocks(int ship, Hull hull) implements CustomPacketPayload {
		public static final Type<Blocks> TYPE = ShipPayloads.type("ship_blocks");
		static final StreamCodec<RegistryFriendlyByteBuf, Blocks> CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.ship);
			p.hull.write(b);
		}, b -> new Blocks(b.readVarInt(), Hull.read(b)));

		@Override
		public Type<Blocks> type() { return TYPE; }
	}

	/** One block became another. */
	public record Change(int ship, BlockPos cell, BlockState state) implements CustomPacketPayload {
		public static final Type<Change> TYPE = ShipPayloads.type("ship_change");
		static final StreamCodec<RegistryFriendlyByteBuf, Change> CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.ship);
			b.writeBlockPos(p.cell);
			b.writeVarInt(Block.getId(p.state));
		}, b -> new Change(b.readVarInt(), b.readBlockPos(), Block.stateById(b.readVarInt())));

		@Override
		public Type<Change> type() { return TYPE; }
	}

	public record Spot(int entity, Vec3 at) {}

	/** Where people stand on board. */
	public record Spots(int ship, List<Spot> spots) implements CustomPacketPayload {
		public static final Type<Spots> TYPE = ShipPayloads.type("ship_spots");
		static final StreamCodec<RegistryFriendlyByteBuf, Spots> CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.ship).writeVarInt(p.spots.size());
			for (Spot spot : p.spots) {
				b.writeVarInt(spot.entity);
				writeSpot(b, spot.at);
			}
		}, b -> {
			int ship = b.readVarInt(), size = b.readVarInt();
			List<Spot> spots = new ArrayList<>();
			for (int i = 0; i < size; i++) spots.add(new Spot(b.readVarInt(), readSpot(b)));
			return new Spots(ship, spots);
		});

		@Override
		public Type<Spots> type() { return TYPE; }
	}

	/** Puts the player who gets this somewhere on board. */
	public record Place(int ship, Vec3 at) implements CustomPacketPayload {
		public static final Type<Place> TYPE = ShipPayloads.type("ship_place");
		static final StreamCodec<RegistryFriendlyByteBuf, Place> CODEC = StreamCodec.of((b, p) -> writeSpot(b.writeVarInt(p.ship), p.at), b -> new Place(b.readVarInt(), readSpot(b)));

		@Override
		public Type<Place> type() { return TYPE; }
	}

	/** The player walked on board. */
	public record Walk(int ship, Vec3 to, boolean onDeck) implements CustomPacketPayload {
		public static final Type<Walk> TYPE = ShipPayloads.type("ship_walk");
		static final StreamCodec<RegistryFriendlyByteBuf, Walk> CODEC = StreamCodec.of((b, p) -> {
			writeSpot(b.writeVarInt(p.ship), p.to);
			b.writeBoolean(p.onDeck);
		}, b -> new Walk(b.readVarInt(), readSpot(b), b.readBoolean()));

		@Override
		public Type<Walk> type() { return TYPE; }
	}

	/** The player went over the side, this fast. */
	public record Leave(int ship, Vec3 speed) implements CustomPacketPayload {
		public static final Type<Leave> TYPE = ShipPayloads.type("ship_leave");
		static final StreamCodec<RegistryFriendlyByteBuf, Leave> CODEC = StreamCodec.of((b, p) -> writeSpot(b.writeVarInt(p.ship), p.speed), b -> new Leave(b.readVarInt(), readSpot(b)));

		@Override
		public Type<Leave> type() { return TYPE; }
	}

	/** The player uses a block of a ship, or climbs aboard there. */
	public record Use(int ship, BlockPos cell, boolean mainHand) implements CustomPacketPayload {
		public static final Type<Use> TYPE = ShipPayloads.type("ship_use");
		static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.ship);
			b.writeBlockPos(p.cell);
			b.writeBoolean(p.mainHand);
		}, b -> new Use(b.readVarInt(), b.readBlockPos(), b.readBoolean()));

		@Override
		public Type<Use> type() { return TYPE; }
	}

	static Packet<?> packet(CustomPacketPayload payload) { return new ServerboundCustomPayloadPacket(payload); }

	private static Ship ship(Level level, int id) { return level != null && level.getEntity(id) instanceof Ship ship ? ship : null; }

	static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Walk.TYPE, Walk.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Leave.TYPE, Leave.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Use.TYPE, Use.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Blocks.TYPE, Blocks.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Change.TYPE, Change.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Spots.TYPE, Spots.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Place.TYPE, Place.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			Ship ship = ship(player.level(), ask.ship);
			if (ship == null || ship.hull() == null || ship.distanceTo(player) > 512) return;
			context.responseSender().sendPacket(new Blocks(ask.ship, ship.hull()));
			List<Spot> spots = new ArrayList<>();
			ship.riders().forEach((entity, rider) -> spots.add(new Spot(entity.getId(), rider.body.at())));
			context.responseSender().sendPacket(new Spots(ask.ship, spots));
			if (player.getVehicle() == ship) context.responseSender().sendPacket(new Place(ask.ship, ship.rider(player).body.at()));
		});
		ServerPlayNetworking.registerGlobalReceiver(Walk.TYPE, (walk, context) -> {
			if (context.player().getVehicle() instanceof Ship ship && ship.getId() == walk.ship) ship.walked(context.player(), walk.to, walk.onDeck);
		});
		ServerPlayNetworking.registerGlobalReceiver(Leave.TYPE, (leave, context) -> {
			if (context.player().getVehicle() instanceof Ship ship && ship.getId() == leave.ship) ship.leave(context.player(), leave.speed);
		});
		ServerPlayNetworking.registerGlobalReceiver(Use.TYPE, (use, context) -> {
			Ship ship = ship(context.player().level(), use.ship);
			if (ship != null) ship.use(context.player(), use.cell, use.mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
		});
	}

	/** For the client: what to do when something arrives. */
	public static void receive(Level level, net.minecraft.world.entity.player.Player player, CustomPacketPayload payload) {
		switch (payload) {
			case Blocks blocks when ship(level, blocks.ship) != null -> ship(level, blocks.ship).setHull(blocks.hull);
			case Change change when ship(level, change.ship) instanceof Ship ship && ship.hull() != null -> ship.hull().set(change.cell, change.state);
			case Spots spots when ship(level, spots.ship) instanceof Ship ship -> {
				for (Spot spot : spots.spots) {
					Entity entity = level.getEntity(spot.entity);
					if (entity != null && entity != player) ship.moved(entity, spot.at);
				}
			}
			case Place place when ship(level, place.ship) instanceof Ship ship -> ship.placed(player, place.at);
			default -> {}
		}
	}
}
