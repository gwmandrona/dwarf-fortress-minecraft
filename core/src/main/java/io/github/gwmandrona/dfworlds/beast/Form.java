package io.github.gwmandrona.dfworlds.beast;

import java.util.List;

/**
 * Everything about the body of a beast that there is only one of. What it looks like, what it does and what people say about
 * it all follow from this.
 *
 * @param animal   what it looks most like, such as "salamander". See {@link Animal}.
 * @param matter   what it is made of, such as "obsidian", or "flesh"
 * @param cover    what is on its flesh. It means nothing for the others.
 * @param shade    the name of its color, see {@link Shades}
 * @param texture  what its cover is like, such as "jagged"
 * @param twist    decides on proportions and patterns that nobody puts into words
 */
public record Form(Shape shape, String animal, Stuff stuff, String matter, Cover cover, String shade, String texture, Size size, int eyes, Wings wings,
		int horns, HornStyle hornStyle, Mouth mouth, int tails, Back back, Build build, Habit habit, Attack attack, Ailment ailment, int twist) {
	public enum Size {
		GREAT("great", 1.15, 230, 0.95), HUGE("huge", 1.23, 250, 1), ENORMOUS("enormous", 1.31, 270, 1.05), TOWERING("towering", 1.4, 290, 1.1), GIGANTIC("gigantic", 1.5, 310, 1.15),
		/** For what comes out at night. A lanky one is a head taller than people, and no wider than a street. A hulking one has less than 100 health, because every beast with more leaves a rare find. */
		SMALL("small", 0.42, 22, 0.25), MIDDLING("misshapen", 0.55, 34, 0.35), LANKY("lanky", 0.72, 100, 0.55), HULKING("hulking", 0.95, 90, 0.65);

		private final String word;
		private final double scale;
		private final double health;
		private final double strength;

		Size(String word, double scale, double health, double strength) {
			this.word = word;
			this.scale = scale;
			this.health = health;
			this.strength = strength;
		}

		/** Those that beasts come in of which there is only one. The dice for each of them count on this order. */
		public static List<Size> ofBeasts() { return List.of(GREAT, HUGE, ENORMOUS, TOWERING, GIGANTIC); }

		/** True for a beast that a town would remember. */
		public boolean isGreat() { return ofBeasts().contains(this); }

		public String word() { return word; }
		public double scale() { return scale; }
	}

	public enum Wings {
		NONE(""), FEATHERED("a pair of feathered wings"), SKIN("wings of stretched skin"), LACY("lacy wings");

		private final String words;

		Wings(String words) { this.words = words; }

		public String words() { return words; }
	}

	public enum HornStyle {
		STRAIGHT("long, straight"), CURVED("long, curved"), SPIRAL("long, spiral"), SHORT("short, stubby");

		private final String words;

		HornStyle(String words) { this.words = words; }

		public String words() { return words; }
	}

	public enum Mouth {
		PLAIN(""), MANDIBLES("large mandibles"), TRUNK("a knobby trunk"), TUSKS("curving tusks"), PROBOSCIS("a pointed proboscis");

		private final String words;

		Mouth(String words) { this.words = words; }

		public String words() { return words; }
	}

	public enum Back {
		BARE(""), SHELL("a broad shell"), SPINES("a row of spines down its back");

		private final String words;

		Back(String words) { this.words = words; }

		public String words() { return words; }
	}

	public enum Build {
		USUAL(""), GAUNT("it appears gaunt"), BLOATED("it has a bloated body");

		private final String words;

		Build(String words) { this.words = words; }

		public String words() { return words; }
	}

	/** How it moves. */
	public enum Habit {
		FIDGETS("it squirms and fidgets", 1.12, 0.95), DELIBERATE("it moves deliberately", 0.85, 1.15), REGAL("it has a regal bearing", 1, 1.05),
		UNDULATES("it undulates rhythmically", 1, 1), CROAKS("it belches and croaks", 0.95, 1), SLAVERS("it slavers without end", 1.05, 1.05);

		private final String words;
		private final double pace;
		private final double strength;

		Habit(String words, double pace, double strength) {
			this.words = words;
			this.pace = pace;
			this.strength = strength;
		}

		public String words() { return words; }
	}

	/** True for one that is nothing but darkness. */
	public boolean isShadow() { return matter.equals("shadow"); }

	public boolean flies() { return wings != Wings.NONE; }

	public boolean isFireproof() { return attack == Attack.FIRE || stuff.isFireproof(); }

	/** How wide and high it is where it can be hit, before {@link Size#scale}. */
	public double width() { return shape.width() * (build == Build.GAUNT ? 0.92 : build == Build.BLOATED ? 1.08 : 1); }
	public double height() { return shape.height(); }

	public double health() { return Math.round(size.health * stuff.health() * (build == Build.BLOATED ? 1.1 : 1) * (back == Back.SHELL ? 1.1 : 1)); }
	/** A beast without a trick hits harder. */
	public double damage() { return Math.round((attack == Attack.NONE ? 16 : 12.5) * habit.strength * size.strength); }
	/** Minecraft's measure. A player walks at 0.1 and runs at 0.13, but creatures count otherwise: a ravager has 0.3. */
	public double pace() { return 0.31 * shape.pace() * habit.pace; }

	/** One line that {@link #read} understands. */
	public String write() {
		return String.join(";", shape.name(), animal, stuff.name(), matter, cover.name(), shade, texture, size.name(), "" + eyes, wings.name(), "" + horns, hornStyle.name(),
			mouth.name(), "" + tails, back.name(), build.name(), habit.name(), attack.name(), ailment.name(), "" + twist);
	}

	/** What {@link #write} gave, or null if it is nothing like that. */
	public static Form read(String line) {
		String[] p = line.split(";", -1);
		if (p.length != 20) return null;
		try {
			return new Form(Shape.valueOf(p[0]), p[1], Stuff.valueOf(p[2]), p[3], Cover.valueOf(p[4]), p[5], p[6], Size.valueOf(p[7]), Integer.parseInt(p[8]), Wings.valueOf(p[9]),
				Integer.parseInt(p[10]), HornStyle.valueOf(p[11]), Mouth.valueOf(p[12]), Integer.parseInt(p[13]), Back.valueOf(p[14]), Build.valueOf(p[15]), Habit.valueOf(p[16]),
				Attack.valueOf(p[17]), Ailment.valueOf(p[18]), Integer.parseInt(p[19]));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
