package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Puts what a player knows about a beast into words, for the journal and for those who are asked. */
public final class Pages {
	/** @param known false for a gap, whose text says how to fill it */
	public record Line(String title, String text, boolean known) {}

	/** What helps in a fight comes first. */
	private static final List<Fact> ORDER = List.of(Fact.OPENING, Fact.BANE, Fact.FRAILTY, Fact.HIDE, Fact.HABITS, Fact.PARTS);

	private Pages() {}

	/** The page about one kind. */
	public static List<Line> of(Bestiary book, Weaknesses world, Species species) {
		List<Line> lines = new ArrayList<>();
		for (Fact fact : ORDER) {
			if (!species.facts().contains(fact)) continue;
			boolean known = book.knows(species, fact);
			lines.add(new Line(fact.title(), known ? tell(world, species, fact, book.knows(species, Fact.OPENING)) : gap(book, world, species, fact), known));
		}
		return lines;
	}

	/** A fact in words, as true as it gets. */
	public static String tell(Weaknesses world, Species species, Fact fact) { return tell(world, species, fact, true); }

	private static String tell(Weaknesses world, Species species, Fact fact, boolean knowsOpening) {
		return switch (fact) {
			case LOOKS -> Names.sentences(species.many()) + " live here: " + species.home() + ".";
			case HABITS -> species.habits() + " Home: " + species.home() + "." + switch (species.diet()) {
				case MEAT -> " Comes to meat bait.";
				case GREEN -> " Comes to green bait.";
				case NOTHING -> "";
			} + (knowsOpening ? "" : " " + world.opening(species).sign());
			case HIDE -> species.hide() == Hide.HARD ? "Its body is no flesh. What it is made of says what breaks it: a pickaxe for stone, a mace for metal and gems, fire for ice, water for flame." : species.hide().words();
			case OPENING -> world.opening(species).words();
			case FRAILTY -> Names.sentences(world.frailty(species).name(false)) + ". An oil or a flask of it works twice as long, and makes it reel.";
			case BANE -> Names.sentences(world.bane(species).word()) + ". A weapon of it burns " + (species.kin().equals(species.id()) ? "it" : "all of its kind") + ", and makes it reel.";
			case PARTS -> species.parts().stream().map(p -> p.title() + (p == species.finest() ? " (the finest)" : "")).collect(Collectors.joining(", ")) + ".";
		};
	}

	/** What a player knows for now, and how to learn the rest. */
	private static String gap(Bestiary book, Weaknesses world, Species species, Fact fact) {
		return switch (fact) {
			case LOOKS -> "";
			case HABITS -> "Watch it for a while. A spyglass helps, and so does not being seen.";
			case HIDE -> "Keep watching it, or fight it.";
			case OPENING -> "Keep watching it, or try things out.";
			case FRAILTY -> !book.knows(species, Fact.HABITS) ? "Watch it first." : "One of these: " + book.brews(world, species).stream().map(v -> v.name(false)).collect(Collectors.joining(", ")) + ".";
			case BANE -> "One of these: " + book.metals(species).stream().map(Metal::word).collect(Collectors.joining(", ")) + ".";
			case PARTS -> {
				List<Part> found = species.parts().stream().filter(book.parts(species)::contains).toList();
				yield found.isEmpty() ? "Cut one up with a skinning knife." : found.stream().map(Part::title).collect(Collectors.joining(", ")) + ", and more.";
			}
		};
	}

	/** What the player is told when they learn something. */
	public static String news(Weaknesses world, Species species, Fact fact) {
		return Names.sentences(species.title()) + ": " + switch (fact) {
			case LOOKS -> "a new page in your journal.";
			case HABITS -> species.clan() == Clan.LONE ? world.opening(species).sign() : species.habits() + " " + world.opening(species).sign();
			default -> tell(world, species, fact);
		};
	}

}
