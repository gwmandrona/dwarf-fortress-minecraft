package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.smithing.Traits;
import io.github.gwmandrona.dfworlds.smithing.Smith;
import io.github.gwmandrona.dfworlds.smithing.Melting;
import io.github.gwmandrona.dfworlds.smithing.Ring;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import io.github.gwmandrona.dfworlds.smithing.Metal;
import io.github.gwmandrona.dfworlds.smithing.Addition;
import io.github.gwmandrona.dfworlds.smithing.Arms;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

/** Has things made by the smith of a town. */
public class SmithGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	@GameTest(environment = "dfworlds-test:smiths", maxTicks = 600)
	public void smithsMakeNamedArmsToOrder(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper);
		ServerLevel level = scene.level();
		level.getDataStorage().set(OrderData.TYPE, new OrderData());
		ServerPlayer player = scene.player();
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			scene.keepQuiet();
			StoryLevel story = scene.living().story();
			int home = scene.town().site().id();
			HistoricalFigure smith = Smiths.smithOf(level, story, home).orElseThrow(() -> new IllegalStateException("No smith"));
			check(Smiths.reply(player, story, smith, home).isPresent(), "The smith takes no orders");
			check(scene.people().stream().filter(p -> Smiths.smithOf(level, story, home).filter(s -> s.id() == Inhabitants.figureId(p)).isPresent()).count() == 1, "More than one smith");
			check(Smiths.answer(player, story, smith, home, "forge").replies().size() == 3, "The smith offers nothing");
			check(Smiths.answer(player, story, smith, home, "forge:weapons").replies().size() + Smiths.answer(player, story, smith, home, "forge:others").replies().size() == Arms.values().length, "Something cannot be ordered");
			Answer metals = Smiths.answer(player, story, smith, home, "forge:SWORD");
			String choice = metals.replies().getFirst().id();
			check(Smiths.answer(player, story, smith, home, "forge:SWORD:LEAD").replies().equals(metals.replies()), "Lead is a metal for swords");
			Smiths.answer(player, story, smith, home, choice);
			check(OrderData.of(level).all().isEmpty(), "Made for nothing");

			player.addItem(new ItemStack(Metals.item("bronze_ingot"), 3));
			Money.give(player, Coins.silver(64));
			Conversation talk = new Conversation(level, story, player, scene.body(smith.id()));
			talk.reply(smith, choice);
			check(OrderData.of(level).all().size() == 1, "The order was not taken");
			check(Purse.count(player, Metals.item("bronze_ingot")) == 1 && Money.of(player) / 10 < 64, "The price was not taken");
			int left = Money.of(player) / 10;
			talk.reply(smith, choice);
			check(OrderData.of(level).all().size() == 1 && Money.of(player) / 10 == left, "Paid twice");
			check(AdventurerViews.of(player, story).promises().stream().anyMatch(p -> p.title().equals("Pick up your sword") && p.state() == AdventurerView.State.OPEN), "Not in the journal");
			Set<Integer> sites = new HashSet<>(), figures = new HashSet<>();
			Smiths.shield(level, sites, figures);
			check(sites.contains(home) && figures.contains(smith.id()), "The smith is not kept safe");
			check(Smiths.claim(player, story, smith, home).isEmpty(), "It is ready too soon");

			var saved = OrderData.CODEC.encodeStart(JsonOps.INSTANCE, OrderData.of(level)).getOrThrow();
			check(OrderData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().all().equals(OrderData.of(level).all()), "The order was not saved");

			OrderData.Order order = OrderData.of(level).all().iterator().next();
			OrderData.of(level).change(order, o -> new OrderData.Order(o.player(), o.smith(), o.site(), o.arms(), o.metal(), o.name(), o.quality(), o.year(), level.getDefaultClockTime(), false));
			new Conversation(level, story, player, scene.body(smith.id())).talk(smith);
			check(OrderData.of(level).all().isEmpty(), "It was not handed over");
			ItemStack sword = player.getInventory().getNonEquipmentItems().stream().filter(s -> s.is(Metals.item("bronze_sword"))).findFirst().orElseThrow();
			check(sword.has(DataComponents.CUSTOM_NAME) && !sword.get(DataComponents.LORE).lines().isEmpty(), "It has no name or no story");
			check(Workmanship.of(sword).maker().equals(Names.title(smith.name())) && Workmanship.qualityOf(sword).compareTo(Quality.ORDINARY) > 0, "Poor work");
			check(Traits.level(sword, Smith.hand(smith.id())) > 0, "Nobody can tell whose work it is");

			// The smith teaches for money, but not without end.
			Melting.forget(player);
			Smiths.answer(player, story, smith, home, "forge:lesson");
			check(Melting.notes(player).facts().size() == 1, "Learned " + Melting.notes(player).facts());
			Money.give(player, Coins.silver(200));
			for (int i = 0; i < 20; i++) Smiths.answer(player, story, smith, home, "forge:lesson");
			int known = Melting.notes(player).facts().size();
			check(known >= Ring.SIZE / 2 + 1 && known <= Ring.SIZE / 2 + 5, "One smith knows " + known + " things");

			// Of an alloy that the player brought.
			Cast alloy = Cast.of(Melting.ring(level).melt(Metal.BRONZE, Addition.ZINC, null));
			player.addItem(Cast.bars(Melting.ring(level).melt(Metal.BRONZE, Addition.ZINC, null), 6));
			check(Smiths.answer(player, story, smith, home, "forge:HAMMER").replies().stream().anyMatch(r -> r.id().equals("forge:HAMMER:BRONZE:" + alloy.name())), "The smith does not see the alloy");
			Smiths.answer(player, story, smith, home, "forge:HAMMER:BRONZE:" + alloy.name());
			OrderData.Order hammer = OrderData.of(level).all().getFirst();
			check(Smiths.make(level, story, hammer, "Urist").get(Cast.TYPE).equals(alloy), "The hammer is of plain bronze");
			check(player.getInventory().getNonEquipmentItems().stream().filter(s -> alloy.equals(Cast.of(s))).mapToInt(ItemStack::getCount).sum() == 1, "The bars were not taken");
			OrderData.of(level).remove(hammer);
		}).thenExecute(scene::close).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:smiths_shop", maxTicks = 600)
	public void shopsSellTheMetalsOfTheirPeople(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			Villager keeper = EntityTypes.VILLAGER.create(scene.level(), EntitySpawnReason.COMMAND);
			keeper.setPos(scene.player().position());
			var trades = BuiltInRegistries.VILLAGER_PROFESSION;
			keeper.setVillagerData(keeper.getVillagerData().withProfession(trades.getOrThrow(VillagerProfession.FARMER)));
			int before = keeper.getOffers().size();
			Smiths.stock(scene.level(), keeper);
			check(keeper.getOffers().size() == before, "Farmers sell metal");
			keeper.setVillagerData(keeper.getVillagerData().withProfession(trades.getOrThrow(VillagerProfession.WEAPONSMITH)));
			before = keeper.getOffers().size();
			Smiths.stock(scene.level(), keeper);
			int stocked = keeper.getOffers().size();
			check(stocked > before + 3, "Nothing new for sale");
			Smiths.stock(scene.level(), keeper);
			check(keeper.getOffers().size() == stocked, "The same again");
			MerchantOffer sword = keeper.getOffers().stream().filter(o -> Workmanship.of(o.getResult()) != null).findFirst().orElseThrow();
			check(Workmanship.qualityOf(sword.getResult()) != Quality.MASTERWORK, "Masterworks are for sale");
		}).thenExecute(scene::close).thenSucceed();
	}
}
