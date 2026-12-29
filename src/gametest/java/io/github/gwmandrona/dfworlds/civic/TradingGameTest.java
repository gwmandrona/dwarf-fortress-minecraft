package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.loot.Finder;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.trade.Appraisal;
import io.github.gwmandrona.dfworlds.trade.Deals;
import io.github.gwmandrona.dfworlds.trade.Haggle;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.Place;
import io.github.gwmandrona.dfworlds.trade.Stall;
import io.github.gwmandrona.dfworlds.trade.Stock;
import io.github.gwmandrona.dfworlds.trade.TradePayloads;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.AABB;

/** Buys and sells in a real trading hall, and looks for ways to make money out of nothing. */
public class TradingGameTest {
	private static final int VILLAGERS = 12;

	/** The best price that anybody gets anywhere as long as there is no shortage. */
	private static double bestBid(ServerLevel level, ItemStack stack) {
		return Haggle.bid(Appraisal.of(level, stack).worth(), Haggle.Supply.USUAL, 1) * stack.getCount();
	}

	@GameTest(maxTicks = 100)
	public void nobodyGetsRichBetweenVillagersAndHalls(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel();
		Set<String> wrong = new TreeSet<>();
		BuiltInRegistries.VILLAGER_PROFESSION.listElements().forEach(profession -> {
			for (int i = 0; i < VILLAGERS; i++) {
				Villager villager = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 3, 1, 3);
				villager.setVillagerData(villager.getVillagerData().withProfession(profession).withLevel(1 + i % 5));
				Market.mint(villager.getOffers());
				for (MerchantOffer offer : villager.getOffers()) {
					ItemStack cost = offer.getItemCostA().itemStack(), result = offer.getResult();
					if (Mint.isCoin(cost)) {
						double also = offer.getItemCostB().map(c -> Appraisal.of(level, c.itemStack()).worth() * c.count()).orElse(0.0);
						double got = bestBid(level, result);
						if (Mint.worth(cost) * 0.8 + also < got) {
							wrong.add("Buy " + result + " for " + Mint.worth(cost) + ", and a hall pays " + got);
						}
					} else if (Mint.isCoin(result) && Stock.canHave(BuiltInRegistries.ITEM.getKey(cost.getItem()).toString())) {
						double paid = Haggle.ask(Appraisal.of(level, cost).worth(), null, Haggle.Supply.USUAL, 1) * offer.getItemCostA().count();
						if (paid < Mint.worth(result)) {
							wrong.add("Buy " + offer.getItemCostA().count() + " " + cost + " in a hall for " + paid + ", and a villager pays " + Mint.worth(result));
						}
					}
				}
				villager.discard();
			}
		});
		helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
		helper.succeed();
	}

	@GameTest
	public void tradersKnowWhatThingsAreWorth(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel();
		double sword = Appraisal.of(level, new ItemStack(Items.IRON_SWORD)).worth();
		ItemStack worn = new ItemStack(Items.IRON_SWORD);
		worn.setDamageValue(worn.getMaxDamage() - 1);
		helper.assertTrue(sword > 0 && Appraisal.of(level, worn).worth() < sword * 0.4, "Worn swords cost as much");
		helper.assertTrue(Appraisal.of(level, Workmanship.mark(new ItemStack(Items.IRON_SWORD), Quality.MASTERWORK, "")).worth() == 2 * sword, "Nobody sees good work");
		double before = sword;
		for (Tier tier : List.of(Tier.FINE, Tier.RARE, Tier.STORIED)) {
			for (int i = 0; i < 20; i++) {
				ItemStack find = Loot.stack(level, helper.absolutePos(BlockPos.ZERO), Finder.of(tier, new Random(i)), new Random(i));
				Appraisal.Value value = Appraisal.of(level, find);
				helper.assertTrue(value.refusal().isEmpty() && value.worth() > 0, "Nobody wants " + find);
				if (find.getMaxStackSize() == 1 && find.isDamageableItem()) {
					helper.assertTrue(value.isRare() && value.isDear() && value.worth() > before, find + " is worth " + value);
				}
			}
			before = switch (tier) {
				case FINE -> 180;
				default -> 750;
			};
		}
		for (ItemStack junk : List.of(Mint.pouch(50), new ItemStack(Items.WRITTEN_BOOK), new ItemStack(Items.BARRIER))) {
			helper.assertTrue(!Appraisal.of(level, junk).refusal().isEmpty(), "Somebody buys " + junk);
		}
		// Most of what can be picked up can be sold.
		List<String> worthless = BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(s -> !s.isEmpty() && Appraisal.of(level, s).worth() <= 0).map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList();
		helper.assertTrue(worthless.size() < BuiltInRegistries.ITEM.size() / 4, worthless.size() + " without a price: " + worthless);
		helper.succeed();
	}

	private static TradePayloads.Show act(ServerPlayer player, Place place, int trader, TradePayloads.Deal deal, int id, int count, int price, String notice) {
		return Deals.view(player, place, trader, null, Deals.act(player, place, new TradePayloads.Act(trader, deal, id, count, price, notice)));
	}

	/**
	 * Other tests use the same towns, and some raise them high above the land. Whoever works up there, or came today and was
	 * sent away with everybody else, would keep others from coming. Only for tests that run apart.
	 */
	private static void hireAnew(GameTestHelper helper, ServerLevel level, AABB inside) {
		AABB column = new AABB(inside.minX, level.getMinY(), inside.minZ, inside.maxX, level.getMaxY(), inside.maxZ);
		level.getDataStorage().set(CivicData.TYPE, new CivicData());
		helper.onEachTick(() -> {
			List<Villager> strays = level.getEntitiesOfClass(Villager.class, column, v -> (Traders.isTrader(v) || Bankers.isBanker(v)) && !inside.contains(v.position()));
			if (!strays.isEmpty()) {
				strays.forEach(Villager::discard);
				level.getDataStorage().set(CivicData.TYPE, new CivicData());
			}
		});
	}

	/** Runs apart, because it forgets who works in the towns, and because the test of the bank lets go of the same ground. */
	@GameTest(maxTicks = 3000, environment = "dfworlds-test:civic_hall")
	public void aHallTradesInEverything(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = CivicGameTest.export(helper);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		Town town = story.places().stream().flatMap(p -> Town.of(level, story, p.site().id()).stream()).filter(t -> !t.race().equals("GOBLIN") && Traders.hallOf(t) != null).findFirst().orElseThrow();
		StoryLevel.PlacedPlot hall = Traders.hallOf(town);
		helper.assertTrue(hall.plot().use() == TownPlan.Use.TRADE, "No hall");
		BlockPos middle = hall.at(0, 1, 3);
		ServerPlayer player = CivicGameTest.enter(helper, level, middle);
		List<ChunkPos> around = ChunkPos.rangeClosed(ChunkPos.containing(middle), 3).toList();
		around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true));
		AABB inside = new AABB(middle).inflate(40, 30, 40);
		hireAnew(helper, level, inside);
		// As if all of them felt like a stroll through town, all the time.
		helper.onEachTick(() -> level.getEntitiesOfClass(Villager.class, inside, v -> (Traders.isTrader(v) || Bankers.isBanker(v)) && v.hasHome())
			.forEach(v -> v.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(middle, 0.6F, 0))));
		helper.succeedWhen(() -> {
			helper.assertTrue(helper.getTick() > 200, "They had no time to walk off yet");
			List<Villager> traders = level.getEntitiesOfClass(Villager.class, inside, Traders::isTrader), bankers = level.getEntitiesOfClass(Villager.class, inside, Bankers::isBanker);
			helper.assertTrue(traders.size() == Stall.ALL.size() && bankers.size() == 1, traders.size() + " traders and " + bankers.size() + " bankers in " + town.place().site());
			for (Villager trader : traders) {
				helper.assertTrue(trader.getHomePosition().closerThan(trader.blockPosition(), 4) && !trader.isInWall() && hall.contains(trader.getX(), trader.getY(), trader.getZ()),
					trader.getName().getString() + " is at " + trader.blockPosition() + " and not at " + trader.getHomePosition());
			}
			helper.assertTrue(hall.contains(bankers.getFirst().getX(), bankers.getFirst().getY(), bankers.getFirst().getZ()), "The bank is elsewhere");
			List<BlockPos> signs = Traders.signsOf(hall);
			helper.assertTrue(signs.size() == 12 && signs.stream().allMatch(s -> level.getBlockEntity(s) instanceof SignBlockEntity sign && sign.isWaxed()), "The notice boards are not in use");

			int seller = traders.getFirst().getId();
			Place place = new Place(level, story, town.id(), town.race(), hall.plot().name(), true);
			TradePayloads.Show show = Deals.view(player, place, seller, Stall.FOOD, "");
			for (Stall stall : Stall.ALL) {
				helper.assertTrue(show.goods().stream().filter(g -> g.stall() == stall).count() > 2, "Too little at " + stall + ": " + show.goods());
			}
			helper.assertTrue(!show.notices().isEmpty(), "Nobody asks for anything");
			String title = String.join(" ", ((SignBlockEntity) level.getBlockEntity(signs.getFirst())).getText(SignTextSlot.FRONT).getMessages(false).stream().map(c -> c.getString()).toList());
			helper.assertTrue(title.startsWith(show.notices().getFirst().title().substring(0, 5)), "The sign says: " + title);

			player.getInventory().clearContent();
			Money.take(player, Money.of(player));
			TradePayloads.Good bread = show.goods().stream().filter(g -> g.stall() == Stall.METALS && g.count() > 3).findFirst().orElseThrow();
			int cost = Haggle.cost(bread.ask(), 3);
			act(player, place, seller, TradePayloads.Deal.BUY, bread.id(), 3, cost, "");
			helper.assertTrue(player.getInventory().isEmpty(), "Bought with nothing");
			Money.give(player, cost + 7);
			act(player, place, seller, TradePayloads.Deal.BUY, bread.id(), 3, cost - 1, "");
			helper.assertTrue(player.getInventory().isEmpty(), "Bought for another price");
			show = act(player, place, seller, TradePayloads.Deal.BUY, bread.id(), 3, cost, "");
			helper.assertValueEqual(7, Money.of(player), "coins left");
			helper.assertTrue(player.getInventory().countItem(bread.one().getItem()) == 3, "Got something else");
			helper.assertTrue(show.goods().stream().anyMatch(g -> g.id() == bread.id() && g.count() == bread.count() - 3), "It is still for sale");

			// And back again, for less.
			TradePayloads.Bid bid = show.bids().getFirst();
			int pay = Haggle.pay(bid.bid() * 3, show.sold(), true);
			show = act(player, place, seller, TradePayloads.Deal.SELL, bid.slot(), 3, pay, "");
			helper.assertTrue(pay > 0 && pay < cost && Money.of(player) == 7 + pay && player.getInventory().isEmpty(), "Paid " + cost + " and got " + pay);
			helper.assertTrue(show.goods().stream().anyMatch(g -> g.id() == bread.id() && g.count() == bread.count()), "It is not for sale again");

			// A hall gets tired of the same player's harvest.
			player.addItem(new ItemStack(Items.WHEAT, 64));
			player.addItem(new ItemStack(Items.IRON_BLOCK, 64));
			show = Deals.view(player, place, seller, Stall.FOOD, "");
			int slot = player.getInventory().findSlotMatchingItem(new ItemStack(Items.IRON_BLOCK));
			TradePayloads.Bid iron = show.bids().stream().filter(b -> b.slot() == slot).findFirst().orElseThrow();
			int all = Haggle.pay(iron.bid() * 64, show.sold(), true), one = Haggle.pay(iron.bid(), show.sold(), true);
			helper.assertTrue(all < 32 * one, "One brings " + one + " and 64 bring " + all);
			show = act(player, place, seller, TradePayloads.Deal.SELL, slot, 64, all, "");
			helper.assertTrue(show.sold() >= all, "Nobody remembers: " + show.sold());

			// Animals come on a lead, and leave on one.
			TradePayloads.Good animal = show.goods().stream().filter(g -> !g.name().isEmpty()).findFirst().orElseThrow();
			Money.give(player, 1000);
			int before = Money.of(player);
			show = act(player, place, seller, TradePayloads.Deal.BUY, animal.id(), 1, Haggle.cost(animal.ask(), 1), "");
			helper.assertTrue(show.beasts().size() == 1 && Money.of(player) < before, "No " + animal.name() + ": " + show.answer());
			Cow cow = EntityTypes.COW.create(level, null, player.blockPosition(), net.minecraft.world.entity.EntitySpawnReason.EVENT, false, false);
			level.addFreshEntity(cow);
			cow.setLeashedTo(player, true);
			show = Deals.view(player, place, seller, Stall.FOOD, "");
			TradePayloads.Beast led = show.beasts().stream().filter(b -> b.entityId() == cow.getId()).findFirst().orElseThrow();
			show = act(player, place, seller, TradePayloads.Deal.SELL_BEAST, cow.getId(), 1, led.pay(), "");
			helper.assertTrue(led.pay() == 0 ? cow.isAlive() : cow.isRemoved(), "The cow is still here: " + show.answer());
			cow.discard();
			level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, inside, m -> m.isLeashed() && m.getLeashHolder() == player).forEach(m -> m.discard());

			// The board.
			Notice quest = show.notices().stream().filter(n -> n.state() == Notice.State.OPEN).findFirst().orElseThrow();
			show = act(player, place, -1, TradePayloads.Deal.PROMISE, 0, 1, 0, quest.id());
			helper.assertTrue(show.goods().isEmpty() && show.notices().stream().anyMatch(n -> n.id().equals(quest.id()) && n.state() == Notice.State.TAKEN), "Not promised: " + show);
			helper.assertTrue(!quest.pay().isEmpty(), "Nobody pays");
			helper.assertTrue(Deals.act(player, place, new TradePayloads.Act(-1, TradePayloads.Deal.PROMISE, 0, 1, 0, "quest:nothing")).startsWith("That is no longer"), "Promised nothing");

			around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), false));
			player.level().getServer().getPlayerList().remove(player);
		});
	}

	/** Runs apart, because it forgets who works in the towns. */
	@GameTest(maxTicks = 3000, environment = "dfworlds-test:civic_small")
	public void aSmallPlaceHasOneTrader(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = CivicGameTest.export(helper);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		Town town = story.places().stream().filter(p -> !p.plan().underground()).flatMap(p -> Town.of(level, story, p.site().id()).stream())
			.filter(t -> !t.race().equals("GOBLIN") && Traders.hallOf(t) == null).findFirst().orElseThrow();
		BlockPos middle = new BlockPos(town.place().centerX(), town.place().gateY() + 1, town.place().centerZ());
		ServerPlayer player = CivicGameTest.enter(helper, level, middle);
		List<ChunkPos> around = ChunkPos.rangeClosed(ChunkPos.containing(middle), 5).toList();
		around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true));
		AABB inside = new AABB(middle).inflate(100, 60, 100);
		hireAnew(helper, level, inside);
		helper.succeedWhen(() -> {
			List<Villager> traders = level.getEntitiesOfClass(Villager.class, inside, Traders::isTrader), bankers = level.getEntitiesOfClass(Villager.class, inside, Bankers::isBanker);
			helper.assertTrue(traders.size() == 1 && bankers.size() == 1, traders + " and " + bankers + " in " + town.place().site());
			helper.assertTrue(!traders.getFirst().getHomePosition().equals(bankers.getFirst().getHomePosition()), "They stand in each other's way");
			TradePayloads.Show show = Deals.view(player, new Place(level, story, town.id(), town.race(), "The trader", false), traders.getFirst().getId(), null, "");
			helper.assertTrue(show.goods().size() > 8 && show.goods().stream().noneMatch(g -> g.stall() == Stall.RARITIES), "For sale: " + show.goods());
			around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), false));
			player.level().getServer().getPlayerList().remove(player);
		});
	}

	@GameTest
	public void noticesFitOnSigns(GameTestHelper helper) {
		for (Notice notice : List.of(new Notice("a", "Slay Urist the Everlasting Doom of Mountains and Rivers", "", "12 silver, and your pick of three things", Notice.State.OPEN),
			new Notice("b", "Food wanted", "", "", Notice.State.NEWS))) {
			List<String> lines = Traders.linesOf(notice);
			helper.assertTrue(lines.size() == 4 && lines.stream().allMatch(l -> l.length() <= 18), "Too much: " + lines);
		}
		helper.assertTrue(Coins.words(12).equals("1 silver and 2 copper"), Coins.words(12));
		helper.succeed();
	}
}
