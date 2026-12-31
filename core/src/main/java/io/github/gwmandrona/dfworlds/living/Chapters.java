package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.guild.*;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.*;

/** How the guilds stand now, as part of {@link Present}. The export gives the beginning, and only events change it. What makes them happen is in {@link Guildsmen}. */
final class Chapters {
	/** One guild. */
	static final class Chapter {
		final Guild guild;
		final List<Integer> houses;
		int master = -1;
		String hero = "";
		boolean feud;
		int blows;
		/** Until this season it pays better. */
		int wages = -1;
		final Map<Motion, Integer> votes = new LinkedHashMap<>();

		private Chapter(Guild guild) {
			this.guild = guild;
			houses = new ArrayList<>(guild.houses());
		}

		boolean stands() { return !houses.isEmpty(); }
	}

	private final Present present;
	private final Map<Integer, Chapter> all = new LinkedHashMap<>();

	Chapters(Present present, Guilds charter) {
		this.present = present;
		for (Guild guild : charter.all()) {
			Chapter chapter = new Chapter(guild);
			all.put(guild.id(), chapter);
			chapter.master = firstMaster(guild);
		}
	}

	Collection<Chapter> all() { return all.values(); }
	Chapter of(int guild) { return all.get(guild); }

	/** Who has a house of this craft there, or null. */
	Chapter at(int site, Craft craft) { return all.values().stream().filter(c -> c.guild.craft() == craft && c.houses.contains(site)).findFirst().orElse(null); }

	/** Those who can lead a guild: its members, then people of its craft who live at its seat, then others there. The best comes first. */
	List<HistoricalFigure> able(Guild guild, int seat) {
		Set<Integer> taken = new HashSet<>();
		all.values().forEach(c -> taken.add(c.master));
		return present.residents(seat).stream().filter(f -> Ages.isGrown(f, present.year()) && !taken.contains(f.id()) && !present.mad().containsKey(f.id()))
			.sorted(Comparator.comparingInt((HistoricalFigure f) -> guild.members().contains(f.id()) ? 0 : Craft.ofProfession(f.associatedType()) == guild.craft() ? 1 : 2).thenComparingInt(HistoricalFigure::birthYear)
				.thenComparingInt(HistoricalFigure::id)).toList();
	}

	private int firstMaster(Guild guild) {
		for (int member : guild.members().stream().limit(6).toList()) {
			HistoricalFigure figure = present.figure(member);
			if (figure != null && figure.isAlive() && present.homeOf(member) >= 0) return member;
		}
		HistoricalFigure founder = present.figure(guild.founder());
		if (founder != null && founder.isAlive() && present.homeOf(founder.id()) == guild.seat()) return founder.id();
		return able(guild, guild.seat()).stream().filter(f -> !isOfficer(f)).findFirst().map(HistoricalFigure::id).orElse(-1);
	}

	/** Rulers have no time for it. */
	private boolean isOfficer(HistoricalFigure figure) {
		return figure.entityLinks().stream().map(l -> present.entity(l.entityId())).filter(Objects::nonNull).anyMatch(e -> e.assignments().stream().anyMatch(a -> a.figureId() == figure.id()));
	}

	void apply(HistoricalEvent event) {
		Fields f = event.fields();
		if (!f.has(GUILD)) {
			if (event.type().equals(DIED)) all.values().stream().filter(c -> c.master == f.getInt("hfid")).forEach(c -> c.master = -1);
			return;
		}
		Chapter chapter = all.get(f.getInt(GUILD));
		if (chapter == null) return;
		Chapter rival = all.get(f.getInt("rival"));
		int site = f.getInt("site_id");
		switch (event.type()) {
			case GUILD_HOUSE -> { if (!chapter.houses.contains(site)) chapter.houses.add(site); }
			case GUILD_LEFT -> {
				chapter.houses.remove((Integer) site);
				chapter.blows = 0;
			}
			case GUILD_OVER -> {
				chapter.houses.clear();
				chapter.feud = false;
				chapter.master = -1;
				chapter.hero = "";
				if (rival != null) rival.feud = false;
			}
			case GUILD_MASTER -> {
				chapter.master = f.has("hfid") ? f.getInt("hfid") : -1;
				chapter.hero = f.has(PLAYER) ? f.get(PLAYER) : "";
			}
			case GUILD_FEUD, GUILD_PEACE -> {
				for (Chapter each : rival == null ? List.of(chapter) : List.of(chapter, rival)) {
					each.feud = event.type().equals(GUILD_FEUD);
					each.blows = 0;
				}
			}
			case GUILD_BLOW -> { if (rival != null) rival.blows++; }
			case GUILD_WAGES -> chapter.wages = present.seasons() + 1;
			case GUILD_VOTE -> chapter.votes.merge(new Motion(Motion.Kind.valueOf(f.get("motion")), f.getInt("target")), f.getInt("by"), Integer::sum);
			case GUILD_COUNCIL -> chapter.votes.clear();
			default -> { }
		}
	}
}
