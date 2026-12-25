package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.living.Reign.Holding;
import io.github.gwmandrona.dfworlds.living.Reign.Rate;
import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;
import java.util.function.UnaryOperator;

/** Which players hold land and thrones, as events tell it. A part of {@link Present}. */
final class Crowns {
	/** Seasons in which goblins remember who slew their ruler. */
	private static final int CLAIM = 4;

	/** Whoever slew the ruler of goblins may sit down in their place. */
	private record Claim(String hero, int until) {
	}

	private final Present present;
	private final Map<String, Reign> reigns = new TreeMap<>();
	private final Map<Integer, Claim> claims = new TreeMap<>();

	Crowns(Present present) { this.present = present; }

	Collection<Reign> all() { return Collections.unmodifiableCollection(reigns.values()); }
	Reign of(String hero) { return reigns.get(hero); }
	/** The player who rules a people, or null. */
	Reign over(int civ) { return reigns.values().stream().filter(r -> r.crowned() && r.civ() == civ).findFirst().orElse(null); }
	Optional<Reign> lordOf(int site) { return reigns.values().stream().filter(r -> r.fiefs().containsKey(site)).findFirst(); }

	/** Peoples whose throne a player may take because of whom they slew. */
	Map<Integer, String> claims() {
		Map<Integer, String> open = new TreeMap<>();
		claims.forEach((civ, claim) -> { if (present.seasons() < claim.until()) open.put(civ, claim.hero()); });
		return open;
	}

	/** Before {@link Present} changes anything, because afterwards nobody holds the office. */
	void before(HistoricalEvent event) {
		if (!event.type().equals(DIED) || !event.fields().has(PLAYER)) return;
		int victim = event.fields().getInt("hfid");
		for (Entity people : present.entities()) {
			if (people.type().equals("civilization") && people.race().equalsIgnoreCase("GOBLIN") && !people.assignments().isEmpty()
				&& people.assignments().getFirst().figureId() == victim && victim >= 0) claims.put(people.id(), new Claim(event.fields().get(PLAYER), present.seasons() + CLAIM));
		}
	}

	void apply(HistoricalEvent event) {
		Fields f = event.fields();
		String hero = f.has(PLAYER) ? f.get(PLAYER) : "";
		int site = f.getInt("site_id"), civ = f.getInt("civ_id");
		switch (event.type()) {
			case SWORN -> reigns.put(hero, Reign.sworn(hero, isFeminine(f), civ, present.seasons()));
			case LAND_GRANTED -> change(hero, r -> r.withForm(isFeminine(f)).withFief(site, Holding.NEW));
			case LAND_LOST -> change(hero, r -> r.withFief(site, null));
			case HEIR_NAMED -> change(hero, Reign::asHeir);
			case BACKED -> change(hero, r -> r.backedBy(site));
			case SERVICE_OVER -> reigns.remove(hero);
			case CROWNED -> {
				int before = present.crown(civ, hero);
				claims.remove(civ);
				Reign now = reigns.containsKey(hero) && reigns.get(hero).civ() == civ ? reigns.get(hero) : Reign.sworn(hero, isFeminine(f), civ, present.seasons());
				reigns.put(hero, now.withForm(isFeminine(f)).crowned(before, present.seasons()));
				// Whoever ruled over them, or had hopes, has to look elsewhere now.
				reigns.replaceAll((name, r) -> r.civ() == civ && !name.equals(hero) && r.heir() ? Reign.sworn(name, r.feminine(), civ, r.since()).withFiefs(r) : r);
			}
			case DETHRONED -> {
				Reign was = reigns.remove(hero);
				if (was != null) present.uncrown(was.civ(), was.before());
			}
			case TAXES_SET -> change(hero, r -> on(r, site, h -> h.with(Rate.valueOf(f.get("rate")))));
			case LOYALTY -> change(hero, r -> on(r, site, h -> h.with(f.getInt("loyalty"), f.get("restless").equals("true"))));
			case FEAST -> change(hero, r -> on(r, r.fiefs().containsKey(site) ? site : -1, h -> h.changed(Lords.FEAST_JOY).feasted(present.seasons())));
			// What a lord gives a town, it remembers.
			case GREW, WALLED, RELIEVED -> {
				if (!hero.isEmpty()) change(hero, r -> on(r, r.fiefs().containsKey(site) ? site : -1, h -> h.changed(Lords.GIFT_JOY)));
			}
			case PEACE_OFFERED -> change(hero, r -> r.offered(f.getInt("source"), true));
			case PEACE_REFUSED -> change(hero, r -> r.asked(f.getInt("source"), present.seasons()));
			case WAR -> {
				if (!hero.isEmpty()) change(hero, r -> r.withRealm(r.realm().changed(-Lords.WAR_GRIEF)));
			}
			case MARCHED -> {
				if (!hero.isEmpty()) change(hero, r -> r.withRealm(r.realm().changed(-Lords.MARCH_GRIEF)).offered(f.getInt("defender_civ_id"), false));
			}
			case PEACE -> {
				int source = f.getInt("source"), destination = f.getInt("destination");
				reigns.replaceAll((name, r) -> r.crowned() && (r.civ() == source || r.civ() == destination)
					? r.offered(r.civ() == source ? destination : source, false).withRealm(r.realm().changed(Lords.PEACE_JOY)) : r);
			}
			case SEIZED -> {
				fallen(site);
				glory(f.getInt("attacker_civ_id"), 8);
				glory(f.getInt("defender_civ_id"), -10);
			}
			case BATTLE -> {
				boolean won = f.get("won").equals("true");
				glory(f.getInt("attacker_civ_id"), won ? 4 : -4);
				glory(f.getInt("defender_civ_id"), won ? -4 : 4);
			}
			case DESTROYED, BEAST_DESTROYED, ABANDONED -> fallen(site);
			default -> { }
		}
	}

	private static boolean isFeminine(Fields f) { return Order.FEMININE.equals(f.get("form")); }

	private void change(String hero, UnaryOperator<Reign> how) { reigns.computeIfPresent(hero, (name, reign) -> how.apply(reign)); }

	/** @param site a town that they hold, or -1 for the realm */
	private static Reign on(Reign reign, int site, UnaryOperator<Holding> how) {
		if (site < 0) return reign.withRealm(how.apply(reign.realm()));
		return reign.fiefs().containsKey(site) ? reign.withFief(site, how.apply(reign.fiefs().get(site))) : reign;
	}

	private void glory(int civ, int loyalty) { reigns.replaceAll((name, r) -> r.crowned() && r.civ() == civ ? r.withRealm(r.realm().changed(loyalty)) : r); }

	/** Nobody holds a town that is gone, or that another people took. */
	private void fallen(int site) { reigns.replaceAll((name, r) -> r.fiefs().containsKey(site) ? r.withFief(site, null) : r); }
}
