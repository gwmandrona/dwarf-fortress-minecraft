package io.github.gwmandrona.dfworlds.civic;

import com.mojang.serialization.DynamicOps;
import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.alchemy.AlchemyScenes;
import io.github.gwmandrona.dfworlds.alchemy.Lessons;
import io.github.gwmandrona.dfworlds.alchemy.Orders;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.kitchen.Cookbook;
import io.github.gwmandrona.dfworlds.kitchen.Cookery;
import io.github.gwmandrona.dfworlds.kitchen.FeastTableBlockEntity;
import io.github.gwmandrona.dfworlds.kitchen.KitchenScenes;
import io.github.gwmandrona.dfworlds.kitchen.Wanted;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.rune.Runes;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Stores;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import io.github.gwmandrona.dfworlds.ui.HudView;
import io.github.gwmandrona.dfworlds.ui.HudWatch;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Drinks, steals, stands trial and serves rulers in the sample world, on a real server. */
public class CivicGameTest {
	private static final String CIVIC = "dfworlds-test:civic";
	/** Has the server to itself, because days only go by for a player who is alone. */
	private static final String CELLS = "dfworlds-test:civic_cells";

	private record Visit(ServerPlayer player, Town town) {
		HistoricalFigure judge() {
			return town.judge().orElseThrow();
		}

		Answer say(String id) {
			return CivicModule.answer(player, town.story(), judge(), town.id(), id);
		}

		List<String> replies(HistoricalFigure speaker) {
			return CivicModule.matters(player, town, speaker).stream().map(r -> r.id()).toList();
		}

		void leave(GameTestHelper helper) {
			player.level().getServer().getPlayerList().remove(player);
			helper.succeed();
		}
	}

	static ServerLevel export(GameTestHelper helper) {
		return helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
	}

	/** Puts a player before the stage of a town that has a ruler, a tavern and ordinary people. */
	private static Visit visit(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = export(helper);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		Town town = story.places().stream().flatMap(p -> Town.of(level, story, p.site().id()).stream())
			.filter(t -> !t.race().equals("GOBLIN") && !t.rulers().isEmpty() && !t.subjects().isEmpty() && Taverns.tavernOf(story, t.id()).isPresent())
			.findFirst().orElseThrow();
		return new Visit(enter(helper, town), town);
	}

	private static ServerPlayer enter(GameTestHelper helper, Town town) {
		BlockPos spot = Taverns.tavernOf(town.story(), town.id()).map(t -> t.at(1, 1, 1))
			.orElseGet(() -> new BlockPos(town.place().centerX(), town.place().gateY() + 1, town.place().centerZ()));
		return enter(helper, town.level(), spot);
	}

