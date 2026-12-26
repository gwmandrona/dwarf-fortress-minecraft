package io.github.gwmandrona.dfworlds.beast;

import io.github.gwmandrona.dfworlds.beast.Form.*;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.*;

/** Puts a beast into words. */
public final class Telling {
	private static final String[] NUMBERS = {"no", "one", "two", "three", "four", "five", "six", "seven", "eight"};

	private Telling() {}

	/**
	 * All there is to see, the way Dwarf Fortress says it: "A towering three-eyed pterosaur. It has a long, curved horn, and it
	 * appears gaunt. Its chocolate skin is warty. Beware its hunger for warm blood!" {@link Reading} understands it.
	 */
	public static String describe(Form form) {
		StringBuilder text = new StringBuilder(Names.sentences(Names.withArticle(form.size().word() + " " + looks(form)))).append('.');
		String parts = list(parts(form));
		String build = form.build().words();
		text.append(parts.isEmpty() ? " " + Names.sentences(form.habit().words()) : " It has " + parts + (build.isEmpty() ? "" : ", " + build) + ", and " + form.habit().words()).append('.');
		if (parts.isEmpty() && !build.isEmpty()) text.append(' ').append(Names.sentences(build)).append('.');
		if (form.stuff() == Stuff.FLESH) {
			text.append(" Its ").append(form.shade()).append(' ').append(form.cover().noun()).append(form.cover().isMany() ? " are " : " is ").append(form.texture()).append('.');
		}
		if (form.attack() != Attack.NONE) text.append(" Beware its ").append(form.attack().warning()).append('!');
		return text.toString();
	}

	/** Such as "three-eyed pterosaur" or "blob composed of steam". */
	public static String looks(Form form) {
		Animal animal = Animal.of(form.animal());
		String eyes = form.eyes() == form.shape().eyes() ? "" : form.eyes() == 0 ? "eyeless " : NUMBERS[Math.min(form.eyes(), 8)] + "-eyed ";
		boolean flesh = form.stuff() == Stuff.FLESH;
		String cover = !flesh || form.cover() == animal.cover() || form.cover().adjective().isEmpty() ? "" : form.cover().adjective() + " ";
		return eyes + cover + form.animal() + (flesh ? "" : " composed of " + form.matter());
	}

	/** What it has that one like it usually does not. */
	private static List<String> parts(Form form) {
		Animal animal = Animal.of(form.animal());
		List<String> parts = new ArrayList<>();
		if (form.flies() && !animal.flies()) parts.add(form.wings().words());
		if (form.horns() > 0) {
			parts.add(form.horns() == 1 ? "a " + form.hornStyle().words() + " horn" : NUMBERS[form.horns()] + " " + form.hornStyle().words() + " horns");
		}
		if (form.mouth() != Mouth.PLAIN) parts.add(form.mouth().words());
		if (form.back() == Back.SHELL && !animal.extra().equals("shell") || form.back() == Back.SPINES && !animal.extra().equals("spines")) parts.add(form.back().words());
		if (form.tails() > 1) parts.add(NUMBERS[Math.min(form.tails(), 8)] + " tails");
		return parts;
	}

	private static String article(String noun) { return noun.startsWith("one-") ? "a " + noun : Names.withArticle(noun); }

	private static String list(List<String> parts) {
		if (parts.size() < 2) return String.join("", parts);
		return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
	}

	/** What people say who have never seen it themselves, in one to three sentences: what it is, what it does and what helps. */
	public static String rumor(Form form) {
		List<String> parts = parts(form);
		String words = "Those who saw it speak of " + article(looks(form)) + (parts.isEmpty() ? "" : " with " + list(parts.subList(0, Math.min(2, parts.size())))) + ". "
			+ form.attack().advice();
		if (form.attack().isPoisonous()) words += " Some who got away had " + form.ailment().words() + ".";
		return words + (counsel(form).isEmpty() ? "" : " " + counsel(form));
	}

	/** What people add to a story about this beast, with a space before it, or empty if they know no more than its name. */
	public static String advice(DfWorld world, HistoricalFigure beast) {
		return Forms.of(world, beast).map(Telling::rumor).or(() -> Breed.of(beast.race()).map(Breed::counsel)).map(words -> " " + words).orElse("");
	}

	/** Which weapon to bring, or empty if any will do. */
	public static String counsel(Form form) {
		String matter = form.matter();
		return switch (form.stuff().weakness()) {
			case PICK -> "A blade does little to " + matter + ". Take a pickaxe to it.";
			case MACE -> (form.stuff().isHard() ? "Blades slide off " + matter + ". " : "") + "Something heavy, like a mace, breaks it.";
			case FIRE -> "It is only " + matter + ", so bring fire.";
			case WATER -> "Water hurts it. Fight it in a river, or throw bottles of water at it.";
			case NONE -> form.stuff().letsArrowsThrough() ? "Arrows go right through it. Go near and strike." : "";
		};
	}
}
