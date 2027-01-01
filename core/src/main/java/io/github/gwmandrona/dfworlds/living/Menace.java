package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import java.util.*;

/** Keeps how it stands with the {@link Doom} of this world. Only events change it. */
final class Menace {
	private final Set<Integer> past = new HashSet<>();
	private Doom doom;
	/** The season in which the last one ended. */
	private int over;

	/** The threat there is, or the last one there was. Null if there never was any. */
	Doom doom() { return doom; }
	int over() { return over; }
	/** True for whoever is a threat now, and can be found nowhere but at their seat. */
	boolean is(int figure) { return doom != null && !doom.isOver() && doom.figure() == figure; }
	/** True for whoever was one before. Nobody gets a second chance. */
	boolean wasEver(int figure) { return past.contains(figure); }

	void apply(HistoricalEvent event, int seasons) {
		Fields f = event.fields();
		if (event.type().equals(DOOM)) {
			past.add(f.getInt("hfid"));
			doom = new Doom(event.id(), Origin.valueOf(f.get("origin")), f.getInt("hfid"), f.getInt("home"), f.get("title"), f.getInt(CAUSE), f.getInt("memory"), new Doom.Spot(f.getInt("x"), f.getInt("z")), 0, 1,
				List.of(), Set.of(), Set.of(), seasons, -1, "", Doom.Fate.GROWING);
			return;
		}
		if (doom == null || doom.isOver()) return;
		switch (event.type()) {
			case DOOM_POWER -> with(Double.parseDouble(f.get("power")), doom.stage(), doom.since());
			case DOOM_STAGE -> with(Math.max(doom.power(), Doom.beginsAt(f.getInt("stage"))), f.getInt("stage"), seasons);
			case DOOM_HOLD -> {
				List<Doom.Hold> holds = new ArrayList<>(doom.holds());
				holds.add(new Doom.Hold(event.id(), new Doom.Spot(f.getInt("x"), f.getInt("z")), true));
				with(holds, doom.allies(), doom.ready());
			}
			case DOOM_RAZED -> with(doom.holds().stream().map(h -> h.id() == f.getInt("hold") ? new Doom.Hold(h.id(), h.at(), false) : h).toList(), doom.allies(), doom.ready());
			case DOOM_PACT -> with(doom.holds(), and(doom.allies(), f.getInt("civ_id")), doom.ready());
			case DOOM_READY -> with(doom.holds(), doom.allies(), and(doom.ready(), f.getInt("site_id")));
			case DOOM_MARCH -> march(seasons, f.get(PLAYER));
			case DOOM_BEATEN -> march(-1, "");
			case DOOM_WON -> end(Doom.Fate.TRIUMPHANT);
			case DOOM_OVER -> {
				end(Doom.Fate.valueOf(f.get("how")));
				over = seasons;
			}
			default -> { }
		}
	}

	private static Set<Integer> and(Set<Integer> some, int more) {
		Set<Integer> all = new TreeSet<>(some);
		all.add(more);
		return all;
	}

	private void with(double power, int stage, int since) {
		doom = new Doom(doom.id(), doom.origin(), doom.figure(), doom.home(), doom.title(), doom.cause(), doom.memory(), doom.seat(), power, stage, doom.holds(), doom.allies(), doom.ready(), since, doom.march(), doom.caller(), doom.fate());
	}

	private void with(List<Doom.Hold> holds, Set<Integer> allies, Set<Integer> ready) {
		doom = new Doom(doom.id(), doom.origin(), doom.figure(), doom.home(), doom.title(), doom.cause(), doom.memory(), doom.seat(), doom.power(), doom.stage(), holds, allies, ready, doom.since(), doom.march(), doom.caller(), doom.fate());
	}

	private void march(int season, String caller) {
		doom = new Doom(doom.id(), doom.origin(), doom.figure(), doom.home(), doom.title(), doom.cause(), doom.memory(), doom.seat(), doom.power(), doom.stage(), doom.holds(), doom.allies(), doom.ready(), doom.since(), season, caller, doom.fate());
	}

	private void end(Doom.Fate fate) {
		doom = new Doom(doom.id(), doom.origin(), doom.figure(), doom.home(), doom.title(), doom.cause(), doom.memory(), doom.seat(), doom.power(), doom.stage(), fate.isOver() ? doom.holds().stream().map(h -> new Doom.Hold(h.id(), h.at(), false)).toList() : doom.holds(),
			doom.allies(), doom.ready(), doom.since(), -1, doom.caller(), fate);
	}
}
