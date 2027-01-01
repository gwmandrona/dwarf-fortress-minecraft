package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.building.Brick;
import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.season.Seasons;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Plays one small history through in a real server: a town, a dragon's lair and a burned hamlet with a lost crown. */
public class StoryGameTest {
	private static final int TOWN = 1, LAIR = 2, RUIN = 3, FORTRESS = 4, DRAGON = 100, KING = 101, HEIR = 102, CROWN = 200;

	private static HistoricalFigure figure(int id, String name, String race, int death, int home, String link, int linked) {
		return new HistoricalFigure(id, name, race, "DEFAULT", -1, 1, death, "standard", false, false, List.of(), List.of(),
			home < 0 ? List.of() : List.of(new HistoricalFigure.SiteLink("home", home, -1, -1)),
			List.of(new HistoricalFigure.FigureLink(link, linked, 100)), List.of(), List.of(), List.of(), Fields.EMPTY);
	}

	private static Site site(int id, String type, String name, int x, int owner) {
		return new Site(id, type, name, new Coord(x, 1), null, -1, owner, List.of(), Fields.EMPTY);
	}

	private static HistoricalEvent event(int id, String type, int year, String keys, String values) {
		return new HistoricalEvent(id, type, "", year, 0, new Fields(List.of(keys.split(" ")), List.of(values.split(" "))));
	}

