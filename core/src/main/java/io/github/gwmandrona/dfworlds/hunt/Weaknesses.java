package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.alchemy.Rules;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * What the beasts of one world cannot stand. It all follows from the world's name, so nothing about it is saved.
 *
 * <p>No dice are thrown in a row here. Every possibility gets a number of its own, and the highest wins. So a new metal or a
 * new kind of beast leaves the others as they are.
 */
public final class Weaknesses {
	/** A hunter who watches a beast can tell that it is one of these. */
	public static final int SUSPECTS = 4;

	private final String world;
	private final List<Virtue> virtues;

	public Weaknesses(String world) {
		this.world = world;
		Rules rules = new Rules(world);
		virtues = IntStream.range(0, Rules.ESSENCES).mapToObj(rules::virtue).toList();
	}

	public Opening opening(Species species) { return best(species.openings(), species.id()).getFirst(); }

	/** The brew that does the most to it. */
	public Virtue frailty(Species species) { return best(possible(species), species.id()).getFirst(); }

	/** The brews that it might be, the right one among them, in an order that does not give it away. */
	public List<Virtue> suspects(Species species) {
		List<Virtue> all = best(possible(species), species.id());
		return all.subList(0, Math.min(SUSPECTS, all.size())).stream().sorted(Comparator.comparing(v -> v.name(false))).toList();
	}

	private List<Virtue> possible(Species species) { return virtues.stream().filter(v -> !species.clan().shrugsOff().contains(v)).toList(); }

	/** The metal that burns it, or null for what is natural. */
	public Metal bane(Species species) {
		if (!species.clan().dreadsMetal()) return null;
		// They were here before the bestiary was, and people know it.
		if (species.id().startsWith("were:")) return switch (species.id().substring(5)) {
			case "werewolf" -> Metal.GOLD;
			case "werebear" -> Metal.COPPER;
			default -> Metal.IRON;
		};
		return best(Arrays.asList(Metal.values()), species.kin()).getFirst();
	}

	private <E extends Enum<E>> List<E> best(Collection<E> from, String who) {
		List<E> all = new ArrayList<>(from);
		all.sort(Comparator.comparingLong((E each) -> mix(world + "/" + who + "/" + each.getDeclaringClass().getSimpleName() + "/" + each.name())).reversed());
		return all;
	}

	private static long mix(String text) {
		long h = 1125899906842597L;
		for (int i = 0; i < text.length(); i++) h = 31 * h + text.charAt(i);
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return h ^ h >>> 31;
	}
}
