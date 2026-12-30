package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** A clearing with beasts to take pictures of. */
public final class HuntScenes {
	private static final int WIDE = 15;
	private static BlockPos clearing;
	private static Mob bear;

	private HuntScenes() {}

	/** Levels the ground around the player, with some grass and stones on it. */
	public static void clear(ServerPlayer player) {
		ServerLevel level = player.level();
		clearing = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.blockPosition());
		Random random = new Random(5);
		for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) {
			if (x * x + z * z > WIDE * WIDE + random.nextInt(30)) continue;
			for (int y = 0; y < 24; y++) level.setBlock(clearing.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			for (int y = -3; y < 0; y++) level.setBlock(clearing.offset(x, y, z), (y == -1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
			int roll = random.nextInt(40);
			if (z < -1 && roll < 7) level.setBlock(clearing.offset(x, 0, z), (roll < 5 ? Blocks.SHORT_GRASS : roll == 5 ? Blocks.FERN : Blocks.MOSSY_COBBLESTONE).defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		player.teleportTo(level, clearing.getX() + 0.5, clearing.getY(), clearing.getZ() + 3.5, Set.of(), 180, 22, true);
		player.getInventory().clearContent();
	}

	private static Mob beast(ServerPlayer player, EntityType<? extends Mob> type, double x, double z, float turn) {
		Mob mob = type.create(player.level(), EntitySpawnReason.EVENT);
		mob.setBaby(false);
		mob.setNoAi(true);
		mob.snapTo(clearing.getX() + 0.5 + x, clearing.getY(), clearing.getZ() + 0.5 + z, turn, 0);
		mob.setYHeadRot(turn);
		mob.setYBodyRot(turn);
		player.level().addFreshEntity(mob);
		return mob;
	}

	/** What somebody knows after some weeks in the wild. */
	public static void learn(ServerPlayer player) {
		HuntersBook.change(player, book -> {

			for (String id : List.of("cow", "sheep", "wolf", "bear", "spider", "zombie", "skeleton", "enderman", "dragon")) book.study(Species.of(id), 10 + id.length() * 6);
			Species bear = Species.of("bear"), dead = Species.of("zombie"), dragon = Species.of("dragon");
			for (Fact fact : bear.facts()) if (fact != Fact.FRAILTY) book.learn(bear, fact);
			for (int i = 0; i < 4; i++) book.killed(bear);
			for (Fact fact : dead.facts()) book.learn(dead, fact);
			for (int i = 0; i < 23; i++) book.killed(dead);
			book.learn(dragon, Fact.HABITS);
			book.learn(dragon, Fact.OPENING);
			for (Species one : HuntersPage.alone(player.level()).stream().limit(2).toList()) {
				book.study(one, 50);
				book.learn(one, Fact.BANE);
			}
			return null;
		});
		HuntersBook.follow(player, "bear");
	}

	/** A bear that fell a moment ago, and a hunter with a knife. */
	public static void kill(ServerPlayer player) {
		bear = beast(player, EntityTypes.POLAR_BEAR, 0.4, 0, 60);
		player.getInventory().setItem(0, new ItemStack(Hunt.KNIFE));
		player.getInventory().setItem(1, new ItemStack(Items.IRON_SPEAR));
		player.getInventory().setItem(2, new ItemStack(Items.BOW));
		player.getInventory().setItem(3, new ItemStack(Hunt.MEAT_BAIT, 5));
		player.getInventory().setItem(8, new ItemStack(Hunt.item(Part.SINEW), 6));
		player.getInventory().setSelectedSlot(0);
		bear.hurtServer(player.level(), player.damageSources().playerAttack(player), 500);
	}

	public static boolean isLying(ServerPlayer player) { return !bear.isRemoved() && Carcasses.stays(bear); }
	public static boolean hasParts(ServerPlayer player) { return player.getInventory().contains(stack -> stack.getItem() instanceof PartItem item && !stack.is(Hunt.item(Part.SINEW))) || player.getInventory().countItem(Hunt.item(Part.SINEW)) > 6; }

	/** Another bear farther off, whose tracks begin here. */
	public static void track(ServerPlayer player) {
		bear.discard();
		beast(player, EntityTypes.POLAR_BEAR, -3, -11, 20);
		player.teleportTo(player.level(), clearing.getX() + 1.5, clearing.getY(), clearing.getZ() + 3.5, Set.of(), 170, 24, true);
	}

	/** Bait, and those who came to it. */
	public static void lure(ServerPlayer player) {
		beast(player, EntityTypes.WOLF, 2, -1.5, 90).setNoAi(false);
		Baits.lay(player.level(), net.minecraft.world.phys.Vec3.atBottomCenterOf(clearing).add(0.3, 0.05, -1.5), new ItemStack(Hunt.MEAT_BAIT));
	}

	/** Something that this world alone has. */
	public static void meet(ServerPlayer player) {
		Behemoth beast = (Behemoth) beast(player, Behemoth.TYPE, 0, -7, 20);
		beast.setForm(Forms.any(77));
		beast.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
	}

	/** Gear with parts on it. */
	public static ItemStack fitted() {
		ItemStack spear = new ItemStack(Items.IRON_SPEAR);
		spear.set(Fitting.TYPE, new Fitting(Part.FANG));
		return spear;
	}
}
