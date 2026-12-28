package io.github.gwmandrona.dfworlds.night;

import io.github.gwmandrona.dfworlds.beast.Ailment;
import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Cover;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Shape;
import io.github.gwmandrona.dfworlds.beast.Stuff;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The bodies of what comes out at night. They are drawn like those of forgotten beasts, but are smaller and weaker. All of a
 * kind look alike, and nothing about that is saved, so never change the order in which the dice fall here.
 */
public final class NightForms {
	private static final List<String> PALE = List.of("ash gray", "slate gray", "gray", "pale green", "charcoal", "mauve", "taupe gray", "midnight blue", "moss green");
	private static final List<String> RAW = List.of("pink", "rose taupe", "dark pink", "maroon", "cream", "gray", "mauve", "burnt umber");
	/** What there is in a village to work on. */
	private static final List<String> LIVESTOCK = List.of("dog", "ox", "goat", "boar", "horse", "cat", "ram");
	private static final List<String> FAILURES = List.of("worm", "blob", "snake", "slug");

	private NightForms() {}

	/** @param seed the same for all trolls of a kind */
	public static Form troll(long seed) {
		Random dice = dice(seed);
		Cover cover = dice.nextDouble() < 0.4 ? Cover.HAIR : Cover.SKIN;
		int eyes = dice.nextDouble() < 0.25 ? 1 : dice.nextDouble() < 0.2 ? 3 : 2;
		int horns = dice.nextDouble() < 0.4 ? 2 : 0;
		Form.Mouth mouth = dice.nextDouble() < 0.35 ? Form.Mouth.TUSKS : Form.Mouth.PLAIN;
		return new Form(Shape.HUMANOID, cover == Cover.HAIR ? "ape" : "humanoid", Stuff.FLESH, "flesh", cover, pick(dice, PALE), pick(dice, cover == Cover.HAIR ? List.of("shaggy", "matted") : List.of("leathery", "warty", "wrinkled")),
			Form.Size.LANKY, eyes, Form.Wings.NONE, horns, pick(dice, List.of(Form.HornStyle.values())), mouth, 0, Form.Back.BARE,
			Form.Build.GAUNT, pick(dice, List.of(Form.Habit.FIDGETS, Form.Habit.DELIBERATE, Form.Habit.SLAVERS)), Attack.NONE, Ailment.FEVER, dice.nextInt(1 << 30));
	}

	/** A bogeyman is a small shadow. No two are quite alike. */
	public static Form bogeyman(long seed) {
		Random dice = dice(seed);
		return new Form(Shape.HUMANOID, "humanoid", Stuff.STEAM, "shadow", Cover.SKIN, "black", "glossy", Form.Size.SMALL, dice.nextInt(3) == 0 ? 1 : 2, Form.Wings.NONE, dice.nextInt(3) == 0 ? 2 : 0,
			Form.HornStyle.SHORT, Form.Mouth.PLAIN, dice.nextInt(4) == 0 ? 1 : 0, Form.Back.BARE, Form.Build.USUAL, Form.Habit.FIDGETS, Attack.NONE, Ailment.FEVER, dice.nextInt(1 << 30));
	}

	/** @param flags what the export says about the kind, or nothing */
	public static Form experiment(long seed, Experiment.Sort sort, Set<String> flags) {
		Random dice = dice(seed);
		boolean failure = sort == Experiment.Sort.SMALL_FAILURE || sort == Experiment.Sort.LARGE_FAILURE;
		String animal = sort == Experiment.Sort.PERSON ? "humanoid" : pick(dice, failure ? FAILURES : LIVESTOCK);
		Shape shape = switch (animal) {
			case "humanoid" -> Shape.HUMANOID;
			case "worm" -> Shape.WORM;
			case "blob" -> Shape.BLOB;
			case "snake" -> Shape.SERPENT;
			case "slug" -> Shape.SNAIL;
			default -> Shape.QUADRUPED;
		};
		Form.Size size = switch (sort) {
			case PERSON -> Form.Size.LANKY;
			case SMALL_FAILURE -> Form.Size.SMALL;
			case BEAST -> Form.Size.MIDDLING;
			case LARGE_FAILURE, GREAT_BEAST -> Form.Size.HULKING;
		};
		double odd = dice.nextDouble();
		int eyes = odd < 0.3 ? 0 : odd < 0.5 ? 1 : odd < 0.7 ? 3 : 4;
		boolean flies = flags.contains("has_any_flier") && shape == Shape.QUADRUPED;
		Attack attack = !sort.isLarge() ? Attack.NONE : pick(dice, List.of(Attack.NONE, Attack.VAPOR, Attack.SECRETIONS));
		return new Form(shape, animal, Stuff.FLESH, "flesh", Cover.SKIN, pick(dice, RAW), pick(dice, List.of("wrinkled", "warty", "glossy", "leathery")), size, eyes,
			flies ? Form.Wings.SKIN : Form.Wings.NONE, dice.nextDouble() < 0.25 ? 1 : 0, Form.HornStyle.CURVED, Form.Mouth.PLAIN, shape == Shape.QUADRUPED ? 1 + dice.nextInt(2) : 0,
			dice.nextDouble() < 0.3 ? Form.Back.SPINES : Form.Back.BARE, sort.isLarge() ? Form.Build.BLOATED : Form.Build.GAUNT, pick(dice, List.of(Form.Habit.FIDGETS, Form.Habit.UNDULATES, Form.Habit.CROAKS)),
			attack, pick(dice, List.of(Ailment.values())), dice.nextInt(1 << 30));
	}

	/** Dice of nearly the same seed fall nearly the same at first, so the seed is spread out. */
	private static Random dice(long seed) {
		long spread = seed * 0x9E3779B97F4A7C15L;
		return new Random(spread ^ spread >>> 32);
	}

	private static <T> T pick(Random dice, List<T> from) { return from.get(dice.nextInt(from.size())); }
}
