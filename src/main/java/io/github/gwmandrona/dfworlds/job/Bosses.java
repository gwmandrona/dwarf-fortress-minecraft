package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Smiths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Who hands out the work. They are people of the town, and as many different ones as there are. */
final class Bosses {
	private static final Map<Job, List<String>> TRADES = Map.of(
		Job.MINER, List.of("miner", "mason", "engraver", "stone", "gem", "jewel"),
		Job.FARMER, List.of("farmer", "planter", "grower", "herd", "thresh", "milk", "shear", "brew"),
		Job.HUNTER, List.of("hunter", "ranger", "trapper", "tanner", "animal", "butcher", "bow"),
		Job.COURIER, List.of("trader", "merchant", "broker", "peddler", "clerk", "scholar", "scout"),
		Job.INNKEEPER, List.of("tavern", "innkeeper", "brewer", "cook", "performer", "poet", "bard", "dancer"));

	private Bosses() {
	}

	/** Remembered, so that it stays the same person for as long as they are there. */
	static Optional<HistoricalFigure> of(Town town, Job job) {
		return Optional.ofNullable(all(town).get(job));
	}

	static Map<Job, HistoricalFigure> all(Town town) {
		JobData data = JobData.of(town.level());
		List<HistoricalFigure> people = town.adults();
		Map<Job, HistoricalFigure> bosses = new EnumMap<>(Job.class);
		if (people.isEmpty()) {
			return bosses;
		}
		Set<Integer> busy = new HashSet<>();
		List<Job> open = new ArrayList<>();
		for (Job job : Job.values()) {
			int known = data.boss(town.id(), job);
			HistoricalFigure boss = people.stream().filter(p -> p.id() == known).findFirst().orElse(null);
			if (boss == null) {
				open.add(job);
			} else {
				bosses.put(job, boss);
				busy.add(known);
			}
		}
		// First those whose office it is.
		open.sort(Comparator.comparing(job -> job != Job.SMITH && job != Job.GUARD && job != Job.BOUNTY_HUNTER));
		for (Job job : open) {
			HistoricalFigure boss = choose(town, job, people, busy);
			bosses.put(job, boss);
			busy.add(boss.id());
			data.setBoss(town.id(), job, boss.id());
		}
		return bosses;
	}

	private static HistoricalFigure choose(Town town, Job job, List<HistoricalFigure> people, Set<Integer> busy) {
		Optional<HistoricalFigure> office = switch (job) {
			case SMITH -> Smiths.smithOf(town.level(), town.story(), town.id());
			case GUARD -> town.judge();
			case BOUNTY_HUNTER -> town.rulers().stream().filter(r -> !busy.contains(r.id())).findFirst();
			default -> Optional.empty();
		};
		return office.filter(people::contains).orElseGet(() -> people.stream().min(Comparator.comparing((HistoricalFigure p) -> busy.contains(p.id()))
			.thenComparing(p -> !fits(job, p)).thenComparingInt(p -> Math.floorMod(p.id() * 7919 + job.ordinal() * 104_729, 1_000_003))).orElseThrow());
	}

	private static boolean fits(Job job, HistoricalFigure person) {
		String trade = person.associatedType() == null ? "" : person.associatedType().toLowerCase(Locale.ROOT);
		return TRADES.getOrDefault(job, List.of()).stream().anyMatch(trade::contains);
	}
}
