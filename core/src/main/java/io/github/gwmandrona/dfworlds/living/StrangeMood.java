package io.github.gwmandrona.dfworlds.living;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Someone who has to make one great thing, and loses their mind if they cannot.
 *
 * @param name  what the finished thing will be called
 * @param wants the first is what the thing is made of, the others adorn it
 */
public record StrangeMood(int figureId, int siteId, Kind kind, String name, Form form, List<Want> wants) {
	/** Dwarf Fortress's own five. Saved by name, so never rename one. */
	public enum Kind {
		FEY, SECRETIVE, POSSESSED,
		/** For those who lost family to violence. */
		MACABRE,
		/** The same, but they kill to get what they need. Only happens where no player is. */
		FELL
	}

	public record Want(Ingredient what, int count) {
	}

	/** How the town hears about it, in Dwarf Fortress's words. */
	public String announce(String who) {
		return who + switch (kind) {
			case FEY -> " is taken by a fey mood!";
			case SECRETIVE -> " withdraws from society...";
			case POSSESSED -> " has been possessed!";
			case MACABRE -> " begins to stalk and brood...";
			case FELL -> " looses a roaring laughter, fell and terrible!";
		};
	}

	/** What they say to anyone who asks, for the things they still need. */
	public String plea(List<Ingredient> missing) {
		return switch (kind) {
			case FEY -> missing.stream().map(i -> "I must have " + i.words() + "!").collect(Collectors.joining(" "));
			case SECRETIVE -> "(No answer. Only quick sketches in the dust, of " + missing.stream().map(Ingredient::sketch).collect(Collectors.joining(", of ")) + ".)";
			case POSSESSED -> missing.stream().map(i -> name + " needs " + i.words() + "...").collect(Collectors.joining(" "));
			case MACABRE, FELL -> "Leave me. I need... " + missing.stream().map(Ingredient::words).collect(Collectors.joining("... I need... ")) + ".";
		};
	}

	/** What can be heard once they have everything. */
	public String atWork(String who) {
		return who + switch (kind) {
			case FEY -> " works furiously!";
			case SECRETIVE -> " works secretly...";
			case POSSESSED -> " keeps muttering " + name + "...";
			case MACABRE -> " works, darkly brooding...";
			case FELL -> " works with menacing fury!";
		};
	}
}
