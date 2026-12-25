package io.github.gwmandrona.dfworlds.beast;

/** The body plan of a one-of-a-kind beast. The sizes are those of what can be hit, in blocks, before {@link Size}. */
public enum Shape {
	HUMANOID(1.5, 3.3, 2, 1, true),
	QUADRUPED(1.9, 2.3, 2, 1.1, false),
	LIZARD(1.9, 1.5, 2, 1, false),
	THEROPOD(1.7, 2.9, 2, 1.15, false),
	BIRD(1.6, 2.7, 2, 1.1, false),
	SERPENT(1.7, 1.9, 2, 1.1, false),
	WORM(1.7, 1.6, 0, 0.85, false),
	SNAIL(1.9, 2, 2, 0.7, false),
	FROG(1.9, 1.7, 2, 1, false),
	SPIDER(2.2, 1.5, 8, 1.15, false),
	INSECT(1.9, 1.6, 2, 1.1, false),
	SCORPION(2.1, 1.4, 4, 1.05, true),
	CRAB(2.2, 1.5, 2, 0.95, true),
	TENTACLED(1.8, 2.4, 2, 0.9, true),
	BLOB(2.1, 1.9, 0, 0.8, false);

	private final double width;
	private final double height;
	private final int eyes;
	private final double pace;
	private final boolean grasps;

	Shape(double width, double height, int eyes, double pace, boolean grasps) {
		this.width = width;
		this.height = height;
		this.eyes = eyes;
		this.pace = pace;
		this.grasps = grasps;
	}

	public double width() { return width; }
	public double height() { return height; }
	/** How many eyes one like this has if nothing is said about them. */
	public int eyes() { return eyes; }
	/** How fast it is, compared with the others. */
	public double pace() { return pace; }
	/** True if it has something to hold things with. The export says of each beast if it does. */
	public boolean grasps() { return grasps; }
}
