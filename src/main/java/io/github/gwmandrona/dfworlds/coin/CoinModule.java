package io.github.gwmandrona.dfworlds.coin;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.AbstractVillager;

/** Coins, purses, and what enemies leave behind. Called once when the mod starts. */
public final class CoinModule {
	private CoinModule() {
	}

	/** Items have to be known before anything asks for one. */
	public static void initItems() {
		Mint.init();
		Money.init();
		Market.init();
	}

	public static void init() {
		Loot.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(player -> {
			// Builders may want to hold a coin.
			if (!player.isCreative() && player.isAlive()) {
				Money.gather(player);
			}
		}));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!level.isClientSide() && entity instanceof AbstractVillager trader && trader.isAlive() && !trader.isBaby() && !trader.isTrading()) {
				Market.prepare(trader, trader.getOffers());
			}
			return InteractionResult.PASS;
		});
	}
}
