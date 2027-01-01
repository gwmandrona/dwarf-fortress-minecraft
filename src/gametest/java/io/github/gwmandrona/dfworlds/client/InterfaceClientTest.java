package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.injury.BodyPart;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Wound;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Healers;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.travel.Journeys;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.ui.Sighting;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.PromiseMarks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Opens the interface in a real client, in a world made from the sample export, and takes pictures of it. */
public class InterfaceClientTest implements FabricClientGameTest {
	/** Ashenlantern, a human town with a promise to offer. */
	private static final int TOWN = 5;
	/** A town that the player has seen, far enough for a journey. */
	private static final int GOAL = 18;
	/** A swordfighter from another town of the same people. */
	private static final int FOLLOWER = 45;

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			context.runOnClient(client -> client.options.renderDistance().set(8));
			game.getServer().runCommand("gamerule send_command_feedback false");
			game.getServer().runCommand("gamerule show_advancement_messages false");
			game.getServer().runCommand("time set 2000");
			game.getServer().runCommand("gamerule advance_time false");
			game.getServer().runCommand("gamerule spawn_mobs false");
			int[] town = game.getServer().computeOnServer(server -> {
				StoryLevel.PlacedSite place = story(server).place(TOWN).orElseThrow();
				int x = place.centerX() + 4, z = place.centerZ() + place.plan().radius() + 11;
				return new int[] {x, story(server).ground().at(x, z) + 1, z};
			});
			game.getServer().runCommand("tp @p " + town[0] + " " + town[1] + " " + town[2] + " 205 8");
			game.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:iron_sword");
			game.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:bow");
			game.getServer().runCommand("item replace entity @p hotbar.2 with minecraft:torch 32");
			game.getServer().runCommand("item replace entity @p hotbar.3 with minecraft:bread 9");
			game.getServer().runCommand("item replace entity @p hotbar.4 with minecraft:cobblestone 64");
			game.getServer().runCommand("item replace entity @p armor.chest with minecraft:chainmail_chestplate");
			game.getServer().runCommand("item replace entity @p armor.legs with minecraft:iron_leggings");
			context.waitTicks(60);
			game.getServer().runCommand("gamemode survival @p");

			game.getServer().runOnServer(InterfaceClientTest::playALittle);
			context.waitTicks(110);
			clearChat(context);
			picture(context, "normal-play");

			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(60);
			picture(context, "character");
			// The button under the best skills leads to all of them.
			click(context, 1080, 840);
			click(context, 500, 250);
			picture(context, "skills-combat");
			click(context, 780, 250);
			picture(context, "skills-everyday");
			// Metalsmith, still to be learned.
			click(context, 700, 700);
			picture(context, "skills-unpracticed");
			context.runOnClient(client -> {
				for (Skill skill : Skill.values()) {
					int lines = 0;
					for (String words : List.of(skill.effect(14), skill.effect(15), skill.practice())) {
						lines += client.font.split(Component.literal(words), 138).size();
					}
					check(lines <= 9, skill.title() + " does not fit on its page");
				}
			});
			openTab(context, JournalScreen.Tab.PROMISES);
			// The dragon, then its place on the map.
			click(context, 640, 330);
			picture(context, "promises");
			click(context, 1266, 912);
			picture(context, "map");
			openTab(context, JournalScreen.Tab.HISTORY);
			picture(context, "history");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitFor(client -> client.gui.screen() == null);

