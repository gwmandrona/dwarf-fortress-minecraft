package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.Entity;
import java.util.*;

/**
 * What a player is to a people: a thane, the lord of some of its towns, or its ruler. Made from events, like everything in {@link Present}.
 *
 * @param feminine true for "baroness" and "queen", false for "baron" and "king"
 * @param heir     true if they will take the throne after the one who holds it now
 * @param before   who ruled before them, or -1
 * @param since    the season in which they took the throne, or swore service
 * @param realm    how the whole people fares under them. Means nothing until they are crowned.
 * @param fiefs    towns they hold themselves, by site
 * @param backers  towns whose leaders want them on the throne
 * @param offers   enemies who want peace with them
 * @param parleys  the season in which they last asked an enemy for peace
 */
public record Reign(String hero, boolean feminine, int civ, boolean crowned, boolean heir, int before, int since, Holding realm,
		SortedMap<Integer, Holding> fiefs, Set<Integer> backers, Set<Integer> offers, Map<Integer, Integer> parleys) {
	/** More land than this no ruler gives to one person. */
	public static final int MOST_FIEFS = 3;

	/** How much of what they earn people must hand over. */
	public enum Rate {
		NONE("no", 0, 6), LOW("low", 0.5, 3), USUAL("usual", 1, 0), HIGH("high", 1.5, -6), CRUSHING("crushing", 2.25, -14);

		private final String word;
		private final double share;
		private final int loyalty;

		Rate(String word, double share, int loyalty) {
			this.word = word;
			this.share = share;
			this.loyalty = loyalty;
		}

		/** To go before "taxes". */
		public String word() { return word; }
		public double share() { return share; }
		/** What each season of it does to {@link Holding#loyalty}. */
		public int loyalty() { return loyalty; }
	}

	/**
	 * A town, or a people, and whoever is above it.
	 *
	 * @param loyalty  from 0 to 100. Below {@link #UNREST} there is trouble.
	 * @param restless true if people have been warned about already
	 * @param feasted  the season of the last feast, or -1
	 */
	public record Holding(Rate rate, int loyalty, boolean restless, int feasted) {
		public static final int START = 55, UNREST = 30, REVOLT = 20;

		static final Holding NEW = new Holding(Rate.USUAL, START, false, -1);

		Holding with(Rate rate) { return new Holding(rate, loyalty, restless, feasted); }
		Holding with(int loyalty, boolean restless) { return new Holding(rate, Math.clamp(loyalty, 0, 100), restless, feasted); }
		Holding changed(int by) { return with(loyalty + by, restless); }
		Holding feasted(int season) { return new Holding(rate, loyalty, restless, season); }

		public String mood() {
			return loyalty >= 75 ? "devoted" : loyalty >= 50 ? "content" : loyalty >= UNREST ? "grumbling" : loyalty >= REVOLT ? "restless" : "close to revolt";
		}
	}

	public Reign {
		fiefs = Collections.unmodifiableSortedMap(new TreeMap<>(fiefs));
		backers = Set.copyOf(backers);
		offers = Set.copyOf(offers);
		parleys = Map.copyOf(parleys);
	}

	static Reign sworn(String hero, boolean feminine, int civ, int season) {
		return new Reign(hero, feminine, civ, false, false, -1, season, Holding.NEW, new TreeMap<>(), Set.of(), Set.of(), Map.of());
	}

	Reign withRealm(Holding realm) { return new Reign(hero, feminine, civ, crowned, heir, before, since, realm, fiefs, backers, offers, parleys); }

	/** @param holding null if they do not hold it any more */
	Reign withFief(int site, Holding holding) {
		SortedMap<Integer, Holding> now = new TreeMap<>(fiefs);
		if (holding == null) now.remove(site);
		else now.put(site, holding);
		return new Reign(hero, feminine, civ, crowned, heir, before, since, realm, now, backers, offers, parleys);
	}

	Reign withForm(boolean feminine) { return new Reign(hero, feminine, civ, crowned, heir, before, since, realm, fiefs, backers, offers, parleys); }
	/** The same land as in {@code other}. */
	Reign withFiefs(Reign other) { return new Reign(hero, feminine, civ, crowned, heir, before, since, realm, other.fiefs, backers, offers, parleys); }
	Reign asHeir() { return new Reign(hero, feminine, civ, crowned, true, before, since, realm, fiefs, backers, offers, parleys); }

	Reign backedBy(int site) {
		Set<Integer> now = new TreeSet<>(backers);
		now.add(site);
		return new Reign(hero, feminine, civ, crowned, heir, before, since, realm, fiefs, now, offers, parleys);
	}

	Reign crowned(int before, int season) { return new Reign(hero, feminine, civ, true, false, before, season, Holding.NEW, fiefs, Set.of(), Set.of(), Map.of()); }

	Reign offered(int enemy, boolean open) {
		Set<Integer> now = new TreeSet<>(offers);
		if (open) now.add(enemy);
		else now.remove(enemy);
		return new Reign(hero, feminine, civ, crowned, heir, before, since, realm, fiefs, backers, now, parleys);
	}

	Reign asked(int enemy, int season) {
		Map<Integer, Integer> now = new TreeMap<>(parleys);
		now.put(enemy, season);
		return new Reign(hero, feminine, civ, crowned, heir, before, since, realm, fiefs, backers, offers, now);
	}

	/** How they are called, in small letters, such as "countess" or "king". */
	public String title(Entity people) { return title(people, crowned, fiefs.size(), feminine); }

	public static String title(Entity people, boolean crowned, int fiefs, boolean feminine) {
		if (crowned) {
			String title = officeOf(people).map(p -> p.titleFor(feminine ? 0 : 1)).orElse("");
			return title.isBlank() ? "ruler" : title;
		}
		return switch (fiefs) {
			case 0 -> "thane";
			case 1 -> feminine ? "baroness" : "baron";
			case 2 -> feminine ? "countess" : "count";
			default -> feminine ? "duchess" : "duke";
		};
	}

	/** The highest office of a people. */
	static Optional<Entity.Position> officeOf(Entity people) {
		return people == null || people.assignments().isEmpty() ? Optional.empty()
			: people.positions().stream().filter(p -> p.id() == people.assignments().getFirst().positionId()).findFirst();
	}
}
