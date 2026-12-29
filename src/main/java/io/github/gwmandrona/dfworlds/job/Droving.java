package io.github.gwmandrona.dfworlds.job;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;

/** Lead living animals to the employer. */
final class Droving implements Work {
	private static final double NEAR = 14;

	private static List<Mob> led(Shift shift) {
		return shift.level().getEntitiesOfClass(Mob.class, shift.player().getBoundingBox().inflate(NEAR), mob -> mob.isAlive() && !mob.isBaby()
			&& BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath().equals(shift.task().what()) && mob instanceof Leashable led && led.getLeashHolder() == shift.player());
	}

	@Override
	public boolean canHandIn(Shift shift) {
		return isReady(shift.task()) || !led(shift).isEmpty();
	}

	@Override
	public Shift handIn(Shift shift) {
		int done = shift.task().done();
		for (Mob animal : led(shift)) {
			if (done >= shift.task().count()) {
				break;
			}
			((Leashable) animal).dropLeash();
			animal.discard();
			done++;
		}
		return done == shift.task().done() ? shift : shift.save(shift.task().done(done));
	}

	@Override
	public String thanks(Shift shift) {
		return "Good, strong animals. They will like it here.";
	}

	@Override
	public String progress(Shift shift) {
		return shift.task().done() + " of " + many(shift.task().what(), shift.task().count()) + " brought. Lead them on a lead";
	}

	static String many(String animal, int count) {
		return count + " " + (count == 1 || animal.equals("sheep") ? animal : animal.equals("wolf") ? "wolves" : animal + "s");
	}
}
