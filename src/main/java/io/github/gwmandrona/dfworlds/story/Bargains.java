package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.fortress.Deal;
import io.github.gwmandrona.dfworlds.fortress.Rank;
import io.github.gwmandrona.dfworlds.fortress.Work;
import io.github.gwmandrona.dfworlds.market.Ware;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** What a player's fortress and the traders who visit it have agreed on. The settlers hand over the goods by themselves. */
final class Bargains {
	private static final int BROKEN = -4;

	private final LivingWorld living;
	private final ServerLevel level;
	private final FortData data;
	private final BiConsumer<FortData.Fort, Forts.News> teller;

	Bargains(LivingWorld living, ServerLevel level, FortData data, BiConsumer<FortData.Fort, Forts.News> teller) {
		this.living = living;
		this.level = level;
		this.data = data;
		this.teller = teller;
	}

	static int most(FortData.Fort fort) { return (fort.noble == null ? Rank.NONE : fort.noble.rank).deals(); }

	/** True if this people has an agreement with the fortress, so that they are likelier to come. */
	static boolean isPartner(FortData.Fort fort, int civ) { return fort.deals.stream().anyMatch(d -> d.civ() == civ); }

	/** The fortress that these traders are visiting, if this player speaks for it. */
	FortData.Fort fortFor(ServerPlayer player, CaravanData.Caravan caravan) {
		return !caravan.isResting() || caravan.homeward ? null : data.at(caravan.market).filter(f -> player.getUUID().equals(f.overseer)).orElse(null);
	}

	/** What these traders would agree to, and have not yet. */
	List<Deal> offers(FortData.Fort fort, CaravanData.Caravan caravan) {
		return Deal.offers(living.caravans().peopleOf(caravan.home), caravan.seed).stream()
			.filter(offer -> fort.deals.stream().noneMatch(d -> d.civ() == caravan.civ && d.deal().given().equals(offer.given()) && d.deal().gotten().equals(offer.gotten())))
			.map(offer -> eager(offer, caravan)).toList();
	}

	/** Those who go without at home give more for it. */
	private Deal eager(Deal offer, CaravanData.Caravan caravan) {
		if (offer.given().equals(Work.ALE)) return offer;
		Ware ware = Stalls.wareOf(new ItemStack(Purse.item(offer.given())));
		return ware == null || !living.scarcity().isShort(caravan.home, ware) ? offer : new Deal(offer.given(), Math.max(1, offer.givenCount() * 2 / 3), offer.gotten(), offer.gottenCount());
	}

	/** False if there are as many deals as anyone would trust this place with. */
	boolean agree(FortData.Fort fort, CaravanData.Caravan caravan, Deal deal) {
		if (fort.deals.size() >= most(fort)) return false;
		int id = fort.deals.stream().mapToInt(FortData.Agreement::id).max().orElse(0) + 1;
		// Nobody has to have the goods ready on the day they shake hands.
		fort.deals.add(new FortData.Agreement(id, caravan.civ, deal, -1, -1));
		data.setDirty();
		return true;
	}

	void end(FortData.Fort fort, int id) {
		if (fort.deals.removeIf(d -> d.id() == id)) data.setDirty();
	}

	/** Exchanges goods with whoever waits by the bell. */
	void tick(FortData.Fort fort, Storeroom stores) {
		if (fort.deals.isEmpty() || stores.isEmpty()) return;
		for (CaravanData.Caravan caravan : living.caravans().all()) {
			if (caravan.market != fort.site || caravan.homeward || !caravan.isResting()) continue;
			fort.deals.replaceAll(agreed -> {
				Deal deal = agreed.deal();
				if (agreed.civ() != caravan.civ || agreed.served() == caravan.id || stores.count(deal.given()) < deal.givenCount()) return agreed;
				stores.take(deal.given(), deal.givenCount());
				deliver(fort, stores, deal.gotten(), deal.gottenCount());
				teller.accept(fort, new Forts.News("Your settlers gave the traders from " + living.caravans().nameOf(caravan.home) + " "
					+ Purse.describe(deal.given(), deal.givenCount()) + ", and got " + Purse.describe(deal.gotten(), deal.gottenCount()) + ".", ChatFormatting.GOLD));
				data.setDirty();
				return agreed.after(caravan.id, 0);
			});
		}
	}

	/** Into the stores, or beside the bell if they are full. */
	private void deliver(FortData.Fort fort, Storeroom stores, String item, int count) {
		BlockPos beside = fort.bell.above();
		for (int left = count; left > 0;) {
			ItemStack stack = new ItemStack(Purse.item(item));
			stack.setCount(Math.min(left, stack.getMaxStackSize()));
			left -= stack.getCount();
			ItemStack over = stores.put(stack);
			if (!over.isEmpty()) Block.popResource(level, beside, over);
		}
	}

	/** The traders leave, and may not have got what they came for. Nobody is blamed for what happens while the overseer is away. */
	void departing(CaravanData.Caravan caravan) {
		FortData.Fort fort = data.at(caravan.market).orElse(null);
		if (fort == null || fort.overseer == null || !(level.getPlayerByUUID(fort.overseer) instanceof ServerPlayer overseer)
			|| living.story().placeAt(overseer.getBlockX(), overseer.getBlockZ()).filter(p -> p.site().id() == fort.site).isEmpty()) return;
		for (FortData.Agreement agreed : List.copyOf(fort.deals)) {
			if (agreed.civ() != caravan.civ || agreed.served() == caravan.id) continue;
			FortData.Agreement after = agreed.after(caravan.id, agreed.missed() + 1);
			String goods = Purse.describe(agreed.deal().given(), agreed.deal().givenCount());
			fort.deals.replaceAll(d -> d == agreed ? after : d);
			if (after.missed() >= Deal.PATIENCE) {
				fort.deals.remove(after);
				Standing.change(overseer, caravan.civ, BROKEN);
				teller.accept(fort, new Forts.News("The traders from " + living.caravans().nameOf(caravan.home) + " have waited for " + goods + " in vain again. They want no more of this deal.", ChatFormatting.RED));
			} else if (after.missed() > 0) {
				teller.accept(fort, new Forts.News("The traders leave without the " + goods + " that you agreed on. They will ask once more.", ChatFormatting.RED));
			}
		}
		data.setDirty();
	}

	/** Such as "84 wheat for 4 lanterns". */
	static String describe(Deal deal) { return Purse.describe(deal.given(), deal.givenCount()) + " for " + Purse.describe(deal.gotten(), deal.gottenCount()); }

	/** What the overseer should know about a deal, and whether the goods are missing. */
	String note(FortData.Agreement agreed, Storeroom stores) {
		String who = "With " + Names.title(living.story().history().entityName(agreed.civ()));
		int there = stores.count(agreed.deal().given());
		return isShort(agreed, stores) ? "Only " + there + " in the stores. " + who : who;
	}

	static boolean isShort(FortData.Agreement agreed, Storeroom stores) { return stores.count(agreed.deal().given()) < agreed.deal().givenCount(); }
}
