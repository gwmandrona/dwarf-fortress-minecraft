package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** The player's settings for how history goes on. Each world has its own. */
public final class HistoryRules {
	/** Minutes of play for one Dwarf Fortress season. 0 stops history. */
	public static final GameRule<Integer> SEASON_MINUTES = GameRuleBuilder.forInteger(60).range(0, 10_000).category(GameRuleCategory.MISC)
		.buildAndRegister(id("season_minutes"));
	/**
	 * Whether a town that a player has already seen can show what happened to it. Even then, a building the player
	 * changed is never touched.
	 */
	public static final GameRule<Boolean> CHANGE_SEEN_TOWNS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("change_seen_towns"));

	/** Whether armies and beasts can attack a town while a player is in it. */
	public static final GameRule<Boolean> RAIDS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("raids"));

	/** Whether someone in a town that a player is in can be taken by a strange mood. */
	public static final GameRule<Boolean> STRANGE_MOODS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("strange_moods"));

	/** Whether vampires hunt in a town that a player is in. */
	public static final GameRule<Boolean> VAMPIRES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("vampires"));

	/** Whether anyone in the world schemes, near a player or far away. */
	public static final GameRule<Boolean> VILLAINS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("villains"));

	/** Whether the full moon brings werebeasts. */
	public static final GameRule<Boolean> WEREBEASTS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("werebeasts"));

	/** Whether traders travel between towns. */
	public static final GameRule<Boolean> CARAVANS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("caravans"));

	/** Whether the armies of history can be met on their way. Without this, and without raids, wars are decided out of sight. */
	public static final GameRule<Boolean> ARMIES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("armies"));

	/** Whether towns run short of food or metal, or have plenty of it. */
	public static final GameRule<Boolean> SHORTAGES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("shortages"));

	/** Whether people change what they believe, and what comes of it. */
	public static final GameRule<Boolean> FAITHS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("faiths"));

	/** Whether nobles move into a player's fortress and make demands there. */
	public static final GameRule<Boolean> NOBLES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("nobles"));

	/** Whether people leave and rise against players who rule them badly. */
	public static final GameRule<Boolean> UNREST = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("unrest"));

	/** Whether beasts take land, evil spreads and recedes, and hunting makes animals scarce. What a player built is never touched. */
	public static final GameRule<Boolean> WILD_LANDS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("wild_lands"));

	/** Whether the land looks and grows differently through the year, and some winters are hard. */
	public static final GameRule<Boolean> SEASONS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("seasons"));

	/** Whether towns celebrate their holidays. */
	public static final GameRule<Boolean> FESTIVALS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(id("festivals"));

	private HistoryRules() {}

	/** Loads the class, which registers the rules. */
	static void init() {}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}
}
