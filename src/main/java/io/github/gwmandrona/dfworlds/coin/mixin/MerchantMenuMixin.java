package io.github.gwmandrona.dfworlds.coin.mixin;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Choosing a trade lays out coins from the purse, with the right change, and puts back those that are not needed. */
@Mixin(MerchantMenu.class)
abstract class MerchantMenuMixin implements Money.Counter {
	@Shadow
	@Final
	private Merchant trader;
	@Shadow
	@Final
	private MerchantContainer tradeContainer;

	@Shadow
	public abstract MerchantOffers getOffers();

	@Override
	public void dfworlds$clear(ServerPlayer player) {
		for (int slot = 0; slot < 2; slot++) {
			ItemStack laid = tradeContainer.getItem(slot);
			if (Mint.isCoin(laid)) {
				tradeContainer.setItem(slot, ItemStack.EMPTY);
				Money.give(player, Mint.worth(laid));
			}
		}
	}

	@Inject(method = "tryMoveItems", at = @At("HEAD"))
	private void dfworlds$putBack(int choice, CallbackInfo info) {
		if (trader.getTradingPlayer() instanceof ServerPlayer player) {
			dfworlds$clear(player);
		}
	}

	@Inject(method = "tryMoveItems", at = @At("TAIL"))
	private void dfworlds$layOut(int choice, CallbackInfo info) {
		if (!(trader.getTradingPlayer() instanceof ServerPlayer player) || choice < 0 || choice >= getOffers().size()) {
			return;
		}
		MerchantOffer offer = getOffers().get(choice);
		dfworlds$fill(player, 0, offer.getCostA());
		dfworlds$fill(player, 1, offer.getCostB());
	}

	private void dfworlds$fill(ServerPlayer player, int slot, ItemStack price) {
		Coins.Coin coin = Mint.coinOf(price);
		if (coin == null || !tradeContainer.getItem(slot).isEmpty()) {
			return;
		}
		// Enough for several, as Minecraft does it with other things.
		int times = Math.min(Coins.STACK, Money.of(player) / coin.worth()) / price.getCount();
		int count = times * price.getCount();
		if (count > 0 && Money.take(player, count * coin.worth())) {
			tradeContainer.setItem(slot, new ItemStack(Mint.item(coin), count));
		}
	}

	@Inject(method = "removed", at = @At("HEAD"))
	private void dfworlds$takeBack(Player player, CallbackInfo info) {
		if (player instanceof ServerPlayer customer && customer.isAlive()) {
			dfworlds$clear(customer);
		}
	}
}
