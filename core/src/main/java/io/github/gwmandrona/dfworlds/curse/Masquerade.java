package io.github.gwmandrona.dfworlds.curse;

import io.github.gwmandrona.dfworlds.living.NameMaker;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/** Puts a mask on every exported vampire who lives in a town. See {@link Curses}. */
public final class Masquerade {
	/** Masks have ids far above those of the export, so figures that saved games have added since do not clash with them. */
	static final int FIRST_MASK = 1_000_000_000;

	/** A false name that someone in the export goes by. {@code birthYear} is made up too, and -1 if they never said. */
	public record Identity(int id, String name, int figureId, int birthYear) {
	}

	private Masquerade() {
	}

	/** Changes the figures of a world that is about to be built. */
	public static void hide(DfWorld.Builder world, Collection<Identity> identities) {
		List<HistoricalFigure> figures = new ArrayList<>(world.figures);
		boolean changed = markCursed(figures, world.events);
		List<HistoricalFigure> vampires = figures.stream().filter(f -> f.isAlive() && !f.deity() && Curses.isVampire(f) && !Beasts.isBeast(f)).toList();
		if (changed) {
			world.figures = figures;
		}
		if (vampires.isEmpty()) {
			return;
		}
		Set<Integer> officials = new HashSet<>();
		world.entities.forEach(e -> e.assignments().forEach(a -> officials.add(a.figureId())));
		DfWorld known = world.build();
		History history = new History(known);
		NameMaker names = new NameMaker(known);
		Map<Integer, HistoricalFigure> hidden = new HashMap<>();
		List<HistoricalFigure> masks = new ArrayList<>();
		for (HistoricalFigure vampire : vampires) {
			// Whoever rules under their own name has nothing to hide behind.
			Site home = officials.contains(vampire.id()) ? null : history.homeOf(vampire).orElse(null);
			if (home == null || Outlaws.isCamp(home) || SiteFate.of(history, home).kind() != SiteFate.Kind.STANDING) {
				continue;
			}
			mask(vampire, home, identityOf(vampire, identities), names, known.currentYear()).ifPresent(mask -> {
				masks.add(mask);
				hidden.put(vampire.id(), Curses.with(vampire, Curses.HIDDEN, "true"));
			});
		}
		figures.replaceAll(f -> hidden.getOrDefault(f.id(), f));
		figures.addAll(masks);
		world.figures = figures;
	}

	/** Some curses can only be told from the event that laid them. */
	private static boolean markCursed(List<HistoricalFigure> figures, List<HistoricalEvent> events) {
		Map<Integer, String> cursed = new HashMap<>();
		for (HistoricalEvent event : events) {
			if (!event.isType("hf does interaction")) {
				continue;
			}
			String curse = History.text(event, "interaction");
			String kind = curse.toUpperCase(Locale.ROOT);
			if (kind.contains("VAMPIRE") || kind.contains("WEREBEAST")) {
				cursed.put(History.id(event, "target_hfid", "target"), curse);
			}
		}
		boolean changed = false;
		for (int i = 0; i < figures.size() && !cursed.isEmpty(); i++) {
			HistoricalFigure figure = figures.get(i);
			String curse = cursed.get(figure.id());
			if (curse != null && figure.isAlive() && !Curses.isVampire(figure) && !Curses.isWerebeast(figure)) {
				figures.set(i, Curses.with(figure, Curses.INTERACTION, curse));
				changed = true;
			}
		}
		return changed;
	}

	private static Identity identityOf(HistoricalFigure vampire, Collection<Identity> identities) {
		int current = vampire.fields().getInt("current_identity_id");
		Identity last = null;
		for (Identity identity : identities) {
			if (identity.figureId() != vampire.id() || identity.name().isBlank()) {
				continue;
			}
			if (identity.id() == current) {
				return identity;
			}
			last = identity;
		}
		return last;
	}

	private static Optional<HistoricalFigure> mask(HistoricalFigure vampire, Site home, Identity identity, NameMaker names, int year) {
		Random random = new Random(vampire.id() * 0x9E3779B97F4A7C15L);
		Optional<String> name = identity != null ? Optional.of(identity.name()) : names.person(vampire.race(), random);
		int claimed = identity == null ? -1 : identity.birthYear();
		int birth = claimed > 0 && claimed <= year - 18 ? claimed : year - 25 - random.nextInt(30);
		return name.filter(n -> !n.equalsIgnoreCase(vampire.name())).map(n -> new HistoricalFigure(FIRST_MASK + vampire.id(), n.toLowerCase(Locale.ROOT), vampire.race(), vampire.caste(), vampire.sex(),
			birth, -1, vampire.associatedType(), false, false, List.of(), vampire.entityLinks().stream().filter(l -> l.type().equals("member")).toList(),
			List.of(new HistoricalFigure.SiteLink("home site building", home.id(), -1, -1)), List.of(), vampire.skills(), List.of(), List.of(),
			new Fields(List.of(Curses.MASK_OF), List.of(String.valueOf(vampire.id())))));
	}
}
