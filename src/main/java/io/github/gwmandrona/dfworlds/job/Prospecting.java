package io.github.gwmandrona.dfworlds.job;

import java.util.stream.Collectors;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/** Break into different kinds of ore that nobody touched before. */
final class Prospecting implements Work {
	static final int FAR = 800;

	/** The same ore in another kind of rock is no news. */
	static String kindOf(BlockState state) {
		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().replaceFirst("_ore$", "");
		return id.substring(id.lastIndexOf('_') + 1);
	}

	@Override
	public void broke(Shift shift, BlockPos pos, BlockState state) {
		Assignment task = shift.task();
		if (isReady(task) || !state.is(ConventionalBlockTags.ORES) || shift.distance() > shift.town().place().plan().radius() + FAR) {
			return;
		}
		String kind = kindOf(state);
		if (task.notes().contains(kind)) {
			return;
		}
		Assignment now = task.with(kind).done(task.done() + 1);
		shift.save(now);
		shift.hint("You note the vein of " + kind + ". " + now.done() + " of " + now.count());
		if (isReady(now)) {
			shift.tell("That is enough to report. Somebody in " + shift.town().name() + " will want to hear about it.");
		}
	}

	@Override
	public String thanks(Shift shift) {
		return "So there is " + String.join(", ", shift.task().notes()) + " out there. I will put it on our maps.";
	}

	@Override
	public String progress(Shift shift) {
		Assignment task = shift.task();
		return task.done() + " of " + task.count() + " kinds of ore found" + (task.notes().isEmpty() ? "" : task.notes().stream().collect(Collectors.joining(", ", " (", ")")));
	}
}
