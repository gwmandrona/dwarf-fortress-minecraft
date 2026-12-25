package io.github.gwmandrona.dfworlds.husbandry;

import io.github.gwmandrona.dfworlds.cavern.CavernBeast;

/** The wild animals that can be trained. Wolves, cats and horses are tamed as everywhere in Minecraft. Saved by name, so never rename one. */
public enum Species {
	ELK_BIRD("Elk Bird", Temper.GENTLE, Diet.GREENS, false, 0.26),
	/** Has a camel's body, and with it a saddle and a rider's seat. */
	DRALTHA("Draltha", Temper.GENTLE, Diet.GREENS, false, 0),
	GIANT_OLM("Giant Olm", Temper.GENTLE, Diet.FISH, false, 0.1),
	RUTHERER("Rutherer", Temper.GENTLE, Diet.GREENS, false, 0.15),
	PANDA("Panda", Temper.GENTLE, Diet.GREENS, true, 0.15),
	BEAR("Bear", Temper.FIERCE, Diet.MEAT, true, 0.2),
	CAVE_BEAR("Blind Cave Bear", Temper.FIERCE, Diet.MEAT, true, 0.2),
	SPIDER("Spider", Temper.FIERCE, Diet.MEAT, true, 0.22),
	/** What goblins ride. */
	BEAK_DOG("Beak Dog", Temper.FIERCE, Diet.MEAT, true, 0.28),
	CAVE_CRAWLER("Voracious Cave Crawler", Temper.FIERCE, Diet.MEAT, true, 0.2),
	GIANT_CAVE_SPIDER("Giant Cave Spider", Temper.DREADFUL, Diet.MEAT, true, 0.25),
	CAVE_DRAGON("Cave Dragon", Temper.DREADFUL, Diet.MEAT, true, 0.24);

	public enum Temper {
		/** Can be taught right where you meet it. */
		GENTLE(0.75),
		/** Has to sit in a cage for the first lesson. */
		FIERCE(0.5),
		DREADFUL(0.25);

		private final double willing;

		Temper(double willing) {
			this.willing = willing;
		}

		/** The chance that a beginner's first lesson goes well. */
		double willing() {
			return willing;
		}
	}

	public enum Diet {
		GREENS("plants, seeds or mushrooms"),
		MEAT("meat"),
		FISH("fish");

		private final String title;

		Diet(String title) {
			this.title = title;
		}

		public String title() {
			return title;
		}
	}

	private final String title;
	private final Temper temper;
	private final Diet diet;
	private final boolean fights;
	private final double pace;

	Species(String title, Temper temper, Diet diet, boolean fights, double pace) {
		this.title = title;
		this.temper = temper;
		this.diet = diet;
		this.fights = fights;
		this.pace = pace;
	}

	public String title() {
		return title;
	}

	public Temper temper() {
		return temper;
	}

	public Diet diet() {
		return diet;
	}

	/** True if it can be trained for war. */
	public boolean fights() {
		return fights;
	}

	/** True if it carries a rider without a saddle. */
	public boolean isRidden() {
		return pace > 0;
	}

	/** Its speed under a rider, as Minecraft counts it for horses, whose average is 0.225. */
	public double pace() {
		return pace;
	}

	public boolean swims() {
		return this == GIANT_OLM;
	}

	/** Null for creatures of the caverns that nobody can train: those that think for themselves, and those that only float about. */
	public static Species of(CavernBeast beast) {
		return switch (beast) {
			case ELK_BIRD -> ELK_BIRD;
			case DRALTHA -> DRALTHA;
			case GIANT_OLM -> GIANT_OLM;
			case RUTHERER -> RUTHERER;
			case CAVE_BEAR -> CAVE_BEAR;
			case CAVE_CRAWLER -> CAVE_CRAWLER;
			case GIANT_CAVE_SPIDER -> GIANT_CAVE_SPIDER;
			case CAVE_DRAGON -> CAVE_DRAGON;
			case GIANT_BAT, CAVE_FLOATER, REACHER, TROGLODYTE, CREEPER, CAVE_OGRE, GREEN_DEVOURER, HUNGRY_HEAD -> null;
		};
	}
}
