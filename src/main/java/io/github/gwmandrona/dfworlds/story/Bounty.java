package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What players get for keeping people from night trolls. This is the only place that decides it, so change it here. */
enum Bounty {
	/** They stopped it before it got away. */
	SAVED(3, 5, 20, 20),
	/** They brought someone out of a lair. */
	RESCUED(8, 6, 30, 50),
	/** The same after giving their word. */
	PROMISED(12, 6, 30, 50);

	private final int emeralds, standing, friendship, experience;

	Bounty(int emeralds, int standing, int friendship, int experience) {
		this.emeralds = emeralds;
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
		ItemStack reward = new ItemStack(Items.EMERALD, emeralds);
		if (!player.addItem(reward)) player.spawnAtLocation(player.level(), reward);
	}
}
