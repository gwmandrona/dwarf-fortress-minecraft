package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Devotion;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.injury.BodyPart;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Wound;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.HudView;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

/** Looks at the screen during play: when all is well, and when nothing is. */
public class HudClientTest implements FabricClientGameTest {
	/** Ashenlantern, a human town. */
	private static final int TOWN = 5;
	private static final List<Integer> FOLLOWERS = List.of(45, 46);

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
			for (String command : List.of("gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2000",
					"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule natural_health_regeneration false")) {
				game.getServer().runCommand(command);
			}
			int[] town = game.getServer().computeOnServer(server -> {
				StoryLevel.PlacedSite place = story(server).place(TOWN).orElseThrow();
				int x = place.centerX() + 4, z = place.centerZ() + place.plan().radius() + 11;
				return new int[] {x, story(server).ground().at(x, z) + 1, z};
			});
			game.getServer().runCommand("tp @p " + town[0] + " " + town[1] + " " + town[2] + " 205 8");
			String[] slots = {"weapon.mainhand with minecraft:iron_sword", "hotbar.1 with minecraft:bow", "hotbar.2 with minecraft:torch 32",
				"hotbar.3 with minecraft:bread 9", "hotbar.4 with minecraft:cobblestone 64", "weapon.offhand with minecraft:shield",
				"armor.chest with minecraft:chainmail_chestplate", "armor.legs with minecraft:iron_leggings"};
			for (String slot : slots) {
				game.getServer().runCommand("item replace entity @p " + slot);
			}
			context.waitTicks(25);
			game.getServer().runCommand("gamemode survival @p");
			picture(context, "hud-arrival");
			context.waitTicks(100);
			game.getServer().runCommand("xp set @p 12 levels");
			game.getServer().runCommand("xp set @p 20 points");
			clearChat(context);
			picture(context, "hud-calm");
			HudView calm = context.computeOnClient(client -> AdventurerHud.view());
			check(calm.place().name().equals("Ashenlantern"), "the wrong place: " + calm.place());
			check(calm.conditions().isEmpty() && calm.goals().isEmpty() && calm.party().isEmpty(), "something is wrong already: " + calm);

			game.getServer().runCommand("gamerule dfworlds:injuries true");
			context.waitTicks(25);
			game.getServer().runOnServer(HudClientTest::trouble);
			game.getServer().runCommand("effect give @p minecraft:strength 90 1");
			game.getServer().runCommand("effect give @p minecraft:regeneration 5");
			context.waitTicks(45);
			game.getServer().runOnServer(HudClientTest::practice);
			context.waitTicks(20);
			clearChat(context);
			picture(context, "hud-trouble");
			HudView now = context.computeOnClient(client -> AdventurerHud.view());
			check(now.conditions().stream().map(HudView.Condition::title).anyMatch("Wanted here"::equals), "no word of the crime: " + now.conditions());
			check(now.conditions().stream().anyMatch(c -> c.title().startsWith("Cursed by")), "no word of the curse: " + now.conditions());
			check(now.goals().size() == 2 && now.goals().stream().allMatch(HudView.Goal::known), "the promises are missing: " + now.goals());
			check(now.party().size() == 2 && now.party().getFirst().waiting() != now.party().getLast().waiting(), "the party is wrong: " + now.party());

			game.getServer().runOnServer(server -> player(server).setHealth(4));
			context.waitTicks(4);
			picture(context, "hud-hurt");

			for (int scale : new int[] {3, 2}) {
				context.runOnClient(client -> client.options.guiScale().set(scale));
				context.waitTicks(5);
				picture(context, "hud-scale-" + scale);
			}
			context.runOnClient(client -> client.options.guiScale().set(0));

			context.getInput().pressKey(InputConstants.KEY_H);
			context.waitForScreen(HudScreen.class);
			context.waitTicks(3);
			picture(context, "hud-options");
			// Slim bars come first. The interface is drawn at four times its size.
			int[] row = context.computeOnClient(client -> new int[] {((HudScreen) client.gui.screen()).left + 40, ((HudScreen) client.gui.screen()).top + StoneScreen.MARGIN + 24});
			context.getInput().setCursorPos(4 * row[0], 4 * row[1]);
			context.waitTick();
			context.getInput().pressMouse(0);
			context.waitTicks(2);
			check(!context.computeOnClient(client -> HudOptions.shows(HudOptions.Part.BARS)), "the bars are still there");
			context.getInput().pressKey(InputConstants.KEY_H);
			context.waitFor(client -> client.gui.screen() == null);
			context.waitTicks(3);
			picture(context, "hud-with-hearts");
			context.runOnClient(client -> HudOptions.show(HudOptions.Part.BARS, true));
		}
	}

	private static void trouble(MinecraftServer server) {
		ServerPlayer player = player(server);
		StoryLevel story = story(server);
		StoryLevel.PlacedSite town = story.place(TOWN).orElseThrow();
		for (Quest quest : story.questMaker().open(List.of())) {
			if (quest.kind() == Quest.Kind.SLAY_BEAST && (quest.targetId() == 96 || quest.targetId() == 97)) {
				StoryData.of(player.level()).journal(player.getUUID()).accepted().add(quest.key());
			}
		}
		Standing.change(player, town.site().ownerId() >= 0 ? town.site().ownerId() : town.site().civId(), 40);
		FOLLOWERS.forEach(id -> {
			HistoricalFigure figure = story.world().figure(id);
			Villager friend = (Villager) NamedCreatures.spawn(player.level(), player.blockPosition(), figure);
			Companions.ask(player, friend, figure, false);
			check(Companions.isCompanionOf(friend, player), "nobody joined");
			// Beside the way, and out of the player's face.
			int side = id.equals(FOLLOWERS.getFirst()) ? 0 : 2;
			friend.setNoAi(true);
			friend.teleportTo(player.getX() + 1 + side, player.getY(), player.getZ() - 7);
			if (id.equals(FOLLOWERS.getLast())) {
				Companions.setWaiting(friend, true);
				friend.setHealth(6);
			}
		});
		Crime.WITNESSED.invoker().seen(player, town.site().ownerId() >= 0 ? town.site().ownerId() : town.site().civId(), Reputation.Deed.THEFT);
		HistoricalFigure god = story.world().figures().stream().filter(f -> !f.spheres().isEmpty()).findFirst().orElseThrow();
		Faith.set(player, god.id(), Devotion.NONE.offend(20, Faith.day(player.level())));
		Injuries.wound(player, Wound.fresh(BodyPart.LEFT_LEG, Wound.Kind.FRACTURE));
		Injuries.wound(player, Wound.fresh(BodyPart.SWORD_ARM, Wound.Kind.CUT));
		ItemStack shirt = player.getItemBySlot(EquipmentSlot.CHEST);
		shirt.setDamageValue(shirt.getMaxDamage() - 9);
		player.setHealth(13);
		player.getFoodData().setFoodLevel(14);
	}

	private static void practice(MinecraftServer server) {
		PlayerSkills.practice(player(server), Skill.ARMOR_USER, 330);
		PlayerSkills.practice(player(server), Skill.SWORDSMAN, 700);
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

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static StoryLevel story(MinecraftServer server) {
		return StoryModule.storyOf(player(server).level()).orElseThrow();
	}
}
