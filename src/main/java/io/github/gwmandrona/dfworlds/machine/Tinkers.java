package io.github.gwmandrona.dfworlds.machine;

import io.github.gwmandrona.dfworlds.fortress.Stock;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** The work of a mechanic in a player's fortress: traps that are empty or jammed come first, and then new mechanisms. */
public final class Tinkers {
	private static final int ENOUGH = 32, MADE = 4, STONES = 4;
	private static final String MECHANISM = "dfworlds:mechanism";
	/** Traps that one shift is enough for. */
	private static final int MOST_TRAPS = 8;

	/** @param done false if {@code words} say why nothing was done */
	public record Shift(boolean done, String words) {
	}

	private Tinkers() {
	}

	/**
	 * @param area the whole fortress
	 * @param best takes one thing of a kind out of the stores
	 */
	public static Shift work(ServerLevel level, AABB area, Stock stock, Function<Predicate<ItemStack>, ItemStack> best) {
		int mended = 0;
		boolean noStone = false;
		for (int x = (int) area.minX >> 4; x <= (int) area.maxX >> 4; x++) {
			for (int z = (int) area.minZ >> 4; z <= (int) area.maxZ >> 4; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null) continue;
				for (BlockEntity entity : java.util.List.copyOf(chunk.getBlockEntities().values())) {
					if (!(entity instanceof TrapBlockEntity trap) || mended == MOST_TRAPS) continue;
					boolean worked = trap.isJammed();
					if (worked) trap.setJammed(false);
					if (trap.getBlockState().getBlock() instanceof StoneTrapBlock stones) {
						while (trap.loaded().size() < TrapBlockEntity.ROOM) {
							ItemStack stone = best.apply(stones::accepts);
							if (stone.isEmpty()) {
								noStone = true;
								break;
							}
							trap.load(stone);
							worked = true;
						}
					}
					if (worked) mended++;
				}
			}
		}
		if (mended > 0) return new Shift(true, "Set " + (mended == 1 ? "1 trap" : mended + " traps") + " again");
		if (noStone) return new Shift(false, "No cobblestone for the traps");
		if (stock.count(MECHANISM) >= ENOUGH) return new Shift(true, "All machines are in order");
		if (stock.count("cobblestone") < STONES) return new Shift(false, "No cobblestone");
		if (stock.count("iron_ingot") < 1) return new Shift(false, "No iron");
		int stored = stock.put(MECHANISM, MADE);
		if (stored == 0) return new Shift(false, "The stores are full");
		stock.take("cobblestone", STONES);
		stock.take("iron_ingot", 1);
		return new Shift(true, stored + " mechanisms");
	}
}
