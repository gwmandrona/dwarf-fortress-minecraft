package io.github.gwmandrona.dfworlds.smithing;

import net.fabricmc.fabric.api.item.v1.ItemComponentTooltipProviderRegistry;

/** Metals, and how well things are made of them. Called once when the mod starts, before anything that asks for a block. */
public final class SmithingModule {
	private SmithingModule() {
	}

	public static void init() {
		Metals.init();
		Veins.init();
		Blows.init();
		Melting.init();
		// The last one that is added stands first.
		ItemComponentTooltipProviderRegistry.addFirst(Chronicle.TYPE);
		ItemComponentTooltipProviderRegistry.addFirst(Traits.TYPE);
		ItemComponentTooltipProviderRegistry.addFirst(Cast.TYPE);
		ItemComponentTooltipProviderRegistry.addFirst(Workmanship.TYPE);
	}
}
