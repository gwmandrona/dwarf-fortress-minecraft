package io.github.gwmandrona.dfworlds.rune;

import java.util.Arrays;
import java.util.List;

/** What a rune can mean. The same twenty in every world, but not the same signs. Saved by name, so never rename one. */
public enum Sense {
	FIRE(Kind.POWER, "fire"), FROST(Kind.POWER, "frost"), STORM(Kind.POWER, "storm"), STONE(Kind.POWER, "stone"),
	WIND(Kind.POWER, "wind"), LIFE(Kind.POWER, "life"), SHADOW(Kind.POWER, "shadow"), ROAD(Kind.POWER, "road"),

	STRIKE(Kind.MOMENT, "strike", 1, 6), WOUND(Kind.MOMENT, "wound", 1, 8), SLAYING(Kind.MOMENT, "slaying", 1.4, 5),
	PERIL(Kind.MOMENT, "peril", 2, 90), STILLNESS(Kind.MOMENT, "stillness", 1.2, 25), LANDING(Kind.MOMENT, "landing", 1.2, 12),

	BLOOD(Kind.PRICE, "blood", 1.5, 0), HUNGER(Kind.PRICE, "hunger", 1.25, 0), RUST(Kind.PRICE, "rust", 1.25, 0),
	PATIENCE(Kind.PRICE, "patience", 1.5, 0), MEMORY(Kind.PRICE, "memory", 1.3, 0), TRIBUTE(Kind.PRICE, "tribute", 1.3, 0);

	public enum Kind {
		POWER("What comes"), MOMENT("When it comes"), PRICE("What it costs");

		private final String title;

		Kind(String title) { this.title = title; }

		public String title() { return title; }
	}

	private final Kind kind;
	private final String word;
	private final double weight;
	private final int rest;

	Sense(Kind kind, String word) { this(kind, word, 1, 0); }

	/**
	 * @param weight how many times stronger a power becomes with it
	 * @param rest   seconds until a moment is heard again
	 */
	Sense(Kind kind, String word, double weight, int rest) {
		this.kind = kind;
		this.word = word;
		this.weight = weight;
		this.rest = rest;
	}

	public Kind kind() { return kind; }

	public String word() { return word; }

	public String title() { return Character.toUpperCase(word.charAt(0)) + word.substring(1); }

	public double weight() { return weight; }

	public int rest() { return rest; }

	public static List<Sense> of(Kind kind) { return Arrays.stream(values()).filter(s -> s.kind == kind).toList(); }

	/** What a player reads about it once they know it. */
	public String about() {
		return switch (this) {
			case FIRE -> "Sent out, it burns. Drawn in, fire cannot hurt you, and whoever hits you burns.";
			case FROST -> "Sent out, it freezes. Drawn in, a shell of ice takes some of the harm.";
			case STORM -> "Sent out, lightning leaps from foe to foe. Drawn in, you are quick.";
			case STONE -> "Sent out, it staggers and weakens. Drawn in, blows do less to you.";
			case WIND -> "Sent out, it hurls away. Drawn in, it lifts you up and sets you down softly.";
			case LIFE -> "Sent out, it drains, and half of it is yours. Drawn in, it heals.";
			case SHADOW -> "Sent out, it blinds. Drawn in, nobody sees you.";
			case ROAD -> "Sent out, it drags them to you. Drawn in, it takes you a few steps ahead, or away from whoever hurt you.";
			case STRIKE -> "When you hit somebody.";
			case WOUND -> "When somebody hurts you.";
			case SLAYING -> "When you kill an enemy.";
			case PERIL -> "When little of your life is left. Strong, but seldom.";
			case STILLNESS -> "When you crouch and do not move for two seconds.";
			case LANDING -> "When you fall three blocks or more. The runes catch you.";
			case BLOOD -> "Three points of health. If you have too little, nothing happens.";
			case HUNGER -> "Some of what you ate.";
			case RUST -> "The thing itself wears down.";
			case PATIENCE -> "The runes rest three times as long.";
			case MEMORY -> "Some of your experience.";
			case TRIBUTE -> "Five copper from your purse.";
		};
	}
}
