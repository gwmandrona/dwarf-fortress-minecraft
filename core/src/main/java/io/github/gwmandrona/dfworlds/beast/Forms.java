package io.github.gwmandrona.dfworlds.beast;

import io.github.gwmandrona.dfworlds.beast.Form.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.night.Experiment;
import io.github.gwmandrona.dfworlds.night.NightForms;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import java.util.*;

/**
 * Which body a forgotten beast, titan or demon has.
 *
 * <p>If the export describes it, that is what it looks like. DFHack's own export has no descriptions, but it tells of each kind
 * whether it flies, bleeds, burns and has hands, and what some demons are called. Everything else is up to dice that always
 * fall the same way for one beast, so it is never saved, and whoever asks gets the same answer. For that reason, never change
 * the order in which {@link #invent} throws them: it would give every beast in every world another body.
 */
public final class Forms {
	/** An aspect of the beast that history gives, and what often comes of it. */
	private static final Map<String, Attack> TRICKS = Map.ofEntries(Map.entry("disease", Attack.SECRETIONS), Map.entry("blight", Attack.GAS), Map.entry("deformity", Attack.SECRETIONS),
		Map.entry("murder", Attack.BLOOD), Map.entry("death", Attack.BITE), Map.entry("treachery", Attack.STING), Map.entry("lies", Attack.WEBS), Map.entry("thralldom", Attack.WEBS),
		Map.entry("chaos", Attack.DUST), Map.entry("misery", Attack.VAPOR), Map.entry("suicide", Attack.GAS), Map.entry("torture", Attack.STING), Map.entry("earth", Attack.DUST),
		Map.entry("depravity", Attack.SPITTLE), Map.entry("fire", Attack.FIRE), Map.entry("volcanos", Attack.FIRE));

	private Forms() {}

	/** True for those that Dwarf Fortress makes up anew for each world, so that none is like another. */
	public static boolean isUnique(String race) {
		String id = race.toUpperCase(Locale.ROOT);
		return id.startsWith("FORGOTTEN_BEAST") || id.startsWith("TITAN") || id.startsWith("DEMON");
	}

	/** True for all that have such a body: the unique ones, and what comes out at night, of which there are many of a kind. */
	public static boolean hasForm(String race) { return isUnique(race) || Nightfolk.isNightCreature(race) || Experiment.isMonster(race); }

	/** Empty for everyone else. */
	public static Optional<Form> of(DfWorld world, HistoricalFigure figure) {
		return figure == null || !hasForm(figure.race()) ? Optional.empty() : Optional.of(of(world, figure.race(), figure.id(), figure.spheres()));
	}

	/** A beast that no history knows of. */
	public static Form any(long seed) { return invent(seed, Set.of(), false, List.of()); }

	/** @param figure its id in history. No two have the same body, even if they are of the same race. */
	public static Form of(DfWorld world, String race, int figure, List<String> spheres) {
		String id = race.toUpperCase(Locale.ROOT);
		Creature kind = world.creature(id);
		if (!isUnique(race)) return night(world, id, kind, figure);
		Form form = invent(seed(world.name() + "/" + id + "/" + figure), kind == null ? Set.of() : kind.flags(), id.startsWith("DEMON"), spheres);
		if (kind == null) return form;
		if (!kind.description().isBlank()) return Reading.description(kind.description(), form);
		// "Forgotten beast" and "savanna titan" say nothing about its body.
		return id.startsWith("DEMON") && kind.singular() != null ? Reading.name(kind.singular(), form) : form;
	}

	/** All of a kind look alike. */
	private static Form night(DfWorld world, String id, Creature kind, int figure) {
		long seed = seed(world.name() + "/" + id);
		if (Experiment.isRace(id)) return NightForms.experiment(seed, Experiment.sortOf(id), kind == null ? Set.of() : kind.flags());
		return Nightfolk.isTroll(kind, id) ? NightForms.troll(seed) : NightForms.bogeyman(seed + figure);
	}

	private static long seed(String text) {
		long seed = 1125899906842597L;
		for (int i = 0; i < text.length(); i++) seed = 31 * seed + text.charAt(i);
		return seed;
	}