			String promise = game.getServer().computeOnServer(InterfaceClientTest::meetTheGiver);
			context.waitTicks(100);
			clearChat(context);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(3);
			picture(context, "talk");
			reply(context, "accept:" + promise);
			context.waitTicks(10);
			picture(context, "talk-promised");
			game.getServer().runOnServer(server -> {
				ServerPlayer player = player(server);
				check(StoryData.of(player.level()).journal(player.getUUID()).accepted().contains(promise), "the promise was not kept in mind");
				check(PromiseMarks.wanted(player, story(server)).size() == 3, "a promise has no mark");
			});
			// The offer is gone, so ask about the place.
			int known = game.getServer().computeOnServer(server -> known(server));
			reply(context, "story");
			context.waitTicks(10);
			picture(context, "talk-story");
			check(game.getServer().computeOnServer(server -> known(server)) == known + 1, "the story taught nothing");
			game.getServer().runOnServer(server -> server.getCommands().performPrefixedCommand(
				player(server).createCommandSourceStack().withPermission(PermissionSet.ALL_PERMISSIONS), "df pass 4"));
			known = game.getServer().computeOnServer(server -> known(server));
			reply(context, "news");
			context.waitTicks(10);
			picture(context, "talk-news");
			check(game.getServer().computeOnServer(server -> known(server)) == known + 1, "a year brought no news");
			reply(context, "rumor");
			context.waitTicks(10);
			picture(context, "talk-rumor");
			check(game.getServer().computeOnServer(server -> MapMarkers.of(player(server).level()).of(player(server).getUUID()).size()) == 1, "the rumor is not on the map");
			reply(context, "about");
			context.waitTicks(10);
			picture(context, "talk-about");
			reply(context, "ties");
			context.waitTicks(10);
			picture(context, "talk-ties");
			reply(context, "wish");
			context.waitTicks(10);
			picture(context, "talk-wish");
			// What they like, then back to the usual replies.
			reply(context, "taste");
			context.waitTicks(10);
			reply(context, "back");
			context.waitTicks(10);
			reply(context, "trade");
			context.waitForScreen(MerchantScreen.class);
			context.waitTicks(3);
			check(!game.getServer().computeOnServer(server -> Listening.hasListener(player(server))), "the talk went on behind the trades");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			openTab(context, JournalScreen.Tab.RELATIONSHIPS);
			picture(context, "relationships");
			openTab(context, JournalScreen.Tab.MAP);
			picture(context, "map-rumor");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitFor(client -> client.gui.screen() == null);
			// Only the player's own markers matter from here on.
			game.getServer().runOnServer(server -> {
				MapMarkers markers = MapMarkers.of(player(server).level());
				List.copyOf(markers.of(player(server).getUUID())).forEach(m -> markers.remove(player(server).getUUID(), m.id()));
			});

			game.getServer().runOnServer(InterfaceClientTest::meetAFollower);
			context.waitTicks(40);
			clearChat(context);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(3);
			picture(context, "talk-join");
			reply(context, "join");
			context.waitTicks(10);
			picture(context, "talk-joined");
			check(game.getServer().computeOnServer(server -> Companions.isCompanion(player(server).level(), FOLLOWER)), "nobody joined");
			reply(context, "status");
			context.waitTicks(10);
			picture(context, "talk-condition");
			check(game.getServer().computeOnServer(server -> Listening.hasListener(player(server))), "nobody stands still for the talk");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			context.waitTicks(3);
			check(!game.getServer().computeOnServer(server -> Listening.hasListener(player(server))), "the talk never ended");

			game.getServer().runOnServer(server -> {
				Villager companion = Companions.partyOf(player(server)).getFirst().body();
				companion.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				companion.setGuaranteedDrop(EquipmentSlot.CHEST);
				companion.setHealth(13);
			});
			context.waitTicks(3);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			openTab(context, JournalScreen.Tab.PARTY);
			picture(context, "party");
			click(context, 1100, 916);
			context.waitTicks(10);
			picture(context, "party-waiting");
			check(game.getServer().computeOnServer(server -> Companions.isWaiting(Companions.partyOf(player(server)).getFirst().body())),
				"the companion does not wait");

