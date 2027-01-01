package io.github.gwmandrona.dfworlds.society;

import java.util.List;
import java.util.Locale;

/** What people say to a player who comes by, and when something happens. */
public final class Greeting {
	/** How someone meets a player. */
	public enum Manner { FRIEND, WELCOME, POLITE, COOL, AFRAID }

	private static final List<String> FRIEND = List.of("%s! Good to see you again.", "There you are, %s. Come, sit with us.", "Look who it is! How was the road, %s?"),
		WELCOME = List.of("Welcome, %s. You are always a guest here.", "It is an honor, %s.", "%s! The children talk of nobody else."),
		COOL = List.of("What do you want?", "Keep walking.", "I have work to do."),
		AFRAID = List.of("Stay away from me.", "I know who you are. Leave us alone.", "Not you. Not here.");

	private Greeting() {}

	/**
	 * @param liked    what this person thinks of the player, from -100 to 100
	 * @param standing what their whole people thinks of the player, on the same scale
	 */
	public static Manner manner(Nature nature, int liked, int standing) {
		if (liked <= -40 || standing <= -50) return Manner.AFRAID;
		if (liked >= 30) return Manner.FRIEND;
		if (liked < -10 || standing < -15 || nature.isGruff() && standing < 20 && liked < 10) return Manner.COOL;
		return standing >= 50 ? Manner.WELCOME : Manner.POLITE;
	}

	/**
	 * @param race creature id, such as DWARF
	 * @param name what the player goes by
	 * @param time of day, in ticks since sunrise
	 */
	public static String line(Manner manner, String race, Nature nature, String name, int time, int luck) {
		return switch (manner) {
			case FRIEND -> pick(FRIEND, luck).formatted(name);
			case WELCOME -> pick(WELCOME, luck).formatted(name);
			case COOL -> pick(COOL, luck);
			case AFRAID -> pick(AFRAID, luck);
			case POLITE -> pick(byPeople(race, time), luck) + (nature.cheerful() >= 68 && luck % 3 == 0 ? " Fine day to be alive, no?" : nature.curious() >= 68 && luck % 3 == 1 ? " Where are you from?" : "");
		};
	}

	private static List<String> byPeople(String race, int time) {
		String day = time < 5_000 ? "Good morning." : time < 11_000 ? "Good day to you." : "Good evening.";
		return switch (race.toUpperCase(Locale.ROOT)) {
			case "DWARF" -> List.of("Strike the earth, stranger.", "May your ale never run dry.", "Mind your head.", day);
			case "ELF" -> List.of("The leaves said someone was coming.", "Walk softly, and be welcome.", "May the forest know your name.", day);
			case "GOBLIN" -> List.of("You are brave to walk here.", "Touch nothing.", "Still alive? Good for you.");
			default -> List.of(day, "Safe roads, traveler.", "New in town?", "Well met.");
		};
	}

	/** What someone shouts when they see danger. {@code foe} is its name, such as "goblin", or null. */
	public static String alarm(Fright way, String foe, int luck) {
		String what = foe == null ? "Danger" : foe.substring(0, 1).toUpperCase(Locale.ROOT) + foe.substring(1);
		return switch (way) {
			case STAND -> pick(List.of("Come on, then!", "Not in my town!", "Get behind me!"), luck);
			case CALL -> pick(List.of("Guards! " + what + "!", "To arms! " + what + "!", "Help! Guards!"), luck);
			case HIDE -> pick(List.of(what + "! Get inside!", "Run! Bolt the doors!", what + "! Hide!"), luck);
			case PARENT -> pick(List.of("Mama! Papa!", "Where are you? Help!"), luck);
		};
	}

	/** When it is over. */
	public static String relief(Nature nature, int luck) {
		return nature.isBrave() ? pick(List.of("That was all?", "Everyone in one piece? Good."), luck) : pick(List.of("Is it over?", "My heart is still pounding.", "I thought that was the end."), luck);
	}

	private static String pick(List<String> lines, int luck) { return lines.get(Math.floorMod(luck, lines.size())); }
}
