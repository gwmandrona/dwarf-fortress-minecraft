package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.guild.*;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.market.Shortage;
import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/**
 * How guilds grow, quarrel and choose who leads them. Each has a council that talks about a few things every season. Most of the time nothing
 * comes of it, but when a player has spoken, it decides.
 */
final class Guildsmen {
	/** What one guild does to another, as the end of a sentence that begins with its name. "%s" is the other. */
	static final List<String> DEEDS = List.of("carried off the ledgers of %s", "bought up everything that %s needed", "talked a master of %s into changing sides", "had the cellar of %s flooded one night",
		"spread it about that %s cheats its customers");
	private static final double ACTS = 0.06, STRIKES = 0.12, TIRES = 0.06;
	/** World tiles that a guild looks for new towns and for people in need. */
	private static final int NEAR = 14;
	private static final int MOST_HOUSES = 8, MOST_IN_TOWN = 2, COUNCIL = 5;
	/** After so many blows, a guild loses a house. */
	private static final int ENOUGH = 3;

	private final Chronicler writer;
	private final Present present;
	private final Chapters chapters;
	private boolean on = true;

	Guildsmen(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
		chapters = present.guilds();
	}

	void set(boolean on) { this.on = on; }

	/** @param stage settlements near players, where more happens than elsewhere */
	void season(Random dice, Set<Integer> stage) {
		if (!on) return;
		for (Chapters.Chapter chapter : List.copyOf(chapters.all())) {
			if (!chapter.stands()) continue;
			ruins(chapter);
			if (!chapter.stands()) continue;
			masters(chapter, dice);
			boolean near = chapter.houses.stream().anyMatch(stage::contains);
			if (!chapter.votes.isEmpty() || dice.nextDouble() < ACTS * (near ? 2 : 1)) decide(chapter, dice);
			feud(chapter, dice);
		}
	}

	private Object[] about(Chapters.Chapter chapter, Object... more) {
		Guild guild = chapter.guild;
		return Chronicler.and(new Object[] {GUILD, guild.id(), "name", guild.name(), "craft", guild.craft().name()}, more);
	}

	private Object[] against(Chapters.Chapter chapter, Chapters.Chapter rival, Object... more) {
		return Chronicler.and(about(chapter, "rival", rival.guild.id(), "rival_name", rival.guild.name()), more);
	}

	private boolean isInhabited(int site) { return present.people(site) > 0; }

	/** Nobody holds a house in a ruin. */
	private void ruins(Chapters.Chapter chapter) {
		for (int site : List.copyOf(chapter.houses)) {
			if (!isInhabited(site)) writer.happen(GUILD_LEFT, about(chapter, "site_id", site, "rival_name", ""));
		}
		if (!chapter.stands()) writer.happen(GUILD_OVER, about(chapter, "rival", chapter.guild.rival()));
	}

	private void masters(Chapters.Chapter chapter, Random dice) {
		if (!chapter.hero.isEmpty()) return;
		HistoricalFigure now = present.figure(chapter.master);
		if (now != null && now.isAlive() && present.homeOf(now.id()) >= 0 && !present.mad().containsKey(now.id())) return;
		// The first time, the others are still mourning.
		if (dice.nextDouble() < 0.3) return;
		for (int seat : chapter.houses) {
			HistoricalFigure next = chapters.able(chapter.guild, seat).stream().filter(f -> !writer.holdsOffice(f) && !writer.isHeldBack(f)).findFirst().orElse(null);
			if (next == null) continue;
			writer.happen(GUILD_MASTER, about(chapter, "hfid", next.id(), "site_id", seat));
			return;
		}
	}

	// --- The council -------------------------------------------------------------------------------------------------

	/** What there is to decide this season. Always the same until something changes. */
	List<Motion> motions(Chapters.Chapter chapter) {
		Random dice = new Random((writer.seed() * 53 + present.seasons() * 1_009L + chapter.guild.id()) * 0x9E3779B97F4A7C15L);
		List<Motion> motions = new ArrayList<>();
		List<Site> homes = chapter.houses.stream().map(present::site).filter(Objects::nonNull).toList();
		if (chapter.houses.size() < MOST_HOUSES) {
			List<Site> open = present.sites().stream().filter(s -> isInhabited(s.id()) && !present.isPlayersOwn(s.id()) && !chapter.houses.contains(s.id()) && Guilds.suits(writer.history(), s, chapter.guild.craft())
				&& chapters.at(s.id(), chapter.guild.craft()) == null && (chapter.guild.craft().isSecret() || crafts(s.id()) < MOST_IN_TOWN) && reach(homes, s) <= NEAR)
				.sorted(Comparator.comparingInt((Site s) -> reach(homes, s)).thenComparingInt(Site::id)).limit(3).toList();
			if (!open.isEmpty()) motions.add(new Motion(Motion.Kind.EXPAND, open.get(dice.nextInt(open.size())).id()));
		}
		Chapters.Chapter rival = chapters.of(chapter.guild.rival());
		if (rival != null && rival.stands()) motions.add(new Motion(chapter.feud ? Motion.Kind.PEACE : Motion.Kind.FEUD, rival.guild.id()));
		present.shortages().values().stream().map(s -> present.site(s.siteId())).filter(s -> s != null && reach(homes, s) <= NEAR)
			.min(Comparator.comparingInt((Site s) -> reach(homes, s)).thenComparingInt(Site::id)).ifPresent(s -> motions.add(new Motion(Motion.Kind.ALMS, s.id())));
		motions.add(new Motion(Motion.Kind.WAGES, -1));
		return motions;
	}

