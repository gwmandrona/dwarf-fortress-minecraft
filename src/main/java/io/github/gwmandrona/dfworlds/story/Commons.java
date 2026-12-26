package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.building.Yard;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** What a town shares: paved streets, and the fields, gardens and wells between its houses. They are only made together with the land. */
final class Commons {
	/** What streets are made of. New houses may stand on it. */
	static final Set<Block> PAVING = Set.of(Blocks.COBBLESTONE, Blocks.GRAVEL, Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.STONE_BRICKS, Blocks.ANDESITE, Blocks.SMOOTH_SANDSTONE,
		Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.PACKED_MUD, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF, Blocks.BLACKSTONE, Blocks.MOSS_BLOCK);

	private Commons() {}

	static void lay(ChunkAccess chunk, StoryLevel level, BiConsumer<BlockPos, BlockState> out) {
		ChunkPos pos = chunk.getPos();
		for (StoryLevel.PlacedSite place : level.streetsIn(pos)) {
			Look look = place.plan().look();
			if (look == null) continue;
			boolean cared = !SiteFate.lookOf(level.history(), place.site()).ruined();
			if (place.plan().plots().stream().noneMatch(p -> p.use() == TownPlan.Use.FIRE)) {
				for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) pave(level, place, look, x, z, cared, out);
			}
			for (TownPlan.Open open : level.yards(place)) {
				int cx = place.centerX() + open.x(), cz = place.centerZ() + open.z();
				if (Math.abs(cx - pos.getMiddleBlockX()) > 16 + Yard.REACH || Math.abs(cz - pos.getMiddleBlockZ()) > 16 + Yard.REACH || !isLevel(level, cx, cz)) continue;
				Look own = TownPlan.lookOf(look, look.kind(), open.x(), open.z());
				Masonry.lay(own, open.yard().draw(own, cared), (x, y, z) -> new BlockPos(cx + x, level.ground().at(cx + x, cz + z) + y, cz + z), Rotation.NONE, out);
			}
		}
	}

	/** Dry, and not too steep to stand on. */
	private static boolean isLevel(StoryLevel level, int cx, int cz) {
		int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
		for (int x = -Yard.REACH; x <= Yard.REACH; x += Yard.REACH) {
			for (int z = -Yard.REACH; z <= Yard.REACH; z += Yard.REACH) {
				int ground = level.ground().at(cx + x, cz + z);
				if (level.dry().at(cx + x, cz + z) > ground) return false;
				lowest = Math.min(lowest, ground);
				highest = Math.max(highest, ground);
			}
		}
		return highest - lowest <= 3;
	}

	private static void pave(StoryLevel level, StoryLevel.PlacedSite place, Look look, int x, int z, boolean cared, BiConsumer<BlockPos, BlockState> out) {
		int ground = level.ground().at(x, z);
		if (!level.isStreet(new BlockPos(x, ground, z), 0) || level.dry().at(x, z) > ground) return;
		boolean middle = level.isStreet(new BlockPos(x + 1, ground, z), 0) && level.isStreet(new BlockPos(x - 1, ground, z), 0) && level.isStreet(new BlockPos(x, ground, z + 1), 0) && level.isStreet(new BlockPos(x, ground, z - 1), 0);
		int luck = look.pick(x * 7 + z * 131, 12);
		// Edges are worn, and grass takes back what nobody walks on.
		if (luck < (cared ? middle ? 0 : 5 : 8)) return;
		out.accept(new BlockPos(x, ground, z), paving(look, x, z));
	}

	static BlockState paving(Look look, int x, int z) { return stone(look, look.pick(x * 7 + z * 131, 12), patch(look, x, z)); }

	/** Which of the stones lies here: mostly the common one, 3, with the others in patches a few blocks wide. */
	private static int patch(Look look, int x, int z) {
		int cellX = Math.floorDiv(x, 4), cellZ = Math.floorDiv(z, 4);
		double inX = Math.floorMod(x, 4) / 4.0, inZ = Math.floorMod(z, 4) / 4.0;
		double worn = (corner(look, cellX, cellZ) * (1 - inX) + corner(look, cellX + 1, cellZ) * inX) * (1 - inZ)
			+ (corner(look, cellX, cellZ + 1) * (1 - inX) + corner(look, cellX + 1, cellZ + 1) * inX) * inZ + look.pick(x * 13 + z * 57, 100) * 0.0012;
		return worn < 0.32 ? 0 : worn < 0.42 ? 1 : worn > 0.8 ? 2 : 3;
	}

	private static double corner(Look look, int x, int z) { return look.pick(x * 311 + z * 1709, 1000) / 1000.0; }

	private static BlockState stone(Look look, int luck, int other) {
		Block block = look.culture() == Culture.ELF ? other == 0 ? Blocks.COARSE_DIRT : Blocks.MOSS_BLOCK
			: look.culture() == Culture.GOBLIN ? other == 0 ? Blocks.GRAVEL : other == 1 ? Blocks.COARSE_DIRT : Blocks.BLACKSTONE
			: look.culture() == Culture.DWARF ? other == 0 ? Blocks.TUFF : other == 1 ? Blocks.GRAVEL : Blocks.COBBLED_DEEPSLATE
			: look.region() == Region.SAND ? other == 0 ? Blocks.SANDSTONE : Blocks.SMOOTH_SANDSTONE : look.region() == Region.BADLANDS ? other == 0 ? Blocks.PACKED_MUD : Blocks.RED_SANDSTONE
			: look.wealth() > 1 ? other == 0 ? Blocks.ANDESITE : other == 1 && luck > 8 ? Blocks.STONE_BRICKS : other == 2 ? Blocks.GRAVEL : Blocks.COBBLESTONE
			: other == 0 ? Blocks.GRAVEL : other == 1 ? Blocks.COARSE_DIRT : Blocks.DIRT_PATH;
		return block.defaultBlockState();
	}
}