	/** @param flags what the export says about its kind, or nothing */
	static Form invent(long seed, Set<String> flags, boolean demon, List<String> spheres) {
		// Dice of nearly the same seed fall nearly the same at first, so the seed is spread out.
		long spread = seed * 0x9E3779B97F4A7C15L;
		Random dice = new Random(spread ^ spread >>> 32);
		boolean known = flags.stream().anyMatch(f -> f.startsWith("has_any_"));
		boolean flesh = dice.nextDouble() < 0.7, flies = dice.nextDouble() < 0.4, burns = dice.nextDouble() < 0.85, grasps = dice.nextDouble() < 0.2;
		if (known) {
			flesh = !flags.contains("has_any_not_living");
			flies = flags.contains("has_any_flier");
			burns = flags.contains("has_any_not_fireimmune");
			grasps = flags.contains("has_any_grasp");
		} else if (demon) {
			burns = false;
		}
		boolean mayGrasp = grasps, mayFly = flies;
		List<Shape> shapes = Arrays.stream(Shape.values()).filter(s -> s.grasps() == mayGrasp).toList();
		// The shape first, or there would be more rats than anything else.
		Shape shape = pick(dice, shapes);
		List<Animal> alike = Animal.all().stream().filter(a -> a.shape() == shape && (mayFly || !a.flies())).toList();
		Animal animal = pick(dice, alike);

		Stuff[] all = Stuff.values();
		Stuff solid = all[1 + dice.nextInt(all.length - 2)];
		boolean flame = dice.nextDouble() < 0.5;
		Stuff stuff = flesh ? Stuff.FLESH : !burns && flame ? Stuff.FLAME : solid;
		String matter = pick(dice, stuff.matters());
		double covered = dice.nextDouble();
		Cover odd = pick(dice, List.of(Cover.SCALES, Cover.FEATHERS, Cover.HAIR));
		Cover cover = covered < 0.25 ? odd : animal.cover();
		String shade = pick(dice, Shades.names()), texture = pick(dice, cover.textures());
		Size size = pick(dice, Size.ofBeasts());

		int eyes = shape.eyes();
		double strange = dice.nextDouble();
		if (strange < 0.12) eyes = 1;
		else if (strange < 0.3) eyes = 3;
		else if (strange < 0.36) eyes = 4;
		else if (strange < 0.44) eyes = 0;
		Wings wings = !flies ? Wings.NONE : animal.flies() || cover == Cover.FEATHERS ? Reading.wingsOf(animal) : pick(dice, List.of(Wings.FEATHERED, Wings.SKIN, Wings.LACY));
		int horns = 0;
		double horned = dice.nextDouble();
		if (horned < 0.15 || animal.extra().equals("horn") && horned > 0.7) horns = 1;
		else if (horned < 0.35 || animal.extra().equals("horn")) horns = 2;
		else if (horned < 0.42) horns = 4;
		HornStyle style = pick(dice, List.of(HornStyle.values()));
		double mouthed = dice.nextDouble();
		Mouth mouth = animal.extra().equals("trunk") ? Mouth.TRUNK : shape == Shape.BIRD || shape == Shape.BLOB || mouthed > 0.4 ? Mouth.PLAIN
			: mouthed < 0.1 ? Mouth.TRUNK : mouthed < 0.2 ? Mouth.MANDIBLES : mouthed < 0.3 ? Mouth.TUSKS : Mouth.PROBOSCIS;
		int tails = Reading.usualTails(shape);
		double tailed = dice.nextDouble();
		if (tailed < 0.12) tails = 2;
		else if (tailed < 0.18) tails = 3;
		double backed = dice.nextDouble();
		Back back = animal.extra().equals("shell") ? Back.SHELL : animal.extra().equals("spines") ? Back.SPINES : backed < 0.14 ? Back.SHELL : backed < 0.32 ? Back.SPINES : Back.BARE;
		double built = dice.nextDouble();
		Build build = built < 0.18 ? Build.GAUNT : built < 0.34 ? Build.BLOATED : Build.USUAL;
		Habit habit = pick(dice, List.of(Habit.values()));

		boolean hasBlood = flesh;
		boolean hasSting = shape == Shape.SCORPION || shape == Shape.INSECT || tails > 0;
		List<Attack> tricks = Arrays.stream(Attack.values()).filter(a -> a != Attack.FIRE && (a != Attack.BLOOD || hasBlood) && (a != Attack.STING || hasSting)).toList();
		Attack attack = pick(dice, tricks);
		boolean telling = dice.nextDouble() < 0.6;
		Attack fated = spheres.stream().map(TRICKS::get).filter(Objects::nonNull).filter(tricks::contains).findFirst().orElse(null);
		if (telling && fated != null) attack = fated;
		boolean breathesFire = dice.nextDouble() < (demon ? 0.6 : 1);
		// Dwarf Fortress makes those fireproof that breathe fire, and few others.
		if (!burns && breathesFire && (flesh || demon || stuff == Stuff.FLAME || !stuff.isFireproof()) || stuff == Stuff.FLAME) attack = Attack.FIRE;
		Ailment ailment = pick(dice, List.of(Ailment.values()));
		return new Form(shape, animal.name(), stuff, matter, cover, shade, texture, size, eyes, wings, horns, style, mouth, tails, back, build, habit, attack, ailment, dice.nextInt(1 << 30));
	}

	private static <T> T pick(Random dice, List<T> from) { return from.get(dice.nextInt(from.size())); }
}
