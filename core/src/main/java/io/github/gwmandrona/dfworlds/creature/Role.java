package io.github.gwmandrona.dfworlds.creature;

/** What a vanilla mob stands for in a Dwarf Fortress world. */
public enum Role {
	CITIZEN(Kind.CIVILIZED, true),
	GUARD(Kind.CIVILIZED, false),
	GOBLIN(Kind.CIVILIZED, true),
	/** An outlaw, hostile to everyone outside the gang. */
	BANDIT(Kind.CIVILIZED, true),
	/** Fights for a human, dwarven or elven civilization away from home, and leaves neutral players alone. */
	SOLDIER(Kind.CIVILIZED, true),
	TROLL(Kind.CIVILIZED, false),
	UNDEAD(Kind.UNDEAD, false),
	/** A megabeast or other named monster, hostile to every people. */
	BEAST(Kind.BEAST, false),
	PREDATOR(Kind.PREDATOR, true),
	GRAZER(Kind.GRAZER, true),
	/** A thief. It has its own way of running, so {@link Morale} does not apply. */
	KOBOLD(Kind.THIEF, false);

	public enum Kind { CIVILIZED, UNDEAD, BEAST, PREDATOR, GRAZER, THIEF }

	private final Kind kind;
	private final boolean losesNerve;

	Role(Kind kind, boolean losesNerve) {
		this.kind = kind;
		this.losesNerve = losesNerve;
	}

	public Kind kind() {
		return kind;
	}

	/** Whether {@link Morale} applies. Guards, undead, trolls and beasts fight to the end. */
	public boolean losesNerve() {
		return losesNerve;
	}

	public boolean isGoblinSide() {
		return this == GOBLIN || this == TROLL;
	}
}
