package io.github.gwmandrona.dfworlds.beast;

import io.github.gwmandrona.dfworlds.beast.Form.*;
import java.util.*;
import java.util.regex.*;

/**
 * Finds a beast in words that Dwarf Fortress has for it: its whole description, which {@code dfhack/dfworlds-beasts.lua} saves,
 * or only the name of its kind, such as "tarantula fiend" or "banshee of steam". What the words leave open stays as it was.
 */
public final class Reading {
	private static final Map<String, Integer> NUMBERS = Map.of("one", 1, "two", 2, "three", 3, "four", 4, "five", 5, "six", 6, "seven", 7, "eight", 8, "a pair of", 2);
	private static final Pattern EYED = Pattern.compile("\\b(one|two|three|four|five|six|seven|eight)-eyed\\b");
	/** What stands between a number and its noun. */
	private static final String WORDS = "((?:(?!(?:one|two|three|four|five|six|seven|eight|a|an|and|it|has|with)\\b)[a-z]+,? )*)";
	private static final Pattern HORNS = Pattern.compile("(?:\\b(one|two|three|four|five|six|a pair of) )?\\b" + WORDS + "horns?\\b");
	private static final Pattern TAILS = Pattern.compile("\\b(one|two|three|four|five|six|seven|eight) " + WORDS + "tails\\b");
	private static final Pattern COLORED = Pattern.compile("\\bits ([a-z ]+?) (scales|feathers|hair|fur|skin|exoskeleton|shell)(?: (?:is|are) ([a-z ]+))?");

	private Reading() {}

	/** True if the word, or a few of them, stand in the text by themselves. The plural counts too. */
	static boolean has(String text, String word) { return Pattern.compile("\\b" + Pattern.quote(word) + "s?\\b").matcher(text).find(); }

	private static boolean hasAny(String text, String... words) { return Arrays.stream(words).anyMatch(w -> has(text, w)); }

	/**
	 * @param words a description, which says all there is about the beast
	 * @param base  decides on what no description tells
	 */
	public static Form description(String words, Form base) {
		String text = words.toLowerCase(Locale.ROOT);
		int warned = text.indexOf("beware");
		String warning = warned < 0 ? "" : text.substring(warned), body = warned < 0 ? text : text.substring(0, warned);
		// "A great humanoid composed of flame." Everything after it is about parts.
		String first = body.split("\\.")[0];
		Animal animal = Animal.in(first);
		if (animal == null) animal = Animal.of(unknown(first));
		String made = matterIn(first.contains(" of ") ? first.substring(first.indexOf(" of ")) : "");
		Stuff stuff = made == null ? Stuff.FLESH : stuffOf(made);

		Matcher eyed = EYED.matcher(first);
		int eyes = has(first, "eyeless") ? 0 : eyed.find() ? NUMBERS.get(eyed.group(1)) : animal.shape().eyes();
		Wings wings = !has(body, "wing") ? animal.flies() ? wingsOf(animal) : Wings.NONE
			: has(body, "lacy") || has(body, "lace") ? Wings.LACY : body.contains("skin wing") || body.contains("stretched skin") ? Wings.SKIN
			: animal.cover() == Cover.FEATHERS || body.contains("feathered wing") || body.contains("feathery wing") ? Wings.FEATHERED : wingsOf(animal);

		Matcher horned = HORNS.matcher(body);
		boolean hasHorns = horned.find();
		int horns = !hasHorns ? 0 : horned.group(1) != null ? NUMBERS.get(horned.group(1)) : horned.group().endsWith("s") ? 2 : 1;
		String curl = hasHorns ? horned.group(2) : "";
		HornStyle style = curl.contains("spiral") || curl.contains("curl") ? HornStyle.SPIRAL : curl.contains("curv") ? HornStyle.CURVED
			: curl.contains("short") || curl.contains("stub") ? HornStyle.SHORT : HornStyle.STRAIGHT;
		Mouth mouth = has(body, "mandible") ? Mouth.MANDIBLES : has(body, "trunk") ? Mouth.TRUNK : has(body, "tusk") ? Mouth.TUSKS : has(body, "proboscis") ? Mouth.PROBOSCIS : Mouth.PLAIN;
		Matcher tailed = TAILS.matcher(body);
		int tails = tailed.find() ? NUMBERS.get(tailed.group(1)) : usualTails(animal.shape());
		Back back = body.contains("a shell") || hasAny(body, "broad shell", "round shell", "large shell", "huge shell", "shelled") || animal.extra().equals("shell") ? Back.SHELL
			: hasAny(body, "spine", "spike", "sail") || animal.extra().equals("spines") ? Back.SPINES : Back.BARE;
		Build build = hasAny(body, "gaunt", "emaciated", "skeletal") ? Build.GAUNT : hasAny(body, "bloated", "fat") ? Build.BLOATED : Build.USUAL;
		Habit habit = body.contains("fidget") || body.contains("squirm") ? Habit.FIDGETS : body.contains("deliberate") ? Habit.DELIBERATE : body.contains("regal") ? Habit.REGAL
			: body.contains("undulate") ? Habit.UNDULATES : body.contains("belch") || body.contains("croak") ? Habit.CROAKS : body.contains("slaver") || body.contains("drool") ? Habit.SLAVERS : base.habit();

		Cover cover = has(first, "feathered") ? Cover.FEATHERS : hasAny(first, "hairy", "furry", "shaggy") ? Cover.HAIR : has(first, "scaly") ? Cover.SCALES
			: hasAny(first, "skinless", "hairless", "featherless") ? Cover.SKIN : animal.cover();
		String shade = base.shade(), texture = cover == base.cover() ? base.texture() : cover.textures().get(Math.floorMod(base.twist(), cover.textures().size()));
		Matcher colored = COLORED.matcher(body);
		if (colored.find()) {
			shade = colored.group(1);
			if (colored.group(3) != null) texture = colored.group(3);
			cover = switch (colored.group(2)) {
				case "scales" -> Cover.SCALES;
				case "feathers" -> Cover.FEATHERS;
				case "hair", "fur" -> Cover.HAIR;
				case "exoskeleton" -> Cover.CHITIN;
				case "skin" -> Cover.SKIN;
				default -> cover;
			};
		}
		return new Form(animal.shape(), animal.name(), stuff, made == null ? "flesh" : made, cover, shade, texture, sizeIn(first, base.size()), eyes, wings, horns, style, mouth, tails, back,
			build, habit, attackIn(warning), base.ailment(), base.twist());
	}

