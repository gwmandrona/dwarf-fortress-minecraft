package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.LongStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

/** Sets up forgotten beasts for tests and pictures. */
public final class BeastScenes {
	private static final int FLOOR = 250;

	private BeastScenes() {
	}

	/** The first few made-up beasts that are like this. */
	public static List<Form> some(int count, Predicate<Form> wanted) {
		return LongStream.range(0, 100_000).mapToObj(Forms::any).filter(wanted).limit(count).toList();
	}

	/** A beast that no history knows of, standing still if asked. */
	public static Behemoth place(ServerLevel level, BlockPos pos, Form form, boolean still) {
		Behemoth beast = Behemoth.TYPE.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		beast.setForm(form);
		beast.setNoAi(still);
		beast.setPersistenceRequired();
		level.addFreshEntity(beast);
		return beast;
	}

	/** Puts beasts in rows on a platform in the sky, with the player before them. */
	public static void show(ServerPlayer player, List<Form> forms, int rows) {
		clear(player);
		int inRow = (forms.size() + rows - 1) / rows;
		for (int i = 0; i < forms.size(); i++) {
			int row = i / inRow;
			BlockPos pos = new BlockPos((i % inRow) * 6 - (inRow - 1) * 3, FLOOR + 1 + row * 3, row * 7);
			for (BlockPos step : BlockPos.betweenClosed(pos.offset(-3, -1, -2), pos.offset(3, -1, 3))) player.level().setBlockAndUpdate(step, Blocks.SMOOTH_STONE.defaultBlockState());
			Behemoth beast = place(player.level(), pos, forms.get(i), true);
			// A little to the side shows more of it.
			beast.setYRot(150);
			beast.setYBodyRot(150);
			beast.setYHeadRot(160);
		}
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), 0, FLOOR + 5, -5 - inRow * 1.7, Set.of(), 0, 10, true);
	}

	/** One beast that fights a villager before the player's eyes. */
	public static void fight(ServerPlayer player, Attack attack) {
		clear(player);
		for (BlockPos step : BlockPos.betweenClosed(-14, FLOOR, -4, 14, FLOOR, 16)) player.level().setBlockAndUpdate(step, Blocks.GRASS_BLOCK.defaultBlockState());
		Behemoth beast = place(player.level(), new BlockPos(-5, FLOOR + 1, 6), some(1, form -> form.attack() == attack && !form.flies()).getFirst(), false);
		var prey = EntityTypes.IRON_GOLEM.create(player.level(), null, new BlockPos(5, FLOOR + 1, 6), EntitySpawnReason.EVENT, false, false);
		prey.setNoAi(true);
		player.level().addFreshEntity(prey);
		beast.setTarget(prey);
		player.teleportTo(player.level(), 0, FLOOR + 4, -6, Set.of(), 0, 14, true);
	}

	private static void clear(ServerPlayer player) {
		player.level().getEntitiesOfClass(Entity.class, player.getBoundingBox().inflate(120), entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
		for (BlockPos step : BlockPos.betweenClosed(-30, FLOOR, -6, 30, FLOOR + 8, 24)) player.level().setBlockAndUpdate(step, Blocks.AIR.defaultBlockState());
	}
}
