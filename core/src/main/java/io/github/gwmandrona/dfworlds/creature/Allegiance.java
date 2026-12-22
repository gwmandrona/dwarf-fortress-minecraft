package io.github.gwmandrona.dfworlds.creature;

/** Decides which creatures treat each other as enemies on sight. */
public final class Allegiance {
	/** What the exported history says about two civilizations. */
	public enum Relation { WAR, PEACE, UNKNOWN }

	@FunctionalInterface
	public interface Diplomacy {
		Relation between(int civA, int civB);
	}

	/** Civilization id for a creature that belongs to none. */
	public static final int NO_CIV = -1;

	public record Member(Role role, int civId) {
	}

	private Allegiance() {
	}

	/**
	 * Symmetric. Hunting is separate: a predator eating a sheep is not a feud,
	 * so predators and grazers are enemies only of the undead here.
	 */
	public static boolean areEnemies(Member a, Member b, Diplomacy diplomacy) {
		boolean undeadA = a.role().kind() == Role.Kind.UNDEAD;
		boolean undeadB = b.role().kind() == Role.Kind.UNDEAD;
		if (undeadA || undeadB) {
			return undeadA != undeadB;
		}
		if (a.role().kind() == Role.Kind.THIEF || b.role().kind() == Role.Kind.THIEF) {
			return a.role() == Role.GUARD || b.role() == Role.GUARD;
		}
		boolean beastA = a.role().kind() == Role.Kind.BEAST;
		boolean beastB = b.role().kind() == Role.Kind.BEAST;
		if (beastA || beastB) {
			return beastA != beastB && (beastA ? b : a).role().kind() == Role.Kind.CIVILIZED;
		}
		if (a.role().kind() != Role.Kind.CIVILIZED || b.role().kind() != Role.Kind.CIVILIZED) {
			return false;
		}
		boolean bothHaveCivs = a.civId() != NO_CIV && b.civId() != NO_CIV;
		if (bothHaveCivs && a.civId() == b.civId()) {
			return false;
		}
		if (a.role() == Role.BANDIT || b.role() == Role.BANDIT) {
			// Two outlaws without a gang have no quarrel.
			return bothHaveCivs || a.role() != b.role();
		}
		Relation relation = bothHaveCivs ? diplomacy.between(a.civId(), b.civId()) : Relation.UNKNOWN;
		return switch (relation) {
			case WAR -> true;
			case PEACE -> false;
			case UNKNOWN -> a.role().isGoblinSide() != b.role().isGoblinSide();
		};
	}
}
