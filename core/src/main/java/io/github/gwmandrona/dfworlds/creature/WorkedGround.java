package io.github.gwmandrona.dfworlds.creature;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

/**
 * The blocks of one chunk that teach nothing any more, because a player placed them or already dug there. Without this,
 * placing and breaking one block, or digging at a stone generator, would make a master. Takes 512 bytes at most for each
 * 16 blocks of height.
 */
public final class WorkedGround {
	private final Map<Integer, BitSet> sections = new HashMap<>();

	public WorkedGround() {
	}

	/** @param saved what {@link #save()} returned */
	public WorkedGround(Map<Integer, long[]> saved) {
		saved.forEach((section, bits) -> sections.put(section, BitSet.valueOf(bits)));
	}

	/** Takes any block position. Only its place within the chunk counts. */
	public void mark(int x, int y, int z) {
		sections.computeIfAbsent(y >> 4, section -> new BitSet()).set(index(x, y, z));
	}

	public void clear(int x, int y, int z) {
		BitSet section = sections.get(y >> 4);
		if (section != null) {
			section.clear(index(x, y, z));
			if (section.isEmpty()) {
				sections.remove(y >> 4);
			}
		}
	}

	public boolean isMarked(int x, int y, int z) {
		BitSet section = sections.get(y >> 4);
		return section != null && section.get(index(x, y, z));
	}

	public boolean isEmpty() {
		return sections.isEmpty();
	}

	public Map<Integer, long[]> save() {
		Map<Integer, long[]> saved = new HashMap<>();
		sections.forEach((section, bits) -> saved.put(section, bits.toLongArray()));
		return saved;
	}

	private static int index(int x, int y, int z) {
		return (y & 15) << 8 | (z & 15) << 4 | x & 15;
	}
}
