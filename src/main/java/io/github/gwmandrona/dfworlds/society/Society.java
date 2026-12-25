package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the people of the world need, feel and think of each other and of the players. People go by the id of their
 * historical figure. Use it only from the server's own thread.
 */
public final class Society {
	/** Larger towns have only so many people about, see Inhabitants. */
	private static final int NEIGHBOURS = 24;

	/** Worked out once for each state of history. */
	private record Known(StoryLevel story, Fortunes fortunes, Map<Integer, List<Tie>> ties, Map<String, Set<Integer>> slain) {}

	private static final Map<ServerLevel, Known> KNOWN = new WeakHashMap<>();

	private Society() {
	}

	private static Known known(ServerLevel level) {
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (story == null) {
			return null;
		}
		Known known = KNOWN.get(level);
		if (known == null || known.story() != story) {
			known = new Known(story, new Fortunes(story.history()), new HashMap<>(), new HashMap<>());
			KNOWN.put(level, known);
		}
		return known;
	}

	/** Where someone lives, or -1. */
	private static int homeOf(StoryLevel story, HistoricalFigure person) {
		return story.history().homeOf(person).map(Site::id).orElse(-1);
	}

	/** Those who live in the same town, the person included. */
	static List<HistoricalFigure> neighboursOf(StoryLevel story, HistoricalFigure person) {
		return story.residents().of(homeOf(story, person)).stream().limit(NEIGHBOURS).toList();
	}

	/** Family first, then friends, then grudges, the dead included. Empty for someone who is not in history. */
	public static List<Tie> tiesOf(ServerLevel level, int figure) {
		Known known = known(level);
		HistoricalFigure person = known == null ? null : known.story().world().figure(figure);
		if (person == null) {
			return List.of();
		}
		List<Tie> ties = known.ties().computeIfAbsent(figure, id -> Ties.of(known.story().history(), person, neighboursOf(known.story(), person)));
		List<Tie> now = new ArrayList<>();
		for (Tie tie : ties) {
			// Grudges can be mended, and friends can fall out.
			int bond = bond(level, figure, tie);
			if (tie.kind().isFamily() || tie.kind() == Tie.Kind.FRIEND == bond > 0) now.add(tie);
			else now.add(new Tie(bond > 0 ? Tie.Kind.FRIEND : Tie.Kind.GRUDGE, tie.other(), bond > 0 ? "friend" : "rival", false));
		}
		for (HistoricalFigure other : neighboursOf(known.story(), person)) {
			if (other.id() == figure || ties.stream().anyMatch(t -> t.other() == other.id())) continue;
			int bond = SocietyData.of(level).change(figure, other.id());
			if (bond >= Tie.Kind.FRIEND.bond()) now.add(new Tie(Tie.Kind.FRIEND, other.id(), "friend", false));
			else if (bond <= Tie.Kind.GRUDGE.bond()) now.add(new Tie(Tie.Kind.GRUDGE, other.id(), "rival", false));
		}
		now.sort(Comparator.comparing(Tie::kind));
		return Collections.unmodifiableList(now);
	}

	private static int bond(ServerLevel level, int figure, Tie tie) {
		return Math.clamp(tie.bond() + SocietyData.of(level).change(figure, tie.other()), -100, 100);
	}

	/** What two people think of each other, from -100 to 100. The same both ways. */
	public static int bond(ServerLevel level, int a, int b) {
		Known known = known(level);
		HistoricalFigure person = known == null ? null : known.story().world().figure(a);
		if (person == null) {
			return 0;
		}
		return known.ties().computeIfAbsent(a, id -> Ties.of(known.story().history(), person, neighboursOf(known.story(), person))).stream()
			.filter(t -> t.other() == b).findFirst().map(t -> bond(level, a, t)).orElse(SocietyData.of(level).change(a, b));
	}

	public static void changeBond(ServerLevel level, int a, int b, int delta) {
		int before = bond(level, a, b);
		int after = Math.clamp(before + delta, -100, 100);
		SocietyData data = SocietyData.of(level);
		data.setChange(a, b, data.change(a, b) + after - before);
	}

	/**
	 * Makes someone feel something for a while.
	 *
	 * @param key      a new feeling replaces an old one with the same key
	 * @param words    what they say about it, as one or more whole sentences
	 * @param strength from -50 for grief to 50 for joy
	 * @param days     Minecraft days until it fades
	 */
	public static void feel(ServerLevel level, int figure, String key, String words, int strength, int days) {
		SocietyData data = SocietyData.of(level);
		List<Thought> thoughts = data.life(figure, level.getGameTime()).thoughts;
		thoughts.removeIf(t -> t.key().equals(key));
		thoughts.add(new Thought(key, words, strength, level.getGameTime() + (long) days * Need.TICKS_PER_DAY));
		data.setDirty();
	}

