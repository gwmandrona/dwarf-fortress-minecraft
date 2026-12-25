package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;

/** The joys and sorrows that recent history brought to people. Nothing here is saved, because the events are. */
public final class Fortunes {
	/** Years until people stop talking about it. */
	private static final int FRESH = 2;

	private final History history;
	private final Map<Integer, HistoricalEvent> deaths = new HashMap<>();
	private final Map<Integer, List<HistoricalEvent>> works = new HashMap<>();
	private final Map<Integer, HistoricalEvent> weddings = new HashMap<>();
	/** Whoever lost their mind to a mood that came to nothing. */
	private final Set<Integer> mad = new HashSet<>();
	/** Those who were carried off, until they come home. */
	private final Set<Integer> taken = new HashSet<>();
	private final Set<Integer> freed = new HashSet<>();
	/** What changed in someone's own life: grown up, a trade or an office passed on, a quarrel taken up. */
	private final Map<Integer, List<HistoricalEvent>> turns = new HashMap<>();
	private final Map<Integer, HistoricalEvent> blows = new HashMap<>();
	/** The last thing that a town ran short of, or had enough of again. */
	private final Map<Integer, HistoricalEvent> wants = new HashMap<>();

	/** Looks at every event once, so keep it for as long as the history is the same. */
	public Fortunes(History history) {
		this.history = history;
		int since = history.world().currentYear() - FRESH;
		for (HistoricalEvent event : history.world().events()) {
			if (event.year() < since) continue;
			switch (event.type()) {
				case "hf died" -> deaths.put(History.id(event, "hfid", "victim_hf"), event);
				case "hf abducted" -> {
					freed.remove(event.fields().getInt("target_hfid"));
					taken.add(event.fields().getInt("target_hfid"));
				}
				case "hf freed" -> {
					taken.remove(event.fields().getInt("hfid"));
					freed.add(event.fields().getInt("hfid"));
				}
				case Events.GREW_UP, Events.HANDED_ON, Events.FEUD, "add hf entity link" -> {
					turn(event, "hfid");
					if (event.isType(Events.HANDED_ON)) turn(event, Events.TEACHER);
				}
				case "went mad" -> mad.add(event.fields().getInt("hfid"));
				case "add hf hf link" -> {
					if (!History.text(event, "link_type").equals("spouse")) continue;
					weddings.put(event.fields().getInt("hfid"), event);
					weddings.put(event.fields().getInt("hfid_target"), event);
				}
				case "artifact created" -> works.computeIfAbsent(History.id(event, "hist_figure_id", "hist_fig_id", "creator_hfid"), k -> new ArrayList<>()).add(event);
				case "shortage began", "shortage ended" -> wants.put(History.id(event, History.SITE), event);
				case "plundered site", "site taken over", "reclaim site" -> blows.merge(History.id(event, History.SITE), event,
					(a, b) -> History.ORDER.compare(a, b) > 0 ? a : b);
				default -> { }
			}
		}
	}

	private void turn(HistoricalEvent event, String whose) {
		int figure = event.fields().getInt(whose);
		if (figure >= 0) turns.computeIfAbsent(figure, k -> new ArrayList<>()).add(event);
	}

	/** @param site where they live, or -1 */
	public List<Thought> of(HistoricalFigure person, List<Tie> ties, int site) {
		List<Thought> thoughts = new ArrayList<>();
		for (Tie tie : ties) {
			HistoricalEvent death = deaths.get(tie.other());
			if (death != null) {
				thoughts.add(death(person, tie, death));
			} else if (mad.contains(tie.other()) && tie.kind() != Tie.Kind.GRUDGE) {
				thoughts.add(lasting("mad:" + tie.other(), "My " + tie.word() + ", " + name(tie.other()) + ", lost their mind. I still see the person they were.", -Math.max(12, tie.bond() / 3)));
			}
			if (taken.contains(tie.other()) && death == null && tie.kind() != Tie.Kind.GRUDGE) {
				thoughts.add(lasting("taken:" + tie.other(), "They took my " + tie.word() + ", " + name(tie.other()) + ". I do not know if I will ever see them again.", -Math.max(20, tie.bond() / 2)));
			} else if (freed.contains(tie.other()) && death == null && tie.kind() != Tie.Kind.GRUDGE) {
				thoughts.add(lasting("freed:" + tie.other(), "My " + tie.word() + ", " + name(tie.other()) + ", is home again. I had given up hope.", 35));
			}
			HistoricalFigure other = history.world().figure(tie.other());
			if (tie.kind() == Tie.Kind.CHILD && other != null && other.isAlive() && other.birthYear() >= history.world().currentYear() - FRESH) {
				thoughts.add(lasting("birth:" + tie.other(), "My " + tie.word() + ", " + name(tie.other()) + ", was born not long ago.", 30));
			}
		}
		for (HistoricalEvent work : works.getOrDefault(person.id(), List.of())) {
			int artifact = History.id(work, "artifact_id", "artifact");
			history.artifact(artifact).map(a -> Names.within(a.name())).filter(n -> !n.isEmpty())
				.ifPresent(n -> thoughts.add(lasting("work:" + artifact, "I made " + n + ". I will never make anything finer.", 35)));
		}
		for (HistoricalEvent turn : turns.getOrDefault(person.id(), List.of())) legacy(person, turn).ifPresent(thoughts::add);
		if (freed.contains(person.id())) thoughts.add(lasting("freed", "They kept me in a cellar without a window. I sit outside a lot now.", -10));
		HistoricalEvent wedding = weddings.get(person.id());
		if (wedding != null) {
			int one = wedding.fields().getInt("hfid"), spouse = one == person.id() ? wedding.fields().getInt("hfid_target") : one;
			// Grief has the last word.
			if (!deaths.containsKey(spouse)) thoughts.add(lasting("wedding", name(spouse) + " and I got married. I still cannot believe my luck.", 30));
		}
		HistoricalEvent blow = blows.get(site);
		if (blow != null) fate(person, blow).ifPresent(thoughts::add);
		HistoricalEvent want = wants.get(site);
		if (want != null) want(want).ifPresent(thoughts::add);
		return thoughts;
	}