			openTab(context, JournalScreen.Tab.MAP);
			click(context, 1340, 916);
			picture(context, "marker-placing");
			click(context, 620, 420);
			// With a J, which must not close the journal.
			context.getInput().typeChars("Jeweled cave");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitTicks(2);
			picture(context, "marker-naming");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(10);
			click(context, 1340, 676);
			context.waitTicks(30);
			picture(context, "marker-followed");
			// Another one, where the player stands.
			click(context, 1340, 916);
			click(context, 1340, 400);
			context.getInput().typeChars("Camp");
			click(context, 1340, 836);
			context.waitTicks(10);
			game.getServer().runOnServer(server -> {
				List<MapMarker> markers = MapMarkers.of(player(server).level()).of(player(server).getUUID());
				check(markers.stream().map(MapMarker::name).toList().equals(List.of("Jeweled cave", "Camp")), "wrong markers: " + markers);
				check(markers.getFirst().followed() && !markers.getLast().followed(), "the wrong marker is followed");
				check(markers.getLast().x() == player(server).getBlockX() && markers.getLast().y() == player(server).getBlockY(), "the camp is elsewhere");
			});
			picture(context, "marker-camp");
			// Remove it, and be sure.
			click(context, 1340, 836);
			click(context, 1340, 836);
			context.waitTicks(10);
			check(game.getServer().computeOnServer(server -> MapMarkers.of(player(server).level()).of(player(server).getUUID()).size()) == 1,
				"the marker was not removed");

