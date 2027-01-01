package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;

/** Creatures, NPCs and combat. Called once when the mod starts. */
public final class CreatureModule {
	private static Predicate<ServerLevel> dfLevels = ExportTerrain::isExport;

	private CreatureModule() {
	}

	public static void init() {
		CreatureData.init();
		Behemoth.init();
		LegendaryBeast.init();
		Boulder.init();
		OldMasters.init();
		Childhood.init();
		CavernBodies.init();
		MobBehavior.init();
		Wildlife.init();
		Standing.init();
		Crime.init();
		Surrender.init();
		Soldiers.init();
		Challenge.init();
		March.init();
		Companions.init();
		Guards.init();
		Listening.init();
		Megabeasts.init();
		ForgottenBeasts.init();
		Mummies.init();
		Warders.init();
		Necromancy.init();
		Necromancers.init();
		NightDangers.init();
		PlayerSkills.init();
		EverydaySkills.init();
		CreatureCommands.init();
	}

	/** History went on in this level: wars may have begun or ended, and towns changed hands. */
	public static void worldChanged(ServerLevel level, DfWorld now) {
		ExportedWorld.replace(level, now);
	}

	/** Creature behavior and skills work only in levels this accepts: by default, those made from an export. The underworld goes with the land above it. */
	public static void setDfLevels(Predicate<ServerLevel> test) {
		dfLevels = Objects.requireNonNull(test);
	}

	public static boolean isDfLevel(ServerLevel level) {
		return dfLevels.test(Underworld.landOf(level));
	}
}