	private Optional<Thought> want(HistoricalEvent want) {
		boolean food = History.text(want, "ware").equals("FOOD");
		if (want.isType("shortage began")) {
			return Optional.of(food ? lasting("want", "There is not enough to eat. I count every slice of bread.", -15)
				: lasting("want", "There is no metal to be had, and half my tools are broken.", -5));
		}
		String helper = History.text(want, "player");
		return helper.isEmpty() ? Optional.empty() : Optional.of(food ? lasting("want", "There is bread on the table again, and we have " + helper + " to thank for it.", 12)
			: lasting("want", "The smithy is loud again, thanks to " + helper + ". I missed the noise.", 6));
	}

	/** What they got from their family, or left to it. */
	private Optional<Thought> legacy(HistoricalFigure person, HistoricalEvent event) {
		HistoricalFigure other = history.world().figure(event.fields().getInt(event.isType("add hf entity link") ? Events.HEIR_OF : event.fields().getInt(Events.TEACHER) == person.id()
			? "hfid" : Events.TEACHER));
		String word = other == null ? "" : Kin.relation(history.world(), person, other), who = word.isEmpty() ? "" : "my " + word + ", " + name(other.id());
		if (event.isType(Events.GREW_UP)) {
			return Optional.of(lasting("grown", "I am of age now." + (who.isEmpty() ? " It feels no different, except that everyone expects me to work."
				: " I do the same work as " + who + ", and I mean to do it better."), 15));
		}
		if (who.isEmpty()) return Optional.empty();
		return Optional.ofNullable(switch (event.type()) {
			case Events.HANDED_ON -> other.id() == event.fields().getInt("hfid") ? lasting("handed", who + ", does my work now. I only watch, and say nothing. Well, not much.", 15)
				: other.isAlive() ? lasting("handed", who + ", has left the work to me. I know every tool by its dents.", 16)
				: lasting("handed", "I do the work of " + who + ", now. I still look up when the door opens.", -12);
			case "add hf entity link" -> event.fields().getInt(Events.REGENT_FOR) >= 0 ? null : lasting("office", "I hold the office of " + who + ". Everyone compares us.", 12);
			// Those who lost someone to it have grief enough.
			case Events.FEUD -> lasting("feud", name(event.fields().getInt("target_hfid")) + " will answer for what was done to " + who + ".", -15);
			default -> null;
		});
	}

	private Thought death(HistoricalFigure person, Tie tie, HistoricalEvent death) {
		int slayer = History.id(death, "slayer_hfid", "slayer_hf");
		String key = "death:" + tie.other(), who = name(tie.other());
		if (tie.kind() == Tie.Kind.GRUDGE) {
			return slayer == person.id() ? lasting(key, "I had my reasons with " + who + ". Leave it at that.", -5)
				: lasting(key, who + " is dead. I will not pretend to weep.", 5);
		}
		String how = slayer >= 0 && slayer != person.id() ? " was killed by " + name(slayer) + "." : " died.";
		return lasting(key, "My " + tie.word() + ", " + who + "," + how + (tie.kind().isFamily() ? " The house is quiet now." : " I miss them."), -Math.max(15, tie.bond() / 2));
	}

	private Optional<Thought> fate(HistoricalFigure person, HistoricalEvent blow) {
		String town = history.siteName(History.id(blow, History.SITE));
		int civ = History.id(blow, "attacker_civ_id");
		boolean victor = person.entityLinks().stream().anyMatch(l -> l.entityId() == civ && l.type().equals("member"));
		String who = history.entityName(civ);
		return Optional.ofNullable(switch (blow.type()) {
			case "plundered site" -> lasting("town", who + " plundered " + town + ". We are still counting what they took.", -15);
			case "site taken over" -> victor ? lasting("town", "We took " + town + ". Now we have to live with its people.", 8)
				: lasting("town", who + " rules " + town + " now. We bow, and we remember.", -20);
			case "reclaim site" -> lasting("town", town + " is ours again. Every lit window does me good.", 15);
			default -> null;
		});
	}

	private String name(int figure) { return history.figureName(figure); }

	private static Thought lasting(String key, String words, int strength) {
		return new Thought(key, Names.sentences(words), strength, Long.MAX_VALUE);
	}
}
