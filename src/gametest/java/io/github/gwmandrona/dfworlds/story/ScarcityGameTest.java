package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;

/** Lets towns run short of things, and helps them. */
public class ScarcityGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static MerchantOffer offer(ItemLike cost, int count, ItemLike result) {
		return new MerchantOffer(new ItemCost(cost, count), new ItemStack(result), 12, 1, 0);
	}

	private static Answer say(MoodGameTest.Scene scene, HistoricalFigure speaker, int site, String id) {
		return scene.living().scarcity().answer(scene.player(), speaker, site, "want." + id);
	}

	private static boolean offers(Answer answer, String id) { return answer.replies().stream().anyMatch(r -> r.id().startsWith("want." + id)); }

	@GameTest(environment = "dfworlds-test:scarcity", maxTicks = 600)
	public void aHungryTownShowsItAndCanBeFed(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "hamlet");
		ServerLevel level = scene.level();
		level.getDataStorage().set(ScarcityData.TYPE, new ScarcityData());
		level.getGameRules().set(HistoryRules.SHORTAGES, true, level.getServer());
		ServerPlayer player = scene.player();
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			LivingWorld living = scene.living();
			Scarcity scarcity = living.scarcity();
			StoryLevel.PlacedSite town = scene.town();
			int site = town.site().id();
			HistoricalFigure speaker = living.story().residents().of(site).getFirst();
			// The shops, which the scene leaves out.
			for (StoryLevel.PlacedPlot plot : living.story().plotsOf(site)) {
				for (int[] at : Builder.barrels(plot.plot())) {
					BlockPos pos = plot.at(at[0], at[1], at[2]);
					level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
					for (Goods.Stack goods : Goods.barrel(plot.plot().use(), Goods.peopleOf(living.story().history(), town.site()), pos.asLong())) Stores.put((Container) level.getBlockEntity(pos), Stores.item(goods));
				}
			}
			int stocked = food(level, living.story(), site);
			BlockPos sign = new BlockPos(town.centerX() - 5, town.gateY() + 1, town.centerZ());
			for (BlockPos pos : BlockPos.betweenClosed(sign.offset(-1, 0, -1), sign.offset(0, 1, 1))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			scarcity.update(living.story(), town);
			check(level.getBlockState(sign).isAir() && scarcity.answer(player, speaker, site, "want.ask").replies() == null, "They want something already");

			check(living.runShort(site, Ware.FOOD), "Nothing is short");
			Shortage began = living.shortageAt(site).orElseThrow();
			check(began.cause() == Cause.HARVEST && began.left() == began.need(), "It is " + began);
			check(Discovery.standing(level, living.story(), living.story().place(site).orElseThrow()).startsWith("Food is dear here"), "Nobody can tell on arrival");
			scarcity.update(living.story(), town);
			check(level.getBlockState(sign).is(Blocks.OAK_SIGN), "No sign at " + sign + " but " + level.getBlockState(sign));
			check(level.getBlockState(sign.offset(-1, 1, -1)).is(Blocks.WATER_CAULDRON), "No soup");
			check(stocked == 0 || food(level, living.story(), site) == 0, "There is still food in the shops: " + food(level, living.story(), site));

			MerchantOffer bread = offer(Mint.item(Coins.Coin.SILVER), 2, Items.BREAD), wheat = offer(Items.WHEAT, 20, Mint.item(Coins.Coin.SILVER)), leather = offer(Mint.item(Coins.Coin.SILVER), 2, Items.LEATHER);
			scarcity.price(List.of(bread, wheat, leather), site, site);
			check(bread.getCostA().getCount() == 4 && wheat.getCostA().getCount() == 10 && leather.getCostA().getCount() == 2,
				"Prices: " + bread.getCostA() + ", " + wheat.getCostA() + ", " + leather.getCostA());

			ItemStack keepsake = new ItemStack(Items.BREAD, 60);
			keepsake.set(DataComponents.CUSTOM_NAME, Component.literal("Grandmother's"));
			player.addItem(keepsake);
			player.addItem(new ItemStack(Items.ROTTEN_FLESH, 64));
			Answer why = say(scene, speaker, site, "ask");
			check(why.words().startsWith("The harvest failed.") && !offers(why, "give") && offers(why, "pledge"), "They say: " + why);
			player.addItem(new ItemStack(Items.BREAD, 1));
			check(offers(say(scene, speaker, site, "ask"), "give") && !offers(say(scene, speaker, site, "give"), "give_now"), "One loaf goes round");

			check(say(scene, speaker, site, "pledge").words().contains("until you come back"), "No thanks for a promise");
			check(AdventurerViews.of(player, living.story()).promises().stream().anyMatch(p -> p.title().startsWith("Bring food to") && p.state() == AdventurerView.State.OPEN), "Not in the journal");
			ScarcityData kept = ScarcityData.TYPE.codec().parse(JsonOps.INSTANCE, ScarcityData.TYPE.codec().encodeStart(JsonOps.INSTANCE, ScarcityData.of(level)).getOrThrow()).getOrThrow();
			kept.forget(player.getUUID());
			check(kept.pledges().isEmpty(), "The next character has to keep the word of the last one");
			check(!scarcity.describe(player, site).isEmpty(), "The journal does not know what they lack");
			Set<Integer> sites = new HashSet<>();
			scarcity.shield(sites, new HashSet<>());
			check(sites.contains(site), "They do not wait");
			var saved = ScarcityData.TYPE.codec().encodeStart(JsonOps.INSTANCE, ScarcityData.of(level)).getOrThrow();
			ScarcityData loaded = ScarcityData.TYPE.codec().parse(JsonOps.INSTANCE, saved).getOrThrow();
			check(loaded.pledges().equals(ScarcityData.of(level).pledges()) && loaded.street(site).equals(ScarcityData.of(level).street(site)), "Not saved");

			player.addItem(new ItemStack(Items.BREAD, 7));
			int before = Standing.of(player, town.site().ownerId());
			Answer shown = say(scene, speaker, site, "give");
			check(shown.words().contains("8 bread") && offers(shown, "give_now:40"), "They want " + shown);
			check(offers(say(scene, speaker, site, "give_now:12"), "give_now:40") && Purse.count(player, Items.BREAD) == 8, "They took what the player never saw");
			say(scene, speaker, site, "give_now:40");
			living.catchUp();
			check(Purse.count(player, Items.BREAD) == 0 && Money.of(player) / 10 == 2, "A bad deal");
			check(living.shortageAt(site).orElseThrow().left() == began.need() - 40, "Still missing " + living.shortageAt(site));
			check(player.getInventory().contains(s -> s.has(DataComponents.CUSTOM_NAME) && s.getCount() == 60), "They ate Grandmother's bread");

			player.addItem(new ItemStack(Items.COOKED_BEEF, 64));
			String deal = say(scene, speaker, site, "give").replies().getFirst().id();
			new Conversation(level, living.story(), player, scene.body(speaker.id())).reply(speaker, deal);
			living.catchUp();
			check(living.shortageAt(site).isEmpty(), "Still hungry: " + living.shortageAt(site));
			check(Purse.count(player, Items.COOKED_BEEF) == 64 - Math.ceilDiv(began.need() - 40, 8), "They took too much: " + Purse.count(player, Items.COOKED_BEEF));
			check(Standing.of(player, town.site().ownerId()) >= before + 10, "No thanks");
			check(living.since().stream().anyMatch(e -> e.isType(Events.RELIEVED) && e.fields().has(Events.PLAYER)), "Nobody will remember");
			check(ScarcityData.of(level).pledges().isEmpty(), "The promise stays open");
			scarcity.update(living.story(), town);
			check(level.getBlockState(sign).isAir() && level.getBlockState(sign.offset(-1, 1, -1)).isAir(), "The sign is still there");
			check(food(level, living.story(), site) == stocked, "The shops stay empty");

			living.runShort(site, Ware.FOOD);
			level.getGameRules().set(HistoryRules.SHORTAGES, false, level.getServer());
			check(living.shortageAt(site).isEmpty(), "It cannot be turned off");
			// Other tests build here.
			for (StoryLevel.PlacedPlot plot : living.story().plotsOf(site)) {
				for (int[] at : Builder.barrels(plot.plot())) level.setBlockAndUpdate(plot.at(at[0], at[1], at[2]), Blocks.AIR.defaultBlockState());
			}
		}).thenExecute(scene::close).thenSucceed();
	}

	/** Stacks of unnamed food in the shops. */
	private static int food(ServerLevel level, StoryLevel story, int site) {
		int stacks = 0;
		for (StoryLevel.PlacedPlot plot : story.plotsOf(site)) {
			for (int[] at : Builder.barrels(plot.plot())) {
				Container barrel = (Container) level.getBlockEntity(plot.at(at[0], at[1], at[2]));
				for (int i = 0; i < barrel.getContainerSize(); i++) {
					if (Stalls.wareOf(barrel.getItem(i)) == Ware.FOOD && !barrel.getItem(i).has(DataComponents.CUSTOM_NAME)) stacks++;
				}
			}
		}
		return stacks;
	}

	@GameTest(environment = "dfworlds-test:scarcity_road", maxTicks = 1200)
	public void playersFreeRoadsAndOpenMines(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper);
		ServerLevel level = scene.level();
		level.getDataStorage().set(ScarcityData.TYPE, new ScarcityData());
		level.getGameRules().set(HistoryRules.SHORTAGES, true, level.getServer());
		ServerPlayer player = scene.player();
		int[] freed = new int[1];
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			LivingWorld living = scene.living();
			int home = scene.town().site().id();
			living.story().world().sites().forEach(s -> living.runShort(s.id(), Ware.METAL));
			Shortage mine = living.shortages().values().stream().filter(Shortage::isOwnMine).findFirst().orElseThrow();
			HistoricalFigure speaker = living.story().residents().of(mine.siteId()).getFirst();
			player.addItem(new ItemStack(Items.OAK_LOG, 30));
			check(!offers(say(scene, speaker, mine.siteId(), "ask"), "timber") && say(scene, speaker, mine.siteId(), "timber").words().contains("48 logs"), "30 logs prop up a mine");
			player.addItem(new ItemStack(Items.SPRUCE_LOG, 30));
			check(offers(say(scene, speaker, mine.siteId(), "ask"), "timber"), "60 logs do not");
			say(scene, speaker, mine.siteId(), "timber");
			living.catchUp();
			check(living.shortageAt(mine.siteId()).isEmpty() && Purse.count(player, Items.OAK_LOG) + Purse.count(player, Items.SPRUCE_LOG) == 12, "The mine is not open");

			Shortage road = living.shortages().values().stream().filter(Shortage::hasCamp).findFirst().orElseThrow(() -> new IllegalStateException("No bandits near any town"));
			freed[0] = road.siteId();
			HistoricalFigure neighbour = living.story().residents().of(road.siteId()).getFirst();
			check(living.scarcity().hearsay(player, home).isPresent(), "Nobody has heard of it");
			String words = say(scene, neighbour, road.siteId(), "pledge").words();
			check(words.contains("Their camp is") && words.contains(Names.title(living.story().history().figureName(road.chief()))), words);
			check(StoryData.of(level).journal(player.getUUID()).rumors().containsKey(road.culprit()), "The camp is not on the map");
			Set<Integer> figures = new HashSet<>();
			living.scarcity().shield(new HashSet<>(), figures);
			check(figures.contains(road.chief()), "Someone else may kill their leader");
			check(living.scarcity().claim(player, neighbour, road.siteId()).isEmpty(), "Paid for a promise");
			StoryData.of(level).add(new Deed(Deed.Kind.SLEW, road.chief(), road.culprit(), living.story().year(), Legends.nameOf(player)));
		}).thenWaitUntil(() -> helper.assertTrue(scene.living().isIdle() && scene.living().shortageAt(freed[0]).isEmpty(), "The road is still blocked")).thenExecute(() -> {
			LivingWorld living = scene.living();
			check(AdventurerViews.of(player, living.story()).promises().stream().anyMatch(p -> p.title().startsWith("Free the road to") && p.state() == AdventurerView.State.RETURN), "Not in the journal");
			int before = Money.of(player) / 10;
			HistoricalFigure neighbour = living.story().residents().of(freed[0]).getFirst();
			check(living.scarcity().claim(player, neighbour, freed[0]).isPresent() && Money.of(player) / 10 == before + Prices.ROAD, "No thanks");
			check(living.scarcity().claim(player, neighbour, freed[0]).isEmpty(), "Thanked twice");
			level.getGameRules().set(HistoryRules.SHORTAGES, false, level.getServer());
		}).thenExecute(scene::close).thenSucceed();
	}
}
