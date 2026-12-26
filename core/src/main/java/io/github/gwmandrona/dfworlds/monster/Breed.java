package io.github.gwmandrona.dfworlds.monster;

import java.util.*;

/** The great and lesser legendary monsters of Dwarf Fortress. Unlike forgotten beasts, all worlds know the same eight kinds. */
public enum Breed {
	DRAGON("dragon", 3.2, 3.2, 300, 14, 0.3, 2.4, List.of(Move.FIRE, Move.TAIL),
		"A gigantic reptilian creature. Its %s scales are thick, and smoke drifts from its jaws.",
		"It breathes fire, so run sideways when smoke rises. When it coils its tail, get away from it on all sides."),
	HYDRA("hydra", 3, 2.8, 240, 7, 0.29, 2.2, List.of(Move.FRENZY),
		"A giant dragon-like monster with seven biting heads. Its scales are %s, and no two of its heads look the same way.",
		"Its heads go limp one by one as you wound it, but it heals fast. Do not give it time to rest."),
	ROC("roc", 2.6, 3.8, 200, 11, 0.28, 1.2, List.of(Move.SNATCH, Move.GUST),
		"A bird of prey so large that it dwarfs many dragons. Its feathers are %s. Fear the sky beneath its wings.",
		"It carries people off and drops them. A shield keeps its claws away, and a good blow makes it let go."),
	COLOSSUS("bronze colossus", 2.5, 5.4, 240, 17, 0.24, 1.3, List.of(Move.SLAM),
		"A gigantic magic statue made of bronze, %s. It is bent on mayhem and destruction.",
		"Arrows and fire do nothing to bronze, and blades do little. Take a mace. Jump when it strikes the ground."),
	GIANT("giant", 2, 5.6, 180, 13, 0.28, 2, List.of(Move.SWEEP, Move.KICK),
		"A humanoid monster as tall as a house, with %s hair and a whole tree for a club.",
		"It swings a tree at everyone in front of it. Get behind it, or stay out of reach."),
	CYCLOPS("cyclops", 2, 5, 160, 12, 0.27, 1.3, List.of(Move.HURL),
		"A giant humanoid monster with a single eye in its forehead. Its skin is %s.",
		"It throws boulders from far away. An arrow in its eye blinds it for a while."),
	ETTIN("ettin", 2.2, 4.8, 180, 10, 0.29, 1.8, List.of(Move.FLURRY),
		"A giant humanoid monster with two heads and a club for each of them. Its skin is %s.",
		"It strikes left, right, and then with both clubs. That last blow leaves it open. One head always watches."),
	MINOTAUR("minotaur", 1.7, 3.9, 150, 12, 0.32, 1.6, List.of(Move.CHARGE),
		"A giant humanoid monster with the head of a bull. Its fur is %s, and it carries a great axe.",
		"When it scrapes the ground, it is about to charge. Step aside with a wall or a tree behind you, and it will hurt itself.");

	/** What its colors are called, and the colors themselves: the main one, a second one, and that of the belly or the hair. */
	record Colors(String words, int main, int other, int third) {}

