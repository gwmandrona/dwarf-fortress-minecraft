package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Choice;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Verb;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.OptionalInt;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Buys land and houses in a town, lives there, and lets history go on around them. */
public class PropertyGameTest {
	private static final int GROUND = 225, REACH = 104;
	/** As many as fit into a short test. */
	private static final int MOST_TOWNS = 5;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** A small town in the sky that a player knows. */
	private static final class Scene {
		private final ServerLevel level;
		private final StoryLevel exported;
		private final int site, x, z;
		private final ServerPlayer player;
		private int written;

		private Scene(GameTestHelper helper) {
			CreatureGameTest.prepare(helper);
			level = LivingGameTest.export(helper);
			List.copyOf(level.players()).forEach(p -> level.getServer().getPlayerList().remove(p));
			LivingGameTest.startOverWithoutDeeds(level);
			exported = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> GROUND, (x, z) -> GROUND, (x, z) -> OptionalInt.empty());
			StoryLevel.PlacedSite town = exported.places().stream().filter(p -> p.site().type().equals("hamlet") && p.plan().fate().kind() == SiteFate.Kind.STANDING
				&& Town.of(level, exported, p.site().id()).flatMap(Town::judge).isPresent()).findFirst().orElseThrow();
			site = town.site().id();
			x = town.centerX();
			z = town.centerZ();
			for (int cx = x - REACH >> 4; cx <= x + REACH >> 4; cx++) {
				for (int cz = z - REACH >> 4; cz <= z + REACH >> 4; cz++) level.setChunkForced(cx, cz, true);
			}
			for (BlockPos pos : BlockPos.betweenClosed(x - REACH, GROUND - 1, z - REACH, x + REACH, GROUND + 22, z + REACH)) {
				BlockState state = (pos.getY() < GROUND ? Blocks.DIRT : pos.getY() == GROUND ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState();
				if (!level.getBlockState(pos).equals(state)) level.setBlock(pos, state, 2);
			}
			LivingGameTest.raise(level, exported, town);
			begin();
			living().upkeep().visit(level, living().story(), place());
			player = CreatureGameTest.survivor(helper, 2, 2);
			player.getAbilities().invulnerable = true;
			player.teleportTo(level, x + 0.5, GROUND + 1, z + 0.5, Set.of(), 0, 0, false);
			Money.take(player, Money.of(player));
		}

		private void begin() { StoryModule.setSource(l -> l == level ? Optional.of(exported) : StoryModule.EXPORTS.apply(l)); }

		private LivingWorld living() { return StoryModule.livingOf(level).orElseThrow(); }

		private StoryLevel.PlacedSite place() { return living().story().place(site).orElseThrow(); }

		private Town town() { return Town.of(level, living().story(), site).orElseThrow(); }

		private List<Property.Offer> offers() { return Property.offers(town()); }

		private List<Holding> own() { return PropertyData.of(level).holdings(player.getUUID()); }

		private HistoricalFigure seller() { return town().judge().orElseThrow(); }

		private PropertyPayloads.Show view() { return Property.view(player, town(), 7, seller(), ""); }

		private Choice choice(String lot, Verb verb) {
			return view().lots().stream().filter(l -> l.id().equals(lot)).flatMap(l -> l.choices().stream()).filter(c -> c.verb() == verb).findFirst()
				.orElseThrow(() -> new IllegalStateException("Nobody offers to " + verb + " " + lot));
		}

		/** Pays whatever it costs. */
		private String deal(String lot, Verb verb) {
			Choice choice = choice(lot, verb);
			if (verb != Verb.SELL) Money.give(player, choice.copper());
			return Property.deal(player, town(), lot, verb, choice.copper());
		}

		private Holding buy(Holding.Kind kind) {
			Property.Offer offer = offers().stream().filter(o -> o.area().kind() == kind).findFirst().orElseThrow(() -> new IllegalStateException("There is no " + kind));
			String said = deal(offer.id(), Verb.BUY);
			check(!own().isEmpty() && own().getLast().x() == offer.area().x(), "Not sold: " + said);
			return own().getLast();
		}

