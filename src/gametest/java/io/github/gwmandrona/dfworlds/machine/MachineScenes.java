package io.github.gwmandrona.dfworlds.machine;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;

/** A mill, a windmill, a gate with a moat, traps and a hauling track, for the pictures. */
public final class MachineScenes {
	/** The first layer above the grass of a flat world, on a hill made for this. */
	private static final int G = -52;

	private MachineScenes() {
	}

	private record Site(ServerLevel level, int x0, int z0) {
		void set(int x, int y, int z, BlockState state) {
			level.setBlockAndUpdate(new BlockPos(x0 + x, G + y, z0 + z), state);
		}

		void set(int x, int y, int z, Block block) {
			set(x, y, z, block.defaultBlockState());
		}

		void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
			for (int x = x1; x <= x2; x++) {
				for (int y = y1; y <= y2; y++) {
					for (int z = z1; z <= z2; z++) level.setBlock(new BlockPos(x0 + x, G + y, z0 + z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}

		void axle(int x, int y, int z, Direction.Axis axis) {
			set(x, y, z, Machines.AXLE.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
		}

		BlockPos at(int x, int y, int z) {
			return new BlockPos(x0 + x, G + y, z0 + z);
		}

		<E extends Entity> E spawn(EntityType<E> type, double x, double y, double z) {
			E entity = type.create(level, EntitySpawnReason.COMMAND);
			entity.snapTo(x0 + x, G + y, z0 + z, 0, 0);
			level.addFreshEntity(entity);
			return entity;
		}
	}

	private static final int MILL = 0, TOWER = 60, GATE = 120, TRAPS = 180, HAUL = 240;

	private static Site site(ServerPlayer player, int x) {
		return new Site(player.level(), x, 0);
	}

	private static BlockState facing(Block block, Direction side) {
		return block.defaultBlockState().setValue(SourceBlock.FACING, side);
	}

	/** Stands the player at a spot of the scene that is shown, looking at another. */
	private static void look(ServerPlayer player, int scene, double x, double y, double z, double tx, double ty, double tz) {
		double dx = tx - x, dy = ty - y, dz = tz - z;
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		player.getAbilities().mayfly = true;
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), scene + x, G + y - player.getEyeHeight(), z, Set.of(), yaw, pitch, true);
	}

	public static void build(ServerPlayer player, int part) {
		Site site = site(player, new int[] {MILL, TOWER, GATE, TRAPS, HAUL}[part]);
		for (int x = -30; x < 30; x += 15) {
			for (int z = -30; z <= 30; z += 15) site.level().getChunk(site.at(x, 0, z));
		}
		site.fill(-30, -8, -26, 29, -2, 26, Blocks.DIRT);
		site.fill(-30, -1, -26, 29, -1, 26, Blocks.GRASS_BLOCK);
		switch (part) {
			case 0 -> mill(site);
			case 1 -> tower(site);
			case 2 -> gate(site);
			case 3 -> traps(site);
			default -> haul(site);
		}
	}

	/** Water from an aqueduct falls on a wheel, which turns two millstones. */
	private static void mill(Site site) {
		site.fill(-10, -3, 1, 14, -1, 3, Blocks.MOSSY_COBBLESTONE);
		site.fill(-9, -2, 2, 13, -1, 2, Blocks.WATER);
		// Pillars and the trough on them.
		for (int x : new int[] {-9, -5}) site.fill(x, 0, 2, x, 2, 2, Blocks.STONE_BRICK_WALL);
		site.fill(-10, 3, 1, -1, 4, 3, Blocks.STONE_BRICKS);
		site.fill(-6, 4, 2, 0, 4, 2, Blocks.AIR);
		site.set(-6, 4, 2, Blocks.WATER);
		site.set(1, 1, 2, facing(Machines.WATER_WHEEL, Direction.SOUTH));
		// The mill, open at the front.
		site.fill(-3, -1, -7, 9, -1, 0, Blocks.SPRUCE_PLANKS);
		site.fill(-3, 0, -7, 9, 3, -7, Blocks.STONE_BRICKS);
		site.fill(-3, 0, -7, -3, 3, 0, Blocks.STONE_BRICKS);
		site.fill(9, 0, -7, 9, 3, 0, Blocks.STONE_BRICKS);
		for (int x : new int[] {-3, 9}) site.fill(x, 0, 0, x, 3, 0, Blocks.SPRUCE_LOG);
		for (int step = 0; step < 5; step++) {
			site.fill(-4, 4 + step, -8 + step, 10, 4 + step, -8 + step, Blocks.SPRUCE_PLANKS);
			site.fill(-4, 4 + step, 1 - step, 10, 4 + step, 1 - step, Blocks.SPRUCE_PLANKS);
		}
		for (int x : new int[] {-3, 9}) {
			for (int step = 0; step < 4; step++) site.fill(x, 4 + step, -7 + step, x, 4 + step, -step, Blocks.STONE_BRICKS);
		}
		site.fill(-2, 3, 0, 8, 3, 0, Blocks.SPRUCE_LOG);
		site.axle(1, 1, 1, Direction.Axis.Z);
		site.axle(1, 1, 0, Direction.Axis.Z);
		site.set(1, 1, -1, Machines.GEAR_BOX);
		for (int x = 2; x < 7; x++) site.axle(x, 1, -1, Direction.Axis.X);
		site.set(4, 1, -1, Machines.GEAR_BOX);
		site.set(7, 1, -1, Machines.GEAR_BOX);
		site.set(4, 0, -1, Machines.MILLSTONE);
		site.set(7, 0, -1, Machines.MILLSTONE);
		site.set(1, 0, -1, Blocks.SPRUCE_LOG);
		for (int x : new int[] {-2, 5, 8}) site.set(x, 0, -5, Blocks.BARREL);
		site.set(3, 2, -3, Blocks.LANTERN.defaultBlockState());
		site.fill(3, 3, -3, 3, 3, -3, Blocks.SPRUCE_LOG);
		for (int x : new int[] {4, 7}) ((MillstoneBlockEntity) site.level().getBlockEntity(site.at(x, 0, -1))).put(new ItemStack(Items.BONE, 64));
	}

	/** A windmill turns a pump over a well, and the pump fills a basin. */
	private static void tower(Site site) {
		site.fill(-3, 0, -6, 3, 9, 0, Blocks.STONE_BRICKS);
		site.fill(-2, 1, -5, 2, 8, -1, Blocks.AIR);
		for (int step = 0; step < 4; step++) site.fill(-3 + step, 10 + step, -6 + step, 3 - step, 10 + step, -step, Blocks.SPRUCE_PLANKS);
		site.set(0, 7, 0, facing(Machines.WINDMILL, Direction.SOUTH));
		site.set(0, 7, -1, Machines.GEAR_BOX);
		for (int y = 6; y > 1; y--) site.axle(0, y, -1, Direction.Axis.Y);
		// The well under the pump, and a channel through the wall into the basin.
		site.fill(0, -5, -1, 0, 0, -1, Blocks.AIR);
		site.fill(0, -5, -1, 0, -4, -1, Blocks.WATER);
		site.fill(7, 0, -4, 14, 1, 3, Blocks.STONE_BRICKS);
		site.fill(8, 0, -3, 13, 1, 2, Blocks.AIR);
		site.fill(4, 0, -2, 6, 0, 0, Blocks.STONE_BRICKS);
		site.fill(1, 1, -2, 6, 1, -2, Blocks.STONE_BRICKS);
		site.fill(1, 1, 0, 6, 1, 0, Blocks.STONE_BRICKS);
		site.fill(1, 1, -1, 7, 1, -1, Blocks.AIR);
		site.fill(3, 2, -1, 3, 2, -1, Blocks.AIR);
		// Look inside.
		site.fill(-1, 1, 0, 0, 3, 0, Blocks.AIR);
		site.fill(1, 2, 0, 1, 3, 0, Blocks.AIR);
		site.set(0, 1, -1, facing(Machines.SCREW_PUMP, Direction.EAST));
		((PumpBlockEntity) site.level().getBlockEntity(site.at(0, 1, -1))).change(site.level(), PumpMode.FILL);
	}

	/** A wall with a moat, two towers, a drawbridge and a floodgate behind it. */
	private static void gate(Site site) {
		site.fill(-14, 0, -2, 14, 5, 0, Blocks.STONE_BRICKS);
		for (int x = -14; x <= 14; x += 2) site.set(x, 6, 0, Blocks.STONE_BRICKS);
		for (int x : new int[] {-6, 4}) {
			site.fill(x, 0, -2, x + 2, 8, 1, Blocks.DEEPSLATE_BRICKS);
			for (int dx = 0; dx < 3; dx += 2) site.set(x + dx, 9, 1, Blocks.DEEPSLATE_BRICKS);
		}
		site.fill(-14, -4, 2, 14, -1, 7, Blocks.STONE_BRICKS);
		site.fill(-13, -3, 2, 13, -1, 6, Blocks.WATER);
		site.fill(-1, 0, -2, 1, 3, 1, Blocks.AIR);
		site.fill(-3, -1, -26, 3, -1, 1, Blocks.POLISHED_ANDESITE);
		site.fill(-2, -1, 7, 2, -1, 24, Blocks.GRAVEL);
		site.fill(-3, 0, 1, -2, 3, 1, Blocks.STONE_BRICKS);
		site.fill(2, 0, 1, 3, 3, 1, Blocks.STONE_BRICKS);
		site.set(-3, 5, 1, Blocks.WALL_TORCH.defaultBlockState());
		for (int x = -1; x < 2; x++) {
			site.set(x, -1, 1, facing(Machines.DRAWBRIDGE, Direction.SOUTH));
			site.set(x, 4, -1, facing(Machines.FLOODGATE, Direction.SOUTH));
		}
		site.set(9, 0, 9, Blocks.STONE_BRICKS);
		site.set(9, 1, 9, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
		Links links = Links.of(site.level());
		links.add(site.at(9, 1, 9), site.at(0, -1, 1));
	}

	/** Raises or lowers the bridge. */
	public static void pull(ServerPlayer player) {
		Site site = site(player, GATE);
		BlockPos lever = site.at(9, 1, 9);
		((LeverBlock) Blocks.LEVER).pull(site.level().getBlockState(lever), site.level(), lever, null);
	}

	/** Enemies on the bridge, with helmets against the sun. */
	public static void attack(ServerPlayer player) {
		Site site = site(player, GATE);
		for (double[] spot : new double[][] {{-0.4, 3.5}, {1.2, 4.5}, {0.3, 6.2}}) {
			Mob mob = site.spawn(EntityTypes.HUSK, spot[0], 0.1, spot[1]);
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			mob.setYRot(180);
			mob.setYHeadRot(180);
			mob.setNoAi(true);
		}
	}

	/** Lets those on the bridge move, or they would hang in the air. */
	public static void wake(ServerPlayer player) {
		player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(60), m -> m.getType() == EntityTypes.HUSK).forEach(m -> m.setNoAi(false));
	}

	/** All kinds of things for the floor, in two rows. */
	private static void traps(Site site) {
		site.fill(-8, -1, -6, 8, -1, 6, Blocks.POLISHED_ANDESITE);
		site.fill(-8, 0, -6, 8, 3, -6, Blocks.STONE_BRICKS);
		site.set(-6, 0, -3, Machines.STONE_TRAP);
		TrapBlockEntity stones = (TrapBlockEntity) site.level().getBlockEntity(site.at(-6, 0, -3));
		for (int i = 0; i < 5; i++) stones.load(new ItemStack(Items.COBBLESTONE));
		site.set(-4, 0, -3, Machines.STONE_TRAP);
		site.set(-2, 0, -3, Machines.WEAPON_TRAP);
		((TrapBlockEntity) site.level().getBlockEntity(site.at(-2, 0, -3))).load(new ItemStack(Items.DIAMOND_SWORD));
		site.set(1, 0, -3, Machines.SPIKES);
		site.set(4, 0, -3, Machines.SPIKES);
		site.set(5, 0, -3, Blocks.REDSTONE_BLOCK);
		int x = -6;
		for (PlateBlock.Mode mode : PlateBlock.Mode.values()) {
			site.set(x, 0, 0, Machines.PLATE.defaultBlockState().setValue(PlateBlock.MODE, mode));
			x += 2;
		}
		site.set(3, 0, 0, Machines.ALARM);
		site.set(5, 0, 0, facing(Machines.SCREW_PUMP, Direction.SOUTH));
		site.set(7, 0, 0, facing(Machines.FLOODGATE, Direction.SOUTH));
	}

	/** From a mine up to a store. */
	private static void haul(Site site) {
		site.fill(2, 0, -8, 14, 2, 4, Blocks.STONE);
		site.fill(2, 3, -8, 14, 3, 4, Blocks.GRASS_BLOCK);
		for (int step = 0; step < 4; step++) site.fill(-1 + step, 0, -1, 2 + step, step, 1, Blocks.COBBLESTONE);
		for (int step = 0; step < 4; step++) site.fill(-1 + step, step + 1, -1, -1 + step, 6, 1, Blocks.AIR);
		site.fill(3, 4, -8, 14, 8, 4, Blocks.AIR);
		BlockState rail = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
		for (int x = -9; x < -1; x++) site.set(x, 0, 0, rail);
		site.fill(-2, 0, -1, -2, 0, 1, Blocks.AIR);
		site.set(-2, 0, 0, rail.setValue(RailBlock.SHAPE, RailShape.ASCENDING_EAST));
		for (int step = 0; step < 3; step++) site.set(-1 + step, step + 1, 0, rail.setValue(RailBlock.SHAPE, RailShape.ASCENDING_EAST));
		for (int x = 2; x < 10; x++) site.set(x, 4, 0, rail);
		site.set(-10, 0, 0, Machines.HAUL_STOP.defaultBlockState().setValue(HaulStopBlock.SHAPE, RailShape.EAST_WEST));
		site.set(10, 4, 0, Machines.HAUL_STOP.defaultBlockState().setValue(HaulStopBlock.SHAPE, RailShape.EAST_WEST).setValue(HaulStopBlock.LOADS, false));
		site.set(-10, 0, -1, Blocks.CHEST);
		site.set(10, 4, -1, Blocks.BARREL);
		site.set(10, 4, 1, Blocks.BARREL);
		for (int slot = 0; slot < 27; slot++) ((Container) site.level().getBlockEntity(site.at(-10, 0, -1))).setItem(slot, new ItemStack(Items.IRON_ORE, 40));
		for (int x : new int[] {6, 13}) {
			for (int z : new int[] {-3, 3}) site.fill(x, 4, z, x, 6, z, Blocks.SPRUCE_LOG);
		}
		site.fill(5, 7, -4, 14, 7, 4, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM).getBlock());
		site.spawn(EntityTypes.CHEST_MINECART, -9.5, 0.1, 0.5);
	}

