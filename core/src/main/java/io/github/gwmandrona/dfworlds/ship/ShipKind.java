package io.github.gwmandrona.dfworlds.ship;

/**
 * The ships that shipwrights build.
 *
 * @see io.github.gwmandrona.dfworlds.building.Shipyard
 */
public enum ShipKind {
	CUTTER("Cutter", "A small, quick boat with one mast and room for two barrels. It goes almost anywhere.", 15, 2, 2, 250, 60, 0.52, 2),
	COG("Cog", "A round trading ship with a hold for eight barrels, a cabin for the captain and a ballista in the bow.", 25, 4, 4, 1_200, 160, 0.42, 4),
	CARRACK("Carrack", "Three masts, two castles, four ballistas and a deep hold. Pirates think twice.", 39, 5, 5, 4_000, 320, 0.47, 8);

	public final String title, about;
	/** Blocks from stern to bow, without the bowsprit. */
	public final int length;
	/** Blocks from the middle to the side. */
	public final int half;
	/** Rows of the hull below the deck. */
	public final int draft;
	/** Rows of the hull above the water, not counting the deck. */
	public int lift() { return this == CUTTER ? 0 : 1; }

	/** In silver. */
	public final int silver;
	/** How much the hull can take. */
	public final int strength;
	/** Blocks a tick with all sails set. */
	public final double speed;
	/** People who work on one that trades or robs, the captain not counted. */
	public final int crew;

	ShipKind(String title, String about, int length, int half, int draft, int silver, int strength, double speed, int crew) {
		this.title = title;
		this.about = about;
		this.length = length;
		this.half = half;
		this.draft = draft;
		this.silver = silver;
		this.strength = strength;
		this.speed = speed;
		this.crew = crew;
	}
}
