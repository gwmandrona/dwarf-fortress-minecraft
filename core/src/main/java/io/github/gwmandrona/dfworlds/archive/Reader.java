package io.github.gwmandrona.dfworlds.archive;

import io.github.gwmandrona.dfworlds.story.Deed;
import java.util.List;
import java.util.Set;

/**
 * Who is reading, and what happened too lately to be written down.
 *
 * @param knowsAll  true if the whole history is open to them. If not, only {@code known} and {@code events} are.
 * @param known     what they have seen or heard of. What {@code events} mention is added to it by {@link Archive#reader}.
 * @param unwritten deeds that history has not taken in yet
 */
public record Reader(boolean knowsAll, Set<Ref> known, Set<Integer> events, List<Deed> unwritten) {
	boolean knows(Ref ref) { return knowsAll || ref.kind() == Ref.Kind.AGE || known.contains(ref); }

	boolean knowsEvent(int id) { return knowsAll || events.contains(id); }

	/** True for a figure who died since history was last written. */
	boolean buried(int figure) { return unwritten.stream().anyMatch(d -> d.endsLife() && d.subjectId() == figure); }
}