	/** Puts mechanisms in the player's hand. */
	public static void hold(ServerPlayer player) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Machines.MECHANISM, 12));
	}

	/** The views, by name. */
	public static void view(ServerPlayer player, String name) {
		switch (name) {
			case "mill" -> look(player, MILL, 7.5, 3.8, 9.5, 2, 2, 0);
			case "gears" -> look(player, MILL, 6.8, 2.6, 3.4, 4.2, 0.9, -2);
			case "windmill" -> look(player, TOWER, 9.5, 5, 11.5, 2, 5, -1);
			case "pump" -> look(player, TOWER, 4.5, 5.5, 5.5, 2.5, 1, -1);
			case "gate" -> look(player, GATE, 9.5, 5.5, 16.5, 0, 2.2, 1);
			case "links" -> look(player, GATE, 12.5, 3.6, 13.5, 2, 0.5, 3);
			case "traps" -> look(player, TRAPS, 0.5, 4.2, 3.6, 0.5, 0, -1.4);
			case "track" -> look(player, HAUL, -5.5, 4.5, 8.5, -0.5, 1.6, 0);
			case "store" -> look(player, HAUL, 6.5, 7, 6.5, 10, 4.3, 0);
			default -> throw new IllegalArgumentException(name);
		}
	}

	/** Whether the pump, the mill and the track do what they should. */
	public static List<String> problems(ServerPlayer player) {
		ServerLevel level = player.level();
		java.util.ArrayList<String> problems = new java.util.ArrayList<>();
		if (!level.getBlockState(site(player, MILL).at(7, 0, -1)).getValue(PowerPart.TURNING)) problems.add("The mill stands still");
		if (!level.getBlockState(site(player, TOWER).at(0, 1, -1)).getValue(PowerPart.TURNING)) problems.add("The pump stands still");
		return problems;
	}
}
