package io.github.gwmandrona.dfworlds.machine;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/** Builds each machine and lets it run. */
public class MachineGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** A small stage. All places are counted from its corner. */
	private record Stage(GameTestHelper helper) {
		ServerLevel level() {
			return helper.getLevel();
		}

		BlockPos at(int x, int y, int z) {
			return helper.absolutePos(new BlockPos(x, y, z));
		}

		BlockState get(int x, int y, int z) {
			return level().getBlockState(at(x, y, z));
		}

		void set(int x, int y, int z, BlockState state) {
			level().setBlockAndUpdate(at(x, y, z), state);
		}

		void set(int x, int y, int z, Block block) {
			set(x, y, z, block.defaultBlockState());
		}

		void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
			for (int x = x1; x <= x2; x++) {
				for (int y = y1; y <= y2; y++) {
					for (int z = z1; z <= z2; z++) set(x, y, z, block);
				}
			}
		}

		boolean turns(int x, int y, int z) {
			return get(x, y, z).getValue(PowerPart.TURNING);
		}

		boolean isStill(int x, int y, int z, net.minecraft.world.level.material.Fluid fluid) {
			return get(x, y, z).getFluidState().isSourceOfType(fluid);
		}

		Container chest(int x, int y, int z) {
			return (Container) level().getBlockEntity(at(x, y, z));
		}

		void turnTo(ServerPlayer player, int x, int y, int z, ItemStack hand) {
			player.setItemInHand(InteractionHand.MAIN_HAND, hand);
			Mechanisms.click(player, at(x, y, z));
		}

		void leave(ServerPlayer player) {
			player.discard();
			level().getServer().getPlayerList().remove(player);
		}
	}

	private static Stage stage(GameTestHelper helper) {
		prepare(helper);
		return new Stage(helper);
	}

	private static BlockState facing(Block block, Direction side) {
		return block.defaultBlockState().setValue(SourceBlock.FACING, side);
	}

	@GameTest(environment = "dfworlds-test:machines", maxTicks = 4000)
	public void aRiverTurnsAMillstone(GameTestHelper helper) {
		Stage stage = stage(helper);
		// A trough with a wheel in it.
		stage.fill(0, 1, 2, 7, 1, 4, Blocks.STONE);
		stage.fill(1, 1, 3, 6, 1, 3, Blocks.AIR);
		stage.set(3, 2, 3, facing(Machines.WATER_WHEEL, Direction.NORTH));
		stage.set(3, 2, 4, Machines.AXLE.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
		stage.set(3, 2, 5, Machines.GEAR_BOX);
		stage.set(4, 2, 5, Machines.MILLSTONE);
		check(!stage.turns(3, 2, 3) && !stage.turns(4, 2, 5), "It turns without water");
		stage.set(1, 1, 3, Blocks.WATER);
		MillstoneBlockEntity mill = (MillstoneBlockEntity) stage.level().getBlockEntity(stage.at(4, 2, 5));
		check(!MillstoneBlockEntity.canGrind(new ItemStack(Items.STICK)), "It grinds sticks");
		check(mill.put(new ItemStack(Items.BONE, 3)), "It takes no bones");
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(stage.turns(3, 2, 3) && stage.turns(3, 2, 4) && stage.turns(3, 2, 5) && stage.turns(4, 2, 5), "The river turns nothing"))
			.thenWaitUntil(() -> helper.assertTrue(mill.getItem(1).is(Items.BONE_MEAL) && mill.getItem(1).getCount() == 15 && mill.getItem(0).isEmpty(), "No bone meal: " + mill.getItem(1)))
			.thenExecute(() -> {
				// A signal lets the gear box go.
				stage.set(3, 3, 5, Blocks.REDSTONE_BLOCK);
				check(!stage.turns(4, 2, 5) && !stage.turns(3, 2, 5) && stage.turns(3, 2, 4), "The gear box does not let go");
				stage.set(3, 3, 5, Blocks.AIR);
				check(stage.turns(4, 2, 5), "The gear box does not take hold again");
				stage.set(3, 2, 4, Blocks.AIR);
				check(!stage.turns(4, 2, 5) && !stage.turns(3, 2, 5) && stage.turns(3, 2, 3), "It turns without an axle");
				stage.set(3, 2, 4, Machines.AXLE.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
				check(stage.turns(4, 2, 5), "A new axle does not turn");
				// Now it falls dry.
				stage.set(1, 1, 3, Blocks.AIR);
			})
			.thenWaitUntil(() -> helper.assertTrue(!stage.turns(3, 2, 3) && !stage.turns(4, 2, 5), "It turns in a dry river"))
			.thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:machines", maxTicks = 4000, skyAccess = true)
	public void windTurnsSails(GameTestHelper helper) {
		Stage stage = stage(helper);
		stage.set(3, 4, 5, facing(Machines.WINDMILL, Direction.NORTH));
		stage.set(3, 4, 6, Machines.MILLSTONE);
		check(((SourceBlock) Machines.WINDMILL).power(stage.level(), stage.at(3, 4, 5), stage.get(3, 4, 5)) >= Power.WINDMILL, "No wind");
		check(stage.turns(3, 4, 5) && stage.turns(3, 4, 6), "The wind turns nothing");
		stage.set(5, 6, 4, Blocks.STONE);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(!stage.turns(3, 4, 5) && !stage.turns(3, 4, 6), "The sails go through stone"))
			.thenExecute(() -> stage.set(5, 6, 4, Blocks.AIR))
			.thenWaitUntil(() -> helper.assertTrue(stage.turns(3, 4, 6), "It does not turn again"))
			.thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:machines", maxTicks = 4000)
	public void mechanismsWorkFromAfar(GameTestHelper helper) {
		Stage stage = stage(helper);
		ServerPlayer player = survivor(helper, 3.5, 6.5);
		stage.set(1, 1, 1, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
		stage.set(6, 1, 6, Blocks.IRON_DOOR);
		stage.set(6, 2, 6, Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		stage.set(4, 1, 1, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.UP));
		stage.set(1, 1, 5, Blocks.REDSTONE_LAMP);
		ItemStack mechanisms = new ItemStack(Machines.MECHANISM, 5);
		stage.turnTo(player, 6, 1, 6, mechanisms);
		check(mechanisms.getCount() == 5 && !Links.of(stage.level()).has(stage.at(1, 1, 1), stage.at(6, 1, 6)), "Linked to nothing");
		stage.turnTo(player, 1, 1, 1, mechanisms);
		for (int[] end : new int[][] {{6, 1, 6}, {4, 1, 1}, {1, 1, 5}}) stage.turnTo(player, end[0], end[1], end[2], mechanisms);
		check(mechanisms.getCount() == 2, "Three links took " + (5 - mechanisms.getCount()) + " mechanisms");
		LeverBlock lever = (LeverBlock) Blocks.LEVER;
		lever.pull(stage.get(1, 1, 1), stage.level(), stage.at(1, 1, 1), null);
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(stage.get(6, 1, 6).getValue(DoorBlock.OPEN) && stage.get(6, 2, 6).getValue(DoorBlock.OPEN), "The door stays shut");
				helper.assertTrue(stage.get(4, 1, 1).getValue(PistonBaseBlock.EXTENDED), "The piston does nothing");
				helper.assertTrue(stage.get(1, 1, 5).getValue(RedstoneLampBlock.LIT), "The lamp is dark");
			})
			// Whoever changes something beside it does not switch it off.
			.thenExecute(() -> stage.set(2, 1, 5, Blocks.STONE)).thenIdle(20)
			.thenExecute(() -> {
				check(stage.get(1, 1, 5).getValue(RedstoneLampBlock.LIT), "The lamp went out");
				lever.pull(stage.get(1, 1, 1), stage.level(), stage.at(1, 1, 1), null);
			})
			.thenWaitUntil(() -> helper.assertTrue(!stage.get(6, 1, 6).getValue(DoorBlock.OPEN) && stage.get(4, 1, 1).is(Blocks.PISTON) && !stage.get(4, 1, 1).getValue(PistonBaseBlock.EXTENDED)
				&& !stage.get(1, 1, 5).getValue(RedstoneLampBlock.LIT), "They do not hear that the lever is off"))
			.thenExecute(() -> {
				// A second click takes the link off again.
				stage.turnTo(player, 1, 1, 1, mechanisms);
				stage.turnTo(player, 1, 1, 5, mechanisms);
				check(Links.of(stage.level()).has(stage.at(1, 1, 1), stage.at(4, 1, 1)), "The piston lost its link while it moved");
				check(!Links.of(stage.level()).has(stage.at(1, 1, 1), stage.at(1, 1, 5)), "The link stays");
				lever.pull(stage.get(1, 1, 1), stage.level(), stage.at(1, 1, 1), null);
			})
			.thenWaitUntil(() -> helper.assertTrue(stage.get(6, 1, 6).getValue(DoorBlock.OPEN), "The door stays shut"))
			.thenExecute(() -> {
				check(!stage.get(1, 1, 5).getValue(RedstoneLampBlock.LIT), "The lamp still hears the lever");
				stage.level().destroyBlock(stage.at(1, 1, 1), true);
			})
			.thenWaitUntil(() -> helper.assertTrue(!stage.get(6, 1, 6).getValue(DoorBlock.OPEN) && Links.of(stage.level()).all().stream().noneMatch(l -> l.from.equals(stage.at(1, 1, 1))),
				"A lever that is gone holds the door open"))
			.thenExecute(() -> stage.leave(player)).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:machines", maxTicks = 4000)
	public void aFloodgateHoldsWaterBack(GameTestHelper helper) {
		Stage stage = stage(helper);
		stage.fill(0, 1, 2, 7, 3, 4, Blocks.STONE);
		stage.fill(1, 1, 3, 6, 2, 3, Blocks.AIR);
		stage.set(3, 3, 3, facing(Machines.FLOODGATE, Direction.EAST));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(stage.get(3, 1, 3).is(Machines.GATE_SECTION) && stage.get(3, 2, 3).is(Machines.GATE_SECTION), "It does not close"))
			.thenExecute(() -> stage.set(1, 2, 3, Blocks.WATER))
			.thenWaitUntil(() -> helper.assertTrue(!stage.get(2, 1, 3).getFluidState().isEmpty(), "No water"))
			.thenIdle(40)
			.thenExecute(() -> {
				check(stage.get(4, 1, 3).isAir() && stage.get(4, 2, 3).isAir(), "It leaks");
				stage.set(3, 4, 3, Blocks.REDSTONE_BLOCK);
			})
			.thenWaitUntil(() -> helper.assertTrue(!stage.get(6, 1, 3).getFluidState().isEmpty(), "No water comes through the open gate"))
			.thenExecute(() -> {
				check(!stage.get(3, 1, 3).is(Machines.GATE_SECTION) && !stage.get(3, 2, 3).is(Machines.GATE_SECTION), "Not all of it went up");
				stage.set(3, 4, 3, Blocks.AIR);
			})
			.thenWaitUntil(() -> helper.assertTrue(stage.get(3, 1, 3).is(Machines.GATE_SECTION) && stage.get(6, 1, 3).getFluidState().isEmpty(), "It does not stop the water"))
			// Without its winch, the grille falls apart.
			.thenExecute(() -> stage.set(3, 3, 3, Blocks.STONE))
			.thenWaitUntil(() -> helper.assertTrue(!stage.get(3, 1, 3).is(Machines.GATE_SECTION) && !stage.get(3, 2, 3).is(Machines.GATE_SECTION), "The grille hangs on nothing"))
			.thenExecute(() -> stage.set(1, 2, 3, Blocks.AIR)).thenIdle(100).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:machines", maxTicks = 4000)
	public void aDrawbridgeThrowsOffEnemies(GameTestHelper helper) {
		Stage stage = stage(helper);
		for (int z : new int[] {3, 4}) {
			stage.set(1, 1, z, facing(Machines.DRAWBRIDGE, Direction.EAST));
			stage.set(6, 1, z, Blocks.STONE);
		}
		Mob[] on = new Mob[2];
		helper.startSequence()
			.thenWaitUntil(() -> {
				for (int x = 2; x < 6; x++) helper.assertTrue(stage.get(x, 1, 3).is(Machines.BRIDGE_SECTION) && stage.get(x, 1, 4).is(Machines.BRIDGE_SECTION), "The bridge does not go down");
			})
			.thenExecute(() -> {
				on[0] = helper.spawnWithNoFreeWill(EntityTypes.HUSK, 4, 2, 3);
				on[1] = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 4, 2, 4);
				// One lever for both.
				stage.set(1, 2, 3, Blocks.REDSTONE_BLOCK);
			})
			.thenWaitUntil(() -> {
				// The one under the lever cannot stand up, but the one beside it can.
				for (int y = 2; y < 6; y++) helper.assertTrue(stage.get(1, y, 4).is(Machines.BRIDGE_SECTION), "The bridge does not go up");
				for (int x = 2; x < 6; x++) helper.assertTrue(stage.get(x, 1, 3).isAir() && stage.get(x, 1, 4).isAir(), "Some of it still lies there");
			})
			.thenExecute(() -> {
				check(on[0].getHealth() < on[0].getMaxHealth(), "The enemy was not thrown off");
				check(on[1].getHealth() == on[1].getMaxHealth(), "A villager was hurt");
				stage.set(1, 2, 3, Blocks.AIR);
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(stage.get(5, 1, 3).is(Machines.BRIDGE_SECTION) && stage.get(5, 1, 4).is(Machines.BRIDGE_SECTION), "The bridge does not go down again");
				helper.assertTrue(stage.get(1, 2, 4).isAir(), "Some of it still stands");
			})
			.thenSucceed();
	}

	/** Two pools beside each other, with a pump above the first that pours into the second. */
	@GameTest(environment = "dfworlds-test:machines", maxTicks = 6000)
	public void aPumpFillsDrainsAndPours(GameTestHelper helper) {
		Stage stage = stage(helper);
		stage.fill(0, 1, 0, 6, 4, 3, Blocks.STONE);
		stage.fill(1, 1, 1, 2, 4, 2, Blocks.AIR);
		stage.fill(4, 1, 1, 5, 4, 2, Blocks.AIR);
		stage.set(3, 4, 2, Blocks.AIR);
		stage.fill(1, 1, 1, 2, 2, 2, Blocks.WATER);
		stage.set(2, 4, 2, facing(Machines.SCREW_PUMP, Direction.EAST));
		// As if a wheel turned it.
		stage.set(2, 4, 2, stage.get(2, 4, 2).setValue(PowerPart.TURNING, true));
		PumpBlockEntity pump = (PumpBlockEntity) stage.level().getBlockEntity(stage.at(2, 4, 2));
		pump.change(stage.level(), PumpMode.FILL);
		helper.startSequence()
			.thenWaitUntil(() -> {
				for (int x = 4; x < 6; x++) {
					for (int y = 1; y < 5; y++) helper.assertTrue(stage.isStill(x, y, 1, Fluids.WATER) && stage.isStill(x, y, 2, Fluids.WATER), "Not full: " + pump.news());
				}
			})
			.thenWaitUntil(() -> helper.assertTrue(pump.news().equals("The basin is full."), pump.news()))
			.thenExecute(() -> {
				check(stage.get(2, 3, 2).is(Machines.SCREW), "It has no screw");
				check(stage.isStill(3, 4, 2, Fluids.WATER), "Nothing in front");
				check(stage.isStill(1, 1, 1, Fluids.WATER) && stage.isStill(2, 2, 2, Fluids.WATER), "It used up the water");
				pump.change(stage.level(), PumpMode.DRAIN);
			})
			.thenWaitUntil(() -> {
				for (int x = 1; x < 3; x++) {
					for (int y = 1; y < 3; y++) helper.assertTrue(stage.get(x, y, 1).getFluidState().isEmpty() && stage.get(x, y, 2).getFluidState().isEmpty(), "Not empty: " + pump.news());
				}
			})
			.thenExecute(() -> {
				check(stage.isStill(4, 3, 1, Fluids.WATER), "It emptied the wrong pool");
				for (int y = 4; y > 0; y--) stage.fill(3, y, 1, 5, y, 2, y == 4 ? Blocks.STONE : Blocks.AIR);
				stage.fill(3, 1, 1, 5, 4, 2, Blocks.STONE);
				stage.fill(4, 1, 1, 5, 4, 2, Blocks.AIR);
				stage.set(3, 4, 2, Blocks.AIR);
				stage.fill(1, 1, 1, 2, 2, 2, Blocks.LAVA);
				pump.change(stage.level(), PumpMode.STREAM);
			})
			.thenWaitUntil(() -> helper.assertTrue(stage.isStill(3, 4, 2, Fluids.LAVA) && !stage.get(4, 4, 2).getFluidState().isEmpty(), "No lava pours out: " + pump.news()))
			.thenExecute(() -> {
				int left = 0;
				for (int x = 1; x < 3; x++) {
					for (int y = 1; y < 3; y++) left += (stage.isStill(x, y, 1, Fluids.LAVA) ? 1 : 0) + (stage.isStill(x, y, 2, Fluids.LAVA) ? 1 : 0);
				}
				check(left == 7, left + " lava left of 8, and one poured out");
				stage.set(2, 4, 2, stage.get(2, 4, 2).setValue(PowerPart.TURNING, false));
			})
			.thenWaitUntil(() -> helper.assertTrue(stage.get(4, 4, 2).getFluidState().isEmpty() && !stage.isStill(3, 4, 2, Fluids.LAVA), "The lava does not stop with the pump"))
			.thenExecute(() -> {
				// No more to burn or drown the neighbors.
				stage.fill(0, 1, 0, 6, 4, 3, Blocks.STONE);
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:machines", maxTicks = 4000)
	public void trapsKnowTheirPeople(GameTestHelper helper) {
		Stage stage = stage(helper);
		stage.set(1, 1, 1, Machines.STONE_TRAP);
		stage.set(5, 1, 1, Machines.WEAPON_TRAP);
		stage.set(1, 1, 5, Machines.SPIKES);
		stage.set(5, 1, 5, Machines.PLATE);
		stage.set(5, 1, 6, Blocks.REDSTONE_LAMP);
		TrapBlockEntity stones = (TrapBlockEntity) stage.level().getBlockEntity(stage.at(1, 1, 1)), blades = (TrapBlockEntity) stage.level().getBlockEntity(stage.at(5, 1, 1));
		for (int i = 0; i < TrapBlockEntity.ROOM; i++) check(stones.load(new ItemStack(Items.COBBLESTONE)), "No room for " + i + " stones");
		check(!stones.load(new ItemStack(Items.COBBLESTONE)), "It takes too many stones");
		TrapBlock weapons = (TrapBlock) Machines.WEAPON_TRAP;
		check(weapons.accepts(new ItemStack(Items.IRON_SWORD)) && !weapons.accepts(new ItemStack(Items.IRON_HELMET)) && !weapons.accepts(new ItemStack(Items.STICK)), "It takes the wrong weapons");
		blades.load(new ItemStack(Items.DIAMOND_SWORD));
		blades.load(new ItemStack(Items.IRON_AXE));
		check(stage.get(1, 1, 1).getValue(TrapBlock.LOADED) && stage.get(5, 1, 1).getValue(TrapBlock.LOADED), "Nobody can see that it is loaded");
		int[][] spots = {{1, 1}, {5, 1}, {1, 5}, {5, 5}};
		List<Mob> friends = java.util.stream.Stream.of(spots).map(s -> (Mob) helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, s[0], 1, s[1])).toList();
		friends.forEach(f -> f.snapTo(f.getX(), f.getY() + 0.13, f.getZ()));
		Mob[] foes = new Mob[4];
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> stage.set(1, 1, 6, Blocks.REDSTONE_BLOCK)).thenIdle(30)
			.thenExecute(() -> {
				check(friends.stream().allMatch(f -> f.isAlive() && f.getHealth() == f.getMaxHealth()), "A villager was hurt");
				check(stones.loaded().size() == TrapBlockEntity.ROOM && !stage.get(5, 1, 5).getValue(SignalBlock.POWERED), "Set off by a villager");
				check(stage.get(1, 1, 5).getValue(SpikesBlock.POWERED), "The spikes stay down");
				friends.forEach(Mob::discard);
				stage.set(1, 1, 6, Blocks.AIR);
				for (int i = 0; i < 4; i++) foes[i] = helper.spawnWithNoFreeWill(EntityTypes.HUSK, spots[i][0], 1, spots[i][1]);
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(foes[0].getHealth() < foes[0].getMaxHealth() && stones.loaded().size() < TrapBlockEntity.ROOM, "No stone fell");
				helper.assertTrue(foes[1].getHealth() < 10, "The blades did not strike: " + foes[1].getHealth());
				helper.assertTrue(stage.get(5, 1, 5).getValue(SignalBlock.POWERED) && stage.get(5, 1, 6).getValue(RedstoneLampBlock.LIT), "The plate feels no enemy");
			})
			.thenExecute(() -> stage.set(1, 1, 6, Blocks.REDSTONE_BLOCK)).thenIdle(3)
			.thenExecute(() -> {
				check(foes[2].getHealth() < foes[2].getMaxHealth() || !foes[2].isAlive(), "The spikes stab nobody");
				for (Mob foe : foes) foe.discard();
			})
			.thenWaitUntil(() -> helper.assertTrue(!stage.get(5, 1, 5).getValue(SignalBlock.POWERED), "The plate stays down"))
			.thenExecute(() -> {
				check(blades.getItem(0).getDamageValue() > 0, "The blades do not wear");
				stage.set(5, 1, 5, Machines.PLATE.defaultBlockState().setValue(PlateBlock.MODE, PlateBlock.Mode.WATER));
				stage.set(4, 1, 5, Blocks.WATER);
			})
			.thenWaitUntil(() -> helper.assertTrue(stage.get(5, 1, 5).is(Machines.PLATE) && stage.get(5, 1, 5).getValue(SignalBlock.POWERED), "The plate feels no water"))
			.thenExecute(() -> stage.set(4, 1, 5, Blocks.AIR))
			.thenWaitUntil(() -> helper.assertTrue(!stage.get(5, 1, 5).getValue(SignalBlock.POWERED), "The plate still feels water"))
			.thenExecute(() -> {
				// Whoever is not of this place is felt too, if it is set to that.
				stage.set(5, 1, 5, Machines.PLATE.defaultBlockState().setValue(PlateBlock.MODE, PlateBlock.Mode.ANYONE));
				LivingEntity cow = helper.spawnWithNoFreeWill(EntityTypes.COW, 5, 1, 5);
				check(cow.isAlive(), "No cow");
			})
			.thenWaitUntil(() -> helper.assertTrue(stage.get(5, 1, 5).getValue(SignalBlock.POWERED), "The plate feels no cow"))
			.thenExecute(() -> {
				check(stage.get(1, 1, 1).is(Machines.STONE_TRAP) && stage.get(1, 1, 5).is(Machines.SPIKES), "Water washed a trap away");
			}).thenSucceed();
	}

	private static int count(Container container, Item item) {
		return container.countItem(item);
	}

	/** Loads at the bottom, climbs a step, unloads at the top, and comes back for more. */
	@GameTest(environment = "dfworlds-test:machines", maxTicks = 6000)
	public void cartsHaulByThemselves(GameTestHelper helper) {
		Stage stage = stage(helper);
		stage.fill(4, 1, 3, 7, 1, 4, Blocks.STONE);
		BlockState rail = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
		stage.set(6, 2, 3, Machines.HAUL_STOP.defaultBlockState().setValue(HaulStopBlock.SHAPE, RailShape.EAST_WEST).setValue(HaulStopBlock.LOADS, false));
		for (int x : new int[] {4, 5}) stage.set(x, 2, 3, rail);
		stage.set(3, 1, 3, rail.setValue(RailBlock.SHAPE, RailShape.ASCENDING_EAST));
		stage.set(2, 1, 3, rail);
		stage.set(1, 1, 3, Machines.HAUL_STOP.defaultBlockState().setValue(HaulStopBlock.SHAPE, RailShape.EAST_WEST));
		stage.set(1, 1, 4, Blocks.CHEST);
		stage.set(6, 2, 4, Blocks.CHEST);
		check(BaseRailBlock.isRail(stage.get(1, 1, 3)), "Not a rail");
		stage.chest(1, 1, 4).setItem(3, new ItemStack(Items.COBBLESTONE, 40));
		stage.chest(1, 1, 4).setItem(7, new ItemStack(Items.IRON_INGOT, 3));
		AbstractMinecartContainer cart = helper.spawn(EntityTypes.CHEST_MINECART, 1, 1, 3);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(count(stage.chest(6, 2, 4), Items.COBBLESTONE) == 40 && count(stage.chest(6, 2, 4), Items.IRON_INGOT) == 3,
				"Not all has arrived. Cart at " + cart.position().subtract(net.minecraft.world.phys.Vec3.atLowerCornerOf(stage.at(0, 0, 0))) + " with " + count(cart, Items.COBBLESTONE)))
			.thenWaitUntil(() -> helper.assertTrue(cart.blockPosition().equals(stage.at(1, 1, 3)), "The cart does not come back"))
			.thenExecute(() -> {
				check(cart.isEmpty(), "The cart came back full");
				((HaulStopBlockEntity) stage.level().getBlockEntity(stage.at(1, 1, 3))).setKind(new ItemStack(Items.IRON_INGOT));
				stage.chest(1, 1, 4).setItem(0, new ItemStack(Items.COBBLESTONE, 5));
				stage.chest(1, 1, 4).setItem(1, new ItemStack(Items.IRON_INGOT, 5));
				stage.set(1, 1, 2, Blocks.REDSTONE_BLOCK);
			})
			.thenWaitUntil(() -> helper.assertTrue(count(cart, Items.IRON_INGOT) == 5, "It does not load again")).thenIdle(120)
			.thenExecute(() -> {
				check(cart.blockPosition().equals(stage.at(1, 1, 3)), "The signal does not hold it");
				check(count(stage.chest(1, 1, 4), Items.COBBLESTONE) == 5, "It took more than iron");
				stage.set(1, 1, 2, Blocks.AIR);
			})
			.thenWaitUntil(() -> helper.assertTrue(count(stage.chest(6, 2, 4), Items.IRON_INGOT) == 8, "The iron has not arrived"))
			.thenExecute(cart::discard).thenSucceed();
	}

	/** Everything that is made drops itself, and has a recipe. */
	@GameTest(environment = "dfworlds-test:machines")
	public void everyMachineCanBeMadeAndTakenAway(GameTestHelper helper) {
		Stage stage = stage(helper);
		for (Block block : List.of(Machines.AXLE, Machines.GEAR_BOX, Machines.WATER_WHEEL, Machines.WINDMILL, Machines.SCREW_PUMP, Machines.MILLSTONE, Machines.FLOODGATE, Machines.DRAWBRIDGE,
				Machines.STONE_TRAP, Machines.WEAPON_TRAP, Machines.SPIKES, Machines.PLATE, Machines.ALARM, Machines.HAUL_STOP)) {
			List<ItemStack> drops = Block.getDrops(block.defaultBlockState(), stage.level(), stage.at(1, 1, 1), null, null, new ItemStack(Items.IRON_PICKAXE));
			check(drops.size() == 1 && drops.getFirst().is(block.asItem()), block + " drops " + drops);
			var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block));
			check(stage.level().getServer().getRecipeManager().byKey(key).isPresent(), "No recipe for " + block);
		}
		check(Block.getDrops(Machines.GATE_SECTION.defaultBlockState(), stage.level(), stage.at(1, 1, 1), null, null, new ItemStack(Items.IRON_PICKAXE)).isEmpty(), "A grille can be carried away");
		helper.succeed();
	}

	/** Large machines may not slow the game down. */
	@GameTest(environment = "dfworlds-test:machines", maxTicks = 400)
	public void largeMachinesAreQuick(GameTestHelper helper) {
		Stage stage = stage(helper);
		ServerLevel level = stage.level();
		int top = 101;
		for (int x = 0; x < 4; x++) {
			for (int y = 1; y < top; y++) level.setBlock(stage.at(x, y, 0), Machines.AXLE.defaultBlockState(), 2 | 16 | 512);
			level.setBlock(stage.at(x, top, 0), Machines.GEAR_BOX.defaultBlockState(), 2 | 16 | 512);
		}
		check(PowerTrain.of(level, stage.at(0, 1, 0)).parts().size() == 404, "They are not joined: " + PowerTrain.of(level, stage.at(0, 1, 0)).parts().size());
		for (int i = 0; i < 100; i++) PowerTrain.update(level, stage.at(0, 1, 0));
		long start = System.nanoTime();
		for (int i = 0; i < 100; i++) PowerTrain.update(level, stage.at(0, 1, 0));
		double train = (System.nanoTime() - start) / 1e8;

		Links links = Links.of(level);
		stage.fill(6, 1, 0, 6, 20, 0, Blocks.REDSTONE_LAMP);
		stage.set(6, 1, 1, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
		for (int i = 0; i < 300; i++) links.add(stage.at(6, 1, 1), stage.at(6, 1 + i % 20, 0));
		for (int i = 0; i < 200; i++) links.tick(level);
		start = System.nanoTime();
		for (int i = 0; i < 100; i++) links.tick(level);
		double linked = (System.nanoTime() - start) / 1e8;
		start = System.nanoTime();
		int on = 0;
		BlockPos[] spots = {stage.at(1, 1, 3), stage.at(2, 1, 3), stage.at(3, 1, 3), stage.at(4, 1, 3)};
		for (int i = 0; i < 100_000; i++) on += Links.isOn(level, spots[i % 4]) ? 1 : 0;
		double asked = (System.nanoTime() - start) / 1e5;
		DfWorldsMod.LOGGER.info("Machines: a train of 404 parts takes {} ms, 300 links {} ms, one question {} ns", train, linked, asked);
		links.cut(level, stage.at(6, 1, 1));
		stage.fill(0, 1, 0, 3, top, 0, Blocks.AIR);
		check(on == 0 && train < 10 && linked < 5 && asked < 5000, "Slow: " + train + " ms, " + linked + " ms, " + asked + " ns");
		helper.succeed();
	}

	/** What a player sees and does must not fall over in a fresh block. */
	@GameTest(environment = "dfworlds-test:machines")
	public void lookingAtMachinesTellsWhatTheyDo(GameTestHelper helper) {
		Stage stage = stage(helper);
		ServerPlayer player = survivor(helper, 3.5, 3.5);
		for (Block block : List.of(Machines.GEAR_BOX, Machines.AXLE, Machines.WATER_WHEEL, Machines.WINDMILL, Machines.SCREW_PUMP, Machines.MILLSTONE, Machines.STONE_TRAP, Machines.WEAPON_TRAP, Machines.PLATE,
				Machines.ALARM, Machines.HAUL_STOP)) {
			stage.set(2, 1, 2, block);
			for (boolean sneak : new boolean[] {false, true}) {
				player.setShiftKeyDown(sneak);
				check(stage.get(2, 1, 2).useWithoutItem(stage.level(), player, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(stage.at(2, 1, 2)), Direction.UP, stage.at(2, 1, 2), false)).consumesAction(),
					"Nothing happens at " + block);
			}
		}
		stage.set(2, 1, 2, Blocks.AIR);
		check(stage.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(stage.at(2, 1, 2)).inflate(2)).isEmpty(), "Something fell out");
		stage.leave(player);
		helper.succeed();
	}
}
