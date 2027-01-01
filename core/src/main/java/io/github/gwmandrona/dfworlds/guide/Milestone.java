package io.github.gwmandrona.dfworlds.guide;

import java.util.Locale;

/**
 * What a player can have done or met that is more than an item, a block or a creature. The guide's files call them by
 * their name in small letters, such as {@code did kept-word}. {@code Progress} in the mod says how each one is noticed.
 */
public enum Milestone {
	TALKED, GAVE_WORD, KEPT_WORD, HEARD_RUMOR,
	IN_TOWN, IN_RUIN, TRAVELED,
	/** Been to three places or more. */
	SAW_PLACES,
	HAS_COMPANY,
	/** Any skill at level 5. */
	SKILLED,
	/** 20 silver in the purse at once. */
	EARNED_SILVER,
	SOLD_SOMETHING, HAS_JOB, OWNS_PROPERTY, ORDERED_GEAR,
	PRAYED, READ_BOOK, AT_FESTIVAL, IN_HARD_WINTER, FOLLOWS_FAITH,
	MOOD_NEAR, SHORTAGE_NEAR, IS_ACCUSED,
	UNDER_ATTACK, GUARDS_CARAVAN, FIGHTS_FOR_ARMY,
	SLEW_BEAST, IN_DUNGEON, CLEARED_DUNGEON,
	IN_CAVERN, MET_TRIBE, IN_UNDERWORLD, SEALED_UNDERWORLD,
	ON_HUNTING_GROUND, ON_CURSED_LAND, HEALED_LAND,
	DEATHS_NEAR, UNMASKED_VAMPIRE, ON_TRAIL, CAUGHT_VILLAIN,
	IS_CURSED, IS_NECROMANCER, IS_WOUNDED,
	TAUGHT_ANIMAL, LINKED_MACHINE, SAILED, BREWED, MADE_ALLOY,
	/** Cut something out of a beast, and learned what one cannot stand. */
	BUTCHERED, KNOWS_WEAKNESS,
	READ_RUNES, CARVED_RUNES,
	/** Made a meal in a pot, drew something old from a cask, and ate at a full table. */
	COOKED, AGED_DRINK, FEASTED,
	FOUNDED_PLACE, SERVES_RULER, HOLDS_LAND, WEARS_CROWN,
	HEARD_OF_STYLE, LEARNED_MOVE, USED_MOVE, READ_MOVE, WON_DUEL,
	/** All three lessons of one. */
	LEARNED_STYLE,
	/** They passed the first test, did a task, got a higher rank, a secret, a say, and the whole guild. */
	IN_GUILD, GUILD_WORK, ROSE_IN_GUILD, KNOWS_SECRET, VOTED_IN_GUILD, LEADS_GUILD,
	STOLE_UNSEEN, FOUND_DEN, PICKED_LOCK, SOLD_TO_FENCE,
	/** Found out something about the great threat, destroyed a foothold, made a town ready, won an ally, and saw the end of it. */
	KNOWS_THREAT, RAZED_FOOTHOLD, READIED_TOWN, SWORN_ALLY, THREAT_OVER,
	/** People have a byname for them. */
	HAS_BYNAME;

	public String id() {
		return name().toLowerCase(Locale.ROOT).replace('_', '-');
	}

	public Mark mark() {
		return new Mark(Mark.Kind.DID, id());
	}

	/** Null if there is none of that name. */
	static Milestone of(String id) {
		for (Milestone each : values()) {
			if (each.id().equals(id)) {
				return each;
			}
		}
		return null;
	}
}
