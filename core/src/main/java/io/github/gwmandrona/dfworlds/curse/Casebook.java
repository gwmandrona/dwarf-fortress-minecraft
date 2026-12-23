package io.github.gwmandrona.dfworlds.curse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * What each person in a town can tell about the deaths. True signs point at the vampire, and there are always several of
 * them. Some people blame a neighbour they cannot stand, and one innocent was seen outside at night, but someone else
 * can vouch for them. The vampire lies. Nobody changes their story, so it can be pieced together.
 */
public final class Casebook {
	/** Fewer people than this and there is nothing to find out. */
	public static final int FEWEST = 5;

	/** @param rival someone in the same town whom they cannot stand, or -1 */
	public record Witness(int id, int rival) {
	}

	public enum Kind {
		/** True signs. */
		NEVER_EATS, NEVER_AGES, SEEN_OUT, UNKNOWN_HOME, DENIES_ALIBI,
		/** The vampire claims to have been with someone. */
		FALSE_ALIBI,
		VOUCHES, BLAMES, NOTHING
	}

	/** @param about whom it is about, or -1 */
	public record Testimony(Kind kind, int about) {
		/** True for the signs that only the vampire shows. {@link Kind#SEEN_OUT} can mislead. */
		public boolean isSign() {
			return kind == Kind.NEVER_EATS || kind == Kind.NEVER_AGES || kind == Kind.UNKNOWN_HOME || kind == Kind.DENIES_ALIBI;
		}
	}

	private final int mask;
	private final Map<Integer, Testimony> stories = new HashMap<>();

	/** @param town everyone who lived there when it began, the mask included */
	public Casebook(long seed, int mask, List<Witness> town) {
		this.mask = mask;
		List<Witness> people = new ArrayList<>(town.stream().filter(w -> w.id() != mask).toList());
		people.sort(Comparator.comparingLong((Witness w) -> scramble(seed, w.id())).thenComparingInt(Witness::id));
		if (people.size() < FEWEST) {
			throw new IllegalArgumentException("Only " + people.size() + " witnesses");
		}
		int partner = people.getFirst().id();
		int restless = people.getLast().id();
		tell(mask, Kind.FALSE_ALIBI, partner);
		tell(partner, Kind.DENIES_ALIBI, mask);
		tell(people.get(1).id(), Kind.NEVER_EATS, mask);
		tell(people.get(2).id(), Kind.SEEN_OUT, restless);
		tell(people.get(3).id(), Kind.VOUCHES, restless);
		tell(restless, Kind.VOUCHES, people.get(3).id());
		Kind[] more = {Kind.SEEN_OUT, Kind.UNKNOWN_HOME, Kind.NEVER_AGES};
		int signs = 0;
		for (int i = 4; i < people.size() - 1; i++) {
			Witness witness = people.get(i);
			if (witness.rival() >= 0 && witness.rival() != mask) {
				tell(witness.id(), Kind.BLAMES, witness.rival());
			} else if (signs < more.length && i % 2 == 0) {
				tell(witness.id(), more[signs++], mask);
			} else if (i % 3 == 0) {
				tell(witness.id(), Kind.VOUCHES, people.get(i - 1).id());
			} else {
				tell(witness.id(), Kind.NOTHING, -1);
			}
		}
	}

	private void tell(int witness, Kind kind, int about) {
		stories.put(witness, new Testimony(kind, about));
	}

	private static long scramble(long seed, int id) {
		long mixed = (seed ^ id * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
		return mixed ^ mixed >>> 31;
	}

	/** Someone who moved here since knows nothing. */
	public Testimony of(int witness) {
		return stories.getOrDefault(witness, new Testimony(Kind.NOTHING, -1));
	}

	/** Everything they have to say, spoken to the player. */
	public String words(int witness, IntFunction<String> name) {
		Testimony story = of(witness);
		String who = story.about() < 0 ? "" : name.apply(story.about());
		return switch (story.kind()) {
			case NEVER_EATS -> "I have shared many a table with " + who + ". I have never seen them eat. Not one bite.";
			case NEVER_AGES -> "My grandmother used to talk of a stranger with the very face of " + who + ". That was sixty years ago.";
			case SEEN_OUT -> "I could not sleep that night. I looked out, and there was " + who + ", walking about in the dark.";
			case UNKNOWN_HOME -> who + " will not say where they come from. I asked twice, and heard two different places.";
			case DENIES_ALIBI -> who + " says that we sat together that night? That is a lie. I was at home, alone.";
			case FALSE_ALIBI -> "A terrible thing. I was with " + who + " all night, so I saw nothing. Ask them, if you must.";
			case VOUCHES -> who + " was with me that night until the sun came up. It was not them.";
			case BLAMES -> "It was " + who + ". Who else? I have never trusted them.";
			case NOTHING -> "I bolted my door and put my head under the blanket. I saw nothing.";
		};
	}

	/** The same in short, for the journal. */
	public String note(int witness, IntFunction<String> name) {
		Testimony story = of(witness);
		String who = story.about() < 0 ? "" : name.apply(story.about());
		return name.apply(witness) + switch (story.kind()) {
			case NEVER_EATS -> " has never seen " + who + " eat.";
			case NEVER_AGES -> " says that " + who + " has the face of a stranger from sixty years ago.";
			case SEEN_OUT -> " saw " + who + " outside at night.";
			case UNKNOWN_HOME -> " says that " + who + " lies about where they come from.";
			case DENIES_ALIBI -> " was not with " + who + " that night, whatever " + who + " says.";
			case FALSE_ALIBI, VOUCHES -> " claims to have been with " + who + " all night.";
			case BLAMES -> " blames " + who + ", whom they never liked.";
			case NOTHING -> " saw nothing.";
		};
	}

	public int mask() {
		return mask;
	}
}
