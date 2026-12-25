package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Works out what people want from what happened to them. The same history always gives the same wishes. */
public final class Ambitions {
	private static final Set<String> HOARDERS = Set.of("dragon", "bronze colossus", "minotaur");

	private final History history;
	private final WorldLookup lookup;
	private final Map<Integer, HistoricalEvent> deaths = new HashMap<>();
	/** Rulers of whole civilizations, not of single towns. */
	private final Map<Integer, Entity> realms = new HashMap<>();
	/** By site. Working these out takes time, and every ruler needs them all. */
	private final Map<Integer, SiteFate> fates = new HashMap<>();
	/** Settlements by the civilization that holds them. */
	private final Map<Integer, List<Site>> held = new HashMap<>();
	private final Map<Integer, Ambition> known = new ConcurrentHashMap<>();

	public Ambitions(History history) {
		this.history = history;
		lookup = new WorldLookup(history.world());
		for (HistoricalEvent event : history.world().events()) {
			if (event.isType(Events.DIED)) deaths.put(History.id(event, "hfid", "victim_hf"), event);
		}
		for (Entity entity : history.world().entities()) {
			if (entity.type().equals("civilization")) rulerOf(entity).ifPresent(ruler -> realms.put(ruler.id(), entity));
		}
		for (Site site : history.world().sites()) {
			fates.put(site.id(), SiteFate.of(history, site));
			Entity holder = lookup.civilizationOf(site);
			if (holder != null && isStanding(site) && !Outlaws.isCamp(site)) held.computeIfAbsent(holder.id(), k -> new ArrayList<>()).add(site);
		}
	}

	/** Whoever holds the first office that is not vacant. */
	Optional<HistoricalFigure> rulerOf(Entity civilization) {
		// Who is next in rank does not decide for a player.
		if (civilization.fields().has(Present.CROWN)) return Optional.empty();
		return civilization.assignments().stream().map(a -> history.world().figure(a.figureId()))
			.filter(f -> f != null && f.isAlive()).findFirst();
	}

	private boolean isStanding(Site site) {
		return fates.get(site.id()).kind() == SiteFate.Kind.STANDING;
	}

	public Ambition of(HistoricalFigure figure) {
		return known.computeIfAbsent(figure.id(), id -> find(figure));
	}

	private Ambition find(HistoricalFigure figure) {
		Entity realm = realms.get(figure.id());
		if (realm == null && Beasts.isBeast(figure)) {
			return Ambition.of(HOARDERS.contains(Names.race(figure.race())) ? Ambition.Kind.HOARD : Ambition.Kind.FEED, -1);
		}
		return revenge(figure).orElseGet(() -> realm != null ? ofRuler(figure, realm)
			: Ambition.of(isMaker(figure) ? Ambition.Kind.CREATE : Ambition.Kind.LIVE_WELL, -1));
	}

	private Optional<Ambition> revenge(HistoricalFigure figure) {
		for (HistoricalFigure.FigureLink link : figure.figureLinks()) {
			String relation = switch (link.type()) {
				case "mother", "father", "child", "spouse" -> link.type();
				default -> "";
			};
			HistoricalEvent death = relation.isEmpty() ? null : deaths.get(link.figureId());
			if (death == null) continue;
			HistoricalFigure slayer = history.world().figure(History.id(death, "slayer_hfid", "slayer_hf"));
			if (slayer != null && slayer.isAlive() && slayer.id() != figure.id()) return Optional.of(new Ambition(Ambition.Kind.AVENGE, slayer.id(), relation, link.figureId()));
		}
		return Optional.empty();
	}

	private Ambition ofRuler(HistoricalFigure ruler, Entity realm) {
		List<Ambition> wishes = new ArrayList<>();
		List<Site> ours = held.getOrDefault(realm.id(), List.of());
		for (Site site : history.world().sites()) {
			SiteFate fate = fates.get(site.id());
			if (site.civId() != realm.id() || !fate.kind().ruined()) continue;
			wishes.add(Ambition.of(Ambition.Kind.RECLAIM, site.id()));
			if (fate.kind() == SiteFate.Kind.SACKED && fate.culpritId() >= 0 && fate.culpritId() != realm.id()) {
				wishes.add(Ambition.of(Ambition.Kind.PUNISH, fate.culpritId()));
			}
		}
		for (Artifact artifact : history.world().artifacts()) {
			if (isStolenFrom(realm, artifact)) wishes.add(Ambition.of(Ambition.Kind.RECOVER, artifact.id()));
		}
		if (aggression(realm) > 1 || wishes.isEmpty()) {
			nearest(realm, ours).map(site -> Ambition.of(Ambition.Kind.CONQUER, site.id()))
				.ifPresent(conquest -> wishes.addAll(Collections.nCopies(aggression(realm), conquest)));
		}
		return wishes.isEmpty() ? Ambition.of(Ambition.Kind.LIVE_WELL, -1)
			: wishes.get(Math.floorMod(ruler.id() * 0x9E3779B9 >>> 9, wishes.size()));
	}

	/** True if this people made the artifact and a beast, a bandit, a ruin or another people has it now. */
	private boolean isStolenFrom(Entity realm, Artifact artifact) {
		if (artifact.name().isBlank()) return false;
		HistoricalFigure holder = history.world().figure(artifact.holderId());
		boolean gone = holder != null ? Beasts.isBeast(holder) || Outlaws.isBandit(history, holder)
			: history.site(artifact.siteId()).filter(s -> !isStanding(s) || isForeign(realm, s)).isPresent();
		return gone && history.eventsAbout(artifact).stream().filter(e -> e.isType(Events.CREATED)).findFirst()
			.flatMap(e -> history.site(History.id(e, History.SITE))).filter(s -> s.civId() == realm.id()).isPresent();
	}

	private boolean isForeign(Entity realm, Site site) {
		Entity holder = lookup.civilizationOf(site);
		return holder != null && holder.id() != realm.id();
	}

	/** The settlement of another people that is closest to this one's. */
	Optional<Site> neighbour(Entity realm) { return nearest(realm, held.getOrDefault(realm.id(), List.of())); }

	/** Somebody else's settlement closest to one of ours. */
	private Optional<Site> nearest(Entity realm, List<Site> ours) {
		if (ours.isEmpty()) return Optional.empty();
		return held.entrySet().stream().filter(e -> e.getKey() != realm.id()).flatMap(e -> e.getValue().stream())
			.min(Comparator.comparingInt((Site s) -> ours.stream().mapToInt(o -> distance(o, s)).min().orElseThrow()).thenComparingInt(Site::id));
	}

	/** In world tiles, along the longer axis. */
	public static int distance(Site a, Site b) {
		return Math.max(Math.abs(a.coord().x() - b.coord().x()), Math.abs(a.coord().y() - b.coord().y()));
	}

	/** How readily a people goes to war. */
	static int aggression(Entity civilization) {
		return switch (civilization.race().toUpperCase(Locale.ROOT)) {
			case "GOBLIN" -> 4;
			case "HUMAN" -> 2;
			default -> 1;
		};
	}

	public static boolean isMaker(HistoricalFigure figure) {
		String job = figure.associatedType() == null ? "" : figure.associatedType().toLowerCase(Locale.ROOT);
		return List.of("smith", "mason", "carpenter", "jewel", "craft", "bowyer", "weaver", "leather", "engraver", "potter", "glass")
			.stream().anyMatch(job::contains);
	}
}
