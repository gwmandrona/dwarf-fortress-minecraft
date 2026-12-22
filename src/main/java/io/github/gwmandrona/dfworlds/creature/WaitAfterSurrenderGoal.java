package io.github.gwmandrona.dfworlds.creature;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/** Stands still until the player decides. */
final class WaitAfterSurrenderGoal extends Goal {
	private final Mob mob;

	WaitAfterSurrenderGoal(Mob mob) {
		this.mob = mob;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
	}

	@Override
	public boolean canUse() {
		return Surrender.isWaiting(mob);
	}

	@Override
	public void start() {
		mob.getNavigation().stop();
	}
}
