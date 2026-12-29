package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.Random;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Bring so many of something, in as many trips as it takes. */
final class Orders implements Work {
	@Override
	public Assignment plan(Town town, HistoricalFigure boss, Assignment task, Random random) {
		return Purse.item(task.what()) == Items.AIR ? null : task;
	}

	@Override
	public boolean canHandIn(Shift shift) {
		return isReady(shift.task()) || Purse.count(shift.player(), Purse.item(shift.task().what())) > 0;
	}

	@Override
	public Shift handIn(Shift shift) {
		Assignment task = shift.task();
		Item item = Purse.item(task.what());
		int count = Math.min(task.count() - task.done(), Purse.count(shift.player(), item));
		if (count <= 0 || !Purse.take(shift.player(), item, count)) {
			return shift;
		}
		// What a hungry town gets as an order fills the same bellies.
		StoryModule.helped(shift.player(), shift.town().id(), new ItemStack(item), count);
		return shift.save(task.done(task.done() + count));
	}

	@Override
	public String thanks(Shift shift) {
		return "All there. I counted twice.";
	}

	@Override
	public String progress(Shift shift) {
		Assignment task = shift.task();
		return task.done() + " of " + Purse.describe(task.what(), task.count()) + " brought, " + Math.min(task.count() - task.done(), Purse.count(shift.player(), Purse.item(task.what()))) + " with you";
	}
}
