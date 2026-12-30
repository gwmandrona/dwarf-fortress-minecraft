package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Shipyard;
import io.github.gwmandrona.dfworlds.story.Masonry;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

/** Builds ships: from a drawing, or out of blocks that somebody put together. */
final class Shipwright {
	/** The highest layer of water in the seas of an exported world. */
	static final int SEA = 62;
	private static final int MOST_BLOCKS = 5000, WIDEST = 80;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final int CONFIRM_TICKS = 100;
	private static final Map<UUID, Long> SURE = new HashMap<>();

	private Shipwright() {}

	/** The hull of one of the usual ships. */
	static Hull build(ShipKind kind, Look look) {
		Drawing drawing = Shipyard.draw(kind);
		int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		Map<BlockPos, BlockState> blocks = new HashMap<>();
		Masonry.lay(look, drawing, BlockPos::new, Rotation.NONE, blocks::put);
		blocks.forEach((pos, state) -> {
			if (state.isAir()) return;
			for (Direction.Axis axis : Direction.Axis.values()) {
				low[axis.ordinal()] = Math.min(low[axis.ordinal()], pos.get(axis));
				high[axis.ordinal()] = Math.max(high[axis.ordinal()], pos.get(axis));
			}
		});
		// The deck of the smallest is one block above the highest water, that of the others two.
		Hull hull = new Hull(high[0] - low[0] + 1, high[1] - low[1] + 1, high[2] - low[2] + 1, -1 - kind.lift() - low[1]);
		blocks.forEach((pos, state) -> hull.set(pos.offset(-low[0], -low[1], -low[2]), state));
		return hull;
	}

	/** A ship that swims at sea level, not yet in the world. */
	static Ship make(ServerLevel level, ShipKind kind, Look look, double x, double z, float yaw) {
		Hull hull = build(kind, look);
		return Ship.create(level, hull, x, SEA - hull.waterline, z, yaw, kind.strength, kind.speed);
	}

	/** How fast a ship is that somebody built. More sail for less wood is faster. */
	static double speedOf(Hull hull) {
		int cloth = hull.cloth(), wood = Math.max(1, hull.blocks() - cloth);
		return Math.clamp(0.12 + 0.75 * Math.sqrt(cloth / (double) wood), 0.12, 0.52);
	}

	static float strengthOf(Hull hull) { return Math.clamp(20 + (hull.blocks() - hull.cloth()) * 0.25F, 30, 400); }

