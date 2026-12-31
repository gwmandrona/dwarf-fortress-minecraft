package io.github.gwmandrona.dfworlds.season;

import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Which town celebrates what, and when. Every town has one festival in each season. If its people have holidays in the
 * export, those come first, in the season they were always held in. The rest follow the seasons.
 */
public final class Calendar {
	/** Length of a season as the export counts it. */
	private static final int SEASON_SECONDS = 100_800;
	/** A festival takes up to this share of a season, and not less or more than this many ticks. */
	private static final int SHARE = 3, SHORTEST = 6_000, LONGEST = 24_000;

	/** Holidays of each civilization by season. */
	private final Map<Integer, Map<Season, List<Occasion>>> holidays = new HashMap<>();

	/** What they are held for. */
	private final Map<Long, Integer> origins = new HashMap<>();

	public Calendar(DfWorld export) {
		Map<Long, Season> dates = new HashMap<>();
		for (HistoricalEvent event : export.events()) {
			int occasion = event.fields().getInt("occasion_id"), civ = event.fields().getInt("civ_id");
			if (occasion >= 0 && civ >= 0 && event.seconds72() >= 0) dates.put(key(civ, occasion), Season.of(event.seconds72() / SEASON_SECONDS));
		}
		for (Entity entity : export.entities()) {
			for (String text : entity.fields().all(Occasion.ORIGIN)) {
				String[] parts = text.split("\\|");
				HistoricalEvent event = export.event(Integer.parseInt(parts[1]));
				if (event == null) continue;
				long key = key(entity.id(), Integer.parseInt(parts[0]));
				origins.put(key, event.id());
				dates.put(key, Season.of(event.seconds72() / SEASON_SECONDS));
			}
			for (String text : entity.fields().all(Occasion.FIELD)) {
				Occasion.parse(text).ifPresent(o -> {
					Season season = dates.getOrDefault(key(entity.id(), o.id()), Season.of(o.id()));
					holidays.computeIfAbsent(entity.id(), k -> new HashMap<>()).computeIfAbsent(season, k -> new ArrayList<>()).add(o);
				});
			}
		}
	}

	private static long key(int civ, int occasion) { return (long) civ << 32 | occasion; }

	/** True if the export names at least one holiday. */
	public boolean hasNames() { return !holidays.isEmpty(); }

	/** @param civ who holds the town @param race of its people, such as "ELF" */
	public Festival festival(int site, int civ, String race, int year, Season season) {
		List<Occasion> known = holidays.getOrDefault(civ, Map.of()).getOrDefault(season, List.of());
		if (known.isEmpty()) return new Festival(site, seasonal(race, season), year, season, usual(season), false, -1);
		Occasion occasion = known.get(Math.floorMod(mix(site, year, 1), known.size()));
		List<Act> acts = new ArrayList<>(occasion.acts());
		if (!acts.contains(Act.DANCE)) acts.add(Act.DANCE);
		// Visitors should have something to win.
		if (!acts.contains(Act.RACE) && !acts.contains(Act.THROWING)) acts.add(mix(site, occasion.id(), 2) % 2 == 0 ? Act.RACE : Act.THROWING);
		return new Festival(site, occasion.name(), year, season, List.copyOf(acts), true, origins.getOrDefault(key(civ, occasion.id()), -1));
	}

	private static String seasonal(String race, Season season) {
		return switch (race.toUpperCase(java.util.Locale.ROOT)) {
			case "ELF" -> switch (season) {
				case SPRING -> "The First Blossom";
				case SUMMER -> "The Long Song";
				case AUTUMN -> "The Falling of the Leaves";
				case WINTER -> "The Quiet of the Trees";
			};
			case "DWARF" -> switch (season) {
				case SPRING -> "The Opening of the Gates";
				case SUMMER -> "The Feast of Hammers";
				case AUTUMN -> "The Filling of the Barrels";
				case WINTER -> "The Feast of the Long Dark";
			};
			default -> switch (season) {
				case SPRING -> "The Planting Feast";
				case SUMMER -> "The Midsummer Fair";
				case AUTUMN -> "The Harvest Feast";
				case WINTER -> "The Midwinter Feast";
			};
		};
	}

	private static List<Act> usual(Season season) {
		return switch (season) {
			case SPRING -> List.of(Act.PROCESSION, Act.DANCE, Act.RACE);
			case SUMMER -> List.of(Act.MUSIC, Act.DANCE, Act.RACE, Act.THROWING);
			case AUTUMN -> List.of(Act.DANCE, Act.MUSIC, Act.THROWING);
			case WINTER -> List.of(Act.CEREMONY, Act.STORIES, Act.DANCE, Act.THROWING);
		};
	}

	/** How long a festival takes, for seasons of this many ticks. */
	public static int length(int seasonTicks) { return Math.min(Math.clamp(seasonTicks / SHARE, SHORTEST, LONGEST), seasonTicks); }

	/** Ticks from the start of the season to the start of the festival. Towns do not all celebrate at once. */
	public static int start(int site, int year, Season season, int seasonTicks) {
		return Math.floorMod(mix(site, year * 4 + season.ordinal(), 3), Math.max(1, seasonTicks - length(seasonTicks)));
	}

	public static boolean isOn(int site, int year, Season season, int ticks, int seasonTicks) {
		int since = ticks - start(site, year, season, seasonTicks);
		return seasonTicks > 0 && since >= 0 && since < length(seasonTicks);
	}

	/** Spreads neighbors apart. */
	private static int mix(int a, int b, int c) {
		int h = a * 0x9E3779B1 ^ b * 0x85EBCA77 ^ c * 0xC2B2AE3D;
		h = (h ^ h >>> 15) * 0x2C1B3C6D;
		h = (h ^ h >>> 12) * 0x297A2D39;
		return (h ^ h >>> 15) & Integer.MAX_VALUE;
	}
}
