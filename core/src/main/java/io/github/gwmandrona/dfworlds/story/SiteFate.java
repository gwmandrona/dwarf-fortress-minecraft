package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.List;
import java.util.Locale;

/** What became of a place, worked out from its events. */
public record SiteFate(Kind kind, int year, int culpritId) {
	public enum Kind {
		/** Still lived in. */
		STANDING,
		/** Lived in, but robbed not long ago. Only a state of repair: {@link #lookOf} gives it, and {@link #of} never does. */
		PLUNDERED,
		/** Its people left or died out. */
		ABANDONED,
		/** Destroyed by an army; the culprit is an entity. */
		SACKED,
		/** Destroyed by a single creature; the culprit is a figure. */
		RAVAGED,
		/** A lair, cave or similar place that was never a settlement. */
		WILD;

		public boolean ruined() { return this == ABANDONED || this == SACKED || this == RAVAGED; }
	}

	/** Years that a plundered town needs to repair everything. */
	private static final int REPAIRS = 2;
	/** Lairs, dungeons and palaces older than history. Each belongs to its guardian, but nobody else lives there. */
	private static final String MYSTERIOUS = "mysterious";
	private static final List<String> WILD_TYPES = List.of("lair", "cave", "labyrinth", "shrine", "vault", "tomb");

	private static boolean isWild(Site site) {
		String type = site.type().toLowerCase(Locale.ROOT);
		return WILD_TYPES.contains(type) || isMysterious(site);
	}

	/** One of the places that Dwarf Fortress puts into a world before its history begins. */
	public static boolean isMysterious(Site site) { return site.type().toLowerCase(Locale.ROOT).startsWith(MYSTERIOUS); }

	public static SiteFate of(History history, Site site) {
		if (isWild(site)) return new SiteFate(Kind.WILD, -1, -1);
		SiteFate fate = new SiteFate(Kind.STANDING, -1, -1);
		for (HistoricalEvent event : history.eventsAt(site.id())) {
			fate = switch (event.type()) {
				case "destroyed site" ->
						new SiteFate(Kind.SACKED, event.year(), History.id(event, "attacker_civ_id"));
				case "hf destroyed site" ->
						new SiteFate(Kind.RAVAGED, event.year(), History.id(event, "attacker_hfid"));
				// A sack is often followed by a "site died" event. The sack is the better story, so keep it.
				case "site died", "site abandoned" -> fate.kind().ruined() ? fate
						: new SiteFate(Kind.ABANDONED, event.year(), -1);
				case "created site", "reclaim site", "site taken over", "new site leader" ->
						new SiteFate(Kind.STANDING, event.year(), -1);
				default -> fate;
			};
		}
		// Not every ending is recorded as an event, but a settlement that nobody holds is empty all the same.
		if (fate.kind() == Kind.STANDING && history.ownersKnown() && site.ownerId() < 0) {
			return new SiteFate(Kind.ABANDONED, -1, -1);
		}
		return fate;
	}

	/** The state of repair its buildings are in, which for a town that is lived in depends on what it went through lately. */
	public static Kind lookOf(History history, Site site) {
		Kind kind = of(history, site).kind();
		boolean robbed = kind == Kind.STANDING && history.eventsAt(site.id()).stream().anyMatch(e -> history.world().currentYear() - e.year() < REPAIRS
			&& (e.isType("plundered site") || e.isType("site taken over")));
		return robbed ? Kind.PLUNDERED : kind;
	}

	/** The civilization that took this town by force from another people and still holds it, or -1. */
	public static int conquerorOf(History history, Site site) {
		int holder = Goods.civilizationOf(history, site);
		boolean taken = site.civId() >= 0 && holder != site.civId() && of(history, site).kind() == Kind.STANDING && history.eventsAt(site.id()).stream()
			.anyMatch(e -> e.isType("site taken over") && History.id(e, "attacker_civ_id") == holder);
		return taken ? holder : -1;
	}

	/** One line for a signpost or the moment a player first arrives. */
	public String describe(History history) {
		return switch (kind) {
			case STANDING, PLUNDERED -> "Its people still live here.";
			case WILD -> "No one ever called this place home by choice.";
			case ABANDONED -> year < 0 ? "Abandoned, no one remembers when." : "Abandoned in the year " + year + ".";
			case SACKED -> "Destroyed by " + history.entityName(culpritId) + " in the year " + year + ".";
			case RAVAGED -> "Laid waste by " + history.figureName(culpritId) + " in the year " + year + ".";
		};
	}
}