	private static final Map<Breed, List<Colors>> COLORS = new EnumMap<>(Map.of(
		DRAGON, List.of(new Colors("green", 0x3E7A34, 0x24502A, 0xC9BE84), new Colors("dark green", 0x2B5A36, 0x18352A, 0xA9A877), new Colors("emerald", 0x2A8058, 0x174A3E, 0xD2C68E),
			new Colors("moss green", 0x66763A, 0x3E4A26, 0xD3BE86)),
		HYDRA, List.of(new Colors("gold and red", 0xC2922E, 0xA02A1E, 0xE4CC88), new Colors("red and gold", 0xA6341F, 0xD0A02E, 0xE0BC74), new Colors("dull gold and dark red", 0x9E7C34, 0x6E1D1C, 0xCDB67C)),
		ROC, List.of(new Colors("white", 0xE9E7E0, 0xB7B6B4, 0x26242A), new Colors("white, with gray tips", 0xDEDDDA, 0x77787E, 0x222026), new Colors("cream", 0xE8DDC2, 0xA8946E, 0x2A2524)),
		COLOSSUS, List.of(new Colors("green with age", 0xA8742F, 0x4F9C82, 0x6E4A1E), new Colors("dark with age", 0x80562A, 0x3E6E62, 0x4C3318), new Colors("still polished", 0xC08A3A, 0x5FA68A, 0x7E5522)),
		GIANT, List.of(new Colors("red", 0xC8936E, 0x7A5638, 0xA3461C), new Colors("black", 0xB07F5E, 0x5C4630, 0x2A2322), new Colors("fair", 0xD6A684, 0x826044, 0xC9A050), new Colors("gray", 0xBC9076, 0x6A5440, 0x8E8A84)),
		CYCLOPS, List.of(new Colors("gray", 0x8C9290, 0xD8D0BC, 0x5C6462), new Colors("ochre", 0xB98A4C, 0xD6CCB4, 0x7E5A2E), new Colors("blue-gray", 0x71879A, 0xDAD4C4, 0x4A5C6E)),
		ETTIN, List.of(new Colors("olive", 0x8A8A52, 0x6B4A2E, 0x3A2A1E), new Colors("sallow", 0xB3A06A, 0x5E4632, 0x54321C), new Colors("ruddy", 0xB2745A, 0x5A4836, 0x2C2420)),
		MINOTAUR, List.of(new Colors("dark brown", 0x4E3322, 0x9A6A4A, 0x2A1B14), new Colors("black", 0x2C2829, 0x80604E, 0x171416), new Colors("russet", 0x7E4524, 0xB07C56, 0x45230F))));

	private final String title;
	private final double width;
	private final double height;
	private final double health;
	private final double damage;
	private final double pace;
	private final double reach;
	private final List<Move> moves;
	private final String looks;
	private final String counsel;

	Breed(String title, double width, double height, double health, double damage, double pace, double reach, List<Move> moves, String looks, String counsel) {
		this.title = title;
		this.width = width;
		this.height = height;
		this.health = health;
		this.damage = damage;
		this.pace = pace;
		this.reach = reach;
		this.moves = moves;
		this.looks = looks;
		this.counsel = counsel;
	}

	/** @param race creature id from the export, such as COLOSSUS_BRONZE. Empty for all others. */
	public static Optional<Breed> of(String race) {
		return Optional.ofNullable(switch (race.toUpperCase(Locale.ROOT)) {
			case "DRAGON" -> DRAGON;
			case "HYDRA" -> HYDRA;
			case "ROC", "BIRD_ROC" -> ROC;
			case "COLOSSUS_BRONZE" -> COLOSSUS;
			case "GIANT" -> GIANT;
			case "CYCLOPS" -> CYCLOPS;
			case "ETTIN" -> ETTIN;
			case "MINOTAUR" -> MINOTAUR;
			default -> null;
		});
	}

	/** The one with this title, whatever its case. */
	public static Optional<Breed> named(String title) { return Arrays.stream(values()).filter(b -> b.title.equalsIgnoreCase(title.strip())).findFirst(); }

	/** What decides on the color and the small differences between two of a kind. It is always the same for one figure. */
	public static int twist(String world, int figure, boolean male) {
		long seed = (world.hashCode() * 31L + figure) * 0x9E3779B97F4A7C15L;
		return (int) (seed >>> 33) & ~1 | (male ? 1 : 0);
	}

	static boolean isMale(int twist) { return (twist & 1) == 1; }

	Colors colors(int twist) {
		List<Colors> all = COLORS.get(this);
		return all.get((twist >>> 1) % all.size());
	}

	public String title() { return title; }
	/** How wide and high it is where it can be hit, in blocks. Necks, wings and tails reach farther. */
	public double width() { return width; }
	public double height() { return height; }
	public double health() { return health; }
	public double damage() { return damage; }
	/** Minecraft's measure. A ravager has 0.3. */
	public double pace() { return pace; }
	/** How far its plain blow goes, in blocks from its side. */
	public double reach() { return reach; }
	public List<Move> moves() { return moves; }

	/** What someone sees who meets it. */
	public String describe(int twist) { return looks.formatted(colors(twist).words()); }
	/** What people say who know how to fight one. */
	public String counsel() { return counsel; }

	/** Heads of a hydra that still bite. All others have but one, or two that fall together. */
	public int headsLeft(double share) { return this == HYDRA ? Math.clamp((int) Math.ceil(share * 7), 1, 7) : 1; }
}
