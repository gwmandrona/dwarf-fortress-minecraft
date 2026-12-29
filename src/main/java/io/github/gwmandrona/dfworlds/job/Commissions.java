package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.List;
import java.util.Random;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Make something for a person of the town. Anyone can buy a plain one somewhere, so only the player's own good work brings more. */
final class Commissions implements Work {
	private static final String QUALITY = "quality:";

	@Override
	public Assignment plan(Town town, HistoricalFigure boss, Assignment task, Random random) {
		List<HistoricalFigure> others = town.adults().stream().filter(p -> p.id() != boss.id()).toList();
		if (others.isEmpty() || Purse.item(task.what()) == Items.AIR) {
			return null;
		}
		HistoricalFigure customer = others.get(random.nextInt(others.size()));
		String name = Names.title(customer.name());
		return task.about(customer.id(), -1, "", task.title().formatted(name), task.text().formatted(name) + " Make it yourself, and make it well, and there is more in it for you.");
	}

	private static int slot(Shift shift) {
		ServerPlayer player = shift.player();
		int best = -1;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(Purse.item(shift.task().what())) && !stack.has(DataComponents.CUSTOM_NAME) && !stack.isEnchanted() && !stack.isDamaged()
				&& (best < 0 || steps(player, stack) > steps(player, player.getInventory().getItem(best)))) {
				best = slot;
			}
		}
		return best;
	}

	/** Above ordinary, for what the player made themselves. */
	private static int steps(ServerPlayer player, ItemStack stack) {
		Workmanship work = Workmanship.of(stack);
		return work != null && work.maker().equals(Legends.nameOf(player)) ? work.quality().ordinal() : 0;
	}

	@Override
	public boolean canHandIn(Shift shift) {
		return isReady(shift.task()) || slot(shift) >= 0;
	}

	@Override
	public Shift handIn(Shift shift) {
		int slot = slot(shift);
		if (slot < 0) {
			return shift;
		}
		int steps = steps(shift.player(), shift.player().getInventory().getItem(slot));
		shift.player().getInventory().getItem(slot).shrink(1);
		if (steps > 0) {
			Society.befriend(shift.player(), shift.task().who(), steps, "You made something for me, and made it well.");
		}
		return shift.save(shift.task().with(QUALITY + steps).done(1));
	}

	private static int steps(Assignment task) {
		String known = task.note(QUALITY);
		return known == null ? 0 : Integer.parseInt(known);
	}

	@Override
	public int extra(Shift shift) {
		return Pay.forQuality(shift.task().pay(), steps(shift.task()));
	}

	@Override
	public String thanks(Shift shift) {
		int steps = steps(shift.task());
		String name = shift.nameOf(shift.task().who());
		return steps == 0 ? "Plain, but it will do. " + name + " will be glad to have it." : steps == Quality.MASTERWORK.ordinal() ? "I have never held anything like it. " + name + " does not deserve this."
			: "Now that is work! " + name + " gave me something extra for you.";
	}

	@Override
	public String progress(Shift shift) {
		return slot(shift) < 0 ? Purse.describe(shift.task().what(), 1) + ", new and without enchantments" : "you have one with you";
	}
}
