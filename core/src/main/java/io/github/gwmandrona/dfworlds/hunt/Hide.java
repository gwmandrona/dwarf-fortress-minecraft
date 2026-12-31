package io.github.gwmandrona.dfworlds.hunt;

/** How a body stands up to blades, points and heavy things. It is the same in every world, and can be seen by looking closely. */
public enum Hide {
	SOFT(1, 1, 1, "Its skin is thin. Any weapon will do."),
	FUR(1, 1.2, 0.9, "Fur and fat soften heavy blows. A spear or an arrow goes deep."),
	SCALE(0.8, 1.25, 1, "Blades slide off its scales. A point finds the way between them."),
	SHELL(0.85, 0.85, 1.35, "Its shell turns blades and points. Something heavy, like a mace or even a shovel, cracks it."),
	BONE(0.95, 0.65, 1.4, "Arrows and spears go between the bones. Something heavy, like a mace or even a shovel, breaks them."),
	ROT(1.2, 0.8, 1, "Points do little to it, because it does not bleed. A blade takes it apart."),
	OOZE(1.2, 0.7, 0.8, "It closes around points and gives way to heavy blows. Cut it."),
	SHADE(1, 1, 1, "There is hardly a body to hit. No weapon is better than another."),
	/** What it is made of decides, and the beast itself knows how. */
	HARD(1, 1, 1, "Its body is no flesh.");

	/** What a weapon does. */
	public enum Blow { CUT, PIERCE, CRUSH, OTHER }

	private final double cut, pierce, crush;
	private final String words;

	Hide(double cut, double pierce, double crush, String words) {
		this.cut = cut;
		this.pierce = pierce;
		this.crush = crush;
		this.words = words;
	}

	/** How much of a blow gets through. */
	public double against(Blow blow) {
		return switch (blow) {
			case CUT -> cut;
			case PIERCE -> pierce;
			case CRUSH -> crush;
			case OTHER -> 1;
		};
	}

	public String words() { return words; }
}
