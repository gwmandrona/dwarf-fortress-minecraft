package io.github.gwmandrona.dfworlds.alchemy;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Makes brews for the tests of other packages, and an alchemist's room to take pictures of. */
public final class AlchemyScenes {
	/** Something that the player in the pictures does not know yet. */
	public static final String UNKNOWN = "spider_eye";
	private static final int UP = 40;

	private static BlockPos room;

	private AlchemyScenes() {}

	public static ItemStack brew(Form form, Virtue virtue, int strength) {
		return BrewItem.stack(Vial.of(new Brew(form, virtue, Optional.empty(), Optional.empty(), strength, Grade.PLAIN, 0x80C080), 0), 1);
	}

	private static void put(ServerLevel level, int x, int y, int z, Block block) { put(level, x, y, z, block.defaultBlockState()); }

	private static void put(ServerLevel level, int x, int y, int z, BlockState state) { level.setBlockAndUpdate(room.offset(x, y, z), state); }

	/** A room of stone and dark wood high above the ground, with the player before the alembic. */
	public static void laboratory(ServerPlayer player) {
		ServerLevel level = player.level();
		room = player.blockPosition().above(UP);
		for (BlockPos pos : BlockPos.betweenClosed(room.offset(-6, -1, -7), room.offset(6, 6, 7))) {
			int x = pos.getX() - room.getX(), y = pos.getY() - room.getY(), z = pos.getZ() - room.getZ();
			boolean wall = Math.abs(x) == 6 || y == -1 || y == 6 || Math.abs(z) == 7;
			level.setBlockAndUpdate(pos, (!wall ? Blocks.AIR : y == -1 ? Blocks.SPRUCE_PLANKS : y == 6 ? Blocks.DARK_OAK_PLANKS : (x + y * 3 + z) % 5 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
		}
		for (int x : new int[] {-5, 5}) for (int y = 0; y < 6; y++) put(level, x, y, -6, Blocks.DARK_OAK_LOG);
		for (int x = -4; x <= 4; x++) {
			put(level, x, 3, -6, Blocks.BOOKSHELF);
			put(level, x, 0, -6, Math.abs(x) % 3 == 1 ? Blocks.BARREL : Blocks.POLISHED_ANDESITE);
		}
		put(level, -3, 1, -6, Blocks.POTTED_RED_TULIP);
		put(level, 3, 1, -6, Blocks.POTTED_BROWN_MUSHROOM);
		put(level, -2, 1, -6, Blocks.DECORATED_POT);
		put(level, 2, 1, -6, Blocks.AMETHYST_CLUSTER);
		put(level, 4, 1, -6, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
		put(level, -4, 1, -6, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 2).setValue(BlockStateProperties.LIT, true));
		put(level, 0, 1, -6, Alchemy.ALEMBIC.defaultBlockState().setValue(AlembicBlock.LIT, true).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
		put(level, 0, 5, -2, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
		for (int x = -4; x <= 4; x += 4) put(level, x, 4, -4, Blocks.LIGHT);
		put(level, 0, 4, 4, Blocks.LIGHT);
		put(level, -5, 0, -2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
		player.teleportTo(level, room.getX() + 1.1, room.getY(), room.getZ() - 3.1, Set.of(), 156, 14, true);
		player.getInventory().clearContent();
	}

	private static AlembicBlockEntity still(ServerPlayer player) { return (AlembicBlockEntity) player.level().getBlockEntity(room.offset(0, 1, -6)); }

	/** Fills the pack, and half of the notes. */
	public static void study(ServerPlayer player) {
		still(player).getLevel().setBlockAndUpdate(still(player).getBlockPos(), still(player).getBlockState().setValue(AlembicBlock.LIT, false));
		Rules rules = Alchemy.rules(player.level());
		Random random = new Random(12);
		List<Substance> parts = null;
		while (parts == null) {
			Recipes.Recipe recipe = Recipes.of(rules, random);
			if (recipe.parts().size() == 3 && recipe.outcome().strength() >= 2) parts = recipe.parts();
		}
		Notes notes = Notebook.of(player);
		for (Substance part : parts) notes.learn(rules, Notes.Fact.of(part));
		notes.learn(rules, Notes.Fact.of(Family.FLOWERS));
		notes.learn(rules, Notes.Fact.of(Notes.Kind.HEAT, rules.mix(parts).first()));
		for (int i = 0; i < 55; i++) {
			Notes.Fact fact = notes.unknown(random);
			if (!fact.of().equals(UNKNOWN)) notes.learn(rules, fact);
		}
		Notebook.keep(player, notes);
		for (int i = 0; i < 6; i++) {
			List<Substance> some = new java.util.ArrayList<>(Substance.ALL);
			java.util.Collections.shuffle(some, random);
			List<Substance> three = some.subList(0, 3);
			Notebook.observe(player, new Trial(three.stream().map(Substance::item).toList(), Form.values()[i % 4], rules.mix(three), false));
		}
		notes = Notebook.of(player);
		for (Substance guess : Substance.ALL) if (!notes.knows(Notes.Fact.of(guess)) && random.nextInt(3) == 0) notes.guess(guess.item(), random.nextInt(Rules.ESSENCES));
		Notebook.keep(player, notes);
		int slot = 0;
		for (Substance part : parts) player.getInventory().setItem(slot++, Alchemy.stackOf(part.item()).copyWithCount(6));
		player.getInventory().setItem(slot++, new ItemStack(Items.GLASS_BOTTLE, 8));
		for (String more : List.of("gunpowder", "honeycomb", "slime_ball", "bread", "iron_sword")) player.getInventory().setItem(slot++, Alchemy.stackOf(more));
		for (int i = 0; i < Substance.ALL.size() && slot < 30; i += 5) player.getInventory().setItem(slot++, Alchemy.stackOf(Substance.ALL.get(i).item()).copyWithCount(1 + i % 7));
	}

	public static void open(ServerPlayer player) { Workbench.open(player, still(player)); }

	/** Three husks at the other end of the room, and a flask in the player's hand. */
	public static void fight(ServerPlayer player) {
		ServerLevel level = player.level();
		player.getInventory().clearContent();
		player.teleportTo(level, room.getX() + 0.5, room.getY(), room.getZ() - 3.5, Set.of(), 0, 8, true);
		player.setItemInHand(InteractionHand.MAIN_HAND, BrewItem.stack(Vial.of(new Brew(Form.FLASK, Virtue.EMBER, Optional.empty(), Optional.empty(), 2, Grade.FINE, 0xE8963C), 0), 3));
		for (int i = -1; i <= 1; i++) {
			var husk = EntityTypes.HUSK.create(level, null, room.offset(i * 2, 0, 4), EntitySpawnReason.EVENT, false, false);
			husk.setNoAi(true);
			husk.setYRot(180);
			husk.setYHeadRot(180);
			husk.setYBodyRot(180);
			level.addFreshEntity(husk);
		}
	}

	public static boolean isHit(ServerPlayer player) {
		return !player.level().getEntitiesOfClass(Husk.class, new AABB(room).inflate(10), h -> Powers.level(h, Virtue.EMBER, false) > 0).isEmpty();
	}

	/** Deep in the ground, with ores and somebody behind the stone. */
	public static void mine(ServerPlayer player) {
		ServerLevel level = player.level();
		level.getEntitiesOfClass(Husk.class, new AABB(room).inflate(10)).forEach(Husk::discard);
		room = room.atY(10);
		Random random = new Random(5);
		List<Block> ores = List.of(Blocks.IRON_ORE, Blocks.GOLD_ORE, Blocks.DIAMOND_ORE, Blocks.REDSTONE_ORE, Blocks.COPPER_ORE, Blocks.EMERALD_ORE);
		for (BlockPos pos : BlockPos.betweenClosed(room.offset(-10, -6, -3), room.offset(10, 9, 14))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
		for (int i = 0; i < 14; i++) {
			BlockPos vein = room.offset(random.nextInt(15) - 7, random.nextInt(9) - 3, 4 + random.nextInt(6));
			Block ore = ores.get(i % ores.size());
			for (int j = 0; j < 4; j++) level.setBlockAndUpdate(vein.offset(random.nextInt(2), random.nextInt(2), random.nextInt(2)), ore.defaultBlockState());
		}
		for (BlockPos pos : BlockPos.betweenClosed(room.offset(-1, 0, -2), room.offset(1, 2, 2))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		for (BlockPos pos : BlockPos.betweenClosed(room.offset(3, 0, 7), room.offset(3, 1, 7))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(room.offset(-1, 0, 2), Blocks.LANTERN.defaultBlockState());
		var husk = EntityTypes.HUSK.create(level, null, room.offset(3, 0, 7), EntitySpawnReason.EVENT, false, false);
		husk.setNoAi(true);
		level.addFreshEntity(husk);
		player.teleportTo(level, room.getX() + 0.5, room.getY(), room.getZ() - 1.5, Set.of(), 0, 2, true);
		player.addEffect(new MobEffectInstance(Powers.effect(Virtue.SIGHT, true), 2400, 1));
	}
}
