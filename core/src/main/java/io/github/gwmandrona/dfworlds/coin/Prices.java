package io.github.gwmandrona.dfworlds.coin;

/**
 * What work, danger and goods are worth. All the numbers that decide how fast a player grows rich are here, so that they
 * can be weighed against each other. Amounts are in silver unless their name says copper. How often anything rare is found
 * stands in {@link io.github.gwmandrona.dfworlds.loot.Odds}.
 *
 * <p>The aim: an hour of quests and fighting brings a few gold, an hour of gathering less than one.
 */
public final class Prices {
	// --- Quests and danger, which pay best ---------------------------------------------------------------------------

	/** A quest pays its renown, from 25 to 150, divided by this. */
	private static final int RENOWN_PER_SILVER = 2;
	/** From this much renown on, whoever finishes a quest also picks one of a few things, and from the second one of them has a name. */
	public static final int CHOICE_RENOWN = 50, STORIED_RENOWN = 90;
	/** For walking with a caravan: at least this much, and one more for so many blocks. */
	private static final int GUARD = 6, GUARD_BLOCKS = 100;
	/** For fighting in an army: at least, for each enemy, for scouting, and at most. */
	public static final int SOLDIER = 10, SOLDIER_KILL = 2, SOLDIER_SCOUT = 10, SOLDIER_MOST = 60;
	/** For a town that a vampire or a villain has haunted. */
	public static final int VAMPIRE = 30, VILLAIN = 50, HENCHMAN = 10;
	/** For the bones of somebody's family, when the player was asked for them and when not. */
	public static final int BONES_ASKED = 12, BONES = 6;
	/** For tearing somebody out of the arms of a night troll, and for getting them out of its lair, when the player was asked to and when not. */
	public static final int TROLL_STOPPED = 10, CAPTIVE_ASKED = 40, CAPTIVE = 25;
	/** What a night troll took from people: at least this much, and at most so much more. */
	public static final int TROLL_PURSE = 3, TROLL_PURSE_MORE = 6;
	/** For clearing the road to a town of bandits. */
	public static final int ROAD = 24;

	// --- Jobs in towns, for an apprentice. Danger pays best here as well. All of this in copper --------------------------

	/** For bringing in an outlaw, and more for each of the gang. Alive is worth half as much again. */
	public static final int JOB_OUTLAW_COPPER = 120, JOB_GANG_COPPER = 20;
	/** For a great beast at the end of a trail. */
	public static final int JOB_TRACK_COPPER = 90;
	/** For a night of keeping monsters off, and for a walk through the town. */
	public static final int JOB_WATCH_COPPER = 60, JOB_PATROL_COPPER = 45;
	/** For an evening in the tavern, before tips. */
	public static final int JOB_TAVERN_COPPER = 45;
	/** For a letter, and for each hundred blocks that it goes. */
	public static final int JOB_LETTER_COPPER = 15, JOB_LETTER_FAR_COPPER = 5;
	/** For new veins. The finder keeps the ore. */
	public static final int JOB_PROSPECT_COPPER = 40;
	/** For the trouble of getting goods, on top of what they are worth. */
	public static final int JOB_GOODS_COPPER = 12;
	/** For making something that was not there before. */
	public static final int JOB_CRAFT_COPPER = 25;

	// --- Small favors ------------------------------------------------------------------------------------------------

	public static final int CONTEST = 8;
	/** What villains and those who worship a beast pay for silence. */
	public static final int BRIBE = 32, HUSH = 12;

	// --- What costs money --------------------------------------------------------------------------------------------

	public static final int WOUND = 2, ROUND = 5, BOOK = 4, DRINK = 1;

	/** For a plot with room for one house, in a hamlet, a village and a town. Something to save for: a house in a town takes many hours. */
	public static final int[] LAND = {20, 40, 80};
	/** A plot with room for four costs so many times as much. */
	public static final int LARGE_LAND = 3;
	/** For each block of floor in a house, in the same places. */
	public static final int[] FLOOR_COPPER = {4, 6, 9};
	/** The part of its price that a town pays to have land or a house back, and that conquerors ask to leave it to its owner. */
	public static final double RESALE = 0.75, RANSOM = 0.25;

	// --- Gathering, which is steady but slow -------------------------------------------------------------------------

	/**
	 * Copper that townspeople pay for a load that would have been worth an emerald in Minecraft, such as 20 wheat. The same
	 * emerald's worth costs {@link #GOODS_COPPER} when they sell it, so nobody gains by carrying things from stall to stall.
	 */
	public static final int LOAD_COPPER = 5, GOODS_COPPER = 10;
	/** Caravans come rarely, and pay a little more. */
	public static final int CARAVAN_LOAD_COPPER = 7;
	/** So many loads of one thing a trader takes before they need a rest. */
	public static final int LOADS = 8;
	/** In one town and on one day. For each time that a player has earned this much copper there by selling, everyone asks for half as much again. */
	private static final int GLUT_COPPER = 60;
	private static final double GLUT = 0.5;

	/** What a banker gives for an emerald, in copper. What was earned before there were coins keeps its worth. */
	public static final int EMERALD_COPPER = 10;

	private Prices() {
	}

	/** What a quest pays, in silver. */
	public static int quest(int renown) {
		return Math.max(1, renown / RENOWN_PER_SILVER);
	}

	/** What a caravan pays a guard who walks this far with it, in silver. */
	public static int guard(double blocks) {
		return GUARD + (int) Math.round(blocks / GUARD_BLOCKS);
	}

	/**
	 * How much more of something a town wants for the same money, when a player has already sold a lot there today.
	 *
	 * @param count what they usually want
	 * @param sold  copper the player has earned there today by selling
	 */
	public static int glut(int count, int sold) {
		return (int) Math.round(count * GLUT * (sold / GLUT_COPPER));
	}
}