	private long crafts(int site) { return chapters.all().stream().filter(c -> !c.guild.craft().isSecret() && c.houses.contains(site)).count(); }

	private static int reach(List<Site> from, Site to) { return from.stream().mapToInt(s -> Ambitions.distance(s, to)).min().orElse(Integer.MAX_VALUE); }

	private void decide(Chapters.Chapter chapter, Random dice) {
		List<Motion> motions = motions(chapter);
		Map<Motion, Integer> count = new LinkedHashMap<>();
		boolean asked = !chapter.votes.isEmpty();
		// What a player spoke for may not be possible any more.
		motions.forEach(m -> count.put(m, chapter.votes.getOrDefault(m, 0)));
		int all = motions.stream().mapToInt(m -> chapter.guild.temper().likes(m.kind())).sum();
		for (int member = 0; member < COUNCIL; member++) {
			int at = dice.nextInt(all);
			for (Motion motion : motions) {
				at -= chapter.guild.temper().likes(motion.kind());
				if (at >= 0) continue;
				count.merge(motion, 1, Integer::sum);
				break;
			}
		}
		writer.happen(GUILD_COUNCIL, about(chapter));
		Motion won = motions.getFirst();
		for (Motion motion : motions) if (count.get(motion) > count.get(won)) won = motion;
		if (won.kind() == Motion.Kind.WAGES && !asked) return;
		carryOut(chapter, won, asked);
	}

	private void carryOut(Chapters.Chapter chapter, Motion motion, boolean asked) {
		Chapters.Chapter rival = chapters.of(chapter.guild.rival());
		switch (motion.kind()) {
			case EXPAND -> writer.happen(GUILD_HOUSE, about(chapter, "site_id", motion.target()));
			case FEUD -> writer.happen(GUILD_FEUD, against(chapter, rival, "quarrel", chapter.guild.quarrel(), "site_id", chapter.houses.getFirst()));
			case PEACE -> writer.happen(GUILD_PEACE, against(chapter, rival, "site_id", chapter.houses.getFirst()));
			case ALMS -> {
				Shortage shortage = present.shortages().get(motion.target());
				// Whoever promised to help should not come too late, unless they asked for this.
				if (shortage == null || !asked && writer.shield().sites().contains(motion.target())) return;
				writer.happen(GUILD_ALMS, about(chapter, "site_id", motion.target()));
				writer.markets().relieve(shortage, "guild", "");
			}
			case WAGES -> writer.happen(GUILD_WAGES, about(chapter));
		}
	}

	// --- Feuds -------------------------------------------------------------------------------------------------------

	private void feud(Chapters.Chapter chapter, Random dice) {
		Chapters.Chapter rival = chapters.of(chapter.guild.rival());
		if (!chapter.feud || rival == null || !rival.stands()) return;
		if (dice.nextDouble() < STRIKES) strike(chapter, rival, dice, "");
		else if (dice.nextDouble() < TIRES) writer.happen(GUILD_PEACE, against(chapter, rival, "site_id", chapter.houses.getFirst()));
	}

	/** A guild that suffers too much gives up its farthest house, and the winner may move in. */
	private void strike(Chapters.Chapter chapter, Chapters.Chapter rival, Random dice, String hero) {
		Object[] fields = against(chapter, rival, "deed", DEEDS.get(dice.nextInt(DEEDS.size())), "site_id", rival.houses.get(dice.nextInt(rival.houses.size())));
		writer.happen(GUILD_BLOW, hero.isEmpty() ? fields : Chronicler.and(fields, PLAYER, hero));
		// A guild that is led by a player only loses what they can see coming, and everyone keeps their seat.
		if (rival.blows < ENOUGH || rival.houses.size() < 2) return;
		int lost = rival.houses.getLast();
		writer.happen(GUILD_LEFT, about(rival, "site_id", lost, "rival_name", chapter.guild.name()));
		if (chapter.guild.craft() == rival.guild.craft() && chapter.houses.size() < MOST_HOUSES) writer.happen(GUILD_HOUSE, about(chapter, "site_id", lost));
	}

	// --- For players -------------------------------------------------------------------------------------------------

	List<Chapter> survey() {
		return chapters.all().stream().map(c -> new Chapter(c.guild, List.copyOf(c.houses), c.master, c.hero, c.feud, c.blows, c.wages >= present.seasons() && c.wages > 0, c.stands() ? motions(c) : List.of())).toList();
	}

	void act(String hero, GuildOrder order) {
		Chapters.Chapter chapter = chapters.of(order.guild());
		if (chapter == null || !chapter.stands()) return;
		switch (order.kind()) {
			case VOTE -> {
				if (motions(chapter).contains(order.motion())) writer.happen(GUILD_VOTE, about(chapter, "motion", order.motion().kind(), "target", order.motion().target(), "by", order.voices()));
			}
			case LEAD -> { if (!chapter.hero.equals(hero)) writer.happen(GUILD_MASTER, about(chapter, PLAYER, hero, "site_id", chapter.houses.getFirst())); }
			case RESIGN -> { if (chapter.hero.equals(hero)) writer.happen(GUILD_MASTER, about(chapter, "hfid", chapters.able(chapter.guild, chapter.houses.getFirst()).stream().filter(f -> !writer.holdsOffice(f)).map(HistoricalFigure::id).findFirst().orElse(-1), "site_id", chapter.houses.getFirst())); }
			case BLOW -> {
				Chapters.Chapter rival = chapters.of(chapter.guild.rival());
				if (rival != null && rival.stands()) strike(chapter, rival, writer.random(), hero);
			}
			case COUNCIL -> decide(chapter, writer.random());
		}
	}
}
