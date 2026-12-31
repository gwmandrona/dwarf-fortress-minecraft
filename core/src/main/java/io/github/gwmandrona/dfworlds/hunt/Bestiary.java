package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What one player knows about beasts. Everything in it is true: they saw it, tried it, read it or were told, or it is the
 * only possibility that is left.
 */
public final class Bestiary {
	/** How much watching and fighting it takes to understand something. A second of watching is 1. */
	public static final int HABITS = 12, HIDE = 40, OPENING = 90;
	public static final int BLOW = 2, KILL = 6, BUTCHERED = 10;

	/** What somebody knows about one kind. */
	private static final class Page {
		private int study, kills;
		private String sketch = "";
		private final Set<Fact> known = EnumSet.noneOf(Fact.class);
		private final Set<Part> parts = EnumSet.noneOf(Part.class);
		/** Brews that did nothing special to it. */
		private final Set<Virtue> ruledOut = EnumSet.noneOf(Virtue.class);
	}

	private final Map<String, Page> pages = new LinkedHashMap<>();
	/** Metals that did nothing special, by {@link Species#kin}. */
	private final Map<String, Set<Metal>> harmless = new LinkedHashMap<>();
	/** Those whose metal is known. */
	private final Set<String> burned = new java.util.LinkedHashSet<>();

	public Bestiary() {}

	private Page page(Species species) {
		Page page = pages.computeIfAbsent(species.id(), id -> new Page());
		page.sketch = species.sketch();
		return page;
	}

	/** The kinds that have been seen or heard of, the oldest first. */
	public List<Species> all() { return pages.keySet().stream().map(this::species).filter(java.util.Objects::nonNull).toList(); }

	/** One of them, or null. */
	public Species species(String id) {
		Page page = pages.get(id);
		return page == null ? null : page.sketch.isEmpty() ? Species.of(id) : Species.fromSketch(page.sketch);
	}

	public boolean knows(Species species, Fact fact) {
		if (fact == Fact.BANE) return burned.contains(species.kin());
		Page page = pages.get(species.id());
		return page != null && page.known.contains(fact);
	}

	/** Facts known about it, of {@link Species#facts}. */
	public int count(Species species) { return (int) species.facts().stream().filter(f -> knows(species, f)).count(); }
	public boolean isComplete(Species species) { return count(species) == species.facts().size(); }
	public int kills(Species species) { return pages.containsKey(species.id()) ? pages.get(species.id()).kills : 0; }
	public int study(Species species) { return pages.containsKey(species.id()) ? pages.get(species.id()).study : 0; }
	public Set<Part> parts(Species species) { return pages.containsKey(species.id()) ? Set.copyOf(pages.get(species.id()).parts) : Set.of(); }

	/** The metals that it could still be. */
	public List<Metal> metals(Species species) {
		Set<Metal> not = harmless.getOrDefault(species.kin(), Set.of());
		return java.util.Arrays.stream(Metal.values()).filter(m -> !not.contains(m)).toList();
	}

	/** The brews that it could still be, or all if nobody has watched it yet. */
	public List<Virtue> brews(Weaknesses world, Species species) {
		Page page = pages.get(species.id());
		return world.suspects(species).stream().filter(v -> page == null || !page.ruledOut.contains(v)).toList();
	}

	/** @return true if this is new */
	public boolean learn(Species species, Fact fact) {
		if (!species.facts().contains(fact)) return false;
		Page page = page(species);
		boolean met = page.known.add(Fact.LOOKS);
		if (fact == Fact.LOOKS) return met;
		if (fact == Fact.BANE) return burned.add(species.kin());
		if (fact == Fact.PARTS) page.parts.addAll(species.parts());
		return page.known.add(fact);
	}

	/** Watched or fought it for a while. @return what the player understood */
	public List<Fact> study(Species species, int points) {
		List<Fact> learned = new ArrayList<>();
		if (learn(species, Fact.LOOKS)) learned.add(Fact.LOOKS);
		Page page = page(species);
		page.study = Math.min(10_000, page.study + points);
		if (page.study >= HABITS && learn(species, Fact.HABITS)) learned.add(Fact.HABITS);
		if (page.study >= HIDE && learn(species, Fact.HIDE)) learned.add(Fact.HIDE);
		if (page.study >= OPENING && learn(species, Fact.OPENING)) learned.add(Fact.OPENING);
		return learned;
	}

