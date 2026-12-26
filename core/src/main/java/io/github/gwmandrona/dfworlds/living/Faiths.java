package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.faith.Creed;
import io.github.gwmandrona.dfworlds.faith.Following;
import io.github.gwmandrona.dfworlds.story.History;
import java.util.*;

/**
 * The faiths of the world as they are now.
 *
 * @param creeds    all that anybody follows, by id
 * @param towns     what people believe, by site. Cults are in there too, so players should see it only through {@link #known}.
 * @param prophets  those who go from town to town and preach
 * @param cults     those that nobody has found out
 * @param states    the faith of each ruler, by people
 * @param followers the faith of each player who has taken one, by the name they go by
 * @param spared    towns where a player spoke up for those who believe something else
 * @param cultNames what cults call themselves
 */
public record Faiths(Map<Integer, Creed> creeds, Map<Integer, Following> towns, List<Prophet> prophets, List<Cult> cults, Map<Integer, Integer> states,
		List<HolyWar> wars, Map<String, Integer> followers, Set<Integer> spared, Map<Integer, String> cultNames) {
	public static final Faiths NONE = new Faiths(Map.of(), Map.of(), List.of(), List.of(), Map.of(), List.of(), Map.of(), Set.of(), Map.of());

	/** What a holy war is about. */
	public enum Reason { MARTYR, DRIVEN_OUT, HOLY_TOWN, ZEAL, ALLY }

	/** @param site where they preach now, and {@code since} is the season they came. {@code begun} is when they first heard the god. */
	public record Prophet(int figure, int creed, int site, int since, int begun) {
	}

	/** @param patron the beast or demon that they feed */
	public record Cult(int site, int creed, int leader, int patron, int since) {
	}

	/** @param creed the faith of those who began it */
	public record HolyWar(int aggressor, int defender, int creed) {
		public boolean isBetween(int a, int b) { return aggressor == a && defender == b || aggressor == b && defender == a; }
	}

	/** What the people of a town say they believe. */
	public Following known(int site) { return towns.getOrDefault(site, Following.NONE).without(cults.stream().map(Cult::creed).toList()); }

	public Optional<Prophet> prophet(int figure) { return prophets.stream().filter(p -> p.figure() == figure).findFirst(); }
	public Optional<Prophet> prophetIn(int site) { return prophets.stream().filter(p -> p.site() == site).findFirst(); }
	public Optional<Cult> cultIn(int site) { return cults.stream().filter(c -> c.site() == site).findFirst(); }
	/** Empty if they follow none. */
	public Optional<Creed> of(String hero) { return Optional.ofNullable(followers.get(hero)).map(creeds::get); }
	public Optional<HolyWar> warBetween(int a, int b) { return wars.stream().filter(w -> w.isBetween(a, b)).findFirst(); }

	/** For the middle of a sentence. Knows cults too. */
	public String name(History history, int creed) { return cultNames.containsKey(creed) ? cultNames.get(creed) : Creed.name(history, creed); }

	/** Towns whose temple belongs to a faith. */
	public List<Integer> held(int creed) { return towns.entrySet().stream().filter(t -> t.getValue().temple() == creed).map(Map.Entry::getKey).sorted().toList(); }
}
