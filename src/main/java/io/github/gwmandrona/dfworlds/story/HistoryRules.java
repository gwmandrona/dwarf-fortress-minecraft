package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** The player's settings for how history goes on. Each world has its own. */
final class HistoryRules {
	/** Minutes of play for one Dwarf Fortress season. 0 stops history. */
	static final GameRule<Integer> SEASON_MINUTES = GameRuleBuilder.forInteger(60).range(0, 10_000).category(GameRuleCategory.MISC)
		.buildAndRegister(id("season_minutes"));
	/**
	 * Whether a town that a player has already seen can show what happened to it. Even then, a building the player
	 * changed is never touched.
	 */
	static final GameRule<Boolean> CHANGE_SEEN_TOWNS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("change_seen_towns"));

	/** Whether armies and beasts can attack a town while a player is in it. */
	static final GameRule<Boolean> RAIDS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("raids"));

	/** Whether someone in a town that a player is in can be taken by a strange mood. */
	static final GameRule<Boolean> STRANGE_MOODS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("strange_moods"));

	/** Whether vampires hunt in a town that a player is in. */
	static final GameRule<Boolean> VAMPIRES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("vampires"));

	/** Whether the full moon brings werebeasts. */
	static final GameRule<Boolean> WEREBEASTS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("werebeasts"));

	/** Whether traders travel between towns. */
	static final GameRule<Boolean> CARAVANS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("caravans"));

	private HistoryRules() {}

	/** Loads the class, which registers the rules. */
	static void init() {}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}
}
