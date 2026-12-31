package io.github.gwmandrona.dfworlds.rune;

/** What carved runes are filled with, one for each rune. Saved by name, so never rename one. */
public enum Inlay {
	LAPIS("minecraft:lapis_lazuli", "Lapis", 1, 1, "Plain and cheap."),
	GOLD("minecraft:gold_ingot", "Gold", 1, 0.5, "The runes ask for half the price."),
	ICHOR("dfworlds:beast_ichor", "Beast ichor", 1.35, 1, "A third stronger. From great beasts.");

	private final String item, title, words;
	private final double force, cost;

	Inlay(String item, String title, double force, double cost, String words) {
		this.item = item;
		this.title = title;
		this.force = force;
		this.cost = cost;
		this.words = words;
	}

	public String item() { return item; }

	public String title() { return title; }

	public double force() { return force; }

	/** How much of the usual price the runes ask for. */
	public double cost() { return cost; }

	public String words() { return words; }
}
