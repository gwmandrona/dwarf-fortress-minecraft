package io.github.gwmandrona.dfworlds.trade;

/** Trading halls: what goods are worth, what traders have, and the notice boards. The traders themselves are townspeople, see the civic package. Called once when the mod starts. */
public final class TradingModule {
	private TradingModule() {
	}

	public static void init() {
		TradePayloads.register();
		Appraisal.init();
	}
}