	/** What is on someone's mind, strongest first. */
	public static List<Thought> thoughtsOf(ServerLevel level, int figure) {
		List<Thought> thoughts = new ArrayList<>(SocietyData.of(level).life(figure, level.getGameTime()).thoughts);
		Known known = known(level);
		HistoricalFigure person = known == null ? null : known.story().world().figure(figure);
		if (person != null) {
			known.fortunes().of(person, tiesOf(level, figure), homeOf(known.story(), person)).stream()
				.filter(t -> thoughts.stream().noneMatch(own -> own.key().equals(t.key()))).toList().forEach(thoughts::add);
		}
		thoughts.sort(Comparator.comparingInt((Thought t) -> -Math.abs(t.strength())));
		return thoughts;
	}

	public static Mood moodOf(ServerLevel level, int figure) {
		return Mood.of(thoughtsOf(level, figure), (int) needsOf(level, figure).stream().filter(n -> needOf(level, figure, n) >= Need.PRESSING).count());
	}

	/** What this person can miss. Not everybody drinks, prays or has a trade. */
	public static List<Need> needsOf(ServerLevel level, int figure) {
		Known known = known(level);
		HistoricalFigure person = known == null ? null : known.story().world().figure(figure);
		return person == null ? List.of() : Stream.of(Need.values()).filter(need -> Needs.has(known.story().history(), person, need,
			tiesOf(level, figure).stream().filter(t -> t.kind().isFamily()).map(t -> known.story().world().figure(t.other())).filter(Objects::nonNull)
				.anyMatch(f -> f.isAlive() && homeOf(known.story(), f) == homeOf(known.story(), person)))).toList();
	}

	/** How badly someone wants something, from 0 to 100. */
	public static int needOf(ServerLevel level, int figure, Need need) {
		long now = level.getGameTime();
		return need.after(now - SocietyData.of(level).life(figure, now).met.getOrDefault(need, now));
	}

	/** They just had it. */
	public static void satisfy(ServerLevel level, int figure, Need need) {
		SocietyData data = SocietyData.of(level);
		data.life(figure, level.getGameTime()).met.put(need, level.getGameTime());
		data.setDirty();
	}

	/** What someone thinks of a player, from -100 to 100. 0 for strangers. */
	public static int friendship(ServerPlayer player, int figure) {
		return regardOf(player, figure).score();
	}

	public static Regard regardOf(ServerPlayer player, int figure) {
		Map<Integer, Regard> own = SocietyData.of(player.level()).regards(player.getUUID());
		Regard regard = own.get(figure);
		if (regard != null) {
			return regard;
		}
		Known known = known(player.level());
		HistoricalFigure person = known == null ? null : known.story().world().figure(figure);
		return person == null || person.deity() || Beasts.isBeast(person) ? Regard.NEW
			: Lineage.upbringing(known.story().world(), person, slainBy(player), id -> own.getOrDefault(id, Regard.NEW).score());
	}

	/** Figures whom history says this player killed, under the name they go by now. */
	private static Set<Integer> slainBy(ServerPlayer player) {
		Known known = known(player.level());
		return known == null ? Set.of() : known.slain().computeIfAbsent(Legends.nameOf(player), name -> known.story().world().events().stream()
			.filter(e -> e.isType("hf died") && name.equals(e.fields().get(Events.PLAYER)) && !"drained".equals(e.fields().get("cause")))
			.map(e -> known.story().world().figure(e.fields().getInt("hfid"))).filter(Objects::nonNull)
			// Nobody blames whoever had to do it.
			.filter(f -> !Curses.isVampire(f) && !Curses.isWerebeast(f)).map(HistoricalFigure::id).collect(Collectors.toSet()));
	}

	/** What someone says to a player who killed one of their family. Empty if they have nothing of the kind to say. */
	public static Optional<String> accusation(ServerPlayer player, HistoricalFigure person) {
		Known known = known(player.level());
		return known == null ? Optional.empty() : Lineage.accusation(known.story().history(), person, regardOf(player, person.id()), slainBy(player));
	}

	/**
	 * Changes what someone thinks of a player, who then knows them.
	 *
	 * @param memory why, as a sentence to the player such as "You kept your promise.", or an empty string for small things
	 */
	public static void befriend(ServerPlayer player, int figure, int delta, String memory) {
		setRegard(player, figure, regardOf(player, figure).change(delta, memory));
	}

	public static void setRegard(ServerPlayer player, int figure, Regard regard) {
		SocietyData.of(player.level()).setRegard(player.getUUID(), figure, regard);
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerLevel land, ServerPlayer player) {
		SocietyData.of(land).forget(player.getUUID());
	}

	/** Everyone a player has dealt with, by figure, in the order they met. */
	public static Map<Integer, Regard> acquaintances(ServerPlayer player) {
		return Collections.unmodifiableMap(SocietyData.of(player.level()).regards(player.getUUID()));
	}

	public static long day(ServerLevel level) {
		return level.getGameTime() / Need.TICKS_PER_DAY;
	}
}