	/** How much is left to watch until the next thing, from 0 to 1, or -1 if watching teaches nothing more. */
	public double progress(Species species) {
		int before = 0, study = study(species);
		for (Map.Entry<Fact, Integer> step : List.of(Map.entry(Fact.HABITS, HABITS), Map.entry(Fact.HIDE, HIDE), Map.entry(Fact.OPENING, OPENING))) {
			if (study < step.getValue() && !knows(species, step.getKey())) return Math.max(0, study - before) / (double) (step.getValue() - before);
			before = step.getValue();
		}
		return -1;
	}

	/** Struck it with these metals. @return true if the player now knows which one it cannot bear */
	public boolean struck(Weaknesses world, Species species, Collection<Metal> with) {
		Metal bane = world.bane(species);
		if (bane == null || with.isEmpty() || knows(species, Fact.BANE)) return false;
		if (with.contains(bane)) {
			// With two metals in one blade it could have been either, unless one is known to be harmless.
			if (with.stream().filter(metals(species)::contains).count() == 1) return learn(species, Fact.BANE);
			return false;
		}
		harmless.computeIfAbsent(species.kin(), k -> EnumSet.noneOf(Metal.class)).addAll(with);
		return metals(species).size() == 1 && learn(species, Fact.BANE);
	}

	/** Harmed it with a brew. @return true if the player now knows which one it takes */
	public boolean dosed(Weaknesses world, Species species, Virtue virtue) {
		if (knows(species, Fact.FRAILTY)) return false;
		if (world.frailty(species) == virtue) return learn(species, Fact.FRAILTY);
		page(species).ruledOut.add(virtue);
		return brews(world, species).size() == 1 && knows(species, Fact.HABITS) && learn(species, Fact.FRAILTY);
	}

	public void killed(Species species) { page(species).kills++; }

	/** Cut this out of one. @return true if the player had never seen it */
	public boolean took(Species species, Part part) {
		Page page = page(species);
		boolean isNew = page.parts.add(part);
		if (page.parts.containsAll(species.parts())) page.known.add(Fact.PARTS);
		return isNew;
	}

	/** Lines that {@link #read} understands. */
	public List<String> write() {
		List<String> lines = new ArrayList<>();
		pages.forEach((id, p) -> lines.add(String.join(";", "kind", id, "" + p.study, "" + p.kills, names(p.known), names(p.parts), names(p.ruledOut))));
		pages.forEach((id, p) -> {
			if (!p.sketch.isEmpty()) lines.add("sketch;" + id + ";" + p.sketch);
		});
		harmless.forEach((kin, metals) -> lines.add(String.join(";", "harmless", kin, names(metals))));
		burned.forEach(kin -> lines.add("burned;" + kin));
		return lines;
	}

	/** Leaves out what this version does not know. */
	public static Bestiary read(List<String> lines) {
		Bestiary made = new Bestiary();
		for (String line : lines) {
			String[] p = line.split(";", -1);
			if (p[0].equals("kind") && p.length == 7) {
				Page page = new Page();
				try {
					page.study = Integer.parseInt(p[2]);
					page.kills = Integer.parseInt(p[3]);
				} catch (NumberFormatException e) {
					continue;
				}
				page.known.addAll(values(Fact.class, p[4]));
				page.parts.addAll(values(Part.class, p[5]));
				page.ruledOut.addAll(values(Virtue.class, p[6]));
				made.pages.put(p[1], page);
			} else if (p[0].equals("sketch") && p.length > 2 && made.pages.containsKey(p[1])) {
				made.pages.get(p[1]).sketch = line.split(";", 3)[2];
			} else if (p[0].equals("harmless") && p.length == 3) {
				Set<Metal> metals = EnumSet.noneOf(Metal.class);
				metals.addAll(values(Metal.class, p[2]));
				made.harmless.put(p[1], metals);
			} else if (p[0].equals("burned") && p.length == 2) {
				made.burned.add(p[1]);
			}
		}
		return made;
	}

	private static String names(Set<? extends Enum<?>> all) { return all.stream().map(Enum::name).collect(Collectors.joining(",")); }

	private static <E extends Enum<E>> List<E> values(Class<E> type, String names) {
		List<String> all = List.of(names.split(","));
		return java.util.Arrays.stream(type.getEnumConstants()).filter(e -> all.contains(e.name())).toList();
	}
}
