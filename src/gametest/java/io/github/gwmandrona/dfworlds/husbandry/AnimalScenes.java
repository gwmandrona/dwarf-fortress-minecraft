package io.github.gwmandrona.dfworlds.husbandry;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Moves the player from one animal to the next, for the test in the real client. */
public final class AnimalScenes {
	private static final int HALF = 24;
	private static BlockPos stage;
	private static Mob mount;
	private static Vec3 start;

	private AnimalScenes() {
	}

	private static Mob put(ServerLevel level, Mob mob, double x, double z, float yaw) {
		mob.snapTo(stage.getX() + x, stage.getY(), stage.getZ() + z, yaw, 0);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
		level.addFreshEntity(mob);
		return mob;
	}

	private static Mob own(ServerPlayer player, Species species, double x, double z, float yaw, Training.Order order) {
		Mob mob = Animals.create(player.level(), stage, species);
		Animals.set(mob, Training.of(player.getUUID(), Stage.WELL_TRAINED, species.fights()).told(order));
		return put(player.level(), mob, x, z, yaw);
	}

	private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
		player.getAbilities().flying = y > 0;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), stage.getX() + x, stage.getY() + y, stage.getZ() + z, Set.of(), yaw, pitch, true);
	}

	/** A meadow on dry land. */
	public static void toMeadow(ServerPlayer player) {
		ServerLevel level = player.level();
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		BlockPos at = player.blockPosition();
		int top = 0;
		for (int x = -HALF; x <= HALF; x += 4) {
			for (int z = -HALF; z <= HALF; z += 4) {
				top = Math.max(top, terrain.column(at.getX() + x, at.getZ() + z).surfaceY());
			}
		}
		stage = new BlockPos(at.getX(), top + 8, at.getZ());
		for (BlockPos pos : BlockPos.betweenClosed(stage.offset(-HALF, -1, -HALF), stage.offset(HALF, 12, HALF))) {
			level.setBlock(pos, (pos.getY() < stage.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
		}
		player.getInventory().clearContent();
	}

	private static void clear(ServerPlayer player) {
		player.stopRiding();
		for (BlockPos pos : BlockPos.betweenClosed(stage.offset(-3, 0, 5), stage.offset(3, 4, 9))) {
			player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
		player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(60)).forEach(Mob::discard);
	}

	/** Puts down a cage with an animal in it, and gives the same as an item. */
	public static ItemStack cage(ServerLevel level, BlockPos pos, Species species, Training training) {
		ItemStack cage = Cages.with(level, species, training);
		level.setBlockAndUpdate(pos, Cages.CAGE.defaultBlockState().setValue(CageBlock.CLOSED, true));
		BlockItem.updateCustomBlockEntityTag(level, null, pos, cage);
		return cage;
	}

	/** Four cages and an open trap. */
	public static void showCages(ServerPlayer player) {
		ServerLevel level = player.level();
		int x = 3;
		for (Species species : List.of(Species.CAVE_DRAGON, Species.BEAR, Species.GIANT_CAVE_SPIDER, Species.ELK_BIRD)) {
			player.getInventory().setItem(4 - x, cage(level, stage.offset(x, 0, 0), species, species == Species.ELK_BIRD ? Training.of(player.getUUID(), Stage.TRAINED, false) : null));
			x -= 2;
		}
		level.setBlockAndUpdate(stage.offset(-5, 0, 0), Cages.CAGE.defaultBlockState());
		player.getInventory().setItem(8, new ItemStack(Items.BEEF, 12));
		player.getInventory().setSelectedSlot(8);
		look(player, -0.5, 0.2, 4.5, 180, 22);
	}

	/** Shows the bear in its cage. */
	public static void talkToCaged(ServerPlayer player) {
		AnimalTalk.at(player, stage.offset(1, 0, 0));
	}

	/** Everyone who can be trained, side by side. */
	public static void showAll(ServerPlayer player) {
		clear(player);
		for (int x = -5; x <= 3; x++) {
			player.level().setBlockAndUpdate(stage.offset(x, 0, 0), Blocks.AIR.defaultBlockState());
		}
		double x = 12;
		for (Species species : Species.values()) {
			Mob mob = own(player, species, x, x % 4 == 0 ? 0 : -3, 0, Training.Order.STAY);
			mob.setNoAi(true);
			x -= 2;
		}
		player.getInventory().clearContent();
		look(player, 1, 2.5, 11, 180, 12);
	}

	/** The orders for a bear. */
	public static void talkToBear(ServerPlayer player) {
		clear(player);
		Mob bear = own(player, Species.BEAR, 0, 0, 0, Training.Order.STAY);
		look(player, 0, 0, 3.5, 180, 15);
		AnimalTalk.open(player, bear);
	}

	/** On the back of an animal, looking along the meadow. */
	public static void ride(ServerPlayer player, String species) {
		clear(player);
		mount = own(player, Species.valueOf(species), 0, 14, 180, Training.Order.FOLLOW);
		look(player, 1, 0, 14, 180, 10);
		if (!HusbandryModule.mount(player, mount)) {
			// A camel's body has a seat of its own.
			player.startRiding(mount);
		}
		start = mount.position();
	}

	/** Up a step, and then up a wall if it can. */
	public static void rideAtWall(ServerPlayer player, String species) {
		ride(player, species);
		for (int x = -3; x <= 3; x++) {
			for (int y = 0; y < 5; y++) {
				player.level().setBlockAndUpdate(stage.offset(x, y, 5), Blocks.STONE_BRICKS.defaultBlockState());
			}
			for (int z = 6; z < 10; z++) {
				player.level().setBlockAndUpdate(stage.offset(x, 0, z), Blocks.STONE_BRICKS.defaultBlockState());
			}
		}
	}

	/** How high the animal got. */
	public static double climbed(ServerPlayer player) {
		return player.getVehicle() == mount ? mount.getY() - start.y : -1;
	}

	/** How far the player rode. */
	public static double ridden(ServerPlayer player) {
		return player.getVehicle() == mount ? mount.position().distanceTo(start) : -1;
	}

	/** The riders and war dogs of the peoples. */
	public static void showCavalry(ServerPlayer player) {
		clear(player);
		double x = 6;
		for (Mounts kind : Mounts.values()) {
			String race = switch (kind) {
				case HORSE -> "HUMAN";
				case BEAK_DOG -> "GOBLIN";
				case WAR_DOG -> "DWARF";
				case UNICORN, WAR_BEAR -> "ELF";
			};
			Mob soldier = NamedCreatures.spawnSoldier(player.level(), stage.offset((int) x, 0, 0), null, 85, race);
			Mob animal = Cavalry.bring(player.level(), soldier, 85, kind);
			for (Mob mob : List.of(soldier, animal)) {
				mob.setNoAi(true);
				mob.setYRot(0);
				mob.setYHeadRot(0);
				mob.setYBodyRot(0);
			}
			if (!kind.isRidden()) {
				animal.snapTo(animal.getX() - 1.3, animal.getY(), animal.getZ() + 0.5, 0, 0);
			}
			x -= 3;
		}
		look(player, 0, 1, 8, 180, 10);
	}

	/** A war bear against a zombie, for its owner. */
	public static void fight(ServerPlayer player) {
		clear(player);
		own(player, Species.BEAR, 1, 0, 90, Training.Order.FOLLOW);
		own(player, Species.CAVE_CRAWLER, 2, 2, 90, Training.Order.FOLLOW);
		look(player, 4, 0, 4, 135, 15);
		Mob zombie = EntityTypes.HUSK.create(player.level(), null, stage, EntitySpawnReason.EVENT, false, false);
		put(player.level(), zombie, -3, -2, 0);
		zombie.setTarget(player);
		player.setLastHurtByMob(zombie);
	}

	public static void hold(ServerPlayer player, ItemStack stack) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
	}
}