	private static DfWorld world() {
		DfWorld.Builder w = new DfWorld.Builder();
		w.width = 6;
		w.height = 3;
		w.currentYear = 125;
		w.tiles = IntStream.range(0, 18).mapToObj(i -> new WorldTile(i % 6, i / 6, Biome.GRASSLAND_TEMPERATE,
			50, 50, 120, false, false, false, 0, WorldTile.Peak.NONE, 0)).toList();
		w.sites = List.of(site(TOWN, "hamlet", "oakhall", 1, 10), site(FORTRESS, "fortress", "deephold", 2, 10), site(LAIR, "lair", "the scorched maw", 4, -1),
			site(RUIN, "hamlet", "ashford", 5, -1));
		w.figures = List.of(figure(DRAGON, "tekkud the fiery", "DRAGON", -1, LAIR, "", -1),
			figure(KING, "urist the old", "DWARF", 80, -1, "child", HEIR), figure(HEIR, "fikod the heir", "DWARF", -1, TOWN, "father", KING));
		w.artifacts = List.of(new Artifact(CROWN, "the lost sun", "crown", "", "gold", "", RUIN, -1, Fields.EMPTY));
		w.events = List.of(event(1, "hf died", 80, "hfid slayer_hfid site_id", "101 100 3"),
			event(2, "hf destroyed site", 80, "attacker_hfid site_id", "100 3"));
		return w.build();
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** Generates the site's chunks, builds it, and wakes it. */
	private static void raise(ServerLevel level, StoryLevel story, int site) {
		StoryLevel.PlacedSite place = story.place(site).orElseThrow();
		int reach = place.plan().radius() + 16;
		for (int cx = place.centerX() - reach >> 4; cx <= place.centerX() + reach >> 4; cx++) {
			for (int cz = place.centerZ() - reach >> 4; cz <= place.centerZ() + reach >> 4; cz++) {
				level.setChunkForced(cx, cz, true);
				LivingGameTest.decorate(level, story, cx, cz);
			}
		}
		Inhabitants.populate(level, story, place);
	}

	private static LivingEntity find(ServerLevel level, StoryLevel story, int site, int figure) {
		StoryLevel.PlacedSite place = story.place(site).orElseThrow();
		AABB area = new AABB(new BlockPos(place.centerX(), 0, place.centerZ())).inflate(100, 400, 100);
		return level.getEntitiesOfClass(LivingEntity.class, area, e -> Inhabitants.figureId(e) == figure).stream().findFirst()
			.orElseThrow(() -> new IllegalStateException("Figure " + figure + " is not at site " + site));
	}

	/** Generates every settlement of the sample export with the real terrain, and looks for its doors and people. */
	@GameTest(maxTicks = 1200)
	public void townsStandOnTheGeneratedLand(GameTestHelper helper) {
		ServerLevel level = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		int living = 0;
		for (StoryLevel.PlacedSite place : story.places()) {
			for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
				TownPlan.Plot plot = placed.plot();
				if (plot.use() == TownPlan.Use.DEN) continue;
				if (plot.use() == TownPlan.Use.TENT || plot.use() == TownPlan.Use.FIRE) {
					check(level.getBlockState(placed.at(0, 0, 0)).isSolid(), "No ground under " + placed);
					continue;
				}
				BlockPos door = placed.at(0, 1, plot.depth() / 2);
				boolean ruined = place.plan().fate().kind().ruined();
				check(ruined ? level.getBlockState(door).isAir() : level.getBlockState(door).getBlock() instanceof DoorBlock,
					"No way into " + placed + " but " + level.getBlockState(door));
				check(level.getBlockState(placed.at(0, 0, 0)).isSolid(), "No floor in " + placed);
				check(level.getBlockState(placed.at(1, 1, 1)).getFluidState().isEmpty(), "Water in " + placed);
			}
			if (!place.plan().fate().kind().ruined() && !story.residents().of(place.site().id()).isEmpty()) living++;
		}
		check(living > 5, "Only " + living + " living towns");
		for (StoryLevel.PlacedSite place : story.places()) {
			checkStreets(level, story, place);
			if (place.plan().underground()) checkWayDown(level, place);
			if (place.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(place.site())) checkFallAndRepair(level, story, place);
		}

		StoryLevel.PlacedSite town = story.places().stream().filter(p -> p.site().type().equals("town")).findFirst().orElseThrow();
		int reach = town.plan().radius();
		for (int cx = town.centerX() - reach >> 4; cx <= town.centerX() + reach >> 4; cx++) {
			for (int cz = town.centerZ() - reach >> 4; cz <= town.centerZ() + reach >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		Inhabitants.populate(level, story, town);
		StoryLevel.PlacedSite camp = story.places().stream().filter(p -> Outlaws.isCamp(p.site())).findFirst().orElseThrow();
		raise(level, story, camp.site().id());
		StoryLevel.PlacedPlot shop = story.plotsOf(town.site().id()).stream().filter(p -> !Builder.barrels(p.plot()).isEmpty()).findFirst()
			.orElseThrow();
		int[] barrel = Builder.barrels(shop.plot()).getFirst();
		check(level.getBlockEntity(shop.at(barrel[0], barrel[1], barrel[2])) instanceof Container stock && !stock.isEmpty(), "Empty barrel in " + shop);
		check(level.getBlockEntity(Stores.hoardAt(story, camp)) instanceof Container loot && !loot.isEmpty(), "No loot in the camp");
		helper.runAfterDelay(100, () -> {
			AABB tents = new AABB(new BlockPos(camp.centerX(), camp.gateY(), camp.centerZ())).inflate(60);
			List<Mob> gang = level.getEntitiesOfClass(Mob.class, tents, m -> MobRoles.of(m) == Role.BANDIT);
			check(gang.size() == 5, "The gang has " + gang.size() + " members");
			HistoricalFigure chief = story.residents().of(camp.site().id()).getFirst();
			check(MobRoles.of(find(level, story, camp.site().id(), chief.id())) == Role.BANDIT, "The chief is no bandit");
			AABB counter = new AABB(shop.at(0, 1, 0)).inflate(24);
			int people = Goods.civilizationOf(story.history(), town.site());
			check(level.getEntitiesOfClass(Villager.class, counter, v -> Inhabitants.figureId(v) < 0 && MobRoles.civilizationOf(v) == people
				&& !v.getVillagerData().profession().is(VillagerProfession.NONE) && !v.getOffers().isEmpty()).size() > 0, "Nobody keeps the shop");
			for (HistoricalFigure person : story.residents().of(town.site().id())) {
				if (StoryData.of(level).isGone(person.id())) continue;
				LivingEntity body = find(level, story, town.site().id(), person.id());
				check(!(body instanceof Villager villager) || villager.isBaby() || Goods.tradeOf(person.associatedType()).isEmpty()
					|| !villager.getOffers().isEmpty(), person.name() + ", a " + person.associatedType() + ", has nothing to trade");
			}
			helper.succeed();
		});
	}

	/** Nothing the land does while it is generated may keep a building from changing. All in one tick, so other tests do not notice. */
	private static void checkFallAndRepair(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		List<BlockPos> mushrooms = place.plan().underground() ? List.of() : plantMushrooms(level, story, place);
		Aftermath.show(level, story, place, SiteFate.Kind.STANDING, SiteFate.Kind.SACKED);
		checkDoors(level, story, place, false);
		if (place.plan().underground()) checkWayDown(level, new StoryLevel.PlacedSite(place.site(), place.plan().shownAs(SiteFate.Kind.SACKED), place.centerX(), place.centerZ(),
			place.hallY(), place.gateY(), place.wayDown()));
		Aftermath.show(level, story, place, SiteFate.Kind.SACKED, SiteFate.Kind.STANDING);
		checkDoors(level, story, place, true);
		if (place.plan().underground()) checkWayDown(level, place);
		for (BlockPos pos : mushrooms) if (level.getBlockState(pos).is(Blocks.BROWN_MUSHROOM)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
	}

	/** Mushrooms spread into dark rooms by themselves. One in each house. */
	private static List<BlockPos> plantMushrooms(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		List<BlockPos> planted = new ArrayList<>();
		for (StoryLevel.PlacedPlot plot : story.plotsOf(place.site().id())) {
			BlockPos.betweenClosedStream(plot.at(-1, 1, -1), plot.at(1, 1, 1)).filter(pos -> level.getBlockState(pos).isAir()).findFirst().map(BlockPos::immutable).ifPresent(pos -> {
				level.setBlock(pos, Blocks.BROWN_MUSHROOM.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				planted.add(pos);
			});
		}
		check(!planted.isEmpty(), "No room for a mushroom in " + place.site().name());
		return planted;
	}

	private static void checkDoors(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, boolean whole) {
		for (StoryLevel.PlacedPlot plot : story.plotsOf(place.site().id())) {
			boolean door = level.getBlockState(plot.at(0, 1, plot.plot().depth() / 2)).getBlock() instanceof DoorBlock;
			if (door == whole) continue;
			throw new IllegalStateException((whole ? "Not repaired: " : "Not damaged: ")
				+ Aftermath.obstacle(level, story, plot, whole ? SiteFate.Kind.SACKED : SiteFate.Kind.STANDING) + " in " + plot);
		}
	}

	static void checkStreets(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		int reach = place.plan().radius(), blocked = 0, walked = 0;
		BlockPos first = null;
		Set<BlockPos> steps = new HashSet<>();
		story.plotsOf(place.site().id()).forEach(plot -> Doorsteps.blocks(story, plot, (pos, state) -> steps.add(pos)));
		// The town may have grown in another test, and what a new house has outside reaches one block into the street, as with the old ones.
		List<TownPlan.Plot> lots = Expansion.lots(place.plan(), false);
		for (int x = place.centerX() - reach; x <= place.centerX() + reach; x++) {
			for (int z = place.centerZ() - reach; z <= place.centerZ() + reach; z++) {
				int dx = x - place.centerX(), dz = z - place.centerZ();
				if (lots.stream().anyMatch(lot -> Math.abs(dx - lot.x()) <= lot.reachX() + 1 && Math.abs(dz - lot.z()) <= lot.reachZ() + 1)) continue;
				int ground = story.dry().at(x, z);
				for (int y = ground + 1; y <= ground + 2; y++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!story.isOverStreet(pos) || story.isBuilt(pos) || steps.contains(pos)) continue;
					walked++;
					// Land that was put away in another test's winter has its snow until the next tick.
					if (Seasons.withoutWinter(level.getChunkAt(pos), pos, level.getBlockState(pos)).getCollisionShape(level, pos).isEmpty()) continue;
					blocked++;
					if (first == null) first = pos;
				}
			}
		}
		check(blocked == 0, blocked + " of " + walked + " blocks of street are blocked in " + place.site().name() + ", such as " + first
			+ (first == null ? "" : " by " + level.getBlockState(first)));
	}

	/** The gate opens for a button, and the stair ends in open cavern. */
	private static void checkWayDown(ServerLevel level, StoryLevel.PlacedSite place) {
		String name = place.site().name();
		DeepStair way = place.wayDown().orElseThrow(() -> new IllegalStateException("No way down from " + name));
		BlockPos stair = new BlockPos(place.centerX() + way.x(), place.hallY(), place.centerZ() + way.z(place.plan()));
		BlockPos gate = stair.offset(-2, 1, -3 * way.side());
		if (place.plan().fate().kind().ruined()) {
			check(level.getBlockState(gate).isAir() && level.getBlockState(gate.above()).isAir(), "The gate of a ruin is shut: " + name);
		} else {
			BlockPos button = gate.offset(1, 1, -way.side());
			check(level.getBlockState(gate).is(Blocks.IRON_DOOR) && level.getBlockState(gate.above()).is(Blocks.IRON_DOOR), "No gate in " + name);
			check(level.getBlockState(button).getBlock() instanceof ButtonBlock, "No button outside the gate, but " + level.getBlockState(button));
			check(level.getBlockState(gate.offset(1, 1, way.side())).getBlock() instanceof ButtonBlock, "No button inside the gate");
			((ButtonBlock) level.getBlockState(button).getBlock()).press(level.getBlockState(button), level, button, null);
			check(level.getBlockState(gate).getValue(DoorBlock.OPEN), "The button does not open the gate of " + name);
		}
		BlockPos foot = stair.below(way.drop());
		int open = 0;
		for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-12, 1, -12), foot.offset(12, 3, 12))) {
			if (Math.max(Math.abs(pos.getX() - foot.getX()), Math.abs(pos.getZ() - foot.getZ())) > DeepStair.PLATFORM && level.getBlockState(pos).isAir()) open++;
		}
		check(open > 300, "Only " + open + " blocks of cavern around the foot of the stair in " + name);
		check(level.getBlockState(foot.offset(0, 0, 4)).isSolid(), "No floor at the foot of the stair");
	}

