package io.github.gwmandrona.dfworlds.coin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** Trades for coins. Townspeople know Minecraft's trades, which are for emeralds, so those are changed before anyone sees them. */
public final class Market {
	private static final int DAY = 24_000;

	/** What a player earned by selling on one day, by town. -1 stands for the open road. */
	private record Sales(long day, Map<Integer, Integer> earned) {
		private static final Codec<Sales> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("day").forGetter(Sales::day),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.INT).fieldOf("earned").forGetter(Sales::earned)
		).apply(i, Sales::new));
	}

	private static final AttachmentType<Sales> HALL_SALES = AttachmentRegistry.create(Mint.id("hall_sales"), builder -> builder.persistent(Sales.CODEC).copyOnDeath());
	private static final AttachmentType<Sales> SALES = AttachmentRegistry.create(Mint.id("sales"), builder -> builder.persistent(Sales.CODEC).copyOnDeath());

	private Market() {
	}

	static void init() {
	}

	/** A price in coins of one kind. */
	public static ItemCost cost(int copper) {
		Coins.Pile price = Coins.price(copper);
		return new ItemCost(Mint.item(price.coin()), price.count());
	}

	/** What a trader pays, as coins of one kind. */
	public static ItemStack pay(int copper) {
		return Mint.coins(Coins.price(copper), "");
	}

	/** Turns every offer for emeralds into one for coins, and leaves the others alone. The order stays. */
	public static void mint(MerchantOffers offers) {
		offers.replaceAll(offer -> {
			boolean sells = offer.getItemCostA().itemStack().is(Items.EMERALD), buys = offer.getResult().is(Items.EMERALD);
			if (sells == buys) {
				return offer;
			}
			ItemCost cost = sells ? cost(offer.getItemCostA().count() * Prices.GOODS_COPPER) : offer.getItemCostA();
			ItemStack result = sells ? offer.getResult() : pay(offer.getResult().getCount() * Prices.LOAD_COPPER);
			int most = sells ? offer.getMaxUses() : Math.min(offer.getMaxUses(), Prices.LOADS);
			return new MerchantOffer(cost, offer.getItemCostB(), result, Math.min(offer.getUses(), most), most, offer.getXp(), offer.getPriceMultiplier(), offer.getDemand());
		});
	}

	/** Called before a townsperson's own discounts are worked out. */
	public static void prepare(Entity trader, MerchantOffers offers) {
		if (trader.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level)) {
			mint(offers);
		}
	}

	/** A town that a player has filled with their harvest today wants more of it for the same money. */
	public static void glut(Player player, Iterable<MerchantOffer> offers) {
		if (!(player instanceof ServerPlayer seller)) {
			return;
		}
		int sold = salesOf(seller, SALES).earned().getOrDefault(placeOf(seller), 0);
		for (MerchantOffer offer : offers) {
			if (Mint.isCoin(offer.getResult())) {
				offer.addToSpecialPriceDiff(Prices.glut(offer.getBaseCostA().getCount(), sold));
			}
		}
	}

	public static void traded(Player player, MerchantOffer offer) {
		if (player instanceof ServerPlayer seller && Mint.isCoin(offer.getResult())) {
			earned(seller, SALES, placeOf(seller), Mint.worth(offer.getResult()));
		}
	}

	/** Copper that a player got from the traders of a town today. */
	public static int soldInHall(ServerPlayer player, int site) {
		return salesOf(player, HALL_SALES).earned().getOrDefault(site, 0);
	}

	public static void earnedInHall(ServerPlayer player, int site, int copper) {
		earned(player, HALL_SALES, site, copper);
	}

	private static void earned(ServerPlayer seller, AttachmentType<Sales> where, int site, int copper) {
		Sales today = salesOf(seller, where);
		Map<Integer, Integer> earned = new HashMap<>(today.earned());
		earned.merge(site, copper, Coins::add);
		seller.setAttached(where, new Sales(today.day(), Map.copyOf(earned)));
	}

	private static Sales salesOf(ServerPlayer player, AttachmentType<Sales> where) {
		long day = Math.floorDiv(player.level().getDefaultClockTime(), (long) DAY);
		return Optional.ofNullable(player.getAttached(where)).filter(sales -> sales.day() == day).orElseGet(() -> new Sales(day, Map.of()));
	}

	private static int placeOf(ServerPlayer player) {
		return StoryModule.storyOf(player.level()).flatMap(story -> story.placeAt(player.getBlockX(), player.getBlockZ())).map(place -> place.site().id()).orElse(-1);
	}
}
