package io.github.gwmandrona.dfworlds.ship;

/** Ships, harbors and those who sail. Called once when the mod starts. */
public final class ShipModule {
	private ShipModule() {}

	/** Has to come before anything asks for a block of the terrain. */
	public static void initBlocks() { ShipBlocks.init(); }

	public static void init() {
		Ship.init();
		Bolt.init();
		ShipPayloads.register();
		ShipCommand.init();
		SeaTrade.init();
		Harbormaster.init();
	}
}