			openTab(context, JournalScreen.Tab.PARTY);
			click(context, 1390, 916);
			picture(context, "party-parting");
			click(context, 1390, 916);
			context.waitTicks(10);
			picture(context, "party-empty");
			check(!game.getServer().computeOnServer(server -> Companions.isCompanion(player(server).level(), FOLLOWER)), "the companion did not leave");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitFor(client -> client.gui.screen() == null);
			clearChat(context);
			picture(context, "marks-in-play");
			compassAndMap(context, game);
			wounds(context, game);
			travel(context, game);
			awayFromTheLand(context, game);
		}
	}

	/** The strip at the top and the map in the corner. */
	private static void compassAndMap(ClientGameTestContext context, TestSingleplayerContext game) {
		context.runOnClient(client -> {
			check(AdventurerHud.marks().stream().filter(m -> m.name().equals("Jeweled cave")).count() == 1, "the pinned marker is not on the compass");
			check(AdventurerHud.marks().size() == 4, "a promise is not on the compass");
			check(AdventurerHud.explored().knows(client.player.getBlockX() + 40, client.player.getBlockZ()), "the land nearby is not on the map");
			check(!AdventurerHud.explored().knows(client.player.getBlockX() + 130, client.player.getBlockZ()), "the map shows land nobody went to");
		});
		// Someone behind the player, and someone in front.
		int[] foes = game.getServer().computeOnServer(server -> {
			ServerPlayer player = player(server);
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 100_000));
			player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(6)).forEach(Entity::discard);
			// Trees grow somewhere else in every world, and one of them could hide the enemy in view.
			for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-1, 0, 0), player.blockPosition().offset(4, 4, -7))) {
				BlockState state = player.level().getBlockState(pos);
				if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
			int[] ids = new int[2];
			for (int i = 0; i < 2; i++) {
				Mob foe = EntityTypes.HUSK.create(player.level(), EntitySpawnReason.EVENT);
				foe.setNoAi(true);
				foe.setCustomName(Component.literal(i == 0 ? "Husk" : "Ambusher"));
				foe.setPos(player.getX() + (i == 0 ? 3 : -4), player.getY() + 0.5, player.getZ() + (i == 0 ? -6 : 8));
				player.level().addFreshEntity(foe);
				ids[i] = foe.getId();
			}
			// The player stands outside the town, where nobody has to come by.
			Villager neighbor = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.EVENT);
			neighbor.setNoAi(true);
			neighbor.setPos(player.getX() - 12, player.getY() + 0.5, player.getZ() + 2);
			player.level().addFreshEntity(neighbor);
			player.connection.teleport(player.getX(), player.getY(), player.getZ(), 206, 5);
			return ids;
		});
		game.getServer().runCommand("bossbar add dfworlds:test \"Tekkud, the dragon\"");
		game.getServer().runCommand("bossbar set dfworlds:test players @p");
		context.waitTicks(30);
		clearChat(context);
		picture(context, "compass-and-map");
		context.runOnClient(client -> {
			check(AdventurerHud.sightings().contains(new Sighting(foes[0], Sighting.Kind.ENEMY)), "the enemy in view is missing");
			check(AdventurerHud.sightings().stream().noneMatch(s -> s.entityId() == foes[1]), "the ambusher was given away");
			check(AdventurerHud.sightings().stream().anyMatch(s -> s.kind() == Sighting.Kind.PERSON), "no townspeople on the map");
		});
		game.getServer().runCommand("bossbar remove dfworlds:test");
		for (AdventurerHud.Zoom zoom : List.of(AdventurerHud.Zoom.FAR, AdventurerHud.Zoom.OFF, AdventurerHud.Zoom.NEAR)) {
			context.getInput().pressKey(InputConstants.KEY_M);
			context.waitTicks(15);
			check(context.computeOnClient(client -> HudOptions.zoom()) == zoom, "the key does not lead to " + zoom);
			picture(context, "map-" + zoom.name().toLowerCase(Locale.ROOT));
		}
		context.getInput().pressKey(InputConstants.KEY_M);
		game.getServer().runOnServer(server -> {
			for (int id : foes) {
				player(server).level().getEntity(id).discard();
			}
			player(server).removeEffect(MobEffects.NIGHT_VISION);
		});
		context.waitTicks(70);

		// Pin a place straight from the world map.
		int before = context.computeOnClient(client -> AdventurerHud.marks().size());
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		openTab(context, JournalScreen.Tab.MAP);
		picture(context, "map-place");
		click(context, 1340, 836);
		context.waitTicks(30);
		picture(context, "map-place-pinned");
		check(context.computeOnClient(client -> AdventurerHud.marks().size()) == before + 1, "the place was not pinned");
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitFor(client -> client.gui.screen() == null);

		// The map is still there after it was put away and read again.
		context.runOnClient(client -> {
			Path folder = client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("dfworlds-minimap");
			int x = client.player.getBlockX(), z = client.player.getBlockZ();
			AdventurerHud.explored().close();
			ExploredLand again = new ExploredLand(folder);
			check(again.knows(x, z) && again.knows(x + 40, z), "the map was not saved");
			again.close();
		});
	}

	/** Across the world by the map, first in peace and then into an ambush. */
	private static void travel(ClientGameTestContext context, TestSingleplayerContext game) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
		// Time stands still in the rest of this test.
		game.getServer().runCommand("gamerule advance_time true");
		int hours = game.getServer().computeOnServer(server -> (int) (player(server).level().getDefaultClockTime() / 1000));
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		openTab(context, JournalScreen.Tab.MAP);
		StoryLevel.PlacedSite goal = game.getServer().computeOnServer(server -> story(server).place(GOAL).orElseThrow());
		int[] onMap = context.computeOnClient(client -> {
			JournalScreen journal = (JournalScreen) client.gui.screen();
			int size = Look.HEIGHT - 2 * StoneScreen.MARGIN + 2;
			return new int[] {journal.left + StoneScreen.MARGIN - 1 + journal.drawnMap().pointX(goal.centerX(), size),
				journal.top + StoneScreen.MARGIN - 1 + journal.drawnMap().pointY(goal.centerZ(), size)};
		});
		click(context, 4 * onMap[0] + 2, 4 * onMap[1] + 2);
		picture(context, "travel-place");
		click(context, 1340, 756);
		context.waitTicks(10);
		picture(context, "travel-offer");
		game.getServer().runCommand("gamerule dfworlds:ambushes false");
		click(context, 1340, 836);
		context.waitForScreen(TravelScreen.class);
		context.waitTicks(25);
		picture(context, "travel-underway");
		context.waitFor(client -> client.gui.screen() == null, 1400);
		context.waitTicks(20);
		picture(context, "travel-arrived");
		game.getServer().runOnServer(server -> {
			ServerPlayer player = player(server);
			check(goal.distance(player.getBlockX(), player.getBlockZ()) < 80, "the player is elsewhere");
			check(Companions.partyOf(player).getFirst().body().distanceTo(player) < 12, "the companion was left behind");
			check(player.level().getDefaultClockTime() / 1000 > hours, "no time went by");
			StoryLevel.PlacedSite camp = story(server).places().stream().filter(p -> Outlaws.isCamp(p.site())).findFirst().orElseThrow();
			check(Journeys.setOutInto(player, new TravelView.Goal(false, TOWN), new Peril(Peril.Kind.BANDITS, camp.site().ownerId(), camp.site().id(), 1)),
				"there is no room for an ambush");
		});
		context.waitForScreen(TravelScreen.class);
		context.waitFor(client -> client.gui.screen() == null, 1400);
		context.waitTicks(15);
		picture(context, "travel-ambush");
		game.getServer().runCommand("gamemode creative @p");
		game.getServer().runCommand("gamerule advance_time false");
	}

	/** Neither a cave nor the Nether may leave traces on the map of the land. */
	private static void awayFromTheLand(ClientGameTestContext context, TestSingleplayerContext game) {
		int[] deep = game.getServer().computeOnServer(server -> {
			ServerPlayer player = player(server);
			player.setGameMode(GameType.SPECTATOR);
			int x = player.getBlockX(), z = player.getBlockZ() + 400;
			return new int[] {x, story(server).ground().at(x, z) - 40, z};
		});
		game.getServer().runCommand("tp @p " + deep[0] + " " + deep[1] + " " + deep[2]);
		context.waitTicks(100);
		context.runOnClient(client -> {
			check(AdventurerHud.explored().isUnderground(), "the player is not underground");
			check(!AdventurerHud.explored().knows(deep[0], deep[2]), "a cave shows the land above");
		});
		picture(context, "map-underground");
		game.getServer().runCommand("execute in minecraft:the_nether run tp @p 3000 200 3000");
		context.waitTicks(100);
		check(context.computeOnClient(client -> AdventurerHud.explored() == null), "the map shows outside of the land");
		game.getServer().runCommand("execute in minecraft:overworld run tp @p " + deep[0] + " 250 " + deep[2]);
		context.waitTicks(100);
		context.runOnClient(client -> {
			check(AdventurerHud.explored().knows(deep[0], deep[2]), "the map does not come back");
			check(!AdventurerHud.explored().knows(3000, 3000), "the Nether is on the map");
		});
	}

	/** Lasting wounds: seen beside the hotbar and in the journal, treated there, and by a healer. */
	private static void wounds(ClientGameTestContext context, TestSingleplayerContext game) {
		game.getServer().runCommand("gamerule dfworlds:injuries true");
		game.getServer().runOnServer(server -> {
			meetAFollower(server);
			ServerPlayer player = player(server);
			Villager friend = player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(6)).getFirst();
			Companions.ask(player, friend, story(server).world().figure(FOLLOWER), false);
		});
		game.getServer().runCommand("give @p minecraft:string 2");
		game.getServer().runCommand("give @p minecraft:stick 2");
		context.waitTicks(25);
		game.getServer().runOnServer(server -> {
			ServerPlayer player = player(server);
			Injuries.wound(player, Wound.fresh(BodyPart.LEFT_LEG, Wound.Kind.FRACTURE));
			Injuries.wound(player, Wound.fresh(BodyPart.SWORD_ARM, Wound.Kind.CUT));
			Injuries.wound(player, Wound.fresh(BodyPart.TORSO, Wound.Kind.FRACTURE));
			Injuries.wound(Injuries.company(player).getFirst(), Wound.fresh(BodyPart.SHIELD_ARM, Wound.Kind.CUT));
		});
		context.waitTicks(5);
		picture(context, "wounded");
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		openTab(context, JournalScreen.Tab.SKILLS);
		picture(context, "skills-with-wounds");
		openTab(context, JournalScreen.Tab.PARTY);
		picture(context, "party-wounded");
		openTab(context, JournalScreen.Tab.WOUNDS);
		picture(context, "wounds");
		// The broken leg is on top.
		click(context, 1464, 404);
		context.waitTicks(10);
		picture(context, "wounds-treated");
		check(game.getServer().computeOnServer(server -> Injuries.of(player(server)).untreated().size()) == 2, "the leg was not treated");
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitFor(client -> client.gui.screen() == null);
		clearChat(context);

		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(TalkScreen.class);
		context.waitTicks(3);
		picture(context, "talk-wounded-companion");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);

		game.getServer().runOnServer(server -> {
			StoryLevel story = story(server);
			// The companion keeps close enough to be treated too.
			Injuries.company(player(server)).getFirst().teleportTo(player(server).getX(), player(server).getY(), player(server).getZ() + 3);
			meet(server, Healers.among(story.residents().of(TOWN), story.residents(), story.year()).orElseThrow());
		});
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(TalkScreen.class);
		context.waitTicks(3);
		picture(context, "talk-healer");
		// Whoever bleeds cannot set out on the journey that comes next.
		reply(context, "heal");
		context.waitTicks(10);
		picture(context, "talk-healed");
		check(game.getServer().computeOnServer(server -> Injuries.of(player(server)).untreated().isEmpty()), "the healer did not help");
	}

	private static int known(MinecraftServer server) {
		return StoryData.of(player(server).level()).journal(player(server).getUUID()).knownEvents().size();
	}

	/** Presses the number of this reply, which depends on what else there is to say. */
	static void reply(ClientGameTestContext context, String id) {
		int index = context.computeOnClient(client -> ((TalkScreen) client.gui.screen()).replies().stream().map(TalkView.Reply::id).toList().indexOf(id));
		check(index >= 0, "nothing to say about " + id);
		context.getInput().pressKey(InputConstants.KEY_1 + index);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static void clearChat(ClientGameTestContext context) {
		context.runOnClient(client -> client.gui.hud.getChat().clearMessages(true));
		context.waitTicks(2);
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}

	private static void click(ClientGameTestContext context, double x, double y) {
		context.getInput().setCursorPos(x, y);
		context.waitTick();
		context.getInput().pressMouse(0);
		context.waitTicks(3);
	}

	/** The interface is drawn at four times its size, and the first tab is 92 wide pixels from the left. */
	static void openTab(ClientGameTestContext context, JournalScreen.Tab tab) {
		List<JournalScreen.Tab> shown = context.computeOnClient(client -> ((JournalScreen) client.gui.screen()).shownTabs());
		// More than ten stand closer together.
		int apart = shown.size() > 10 ? (Look.WIDTH - 20 - Look.TAB) / (shown.size() - 1) : Look.TAB + 2;
		click(context, 4 * (92 + 14 + shown.indexOf(tab) * apart), 140);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static StoryLevel story(MinecraftServer server) {
		return StoryModule.storyOf(player(server).level()).orElseThrow();
	}

	/** Gives the player a past, so the screens have something to show. */
	private static void playALittle(MinecraftServer server) {
		ServerPlayer player = player(server);
		StoryLevel story = story(server);
		PlayerSkills.practice(player, Skill.SWORDSMAN, 2900);
		PlayerSkills.practice(player, Skill.FIGHTER, 3300);
		PlayerSkills.practice(player, Skill.ARMOR_USER, 1500);
		PlayerSkills.practice(player, Skill.SHIELD_USER, 800);
		PlayerSkills.practice(player, Skill.ARCHER, 1250);
		PlayerSkills.practice(player, Skill.AMBUSHER, 420);
		PlayerSkills.practice(player, Skill.MINER, 4650);
		PlayerSkills.practice(player, Skill.WOOD_CUTTER, 940);
		PlayerSkills.practice(player, Skill.GROWER, 310);
		PlayerSkills.practice(player, Skill.COOK, 1730);
		PlayerSkills.practice(player, Skill.PERSUADER, 2150);
		PlayerSkills.practice(player, Skill.SWIMMER, 260);
		Standing.change(player, 1, 64);
		Standing.change(player, 0, 31);
		Standing.change(player, 3, -58);
		Standing.change(player, 4, -15);
		StoryData.Journal journal = StoryData.of(player.level()).journal(player.getUUID());
		journal.visitedSites().addAll(List.of(5, 8, 3, 18, 1));
		for (Quest quest : story.questMaker().open(List.of())) {
			if (quest.kind() == Quest.Kind.RECOVER_ARTIFACT && quest.targetId() == 8) {
				journal.finished().add(quest.key());
				StoryData.of(player.level()).add(quest.deed(125, player.getGameProfile().name()));
			} else if (quest.kind() == Quest.Kind.SLAY_BEAST && (quest.targetId() == 96 || quest.targetId() == 97)) {
				journal.accepted().add(quest.key());
			}
		}
		story.world().events().stream().filter(e -> List.of(8, 3, 18, 1, 17).contains(History.id(e, History.SITE)))
			.forEach(e -> journal.knownEvents().add(e.id()));
	}

	/** Puts the player face to face with whoever has a promise to offer in the town. */
	private static String meetTheGiver(MinecraftServer server) {
		ServerPlayer player = player(server);
		StoryLevel story = story(server);
		Quest quest = story.questMaker().open(StoryData.of(player.level()).deeds()).stream().filter(q -> q.giverSiteId() == TOWN).findFirst().orElseThrow();
		Entity giver = null;
		for (Entity entity : player.level().getAllEntities()) {
			if (entity.entityTags().contains(NamedCreatures.FIGURE_TAG + quest.giverId())) {
				giver = entity;
			}
		}
		if (giver == null) {
			throw new IllegalStateException("nobody in town has the tag of figure " + quest.giverId());
		}
		// Townspeople have nothing to trade until they take up a job.
		Villager villager = (Villager) giver;
		villager.setVillagerData(villager.getVillagerData().withProfession(player.registryAccess(), VillagerProfession.FARMER));
		villager.setNoAi(true);
		giver.setYRot(0);
		giver.setYHeadRot(0);
		villager.setYBodyRot(0);
		// The town is alive, so the giver could be anywhere, even behind a wall. Meet on open ground.
		// A tree may have grown there.
		BlockPos feet = player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, 0, -4), feet.offset(2, 3, 1))) {
			player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
		giver.teleportTo(player.getX(), player.getY(), player.getZ() - 2.6);
		player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 20);
		return quest.key();
	}

	/** A townsperson with no plea and no office, who trusts the player. */
	private static void meetAFollower(MinecraftServer server) {
		ServerPlayer player = player(server);
		for (Villager villager : player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(6))) {
			villager.discard();
		}
		meet(server, story(server).world().figure(FOLLOWER));
	}

	/** Puts someone right in front of the player. */
	private static void meet(MinecraftServer server, HistoricalFigure figure) {
		ServerPlayer player = player(server);
		Villager follower = (Villager) NamedCreatures.spawn(player.level(), player.blockPosition(), figure);
		follower.setNoAi(true);
		follower.setYRot(0);
		follower.setYHeadRot(0);
		follower.setYBodyRot(0);
		follower.teleportTo(player.getX(), player.getY(), player.getZ() - 2.6);
		player.connection.teleport(player.getX(), player.getY(), player.getZ(), 180, 20);
	}
}