	/** Only a few words, such as "moss green devil", so everything else about the beast stays. */
	static Form name(String words, Form base) {
		String text = words.toLowerCase(Locale.ROOT);
		Animal animal = Animal.in(text);
		String made = matterIn(text.contains("boiling") ? "steam" : text);
		Stuff stuff = made == null ? animal != null ? Stuff.FLESH : base.stuff() : stuffOf(made);
		String shade = Shades.names().stream().filter(s -> has(text, s)).max(Comparator.comparingInt(String::length)).orElse(base.shade());
		// A devil named after an animal looks like one, whatever the dice said.
		Animal body = animal == null ? Animal.of(base.animal()) : animal;
		boolean same = body.shape() == base.shape();
		Cover cover = animal == null ? base.cover() : animal.cover();
		return new Form(body.shape(), body.name(), stuff, made == null ? stuff == Stuff.FLESH ? "flesh" : base.matter() : made, cover, shade,
			cover == base.cover() ? base.texture() : cover.textures().get(Math.floorMod(base.twist(), cover.textures().size())), base.size(), same ? base.eyes() : body.shape().eyes(),
			base.flies() || body.flies() ? wingsOf(body) : Wings.NONE, has(text, "horned") && base.horns() == 0 ? 2 : base.horns(), base.hornStyle(), base.mouth(),
			same ? base.tails() : usualTails(body.shape()), body.extra().equals("shell") ? Back.SHELL : body.extra().equals("spines") ? Back.SPINES : base.back(), base.build(), base.habit(),
			stuff == Stuff.FLAME ? Attack.FIRE : base.attack(), base.ailment(), base.twist());
	}

	static int usualTails(Shape shape) {
		return switch (shape) {
			case QUADRUPED, LIZARD, THEROPOD, SCORPION -> 1;
			default -> 0;
		};
	}

	static Wings wingsOf(Animal animal) {
		return animal.shape() == Shape.INSECT || animal.shape() == Shape.SPIDER ? Wings.LACY : animal.cover() == Cover.FEATHERS ? Wings.FEATHERED : Wings.SKIN;
	}

	/** The longest name of anything a body can be made of, or null. */
	private static String matterIn(String text) {
		return Arrays.stream(Stuff.values()).filter(s -> s != Stuff.FLESH).flatMap(s -> s.matters().stream()).filter(m -> has(text, m)).max(Comparator.comparingInt(String::length)).orElse(null);
	}

	private static Stuff stuffOf(String matter) {
		return Arrays.stream(Stuff.values()).filter(s -> s.matters().contains(matter)).findFirst().orElse(Stuff.STONE);
	}

	/** The name of an animal that the mod does not know: the last word before any "composed of" or "with". */
	private static String unknown(String first) {
		String[] words = first.split(" (?:composed|made|with)\\b")[0].trim().split(" ");
		return words[words.length - 1].isEmpty() ? "quadruped" : words[words.length - 1];
	}

	private static Size sizeIn(String text, Size otherwise) {
		return Arrays.stream(Size.values()).filter(s -> has(text, s.word())).findFirst().orElse(otherwise);
	}

	private static Attack attackIn(String warning) {
		return hasAny(warning, "fire", "flame", "fireball") ? Attack.FIRE : has(warning, "web") ? Attack.WEBS : has(warning, "dust") ? Attack.DUST : has(warning, "gas") ? Attack.GAS
			: hasAny(warning, "vapor", "vapour", "breath") ? Attack.VAPOR : hasAny(warning, "spittle", "spit", "extract", "glob") ? Attack.SPITTLE : has(warning, "secretion") ? Attack.SECRETIONS
			: has(warning, "bite") ? Attack.BITE : has(warning, "sting") ? Attack.STING : has(warning, "blood") ? warning.contains("warm") || warning.contains("hunger") ? Attack.BLOOD : Attack.SECRETIONS
			: Attack.NONE;
	}
}
