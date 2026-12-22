package io.github.gwmandrona.dfworlds.creature;

import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;

/** Creatures, NPCs and combat. Called once when the mod starts. */
public final class CreatureModule {
	// Terrain knows which levels it generated from an export. Until it says so, vanilla worlds stay untouched.
	private static Predicate<ServerLevel> dfLevels = level -> false;
	private static Allegiance.Diplomacy diplomacy = (civA, civB) -> Allegiance.Relation.UNKNOWN;

	private CreatureModule() {
	}

	public static void init() {
		CreatureData.init();
		MobBehavior.init();
		PlayerSkills.init();
		SkillsCommand.init();
	}

	/** Creature behavior and skills work only in levels this accepts. */
	public static void setDfLevels(Predicate<ServerLevel> test) {
		dfLevels = Objects.requireNonNull(test);
	}

	public static boolean isDfLevel(ServerLevel level) {
		return dfLevels.test(level);
	}

	/** Who is at war, from the exported history. */
	public static void setDiplomacy(Allegiance.Diplomacy source) {
		diplomacy = Objects.requireNonNull(source);
	}

	static Allegiance.Diplomacy diplomacy() {
		return diplomacy;
	}
}