	/** Runs apart, because a relic from the dragon goes into history, and then all creatures of the level live in this small world. */
	@GameTest(environment = "dfworlds-test:history_played", maxTicks = 400)
	public void historyCanBePlayed(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		DfWorld world = world();
		WorldScale.Area area = WorldScale.of(world).areaOf(world.site(TOWN));
		level.getChunk(area.minX() >> 4, area.minZ() >> 4);
		int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE, area.minX(), area.minZ()) - 1;
		StoryLevel story = new StoryLevel(world, (x, z) -> ground, (x, z) -> ground, (x, z) -> OptionalInt.empty());
		// The test world stays on disk between runs, so forget what earlier ones did.
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		for (int site : new int[] {TOWN, LAIR, RUIN, FORTRESS}) raise(level, story, site);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();

		// Entities join the level's lookup a moment after their chunk is ready.
		helper.runAfterDelay(100, () -> {
			for (StoryLevel.PlacedPlot home : story.plotsOf(TOWN)) {
				TownPlan.Plot plot = home.plot();
				BlockPos door = home.at(0, 1, plot.depth() / 2);
				check(level.getBlockState(door).getBlock() instanceof DoorBlock, "No door at " + door);
				check(level.getBlockState(door.above()).getBlock() instanceof DoorBlock, "Half a door at " + door);
				check(level.getBlockState(home.at(0, 1, plot.depth() / 2 - 1)).isAir(), "Blocked doorway at " + door);
				check(level.getBlockState(home.at(plot.width() / 2, 2, 0)).equals(Masonry.state(plot.look(), Brick.of(Stuff.CARVED))), "No engraving");
			}

			StoryLevel.PlacedSite fortress = story.place(FORTRESS).orElseThrow();
			check(fortress.hallY() < ground - 10, "The halls are not underground");
			check(level.getBlockState(new BlockPos(fortress.centerX() - 1, fortress.gateY(), fortress.centerZ() - 2)).getBlock() instanceof StairBlock,
				"No stair in the gate's floor");
			for (StoryLevel.PlacedPlot room : story.plotsOf(FORTRESS)) {
				if (room.plot().use() == TownPlan.Use.GATE) continue;
				check(level.getBlockState(room.at(0, 1, room.plot().depth() / 2)).getBlock() instanceof DoorBlock, "No door to " + room);
				check(level.getBlockState(room.at(0, 1, 0)).isAir(), "Not carved: " + room);
				check(level.getBlockState(new BlockPos(room.x(), ground, room.z())).getBlock() != Blocks.AIR, "The ground above a room is gone");
			}

			Discovery discovery = new Discovery();
			StoryLevel.PlacedPlot hut = story.plotsOf(RUIN).getFirst();
			check(discovery.read(level, story, player, hut.at(hut.plot().width() / 2, 2, 0)), "Engraving cannot be read");
			StoryData data = StoryData.of(level);
			StoryData.Journal journal = data.journal(player.getUUID());
			check(!journal.knownEvents().isEmpty(), "Reading taught nothing");

			HistoricalFigure heir = world.figure(HEIR);
			find(level, story, TOWN, HEIR);
			Conversation talk = new Conversation(level, story, player);
			talk.accept("slay_beast/" + DRAGON);
			talk.accept("recover_artifact/" + CROWN);
			check(journal.accepted().size() == 2, "Accepted " + journal.accepted());
			talk.talk(heir);
			check(journal.finished().isEmpty(), "Finished before anything was done");

			// Both places with a quest are promised already, so there is nothing left to hear.
			talk.reply(heir, "rumor");
			check(journal.rumors().isEmpty(), "Heard about a promise again");
			Set<String> promises = Set.copyOf(journal.accepted());
			journal.accepted().clear();
			talk.reply(heir, "rumor");
			talk.reply(heir, "rumor");
			talk.reply(heir, "rumor");
			check(journal.rumors().keySet().equals(Set.of(LAIR, RUIN)), "Heard about " + journal.rumors());
			List<MapMarker> marks = MapMarkers.of(level).of(player.getUUID());
			StoryLevel.PlacedSite lair = story.place(LAIR).orElseThrow();
			check(marks.size() == 2 && marks.stream().allMatch(MapMarker::followed), "Markers: " + marks);
			check(marks.stream().anyMatch(m -> m.name().equals("Dragon: The Scorched Maw") && m.x() == lair.centerX() && m.z() == lair.centerZ()), "Markers: " + marks);
			check(data.rumored().equals(Set.of(LAIR, RUIN)), "History may change what the rumors are about");
			player.snapTo(lair.centerX(), ground + 1, lair.centerZ());
			discovery.checkArrival(level, story, player);
			check(MapMarkers.of(level).of(player.getUUID()).size() == 1, "The marker is still there after arriving");
			check(data.rumored().equals(Set.of(RUIN)), "The rumor is still open after arriving");
			journal.accepted().addAll(promises);

			find(level, story, LAIR, DRAGON).hurtServer(level, level.damageSources().playerAttack(player), 100_000);
			check(data.deeds().stream().anyMatch(d -> d.kind() == Deed.Kind.SLEW && d.subjectId() == DRAGON), "Kill was not remembered");
			talk.talk(heir);
			check(journal.finished().contains("slay_beast/" + DRAGON), "No thanks for the dragon");
			Quest slain = story.quest("slay_beast/" + DRAGON).orElseThrow();
			check(Money.of(player) >= Coins.silver(Prices.quest(slain.renown())), "No reward");
			check(journal.owed().isEmpty() && !Bounty.choices(slain.key(), slain.renown()).isEmpty(), "Nothing to choose for a dragon");
			// With the conversation screen, the player picks. What they do not pick at once is kept for them.
			check(Bounty.promise(slain).contains("you may pick one"), "They do not say what they pay: " + Bounty.promise(slain));
			check(Bounty.pay(player, journal, slain) && TOWN == journal.owed().get(slain.key()).site(), "Nothing is owed");
			check(StoryData.Journal.CODEC.parse(JsonOps.INSTANCE, StoryData.Journal.CODEC.encodeStart(JsonOps.INSTANCE, journal).getOrThrow()).getOrThrow().owed()
				.equals(journal.owed()), "What is owed is not saved");
			List<TalkView.Reply> choices = Bounty.replies(journal, Bounty.owedIn(journal, TOWN));
			check(choices.size() == 3 && Bounty.pick(player, journal, RUIN, choices.get(1).id()) == null, "Picked in the wrong town: " + choices);
			int things = (int) player.getInventory().getNonEquipmentItems().stream().filter(s -> !s.isEmpty()).count();
			check(Bounty.pick(player, journal, TOWN, choices.get(1).id()) != null && Bounty.pick(player, journal, TOWN, choices.get(0).id()) == null, "Picked nothing, or twice");
			check(player.getInventory().getNonEquipmentItems().stream().filter(s -> !s.isEmpty()).count() == things + 1, "Nothing was handed over");
			check(Society.friendship(player, HEIR) >= 30, "The heir is not grateful");

			ItemStack crown = ItemStack.EMPTY;
			for (StoryLevel.PlacedPlot plot : story.plotsOf(RUIN)) {
				if (level.getBlockEntity(plot.at(1, 1, -1)) instanceof ChestBlockEntity chest) crown = chest.getItem(0);
			}
			check(Relics.idOf(crown) == CROWN, "The crown is not in the ruin");
			player.addItem(crown.copy());
			talk.talk(heir);
			check(journal.finished().contains("recover_artifact/" + CROWN), "No thanks for the crown");
			check(story.questMaker().open(data.deeds()).isEmpty(), "Finished quests are still offered");
			check(!Discovery.journal(level, story, player).isEmpty(), "No journal");

			StoryLevel.PlacedSite ruin = story.place(RUIN).orElseThrow();
			BlockPos bell = new BlockPos(ruin.centerX(), ground + 1, ruin.centerZ());
			// Beds from an earlier run are still in the saved test world.
			for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-5, 0, -4), bell.offset(5, 0, 4))) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			check(Reclaiming.ring(level, story, player, bell) && data.reclaimed(RUIN).isEmpty(), "Reclaimed without beds");
			for (int i = 0; i < Reclaiming.BEDS_NEEDED; i++) {
				level.setBlockAndUpdate(bell.offset(i - 3, 0, 3), Blocks.BED.red().defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
			}
			Reclaiming.ring(level, story, player, bell);
			check(data.reclaimed(RUIN).isPresent(), "Six beds and a bell did not reclaim the ruin");
			check(level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(3)).size() >= Reclaiming.BEDS_NEEDED, "No settlers came");

			// A day later, with more beds, more settlers move in.
			for (int i = 0; i < 8; i++) {
				level.setBlockAndUpdate(bell.offset(i - 4, 0, -3), Blocks.BED.red().defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
			}
			player.snapTo(ruin.centerX(), ground + 1, ruin.centerZ());
			AABB hamlet = new AABB(bell).inflate(60);
			int before = level.getEntitiesOfClass(Villager.class, hamlet).size();
			Reclaiming.grow(level, story, player);
			check(level.getEntitiesOfClass(Villager.class, hamlet).size() == before, "Settlers came twice in one day");
			data.markGrown(RUIN, -1);
			Reclaiming.grow(level, story, player);
			check(level.getEntitiesOfClass(Villager.class, hamlet).size() == before + 3, "The hamlet did not grow");
			data.markGrown(RUIN, -1);
			Reclaiming.grow(level, story, player);
			check(data.has(Deed.Kind.BECAME_VILLAGE, RUIN), "Twelve people did not make a village");

			var saved = StoryData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
			StoryData loaded = StoryData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
			check(loaded.deeds().equals(data.deeds()), "Deeds did not survive saving");
			check(loaded.journal(player.getUUID()).equals(journal), "Journal did not survive saving");
			StoryModule.setSource(null);
			level.getDataStorage().set(LivingData.TYPE, new LivingData());
			CreatureModule.worldChanged(level, DfWorldsMod.world());
			helper.succeed();
		});
	}
}
