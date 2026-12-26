package io.github.gwmandrona.dfworlds.fortress;

/** What a player can have done with an area they mark. */
public enum PlanKind {
	DIG("Dig out", "Miners dig out everything from the two corners inwards. Click the ground for a pit, or a slope for a tunnel.", "How deep", 1, 3, 32),
	STAIRS("Dig stairs down", "Miners cut stairs into the ground, from the first corner towards the second, one block down with each step.", "", 1, 1, 1),
	HOUSE("House", "A room with walls, a pitched roof, a door and light. With logs and glass in your stores it gets posts, beams and windows. Put furniture in it, and it is a room of your fortress.", "Walls how high", 2, 3, 8),
	WALLS("Walls", "Walls around the area, or one straight wall if it is one block wide.", "How high", 1, 3, 12),
	FLOOR("Floor", "One layer in place of the ground you clicked. It also closes holes, and makes a bridge.", "", 1, 1, 1),
	FILL("Fill up", "A solid block of it, from the lower corner upwards.", "How high", 1, 1, 12),
	FELL("Fell trees", "Woodcutters fell the trees whose trunks stand in the area.", "", 1, 1, 1);

	private final String title;
	private final String about;
	private final String sizeName;
	private final int smallest;
	private final int usual;
	private final int largest;

	PlanKind(String title, String about, String sizeName, int smallest, int usual, int largest) {
		this.title = title;
		this.about = about;
		this.sizeName = sizeName;
		this.smallest = smallest;
		this.usual = usual;
		this.largest = largest;
	}

	public String title() {
		return title;
	}

	public String about() {
		return about;
	}

	/** What the player can choose about its size, or an empty string if the corners say it all. */
	public String sizeName() {
		return sizeName;
	}

	public int smallest() {
		return smallest;
	}

	public int usual() {
		return usual;
	}

	public int largest() {
		return largest;
	}

	/** True if the player chooses what it is made of. */
	public boolean isBuilt() {
		return this == HOUSE || this == WALLS || this == FLOOR || this == FILL;
	}

	/** Who does it. */
	public Job job(String material) {
		return switch (this) {
			case DIG, STAIRS -> Job.MINER;
			case FELL -> Job.WOODCUTTER;
			default -> isWood(material) ? Job.CARPENTER : Job.MASON;
		};
	}

	/** True for what carpenters build with. */
	public static boolean isWood(String material) {
		return material.endsWith("_planks") || material.endsWith("_log") || material.endsWith("_wood") || material.endsWith("_stem") || material.endsWith("_hyphae")
			|| material.endsWith("bamboo_block") || material.equals("bamboo_mosaic");
	}
}
