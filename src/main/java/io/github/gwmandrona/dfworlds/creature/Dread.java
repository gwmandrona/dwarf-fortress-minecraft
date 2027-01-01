package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.husbandry.Animals;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;

/**
 * Whom townspeople are afraid of. Minecraft's villagers fear a kind of body, such as a pillager's, and the guards of a caravan
 * have one. These people fear whoever means them harm.
 */
public final class Dread {
	private static final double PERSON = 14, MONSTER = 22, VERMIN = 8;

	private Dread() {
	}

	public static boolean isThreat(LivingEntity person, LivingEntity other) {
		if (!(other instanceof Mob mob) || !mob.isAlive() || mob.isNoAi() || Surrender.hasSurrendered(mob) || mob.entityTags().contains(MobRoles.HELD_TAG) || Animals.isTrained(mob)) {
			return false;
		}
		if (mob.getTarget() == person) {
			return true;
		}
		Role role = MobRoles.of(mob);
		if (role == null) {
			return mob instanceof Enemy && !(mob instanceof NeutralMob);
		}
		return role != Role.CITIZEN && MobRoles.areEnemies(person, mob);
	}

	/** The same for one they have only now noticed, this far away. */
	public static boolean frightens(LivingEntity person, LivingEntity other) {
		double far = person.distanceToSqr(other);
		return far <= MONSTER * MONSTER && isThreat(person, other) && far <= range(other) * range(other);
	}

	private static double range(LivingEntity other) {
		return MobRoles.of(other) == null ? VERMIN : isMonstrous(other) ? MONSTER : PERSON;
	}

	/** True for what no townsperson would stand up to. */
	public static boolean isMonstrous(LivingEntity other) {
		Role role = MobRoles.of(other);
		return role == Role.BEAST || role == Role.TROLL || other.getMaxHealth() > 50;
	}
}
