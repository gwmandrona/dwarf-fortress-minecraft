package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import net.minecraft.server.level.ServerPlayer;

/** What players get for keeping people from night trolls. The silver is in {@link Prices}. */
enum Rescue {
	/** They stopped it before it got away. */
	SAVED(Prices.TROLL_STOPPED, 5, 20, 20),
	/** They brought someone out of a lair. */
	RESCUED(Prices.CAPTIVE, 6, 30, 50),
	/** The same after giving their word. */
	PROMISED(Prices.CAPTIVE_ASKED, 6, 30, 50);

	private final int silver, standing, friendship, experience;

	Rescue(int silver, int standing, int friendship, int experience) {
		this.silver = silver;
		this.standing = standing;
		this.friendship = friendship;
		this.experience = experience;
	}

	/**
	 * @param from   who thanks them
	 * @param civ    the people that hears of it, or -1
	 * @param memory what they remember, such as "You saved me from a troll."
	 */
	void pay(ServerPlayer player, HistoricalFigure from, int civ, String memory) {
		Society.befriend(player, from.id(), friendship, memory);
		Standing.earn(player, civ, standing);
		player.giveExperiencePoints(experience);
		if (this == PROMISED) EverydaySkills.keptPromise(player);
		Money.give(player, Coins.silver(silver));
	}
}