	static ServerPlayer enter(GameTestHelper helper, ServerLevel level, BlockPos spot) {
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		level.getChunkAt(spot);
		player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 180, 0, true);
		// Until then nothing can hurt them.
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		player.hasChangedDimension();
		return player;
	}

	private static void accuse(Visit visit, Reputation.Deed... deeds) {
		for (Reputation.Deed deed : deeds) {
			Standing.change(visit.player(), visit.town().civ(), deed.change());
			Crime.WITNESSED.invoker().seen(visit.player(), visit.town().civ(), deed);
		}
	}

	@GameTest(environment = CIVIC, maxTicks = 3000)
	public void bankersKeepCoins(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		AABB town = new AABB(player.blockPosition()).inflate(200, 100, 200);
		// On the test server, the ground a few steps from a player does not always run.
		BlockPos bank = Traders.hallOf(visit.town()) == null ? player.blockPosition() : Traders.hallOf(visit.town()).at(0, 1, 0);
		List<ChunkPos> around = Stream.concat(ChunkPos.rangeClosed(ChunkPos.containing(player.blockPosition()), 3), ChunkPos.rangeClosed(ChunkPos.containing(bank), 2)).distinct().toList();
		around.forEach(chunk -> visit.town().level().setChunkForced(chunk.x(), chunk.z(), true));
		// One comes to town, and later ones find that there is one already.
		helper.succeedWhen(() -> {
			List<Villager> bankers = visit.town().level().getEntitiesOfClass(Villager.class, town, Bankers::isBanker);
			helper.assertTrue(bankers.size() == 1, "There are " + bankers + ", and their place is " + Bankers.post(visit.town()) + " near " + player.blockPosition() + " in "
				+ StoryModule.storyOf(visit.town().level()).flatMap(s -> Town.at(player, s)).map(Town::id));
			Villager banker = bankers.getFirst();
			helper.assertTrue(banker.getHomePosition().closerThan(banker.blockPosition(), 6) && !banker.isInWall(), "Not at their post: " + banker.blockPosition());
			player.getInventory().clearContent();
			Money.take(player, Money.of(player));
			Money.withdraw(player, Money.saved(player));
			Money.take(player, Money.of(player));
			helper.assertTrue(Bankers.replies(player).isEmpty(), "A beggar can do something here");

			Money.give(player, Coins.silver(50));
			player.addItem(new ItemStack(Items.EMERALD, 7));
			player.addItem(new ItemStack(Items.EMERALD_BLOCK, 1));
			Bankers.answer(player, "bank.gems");
			helper.assertValueEqual(Coins.silver(50 + 16), Money.of(player), "for old emeralds");
			helper.assertTrue(Purse.count(player, Items.EMERALD) + Purse.count(player, Items.EMERALD_BLOCK) == 0, "They left the emeralds");
			Bankers.answer(player, "bank.half");
			helper.assertValueEqual(330, Money.saved(player), "kept");
			Bankers.answer(player, "bank.take.1000");
			helper.assertValueEqual(660, Money.of(player) + Money.saved(player), "altogether");
			Bankers.answer(player, "bank.all");
			Bankers.answer(player, "bank.take.100");
			helper.assertTrue(Bankers.answer(player, "bank.fill.2000") == null && Bankers.answer(player, "bank.fill.7") == null, "A pouch of nothing");
			Bankers.answer(player, "bank.fill.50");
			helper.assertTrue(Money.of(player) == 50 && player.getInventory().contains(s -> Mint.worth(s) == 50), "No pouch");
			helper.assertTrue(Bankers.replies(player).size() <= 8, "Too many replies");
			around.forEach(chunk -> visit.town().level().setChunkForced(chunk.x(), chunk.z(), false));
			visit.leave(helper);
		});
	}

	@GameTest(environment = "dfworlds-test:rune_towns", maxTicks = 3000)
	public void runeCarversTeachAndSell(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		ServerLevel level = visit.town().level();
		AABB town = new AABB(player.blockPosition()).inflate(200, 100, 200);
		List<ChunkPos> around = ChunkPos.rangeClosed(ChunkPos.containing(player.blockPosition()), 4).toList();
		around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true));
		helper.startSequence().thenWaitUntil(() -> {
			List<Villager> all = level.getEntitiesOfClass(Villager.class, town, Carvers::isCarver);
			helper.assertTrue(all.size() == 1, "There are " + all);
			helper.assertTrue(all.getFirst().getHomePosition().closerThan(all.getFirst().blockPosition(), 8) && !all.getFirst().isInWall(), "Not at their post: " + all.getFirst().blockPosition());
		}).thenExecute(() -> {
			player.getInventory().clearContent();
			Money.take(player, Money.of(player));
			helper.assertTrue(Carvers.answer(player, "runes.teach").startsWith("My master"), "Teaches beggars");
			Money.give(player, Coins.silver(100));
			helper.assertTrue(Carvers.answer(player, "runes.teach").contains("it means"), "Teaches nothing");
			helper.assertValueEqual(Coins.silver(95), Money.of(player), "after a lesson");
			helper.assertTrue(Carvers.answer(player, "runes.rule").contains("In this world") && Carvers.answer(player, "runes.rule") == null, "Does not tell the rule once");
			Carvers.answer(player, "runes.rubbing");
			helper.assertTrue(player.getInventory().contains(s -> s.is(Runes.RUBBING)), "No rubbing");
			helper.assertTrue(Carvers.answer(player, "runes.look") == null, "Reads what is not there");
			player.getInventory().clearContent();
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, Runes.inscribe(level, new ItemStack(Items.IRON_SWORD), new java.util.Random(2)));
			helper.assertTrue(Carvers.replies(player).getFirst().id().equals("runes.look"), "Does not see the runes");
			helper.assertTrue(Carvers.answer(player, "runes.look").startsWith("When you"), "Cannot read them");
			helper.assertTrue(Carvers.answer(player, "runes.look") == null, "Reads them twice");
			around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), false));
			visit.leave(helper);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:alchemy_towns", maxTicks = 3000)
	public void apothecariesTeachAndPay(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		ServerLevel level = visit.town().level();
		AABB town = new AABB(player.blockPosition()).inflate(200, 100, 200);
		List<ChunkPos> around = ChunkPos.rangeClosed(ChunkPos.containing(player.blockPosition()), 4).toList();
		around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true));
		helper.startSequence().thenWaitUntil(() -> {
			List<Villager> all = level.getEntitiesOfClass(Villager.class, town, Apothecaries::isApothecary);
			helper.assertTrue(all.size() == 1, "There are " + all);
			helper.assertTrue(all.getFirst().getHomePosition().closerThan(all.getFirst().blockPosition(), 8) && !all.getFirst().isInWall(), "Not at their post: " + all.getFirst().blockPosition());
		}).thenExecute(() -> {
			player.getInventory().clearContent();
			Money.take(player, Money.of(player));
			int before = Lessons.price(player);
			helper.assertTrue(Apothecaries.answer(player, visit.town(), "alchemy.teach").startsWith("Knowledge has its price"), "Teaches beggars");
			Money.give(player, Coins.silver(100));
			String told = Apothecaries.answer(player, visit.town(), "alchemy.teach");
			helper.assertTrue(told.endsWith(".") && Money.of(player) == Coins.silver(100 - before), "Told " + told + " and left " + Money.of(player));
			Money.take(player, Money.of(player));
			Money.give(player, Coins.silver(20));
			Apothecaries.answer(player, visit.town(), "alchemy.page");
			helper.assertTrue(player.getInventory().contains(s -> s.is(Alchemy.PAGE)) && Money.of(player) == Coins.silver(5), "No recipe");
			Orders.Order order = Orders.at(level, visit.town().id());
			helper.assertTrue(Apothecaries.answer(player, visit.town(), "alchemy.fill") == null, "Pays for nothing");
			player.addItem(AlchemyScenes.brew(order.form(), order.virtue(), order.strength()));
			helper.assertTrue(Apothecaries.replies(player, visit.town()).getFirst().id().equals("alchemy.fill"), "Does not see the brew");
			helper.assertTrue(NoticeBoard.at(level, visit.town().story(), visit.town().id(), player).stream().anyMatch(n -> n.title().equals("Brew wanted")), "Not on the board");
			Apothecaries.answer(player, visit.town(), "alchemy.fill");
			helper.assertValueEqual(Coins.silver(5 + order.pay()), Money.of(player), "after the pay");
			player.addItem(AlchemyScenes.brew(order.form(), order.virtue(), order.strength()));
			helper.assertTrue(Apothecaries.answer(player, visit.town(), "alchemy.fill") == null, "Pays twice");
			around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), false));
			visit.leave(helper);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:kitchen_towns", maxTicks = 3000)
	public void cooksTeachAndPayAndNeighborsCome(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		ServerLevel level = visit.town().level();
		AABB town = new AABB(player.blockPosition()).inflate(200, 100, 200);
		List<ChunkPos> around = ChunkPos.rangeClosed(ChunkPos.containing(player.blockPosition()), 4).toList();
		around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true));
		HistoricalFigure[] guest = new HistoricalFigure[1];
		BlockPos[] table = new BlockPos[1];
		helper.startSequence().thenWaitUntil(() -> {
			List<Villager> all = level.getEntitiesOfClass(Villager.class, town, Cooks::isCook);
			helper.assertTrue(all.size() == 1, "There are " + all);
			helper.assertTrue(all.getFirst().getHomePosition().closerThan(all.getFirst().blockPosition(), 8) && !all.getFirst().isInWall(), "Not at their post: " + all.getFirst().blockPosition());
		}).thenExecute(() -> {
			player.getInventory().clearContent();
			Money.take(player, Money.of(player));
			helper.assertTrue(Cooks.answer(player, visit.town(), "kitchen.teach").startsWith("Look over my shoulder"), "Teaches beggars");
			Money.give(player, Coins.silver(Cooks.LESSON + Cooks.SECRET + Cooks.PLATE_PRICE + Cooks.PAGE_PRICE));
			for (String id : new String[] {"kitchen.teach", "kitchen.specialty", "kitchen.plate", "kitchen.page"}) Cooks.answer(player, visit.town(), id);
			helper.assertTrue(Cookbook.of(player).size() == 2 && Cookbook.knows(player, Cooks.specialty(visit.town())) && Money.of(player) == 0, "Knows " + Cookbook.of(player) + ", left " + Money.of(player));
			helper.assertTrue(player.getInventory().contains(s -> s.is(Cookery.MEAL)) && player.getInventory().contains(s -> s.is(Cookery.PAGE)), "Neither a plate nor a page");
			helper.assertTrue(Cooks.answer(player, visit.town(), "kitchen.specialty") == null, "Sells the same secret twice");
			player.getInventory().clearContent();
			Wanted order = io.github.gwmandrona.dfworlds.kitchen.Orders.at(level, visit.town().id());
			helper.assertTrue(Cooks.answer(player, visit.town(), "kitchen.order") == null, "Pays for nothing");
			player.addItem(KitchenScenes.ordered(level, order));
			helper.assertTrue(Cooks.replies(player, visit.town()).getFirst().id().equals("kitchen.order"), "Does not see the food");
			helper.assertTrue(NoticeBoard.at(level, visit.town().story(), visit.town().id(), player).stream().anyMatch(n -> n.title().equals("Food wanted")), "Not on the board");
			Cooks.answer(player, visit.town(), "kitchen.order");
			helper.assertValueEqual(Coins.silver(order.pay()), Money.of(player), "after the pay");
			helper.assertTrue(player.getInventory().isEmpty(), "Did not take the food");
			// Somebody of the town comes to the table.
			table[0] = player.blockPosition().above(20);
			for (BlockPos pos : BlockPos.betweenClosed(table[0].offset(-6, -1, -6), table[0].offset(6, 3, 6))) level.setBlockAndUpdate(pos, (pos.getY() < table[0].getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
			level.setBlockAndUpdate(table[0], Cookery.TABLE.defaultBlockState());
			player.teleportTo(table[0].getX() + 2.5, table[0].getY(), table[0].getZ() + 0.5);
			guest[0] = visit.town().subjects().stream().filter(f -> f.id() != visit.judge().id()).findFirst().orElseThrow();
			NamedCreatures.spawn(level, table[0].offset(-5, 0, -5), guest[0]);
		}).thenIdle(20).thenExecute(() -> {
			FeastTableBlockEntity feast = (FeastTableBlockEntity) level.getBlockEntity(table[0]);
			player.setItemInHand(InteractionHand.MAIN_HAND, KitchenScenes.dishFor(level, guest[0], true, 8));
			use(player, table[0]);
			helper.assertTrue(feast.served().size() == 1 && player.getMainHandItem().isEmpty(), "Not on the table: " + feast.served());
			use(player, table[0]);
		}).thenWaitUntil(() -> helper.assertTrue(((FeastTableBlockEntity) level.getBlockEntity(table[0])).served().getFirst().getCount() < 8, "Nobody eats")).thenExecute(() -> {
			int left = ((FeastTableBlockEntity) level.getBlockEntity(table[0])).served().getFirst().getCount();
			helper.assertTrue(left <= 6 && Society.regardOf(player, guest[0].id()).score() == 12, "Left " + left + ", they think " + Society.regardOf(player, guest[0].id()));
			around.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), false));
			for (BlockPos pos : BlockPos.betweenClosed(table[0].offset(-6, -1, -6), table[0].offset(6, 3, 6))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			visit.leave(helper);
		}).thenSucceed();
	}

	private static void use(ServerPlayer player, BlockPos pos) {
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	@GameTest(environment = CIVIC)
	public void whatNobodyElseHasGoesIntoHistory(GameTestHelper helper) {
		Visit visit = visit(helper);
		ItemStack relic = Loot.tryOut(visit.player(), Tier.UNIQUE);
		helper.assertTrue(relic.has(DataComponents.CUSTOM_NAME), "It has no name: " + relic);
		String name = relic.getHoverName().getString();
		// What was just won is not in the town as it was when the player came.
		helper.assertTrue(StoryModule.storyOf(visit.town().level()).orElseThrow().world().artifacts().stream().anyMatch(a -> Names.title(a.name()).equals(name)), "Nobody knows of " + name);
		helper.assertTrue(relic.get(DataComponents.LORE).lines().stream().anyMatch(l -> l.getString().contains(" won ")), "Not written down: " + relic.get(DataComponents.LORE));
		ItemStack storied = Loot.tryOut(visit.player(), Tier.STORIED);
		helper.assertTrue(storied.has(DataComponents.CUSTOM_NAME) && storied.isEnchanted(), "Without a story: " + storied);
		visit.leave(helper);
	}

	@GameTest
	public void everythingRulersAndTavernsWantExists(GameTestHelper helper) {
		for (String race : List.of("DWARF", "ELF", "HUMAN")) {
			for (int ruler = 0; ruler < 300; ruler++) {
				Demand demand = Demand.on(ruler, race, 20);
				if (demand == null) continue;
				helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(demand.item())), "Minecraft has no " + demand.item());
				helper.assertTrue(!Purse.describe(demand).contains("ss") || demand.item().contains("glass"), "Bad plural: " + Purse.describe(demand));
			}
		}
		for (Drink drink : Drink.values()) {
			helper.assertTrue(BuiltInRegistries.MOB_EFFECT.containsKey(Identifier.withDefaultNamespace(drink.effect())), "Minecraft has no " + drink.effect());
		}
		helper.succeed();
	}

	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void theScreenTellsWhereAndHowThePlayerStands(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		HudView calm = HudWatch.look(player);
		helper.assertValueEqual(Names.title(visit.town().place().site().name()), calm.place().name(), "place");
		helper.assertValueEqual("A stranger here", calm.place().standing(), "standing");
		helper.assertTrue(calm.conditions().isEmpty(), "Something is wrong with a newcomer: " + calm.conditions());
		helper.assertTrue(calm.goals().isEmpty() && calm.party().isEmpty() && calm.followers().isEmpty(), "A newcomer has company or promises");
		accuse(visit, Reputation.Deed.THEFT, Reputation.Deed.THEFT);
		HudView wanted = HudWatch.look(player);
		helper.assertValueEqual(HudView.Mood.BAD, wanted.place().mood(), "mood of the town");
		helper.assertTrue(wanted.conditions().stream().anyMatch(c -> c.title().equals("Wanted here") && c.detail().equals("For theft (2)")),
			"The screen does not say what they are wanted for: " + wanted.conditions());
		visit.leave(helper);
	}

	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void thievesCanPayAndAreForgiven(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		int civ = visit.town().civ();
		helper.assertFalse(visit.replies(visit.judge()).contains("civic.trial"), "Accused of nothing");
		accuse(visit, Reputation.Deed.THEFT, Reputation.Deed.THEFT);
		helper.assertValueEqual(-30, Standing.of(player, civ), "standing after two thefts");
		HistoricalFigure subject = visit.town().subjects().getFirst();
		helper.assertTrue(visit.replies(subject).contains("civic.trial"), "Nobody says who the judge is");
		String directions = CivicModule.answer(player, visit.town().story(), subject, visit.town().id(), "civic.trial").words();
		helper.assertTrue(directions.contains(visit.town().nameOf(visit.judge())), "Wrong: " + directions);
		helper.assertTrue(visit.say("civic.trial").words().contains("theft (2)"), "Wrong charge");
		helper.assertTrue(visit.say("civic.fine").words().startsWith("You are accused"), "Paid before the trial");
		visit.say("civic.admit");
		helper.assertTrue(visit.say("civic.fine").words().startsWith("You do not have"), "Paid without money");
		Money.give(player, Coins.silver(20));
		helper.assertTrue(visit.say("civic.fine").words().startsWith("That settles it"), "The fine was refused");
		helper.assertValueEqual(8, Money.of(player) / 10, "silver left");
		helper.assertTrue(Justice.docket(player, civ).isClean(), "Still wanted");
		helper.assertValueEqual(-15, Standing.of(player, civ), "standing after the fine");
		visit.leave(helper);
	}

	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void liarsAreBelievedOrPunishedHarder(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		int civ = visit.town().civ();
		accuse(visit, Reputation.Deed.THEFT);
		Justice.deny(player, visit.town(), Justice.docket(player, civ), 0);
		helper.assertTrue(Justice.docket(player, civ).isClean() && Standing.of(player, civ) == 0, "The acquittal changed nothing");
		accuse(visit, Reputation.Deed.THEFT);
		Justice.deny(player, visit.town(), Justice.docket(player, civ), 1);
		helper.assertValueEqual(9, Sentence.of(Justice.docket(player, civ)).fine(), "fine for a liar");
		helper.assertFalse(visit.say("civic.deny").words().contains("not so sure"), "Denied twice");
		visit.say("civic.hammer");
		helper.assertTrue(player.isAlive() && player.getHealth() == player.getMaxHealth() - 8 && player.hasEffect(MobEffects.WEAKNESS), "Health " + player.getHealth());
		visit.leave(helper);
	}

	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void enemiesCanTurnThemselvesIn(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		int civ = visit.town().civ();
		accuse(visit, Reputation.Deed.MURDER, Reputation.Deed.MURDER);
		helper.assertTrue(Standing.isEnemy(player, civ), "Two murders are forgiven too easily");
		HistoricalFigure subject = visit.town().subjects().getFirst();
		helper.assertValueEqual(List.of("civic.trial"), visit.replies(subject), "what an enemy can say");
		Answer sentence = CivicModule.answer(player, visit.town().story(), subject, visit.town().id(), "civic.admit");
		helper.assertTrue(sentence.replies().stream().noneMatch(r -> r.id().equals("civic.fine")), "Murder has a price");
		CivicModule.answer(player, visit.town().story(), subject, visit.town().id(), "civic.hammer");
		helper.assertTrue(player.isAlive() && player.getHealth() >= 2, "Killed by the hammer");
		helper.assertFalse(Standing.isEnemy(player, civ), "Still an enemy");
		visit.leave(helper);
	}

	@GameTest(environment = CELLS, maxTicks = 4000)
	public void guardsArrestInsteadOfKilling(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		ServerLevel level = visit.town().level();
		int civ = visit.town().civ();
		// Nobody can be found in a town whose land is still loading, not even by those who call off the guard. On a slow machine that takes many ticks.
		helper.startSequence().thenIdle(40).thenWaitUntil(() -> helper.assertTrue(ChunkPos.rangeClosed(ChunkPos.containing(player.blockPosition()), 3)
			.allMatch(chunk -> level.areEntitiesLoaded(chunk.pack())), "The town has not loaded")).thenExecute(() -> arrest(helper, visit, player, level, civ));
	}

	private static void arrest(GameTestHelper helper, Visit visit, ServerPlayer player, ServerLevel level, int civ) {
		// Other tests leave people behind, and stop the clock.
		List.copyOf(level.getServer().getPlayerList().getPlayers()).stream().filter(p -> p != player).forEach(level.getServer().getPlayerList()::remove);
		boolean moves = level.getGameRules().get(GameRules.ADVANCE_TIME);
		level.getGameRules().set(GameRules.ADVANCE_TIME, true, level.getServer());
		IronGolem guard = EntityTypes.IRON_GOLEM.create(level, null, player.blockPosition(), EntitySpawnReason.EVENT, false, false);
		MobRoles.joinCivilization(guard, civ, visit.town().race());
		guard.setNoAi(true);
		level.addFreshEntity(guard);
		Money.give(player, Coins.silver(4));
		accuse(visit, Reputation.Deed.THEFT, Reputation.Deed.THEFT, Reputation.Deed.THEFT, Reputation.Deed.THEFT);
		guard.setTarget(player);
		long before = Faith.day(level);
		player.hurtServer(level, level.damageSources().mobAttack(guard), 1000);
		helper.assertTrue(player.isAlive(), "Killed");
		helper.runAfterDelay(1, () -> helper.succeedWhen(() -> {
			helper.assertTrue(Justice.docket(player, civ).isClean(), "Not arrested yet");
			helper.assertTrue(Faith.day(level) > before, "No time went by");
			helper.assertFalse(Standing.isEnemy(player, civ), "Still an enemy");
			helper.assertValueEqual(0, Money.of(player) / 10, "silver left");
			helper.assertTrue(player.isAlive() && visit.town().place().contains(player.getBlockX(), player.getBlockZ()), "Not let go in town");
			helper.assertTrue(guard.getTarget() == null, "The guard is not done, but after " + guard.getTarget());
			// Without charges, a guard's blow is as deadly as ever.
			player.hurtServer(level, level.damageSources().mobAttack(guard), 1000);
			helper.assertFalse(player.isAlive(), "Spared for no reason");
			guard.discard();
			level.getGameRules().set(GameRules.ADVANCE_TIME, moves, level.getServer());
			level.getServer().getPlayerList().remove(player);
			// The days in the cells count for history too.
			LivingGameTest.startOver(level);
		}));
	}

	/** The guards of a town can be fooled, but whoever draws first is to blame. */
	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void defendingOneselfIsNoCrime(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		ServerLevel level = visit.town().level();
		for (boolean attacksFirst : new boolean[] {true, false}) {
			Villager villager = EntityTypes.VILLAGER.create(level, null, player.blockPosition(), EntitySpawnReason.EVENT, false, false);
			MobRoles.joinCivilization(villager, visit.town().civ(), visit.town().race());
			level.addFreshEntity(villager);
			if (attacksFirst) {
				player.hurtServer(level, level.damageSources().mobAttack(villager), 1);
			}
			villager.hurtServer(level, level.damageSources().playerAttack(player), 1);
			helper.assertValueEqual(attacksFirst, Justice.docket(player, visit.town().civ()).isClean(), "innocence");
			villager.discard();
		}
		visit.leave(helper);
	}

	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void rulersPayForWhatTheyDemand(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = export(helper);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		Town town = null;
		HistoricalFigure ruler = null;
		for (StoryLevel.PlacedSite place : story.places()) {
			Town here = Town.of(level, story, place.site().id()).orElse(null);
			if (here == null) continue;
			for (HistoricalFigure candidate : here.rulers()) {
				if (Nobles.open(level, candidate) != null) {
					town = here;
					ruler = candidate;
				}
			}
		}
		helper.assertTrue(ruler != null, "Nobody demands anything today");
		ServerPlayer player = enter(helper, town);
		Demand demand = Nobles.open(level, ruler);
		Visit visit = new Visit(player, town);
		helper.assertTrue(visit.replies(ruler).contains("civic.demand"), "No demand among " + visit.replies(ruler));
		CivicModule.answer(player, story, ruler, town.id(), "civic.promise");
		StoryData.of(level).journal(player.getUUID()).visitedSites().add(town.id());
		AdventurerView journal = AdventurerViews.of(player, story);
		helper.assertTrue(journal.promises().stream().anyMatch(p -> p.title().equals("Bring " + Purse.describe(demand))), "The promise is not in the journal");
		int id = town.id();
		helper.assertTrue(journal.places().stream().filter(p -> p.id() == id).anyMatch(p -> p.known().stream().anyMatch(l -> l.contains(" demands "))),
			"The demand is not in the journal");
		for (int left = demand.count(); left > 0; left--) player.getInventory().add(new ItemStack(Purse.item(demand.item())));
		helper.assertTrue(visit.replies(ruler).contains("civic.give"), "It cannot be handed over");
		int trust = Standing.of(player, town.civ());
		CivicModule.answer(player, story, ruler, town.id(), "civic.give");
		helper.assertValueEqual(demand.reward(), Money.of(player) / 10, "silver paid");
		helper.assertValueEqual(0, Purse.count(player, Purse.item(demand.item())), "things left");
		helper.assertValueEqual(trust + 6, Standing.of(player, town.civ()), "standing");
		helper.assertTrue(Nobles.open(level, ruler) == null && CivicData.of(player).promised().isEmpty(), "Still waiting");
		visit.leave(helper);
	}

	@GameTest(environment = CELLS, maxTicks = 1200)
	public void brokenPromisesAndScapegoats(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = export(helper);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		// Goes on day by day until somebody is blamed for something.
		for (int day = 0; day < 60; day++) {
			level.dimensionType().defaultClock().ifPresent(clock -> level.clockManager().addTicks(clock, 24_000));
			for (StoryLevel.PlacedSite place : story.places()) {
				Town town = Town.of(level, story, place.site().id()).orElse(null);
				if (town == null || town.subjects().isEmpty()) continue;
				for (HistoricalFigure ruler : town.rulers()) {
					Demand lapsed = Demand.lapsed(ruler.id(), ruler.race(), Faith.day(level));
					if (lapsed == null) continue;
					ServerPlayer player = enter(helper, town);
					Visit visit = new Visit(player, town);
					CivicData.of(player).promised().add(lapsed.key());
					Nobles.collect(player, story);
					helper.assertValueEqual(-6, Standing.of(player, town.civ()), "standing after a broken promise");
					helper.assertTrue(visit.replies(ruler).contains("civic.blamed"), "Nobody is blamed");
					Money.give(player, Coins.silver(lapsed.bail()));
					String words = CivicModule.answer(player, story, ruler, town.id(), "civic.bail").words();
					helper.assertTrue(words.startsWith("Paid in full"), "Wrong: " + words);
					helper.assertValueEqual(-2, Standing.of(player, town.civ()), "standing after a rescue");
					helper.assertFalse(visit.replies(ruler).contains("civic.blamed"), "Blamed again");
					visit.leave(helper);
					return;
				}
			}
		}
		helper.fail("Nobody was ever blamed");
	}

	@GameTest(environment = CIVIC, maxTicks = 1600)
	public void performersSingOfTheTownsPast(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		StoryLevel.PlacedPlot tavern = Taverns.tavernOf(visit.town().story(), visit.town().id()).orElseThrow();
		Villager bard = Taverns.spawn(visit.town(), tavern.at(0, 1, -2));
		StoryData.Journal journal = StoryData.of(visit.town().level()).journal(player.getUUID());
		List<Integer> events = Taverns.pieceNow(visit.town()).verses().stream().map(Ballad.Verse::eventId).toList();
		helper.assertFalse(events.isEmpty(), "Nothing to sing about");
		Taverns.reply(player, bard, "civic.play");
		helper.succeedWhen(() -> {
			helper.assertTrue(journal.knownEvents().containsAll(events), "Heard only " + journal.knownEvents() + " of " + events + " from " + bard
				+ ", hurt by " + bard.getLastDamageSource() + ", standing " + Standing.of(player, visit.town().civ()) + ", " + player.distanceTo(bard) + " blocks from " + player);
			helper.assertTrue(bard.blockPosition().closerThan(tavern.at(0, 1, -2), 3), "The bard walked off");
			bard.discard();
			visit.town().level().getServer().getPlayerList().remove(player);
		});
	}

	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void talesAndRoundsCountOnceADay(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		int civ = visit.town().civ();
		// How well it goes down depends on deeds, and in other tests someone of the same name does some.
		String tale = Taverns.tale(player, visit.town(), 20);
		int trust = Standing.of(player, civ);
		helper.assertTrue(trust > 0 && Money.of(player) / 10 > 0, "Nobody liked it: " + tale);
		helper.assertTrue(Taverns.tale(player, visit.town(), 20).startsWith("You had your turn"), "Told twice");
		Villager bard = Taverns.spawn(visit.town(), player.blockPosition());
		helper.assertTrue(Taverns.round(player, visit.town(), bard).contains("not free"), "Free drinks");
		Money.give(player, Coins.silver(10 - Money.of(player) / 10));
		Taverns.round(player, visit.town(), bard);
		Taverns.round(player, visit.town(), bard);
		helper.assertValueEqual(trust + 2, Standing.of(player, civ), "standing after two rounds");
		helper.assertTrue(player.getInventory().countItem(Items.HONEY_BOTTLE) == 2 && Money.of(player) / 10 == 0, "Wrong change");
		bard.discard();
		visit.leave(helper);
	}

	@GameTest(environment = CIVIC, maxTicks = 1200)
	public void keepersPourAndDrinksGoToTheHead(GameTestHelper helper) {
		Visit visit = visit(helper);
		ServerPlayer player = visit.player();
		ServerLevel level = visit.town().level();
		Villager keeper = EntityTypes.VILLAGER.create(level, null, player.blockPosition(), EntitySpawnReason.EVENT, false, false);
		keeper.setVillagerData(keeper.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.BUTCHER));
		keeper.setVillagerXp(1);
		keeper.addTag(Stores.STAFF_TAG);
		level.addFreshEntity(keeper);
		int before = keeper.getOffers().size(), drinks = Drink.of(visit.town().race()).size();
		Taverns.stock(player, keeper);
		Taverns.stock(player, keeper);
		helper.assertValueEqual(before + drinks, keeper.getOffers().size(), "offers");
		keeper.discard();
		ItemStack rum = Drinking.pour(Drink.DWARVEN_RUM);
		rum.finishUsingItem(level, player);
		helper.assertTrue(player.hasEffect(MobEffects.STRENGTH) && !player.hasEffect(MobEffects.NAUSEA), "Wrong effects after one");
		for (int i = 0; i < 3; i++) Drinking.pour(Drink.DWARVEN_RUM).finishUsingItem(level, player);
		helper.assertTrue(player.hasEffect(MobEffects.NAUSEA) && player.hasEffect(MobEffects.BLINDNESS), "Still standing");
		player.removeAllEffects();
		new ItemStack(Items.HONEY_BOTTLE).finishUsingItem(level, player);
		helper.assertTrue(player.getActiveEffects().isEmpty(), "Honey is no drink");
		visit.leave(helper);
	}

	@GameTest
	public void affairsAreSavedWithTheWorld(GameTestHelper helper) {
		CivicData data = new CivicData();
		CivicData.Affairs affairs = data.affairs(UUID.randomUUID());
		affairs.dockets().put(7, Docket.CLEAN.add(new Docket.Charge(Reputation.Deed.THEFT, 5, 3)).plead(Docket.Plea.ADMITTED));
		affairs.promised().add("12:3");
		affairs.tales().put(5, 9L);
		data.hire(5, 2);
		DynamicOps<Tag> ops = NbtOps.INSTANCE;
		Tag saved = CivicData.CODEC.encodeStart(ops, data).getOrThrow();
		CivicData loaded = CivicData.CODEC.parse(ops, saved).getOrThrow();
		helper.assertValueEqual(saved, CivicData.CODEC.encodeStart(ops, loaded).getOrThrow(), "saved data");
		helper.assertValueEqual(Set.of("12:3"), loaded.promised(), "promises");
		helper.succeed();
	}
}
