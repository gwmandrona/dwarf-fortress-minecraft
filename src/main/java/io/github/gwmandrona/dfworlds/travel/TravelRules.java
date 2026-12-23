package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** The player's settings for journeys. Each world has its own. */
public final class TravelRules {
	public static final GameRule<Boolean> FAST_TRAVEL = rule("fast_travel", true);
	/** Whether players can travel to places they have only heard of, and to markers on land that nobody has seen. */
	public static final GameRule<Boolean> TRAVEL_UNSEEN = rule("travel_unseen", false);
	public static final GameRule<Boolean> AMBUSHES = rule("ambushes", true);

	private TravelRules() {
	}

	/** Loads the class, which registers the rules. */
	static void init() {
	}

	private static GameRule<Boolean> rule(String name, boolean usual) {
		return GameRuleBuilder.forBoolean(usual).category(GameRuleCategory.PLAYER)
			.buildAndRegister(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}
}
