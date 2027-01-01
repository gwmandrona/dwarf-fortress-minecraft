package io.github.gwmandrona.dfworlds.doom;

import java.util.List;
import java.util.Set;

/**
 * The great threat of a world: someone from its own history who grows stronger until somebody stops them.
 *
 * @param id     the event it began with
 * @param figure who it is
 * @param home   the site where they lived before, or -1
 * @param title  what people call it before they know who it is
 * @param cause  the event that explains why, or -1
 * @param memory a town where people remember enough to help lay it to rest
 * @param power  0 to 100
 * @param stage  1 to 5. It never goes down, whatever happens to its power.
 * @param holds  footholds, also those that are gone
 * @param allies civilizations that swore to fight it
 * @param ready  towns that are prepared for it
 * @param since  seasons that had passed when this stage began
 * @param march  the season in which the allies set out against it, or -1
 * @param caller the player who called them, or an empty string
 */
public record Doom(int id, Origin origin, int figure, int home, String title, int cause, int memory, Spot seat, double power, int stage, List<Hold> holds, Set<Integer> allies,
		Set<Integer> ready, int since, int march, String caller, Fate fate) {
	/** Blocks. */
	public record Spot(int x, int z) {
		public int distance(int otherX, int otherZ) { return Math.max(Math.abs(x - otherX), Math.abs(z - otherZ)); }
	}

	/** A place from which it draws strength. */
	public record Hold(int id, Spot at, boolean stands) {}

	public enum Fate {
		GROWING, TRIUMPHANT, SLAIN, BOUND, BROKEN, APPEASED;

		public boolean isOver() { return this != GROWING && this != TRIUMPHANT; }
	}

	public static final int LAST_STAGE = 5;
	/** The power at which each stage begins. */
	private static final int[] BEGINS = {0, 0, 15, 35, 60, 85};
	private static final String[] STAGES = {"", "Whispers", "Stirring", "Gathering", "War", "Reckoning"};
	/** How many footholds it may have at each stage. */
	private static final int[] HOLDS = {0, 0, 2, 3, 4, 5};

	public Doom {
		holds = List.copyOf(holds);
		allies = Set.copyOf(allies);
		ready = Set.copyOf(ready);
	}

	public static int beginsAt(int stage) { return BEGINS[stage]; }
	/** The stage that goes with this much power. */
	public static int stageAt(double power) {
		int stage = 1;
		while (stage < LAST_STAGE && power >= BEGINS[stage + 1]) stage++;
		return stage;
	}

	public String stageTitle() { return STAGES[stage]; }
	public int mostHolds() { return HOLDS[stage]; }
	public List<Hold> standing() { return holds.stream().filter(Hold::stands).toList(); }
	public boolean isOver() { return fate.isOver(); }

	/** From this stage on, everybody knows who it is. */
	public boolean isNamed() { return stage >= 3; }
	/** From this stage on, everybody knows where it is. */
	public boolean isInTheOpen() { return stage >= LAST_STAGE || fate == Fate.TRIUMPHANT; }

	/** What people in this town can tell, or null if they know nothing. */
	public Truth loreOf(int site) {
		int luck = ((site * 31 + id) * 0x9E3779B9 >>> 9) % 5;
		return luck < Truth.values().length ? Truth.values()[luck] : null;
	}

	/** What part of a blow gets through while footholds still feed it. */
	public double exposed() { return Math.max(0.35, 1 - 0.13 * standing().size()); }
	/** How much it can take before others come to help the player. */
	public int health() { return 180 + 60 * stage; }
	/** Seconds that someone has to hold out at its seat to bind it or to lay it to rest. */
	public int vigil() { return 30 + 10 * standing().size(); }

	/** How many must swear to fight before they march together, in a world with so many peoples who can. */
	public static int alliesNeeded(int peoples) { return Math.clamp(peoples, 1, 3); }

	/** The chance that the allies win without a player at their side. */
	public double odds() {
		return Math.clamp(0.25 + 0.12 * allies.size() + 0.05 * Math.min(5, ready.size()) - 0.07 * standing().size() - (stage == LAST_STAGE ? 0.1 : 0), 0.05, 0.9);
	}
}