		/** Something happens, and a season goes by. */
		private void write(String type, Object... fields) {
			LivingData.of(level).record(List.of(LivingGameTest.event(exported, ++written, type, fields)), 0);
			LivingData.of(level).record(List.of(LivingGameTest.event(exported, ++written, "dfworlds season")), 0);
			begin();
			living().upkeep().visit(level, living().story(), place());
			Property.check(player, living().story());
		}

		private void close() {
			for (BlockPos pos : BlockPos.betweenClosed(x - REACH, GROUND - 10, z - REACH, x + REACH, GROUND + 30, z + REACH)) {
				if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
			}
			Jobs.forget(player);
			LivingGameTest.startOverWithoutDeeds(level);
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
	}

	private static boolean hasDoor(ServerLevel level, StoryLevel.PlacedPlot home) {
		return level.getBlockState(home.at(0, 1, home.plot().depth() / 2)).getBlock() instanceof DoorBlock;
	}

	/** Every town of the sample can be asked, and nothing it sells is in the way of anything else. */
	@GameTest(environment = "dfworlds-test:property", maxTicks = 600)
	public void townsSellWhatIsFree(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		int towns = 0, withLand = 0, withHouse = 0, withEstate = 0;
		for (StoryLevel.PlacedSite place : story.places()) {
			Town town = Town.of(level, story, place.site().id()).orElse(null);
			if (town == null) continue;
			List<Property.Offer> offers = Property.offers(town);
			towns++;
			withLand += offers.stream().anyMatch(o -> o.area().kind() == Holding.Kind.PLOT) ? 1 : 0;
			withEstate += offers.stream().anyMatch(o -> o.area().kind() == Holding.Kind.ESTATE) ? 1 : 0;
			withHouse += offers.stream().anyMatch(o -> !o.area().kind().isLand()) ? 1 : 0;
			for (Property.Offer offer : offers) {
				Holding area = offer.area();
				check(offer.value().price() >= Coins.silver(5), "Far too cheap: " + offer);
				for (Property.Offer other : offers) {
					boolean apart = (area.kind() == Holding.Kind.ROOM) != (other.area().kind() == Holding.Kind.ROOM);
					check(offer == other || apart || !area.touches(other.area().x(), other.area().z(), other.area().reachX(), other.area().reachZ()), offer.id() + " is in " + other.id() + " in " + town.name());
				}
				if (!area.kind().isLand()) continue;
				check(story.plotsOf(town.id()).stream().filter(p -> !StoryLevel.isCarved(p)).noneMatch(p -> area.touches(p.x(), p.z(), p.plot().reachX(), p.plot().reachZ())), offer.id() + " is not free in " + town.name());
			}
		}
		DfWorldsMod.LOGGER.info("Of {} towns {} sell plots, {} large ones and {} houses", towns, withLand, withEstate, withHouse);
		check(withLand > towns * 2 / 3 && withHouse > towns * 2 / 3 && withEstate > towns / 3, "Of " + towns + " towns only " + withLand + " sell land, " + withEstate + " a lot of it, and " + withHouse + " houses");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:property", maxTicks = 600)
	public void aPlayerBuysAHouseLivesThereAndSellsIt(GameTestHelper helper) {
		Scene scene = new Scene(helper);
		ServerPlayer player = scene.player;
		HistoricalFigure seller = scene.seller();
		check(CivicModule.replies(player, scene.living().story(), seller, scene.site).stream().anyMatch(r -> r.id().startsWith("civic.")), "The one who decides does not sell anything");
		check(NoticeBoard.at(scene.level, scene.living().story(), scene.site, player).stream().map(Notice::title).anyMatch("Land and houses"::equals), "No notice tells about it");
		Property.Offer offer = scene.offers().stream().filter(o -> o.area().kind() == Holding.Kind.HOUSE).findFirst().orElseThrow();
		StoryLevel.PlacedPlot house = offer.house();
		BlockPos inside = house.at(0, 1, 0), chest = house.at(1, 1, 1);
		int price = scene.choice(offer.id(), Verb.BUY).copper();
		check(Property.deal(player, scene.town(), offer.id(), Verb.BUY, price).equals("You cannot pay for that.") && scene.own().isEmpty(), "Somebody gave a house away");
		Money.give(player, price * 2);
		check(!Property.deal(player, scene.town(), offer.id(), Verb.BUY, price - 10).isEmpty() && scene.own().isEmpty(), "The player chose the price");
		scene.level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
		Crime.markOwned(scene.level.getBlockEntity(chest), scene.town().civ());
		int before = Standing.of(player, scene.town().civ());
		String said = Property.deal(player, scene.town(), offer.id(), Verb.BUY, price);
		check(scene.own().size() == 1 && Money.of(player) == price, "Not sold: " + said);
		check(said.contains("neighbor") && Standing.of(player, scene.town().civ()) > before, "Nobody welcomes them: " + said);
		check(StoryData.of(scene.level).deeds().stream().anyMatch(d -> d.kind() == Deed.Kind.SETTLED), "Nobody will remember it");
		check(!Crime.isOwned(scene.level.getBlockEntity(chest)), "Their own chest belongs to others");
		check(scene.living().story().isOwned(house), "The town does not know whose house it is");
		check(scene.offers().stream().noneMatch(o -> o.id().equals(offer.id())), "It is still for sale");
		check(Property.isOwned(scene.level, inside), "Nobody owns the inside");
		check(Property.discount(player, scene.site) < 1, "Neighbors pay as much as strangers");

		player.teleportTo(scene.level, inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5, Set.of(), 0, 0, false);
		check(Property.here(player).equals("Your house"), "The screen does not say where they are");
		player.setHealth(3);
		Property.rest(player, inside);
		check(player.getHealth() == player.getMaxHealth() && Property.isRested(player), "They slept badly");
		int learned = 0;
		for (int i = 0; i < 400; i++) learned += Property.practice(player, 10);
		check(learned > 4800 && learned < 5200, "They learned " + learned);

		// Another player takes something, and may once they are friends.
		ServerPlayer thief = CreatureGameTest.survivor(helper, 3, 3);
		thief.teleportTo(scene.level, inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5, Set.of(), 0, 0, false);
		check(Property.guardedAgainst(thief, chest) == scene.town().civ() && Property.guardedAgainst(player, chest) < 0, "Nobody minds a thief");
		check(HomePage.view(player, scene.living().story()).rows().size() > 3, "The journal does not know the house");
		HomePage.act(player, "share " + scene.own().getFirst().id());
		check(Property.guardedAgainst(thief, chest) < 0, "Friends are thieves");
		thief.discard();
		scene.level.getServer().getPlayerList().remove(thief);

		// It is saved, and gets through to the client.
		PropertyData data = PropertyData.of(scene.level);
		var saved = PropertyData.TYPE.codec().encodeStart(com.mojang.serialization.JsonOps.INSTANCE, data).getOrThrow();
		check(PropertyData.TYPE.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, saved).getOrThrow().holdings(player.getUUID()).equals(scene.own()), "Not saved: " + saved);
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		PropertyPayloads.Show.CODEC.encode(buffer, scene.view());
		check(PropertyPayloads.Show.CODEC.decode(buffer).equals(scene.view()) && buffer.readableBytes() == 0, "The screen gets something else");

		int had = Money.of(player), refund = scene.choice("OWN " + scene.own().getFirst().id(), Verb.SELL).copper();
		check(refund > price / 3 && refund < price, "They get " + refund + " for what cost " + price);
		scene.deal("OWN " + scene.own().getFirst().id(), Verb.SELL);
		check(scene.own().isEmpty() && Money.of(player) == had + refund && !scene.living().story().isOwned(house), "Not sold back");
		check(Crime.isOwned(scene.level.getBlockEntity(chest)), "Whatever stays there belongs to nobody");
		scene.close();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:property", maxTicks = 600)
	public void townspeopleBuildAHouseOnTheLand(GameTestHelper helper) {
		Scene scene = new Scene(helper);
		Holding land = scene.buy(Holding.Kind.PLOT);
		String lot = "OWN " + land.id();
		BlockPos stone = new BlockPos(land.x() + 2, GROUND + 1, land.z());
		scene.level.setBlockAndUpdate(stone, Blocks.COBBLESTONE.defaultBlockState());
		check(!scene.choice(lot, Verb.BUILD).problem().isEmpty(), "They would build over what the player built");
		scene.level.removeBlock(stone, false);
		scene.level.setBlockAndUpdate(stone.above(), Blocks.DIRT.defaultBlockState());
		check(!scene.choice(lot, Verb.BUILD).problem().isEmpty(), "They would tear down a hut");
		scene.level.removeBlock(stone.above(), false);
		scene.level.setBlockAndUpdate(stone, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
		scene.level.setBlockAndUpdate(stone.above(), Blocks.BEE_NEST.defaultBlockState());
		int before = scene.living().story().plotsOf(scene.site).size();
		scene.deal(lot, Verb.BUILD);
		check(!scene.choice(lot, Verb.BUILD).problem().isEmpty() && !scene.choice(lot, Verb.SELL).problem().isEmpty(), "They could be asked twice");
		check(scene.living().story().plotsOf(scene.site).size() == before, "The house counts before it stands");
		scene.living().growing().hurry(scene.site, 100_000);
		Holding built = scene.own().getFirst();
		StoryLevel.PlacedPlot house = scene.living().story().plotsOf(scene.site).getLast();
		check(built.house() == StoryLevel.key(house) && scene.living().story().isOwned(house), "The house belongs to nobody");
		check(hasDoor(scene.level, house) && built.paid() > land.paid(), "There is no house");
		check(scene.living().story().isBuilt(house.at(0, 1, 0)), "The world does not know the house");
		int refund = scene.choice(lot, Verb.SELL).copper();
		check(refund > land.paid() / 2 && refund <= built.paid(), "It is worth " + refund + " after " + built.paid());

		// Another one, up to what the town allows.
		scene.buy(Holding.Kind.PLOT);
		scene.buy(Holding.Kind.PLOT);
		check(scene.view().lots().stream().filter(l -> !l.own()).allMatch(l -> !l.choices().getFirst().problem().isEmpty()), "One player can buy the whole town");
		scene.close();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:property_history", maxTicks = 2000)
	public void whatAPlayerOwnsOutlastsTheTown(GameTestHelper helper) {
		Scene scene = new Scene(helper);
		ServerLevel level = scene.level;
		Holding house = scene.buy(Holding.Kind.HOUSE), land = scene.buy(Holding.Kind.PLOT);
		StoryLevel.PlacedPlot home = scene.living().story().plotsOf(scene.site).stream().filter(p -> StoryLevel.key(p) == house.house()).findFirst().orElseThrow();
		int before = scene.living().story().plotsOf(scene.site).size();

		scene.write(Events.GREW, "site_id", scene.site, "room", 60, "came", 60);
		scene.living().growing().hurry(scene.site, 1_000_000);
		List<StoryLevel.PlacedPlot> plots = scene.living().story().plotsOf(scene.site);
		check(plots.size() > before, "The town does not grow any more");
		check(plots.stream().noneMatch(p -> land.touches(p.x(), p.z(), p.plot().reachX(), p.plot().reachZ())), "The town built on the player's land");

		scene.write(Events.SHRANK, "site_id", scene.site, "refuge_site_id", scene.exported.places().stream().filter(p -> p.site().id() != scene.site && p.site().type().equals("hamlet")).findFirst().orElseThrow().site().id(),
			"gone", 100, "cause", "attacked site", "culprit", 1);
		check(plots.stream().anyMatch(scene.living().story()::isDeserted), "Nobody left");
		check(!scene.living().story().isDeserted(home), "The player's house stands empty");

		// An empty house costs less, and is made fit to live in.
		// A street may run over the edge of a new house, and then it does not change its look.
		Property.Offer empty = scene.offers().stream().filter(o -> o.empty() && !hasDoor(level, o.house())).findFirst().orElseThrow(() -> new IllegalStateException("Empty houses are not for sale"));
		scene.deal(empty.id(), Verb.BUY);
		check(hasDoor(level, empty.house()) && !scene.living().story().isDeserted(empty.house()), "The house is still a ruin");

		int goblins = scene.exported.world().entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("GOBLIN")).findFirst().orElseThrow().id(), people = scene.town().civ();
		scene.write(Events.SEIZED, "attacker_civ_id", goblins, "defender_civ_id", people, "site_id", scene.site);
		check(scene.own().stream().allMatch(h -> h.state() == Holding.State.TAKEN), "The goblins respect it: " + scene.own());
		check(!Property.livesIn(scene.player, scene.site) && Property.here(scene.player).isEmpty(), "It is still safe");

		scene.write("destroyed site", "site_id", scene.site, "attacker_civ_id", 1);
		check(scene.living().story().place(scene.site).orElseThrow().plan().fate().kind().ruined(), "It did not fall");
		check(scene.own().size() == 3 && scene.own().stream().allMatch(h -> h.state() == Holding.State.ALONE), "The land is lost: " + scene.own());
		check(hasDoor(level, home), "The player's house fell with the town");
		List<StoryLevel.PlacedPlot> rest = plots.stream().filter(p -> !scene.living().story().isOwned(p) && p.plot().use() == TownPlan.Use.HOME).toList();
		check(rest.stream().filter(p -> hasDoor(level, p)).count() < rest.size() / 2, "The rest of the town stands");

		// Whoever comes next has it all.
		Property.forget(level, scene.player.getUUID());
		check(scene.own().size() == 3, "The next character inherits nothing");
		scene.close();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:property_history", maxTicks = 2000)
	public void newRulersWantToBePaid(GameTestHelper helper) {
		Scene scene = new Scene(helper);
		int people = scene.town().civ();
		scene.buy(Holding.Kind.PLOT);
		int others = scene.exported.world().entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("HUMAN") && e.id() != people).findFirst()
			.or(() -> scene.exported.world().entities().stream().filter(e -> e.type().equals("civilization") && !e.race().equals("GOBLIN") && e.id() != people).findFirst()).orElseThrow().id();
		Standing.change(scene.player, others, -8);
		scene.write(Events.SEIZED, "attacker_civ_id", others, "defender_civ_id", people, "site_id", scene.site);
		check(scene.town().civ() == others, "They do not hold the town");
		Holding taken = scene.own().getFirst();
		check(taken.state() == Holding.State.TAKEN, "They respect someone they do not like: " + taken);
		check(scene.town().judge().isPresent(), "Nobody can be paid");
		scene.deal("OWN " + taken.id(), Verb.RANSOM);
		check(scene.own().getFirst().state() == Holding.State.HELD && scene.own().getFirst().civ() == others, "They took the money and did nothing");
		scene.close();
		helper.succeed();
	}

	/** On real ground, with its trees, stones and bees. */
	@GameTest(environment = "dfworlds-test:property", maxTicks = 4000)
	public void buildersComeToTermsWithNature(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		StoryLevel story = living.story();
		int looked = 0, towns = 0;
		List<String> refused = new java.util.ArrayList<>();
		for (StoryLevel.PlacedSite place : story.places()) {
			Town town = Town.of(level, story, place.site().id()).orElse(null);
			if (town == null || ++towns > MOST_TOWNS) continue;
			for (Property.Offer offer : Property.offers(town)) {
				Holding land = offer.area();
				if (!land.kind().isLand()) continue;
				for (int cx = land.x() - 20 >> 4; cx <= land.x() + 20 >> 4; cx++) for (int cz = land.z() - 20 >> 4; cz <= land.z() + 20 >> 4; cz++) level.getChunk(cx, cz);
				String no = living.growing().refusal(place, Parcels.house(story.built().place(town.id()).orElse(place).plan(), land.x() - place.centerX(), land.z() - place.centerZ()));
				looked++;
				var at = java.util.regex.Pattern.compile("at (-?\\d+) (-?\\d+) (-?\\d+)").matcher(no);
				if (!no.isEmpty()) refused.add(town.name() + ", " + offer.id() + ": " + no + (at.find() ? " " + level.getBlockState(new net.minecraft.core.BlockPos(Integer.parseInt(at.group(1)), Integer.parseInt(at.group(2)), Integer.parseInt(at.group(3)))) : ""));
			}
		}
		check(refused.size() * 10 <= looked, "Of " + looked + " plots they refuse " + refused);
		helper.succeed();
	}
}