	private static boolean isLand(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE) || state.is(Blocks.BEDROCK);
	}

	private static boolean isNothing(BlockState state) { return state.isAir() || state.liquid() || state.canBeReplaced() || state.is(Blocks.ICE); }

	private static void say(ServerPlayer player, String text) { player.sendOverlayMessage(Component.literal(text)); }

	/** Makes a ship of all blocks that hang together with this helm. */
	static void launch(ServerLevel level, ServerPlayer player, BlockPos helm) {
		Set<BlockPos> found = new LinkedHashSet<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		found.add(helm);
		next.add(helm);
		int surface = Integer.MIN_VALUE;
		while (!next.isEmpty()) {
			for (BlockPos near : BlockPos.betweenClosed(next.peek().offset(-1, -1, -1), next.poll().offset(1, 1, 1))) {
				if (found.contains(near)) continue;
				BlockState state = level.getBlockState(near);
				if (state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource()) surface = Math.max(surface, near.getY());
				if (isNothing(state)) continue;
				if (isLand(state)) {
					say(player, "She touches the ground. A ship must float free, one block from any land or quay.");
					return;
				}
				found.add(near.immutable());
				next.add(near.immutable());
			}
			if (found.size() > MOST_BLOCKS) {
				say(player, "This is too large for a ship, or it still touches a quay.");
				return;
			}
		}
		if (surface == Integer.MIN_VALUE) {
			say(player, "A ship has to lie in water.");
			return;
		}
		if (found.size() < 12) {
			say(player, "Build a hull around the helm first.");
			return;
		}
		int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		for (BlockPos pos : found) {
			for (Direction.Axis axis : Direction.Axis.values()) {
				low[axis.ordinal()] = Math.min(low[axis.ordinal()], pos.get(axis));
				high[axis.ordinal()] = Math.max(high[axis.ordinal()], pos.get(axis));
			}
		}
		if (low[1] > surface || surface >= high[1]) {
			say(player, "The hull has to lie in the water, with the deck above it.");
			return;
		}
		// Her bow points south in her own coordinates.
		Direction ahead = level.getBlockState(helm).getValue(HelmBlock.FACING);
		Rotation inward = switch (ahead) {
			case WEST -> Rotation.COUNTERCLOCKWISE_90;
			case NORTH -> Rotation.CLOCKWISE_180;
			case EAST -> Rotation.CLOCKWISE_90;
			default -> Rotation.NONE;
		};
		boolean across = ahead.getAxis() == Direction.Axis.X;
		int width = high[0] - low[0] + 1, length = high[2] - low[2] + 1;
		if (Math.max(width, length) > WIDEST) {
			say(player, "This is too large for a ship.");
			return;
		}
		Hull hull = new Hull(across ? length : width, high[1] - low[1] + 1, across ? width : length, surface - low[1]);
		Vec3 middle = new Vec3(low[0] + width / 2.0, low[1], low[2] + length / 2.0);
		float yaw = ahead.toYRot();
		Ship ship = Ship.create(level, hull, middle.x, middle.y, middle.z, yaw, 1, 0.1);
		Map<BlockPos, BlockPos> cells = new HashMap<>();
		for (BlockPos pos : found) {
			BlockPos cell = BlockPos.containing(ship.toLocal(Vec3.atCenterOf(pos)));
			cells.put(pos, cell);
			hull.set(cell, level.getBlockState(pos).rotate(inward));
		}
		cells.forEach((pos, cell) -> {
			BlockEntity entity = level.getBlockEntity(pos);
			if (entity == null) return;
			SimpleContainer hold = hull.hold(cell);
			if (hold != null && entity instanceof Container chest) {
				for (int i = 0; i < Math.min(hold.getContainerSize(), chest.getContainerSize()); i++) hold.setItem(i, chest.removeItemNoUpdate(i));
			} else {
				hull.remember(cell, entity.saveCustomOnly(level.registryAccess()));
				if (entity instanceof Clearable things) things.clearContent();
			}
		});
		for (int x = low[0]; x <= high[0]; x++) {
			for (int y = low[1]; y <= high[1]; y++) {
				for (int z = low[2]; z <= high[2]; z++) {
					BlockPos pos = new BlockPos(x, y, z), cell = BlockPos.containing(ship.toLocal(Vec3.atCenterOf(pos)));
					boolean mine = found.contains(pos);
					if (y <= surface && (mine || hull.isDry(cell.getX(), cell.getY(), cell.getZ()))) level.setBlock(pos, Blocks.WATER.defaultBlockState(), QUIETLY);
					else if (mine) level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
				}
			}
		}
		ship.refit(strengthOf(hull), speedOf(hull));
		ship.setOwner(player.getUUID());
		String name = Fleet.of(level).unmoor(helm);
		ship.setTitle(name == null ? ShipNames.of(ship.getUUID().getLeastSignificantBits(), false) : name);
		level.addFreshEntity(ship);
		Fleet.of(level).note(ship);
		Vec3 stand = hull.nearestStand(ship.toLocal(player.position()));
		if (stand != null) ship.board(player, stand);
		level.playSound(null, helm, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.BLOCKS, 1, 0.7F);
		player.sendSystemMessage(Component.literal(ship.title() + " floats! She is " + words(ship.fullSpeed()) + ", and her hull can take " + Math.round(ship.soundness()) + ".").withStyle(net.minecraft.ChatFormatting.GOLD));
	}

	private static String words(double speed) { return speed < 0.18 ? "slow, for want of sails" : speed < 0.32 ? "steady" : speed < 0.43 ? "quick" : "as fast as the wind"; }

	/** Turns a ship back into blocks where she lies, so that her owner can rebuild her. */
	static void moor(ServerLevel level, ServerPlayer player, Ship ship) {
		long now = level.getGameTime();
		Long asked = SURE.put(player.getUUID(), now);
		if (asked == null || now - asked > CONFIRM_TICKS) {
			say(player, "Sneak and use the helm again to turn her into blocks. Using the helm makes her a ship again.");
			return;
		}
		SURE.remove(player.getUUID());
		if (Math.abs(ship.speed()) > 0.01) {
			say(player, "She has to lie still for that.");
			return;
		}
		if (ship.strength() < ship.soundness()) {
			say(player, "Mend her hull with planks first.");
			return;
		}
		Hull hull = ship.hull();
		int quarter = Math.floorMod(Math.round(ship.getYRot() / 90), 4);
		boolean across = quarter % 2 == 1;
		double halfX = (across ? hull.sizeZ : hull.sizeX) / 2.0, halfZ = (across ? hull.sizeX : hull.sizeZ) / 2.0;
		Vec3 middle = new Vec3(Math.round(ship.getX() - halfX) + halfX, Mth.floor(ship.getY() + 0.5), Math.round(ship.getZ() - halfZ) + halfZ);
		Vec3 before = ship.position();
		float yaw = ship.getYRot();
		ship.setPos(middle);
		ship.setYRot(quarter * 90);
		Map<BlockPos, BlockPos> places = new HashMap<>();
		for (int x = 0; x < hull.sizeX; x++) {
			for (int y = 0; y < hull.sizeY; y++) {
				for (int z = 0; z < hull.sizeZ; z++) {
					if (hull.get(x, y, z).isAir() && !hull.isDry(x, y, z)) continue;
					BlockPos cell = new BlockPos(x, y, z), pos = BlockPos.containing(ship.toWorld(Vec3.atCenterOf(cell)));
					if (!isNothing(level.getBlockState(pos))) {
						ship.setPos(before);
						ship.setYRot(yaw);
						say(player, "There is no room for that here. Try it in open water.");
						return;
					}
					places.put(cell, pos);
				}
			}
		}
		Rotation outward = Rotation.values()[quarter];
		for (Entity entity : java.util.List.copyOf(ship.getPassengers())) entity.stopRiding();
		places.forEach((cell, pos) -> level.setBlock(pos, hull.getBlockState(cell).rotate(outward), QUIETLY));
		places.forEach((cell, pos) -> {
			BlockEntity entity = level.getBlockEntity(pos);
			if (entity == null) return;
			SimpleContainer hold = hull.hold(cell);
			CompoundTag memory = hull.memory(cell);
			if (hold != null && entity instanceof Container chest) {
				for (int i = 0; i < Math.min(hold.getContainerSize(), chest.getContainerSize()); i++) chest.setItem(i, hold.removeItemNoUpdate(i));
			} else if (memory != null) {
				entity.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), memory));
				entity.setChanged();
			}
		});
		BlockPos helm = hull.find(ShipBlocks.HELM);
		Fleet fleet = Fleet.of(level);
		fleet.remove(ship.getUUID());
		if (helm != null) fleet.moor(places.get(helm), ship.title());
		ship.discard();
		say(player, "She is moored. Build as you like, then use the helm to set sail again.");
	}
}
