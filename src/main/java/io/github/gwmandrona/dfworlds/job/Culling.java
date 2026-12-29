package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.spider.Spider;

/** Kill so many of something around the town. */
final class Culling implements Work {
	private static final int AROUND = 160;

	private static boolean counts(String what, LivingEntity victim) {
		return switch (what) {
			case Offers.SPIDERS -> victim instanceof Spider;
			case Offers.PREDATORS -> MobRoles.of(victim) == Role.PREDATOR;
			default -> victim instanceof Enemy;
		};
	}

	@Override
	public void died(Shift shift, LivingEntity victim, boolean byPlayer) {
		Assignment task = shift.task();
		if (!byPlayer || isReady(task) || !counts(task.what(), victim)
			|| shift.town().place().distance(victim.getBlockX(), victim.getBlockZ()) > shift.town().place().plan().radius() + AROUND) {
			return;
		}
		Assignment now = task.done(task.done() + 1);
		shift.save(now);
		shift.hint(now.done() + " of " + now.count() + " " + now.what());
		if (isReady(now)) {
			shift.tell("That will keep them away for a while. " + shift.town().name() + " owes you for this.");
		}
	}

	@Override
	public String thanks(Shift shift) {
		return shift.task().what().equals(Offers.MONSTERS) ? "I heard it from up here. We slept, thanks to you." : "People go out again. That is your doing.";
	}

	@Override
	public String progress(Shift shift) {
		return shift.task().done() + " of " + shift.task().count() + " " + shift.task().what() + ", not far from the town";
	}
}
