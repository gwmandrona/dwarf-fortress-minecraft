package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import java.util.Set;

/** Kinds of beasts that have something in common. Saved by name, so never rename one. */
public enum Clan {
	GAME("Game", false),
	PREDATORS("Predators", false),
	VERMIN("Vermin", false),
	SEA("The sea", false),
	UNDEAD("The dead", true, Virtue.BLOOD, Virtue.TIDE),
	NIGHT("Night creatures", true),
	DEEP("The deep", true),
	GIANTS("Giants", true),
	WYRMS("Wyrms", true),
	FIRE("Fire", true, Virtue.EMBER),
	/** There is only one of each, and no two share a weakness. */
	LONE("One of a kind", true);

	private final String title;
	private final boolean dreadsMetal;
	private final Set<Virtue> shrugsOff;

	Clan(String title, boolean dreadsMetal, Virtue... shrugsOff) {
		this.title = title;
		this.dreadsMetal = dreadsMetal;
		this.shrugsOff = Set.of(shrugsOff);
	}

	public String title() { return title; }
	/** What is natural fears no metal. */
	public boolean dreadsMetal() { return dreadsMetal; }
	/** What can never be its weakness, because it makes no sense. */
	Set<Virtue> shrugsOff() { return shrugsOff; }
}
