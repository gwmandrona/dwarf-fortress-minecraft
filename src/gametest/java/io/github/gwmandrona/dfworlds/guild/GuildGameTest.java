package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
import io.github.gwmandrona.dfworlds.story.GrowthScenes;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;

/** Joins guilds, rises in them, votes, leads, and steals from towns, on a real server. */
public class GuildGameTest {
	private static final String GUILDS = "dfworlds-test:guilds";

	private static ServerPlayer enter(GameTestHelper helper, ServerLevel level, BlockPos spot) {
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		level.getChunkAt(spot);
		player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 180, 0, true);
		// Until then nothing can hurt them.
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		player.hasChangedDimension();
		return player;
	}

	private static void leave(ServerPlayer player) { player.level().getServer().getPlayerList().remove(player); }

	@GameTest(environment = GUILDS, maxTicks = 4000)
	public void aTownBuildsAHouseForItsGuild(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		// This hall has its door at a main street.
		int site = StoryModule.storyOf(level).orElseThrow().places().stream().filter(p -> p.site().name().equals("ashenlantern")).findFirst().orElseThrow().site().id();
		BlockPos middle = GuildScenes.middle(level, site);
		var before = GuildScenes.remember(level, site);
		GrowthScenes.letGuildsBuild(town -> town == site);
		ServerPlayer player = enter(helper, level, middle);
		GuildScenes.hold(level, middle, 9, true);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(GuildScenes.build(level, site, Craft.ALCHEMISTS), "Nobody builds a house in " + site))
			.thenWaitUntil(() -> {
				StoryLevel.PlacedPlot house = GuildScenes.house(level, site, Craft.ALCHEMISTS).orElseThrow();
				Villager keeper = GuildScenes.keeper(level, middle, Craft.ALCHEMISTS).orElse(null);
				helper.assertTrue(keeper != null, "Nobody keeps the house");
				if (!keeper.blockPosition().closerThan(GuildScenes.post(house), 6)) keeper.teleportTo(GuildScenes.post(house).getX() + 0.5, GuildScenes.post(house).getY(), GuildScenes.post(house).getZ() + 0.5);
				helper.assertTrue(GuildScenes.post(house).equals(keeper.getHomePosition()) && !keeper.isInWall(), "Not at their post " + GuildScenes.post(house) + ": " + keeper.blockPosition() + ", home " + keeper.getHomePosition());
			}).thenExecute(() -> {
				StoryLevel.PlacedPlot house = GuildScenes.house(level, site, Craft.ALCHEMISTS).orElseThrow();
				helper.assertTrue(level.getBlockState(house.at(0, 1, house.plot().depth() / 2)).getBlock() instanceof DoorBlock, "Nobody can get in");
				helper.assertTrue(level.getBlockEntity(GuildScenes.chest(house)) instanceof Container chest && !chest.isEmpty(), "Nothing in the chest: " + level.getBlockState(GuildScenes.chest(house)));
				helper.assertTrue(GrowthScenes.blocked(level, site).isEmpty(), GrowthScenes.blocked(level, site));
				helper.assertTrue(Crime.isOwned(level.getBlockEntity(GuildScenes.chest(house))), "The chest belongs to nobody");
				helper.assertTrue(GuildModule.describe(player, site).stream().anyMatch(l -> l.contains("a guild of alchemists")), "The journal does not tell: " + GuildModule.describe(player, site));
				// Other tests need the town as it was.
				GrowthScenes.letGuildsBuild(town -> false);
				GuildScenes.keeper(level, middle, Craft.ALCHEMISTS).ifPresent(Villager::discard);
				GrowthScenes.forgetGuildHouses(level, site);
				GuildScenes.restore(level, before);
				helper.assertTrue(level.getBlockState(house.at(0, 1, house.plot().depth() / 2)).equals(before.get(house.at(0, 1, house.plot().depth() / 2).asLong())), "The house still stands");
				GuildScenes.hold(level, middle, 9, false);
				leave(player);
			}).thenSucceed();
	}

	@GameTest(environment = GUILDS, maxTicks = 200)
	public void whoeverWorksForAGuildRises(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		for (Craft craft : List.of(Craft.ALCHEMISTS, Craft.SMITHS, Craft.HUNTERS, Craft.THIEVES)) {
			int site = GuildScenes.town(level, craft);
			ServerPlayer player = enter(helper, level, GuildScenes.middle(level, site));
			GuildScenes.broke(player);
			Chapter chapter = GuildScenes.chapter(player, site, craft);
			int id = chapter.guild().id();
			if (craft.isSecret()) {
				helper.assertTrue(GuildScenes.replies(player, site, craft).isEmpty() && GuildScenes.say(player, site, craft, "join") == null, "Thieves talk to strangers");
				GuildData.change(player, m -> m.showDen(id));
			}
			helper.assertValueEqual(Set.of("join", "about"), GuildScenes.replies(player, site, craft), "what a stranger can say");
			String about = GuildScenes.say(player, site, craft, "about");
			helper.assertTrue(!about.contains("null") && !about.contains("  ") && about.contains(chapter.guild().name()), about);
			GuildScenes.say(player, site, craft, "join");
			helper.assertTrue(GuildData.of(player).rank(id) == null && GuildScenes.say(player, site, craft, "give") == null && GuildScenes.say(player, site, craft, "work") == null, "It takes anybody");
			for (GuildRank rank : GuildRank.values()) {
				if (rank != GuildRank.PRENTICE) {
					helper.assertTrue(GuildScenes.say(player, site, craft, "rise") == null, "Rises without honor");
					GuildData.change(player, m -> {
						m.put(new GuildData.Place(id, m.rank(id), rank.honor(chapter.guild().temper())));
						return null;
					});
					helper.assertTrue(GuildScenes.replies(player, site, craft).contains("rise") && GuildScenes.say(player, site, craft, "rise") != null, "Can not rise to " + rank);
				}
				GuildTask trial = GuildData.of(player).tasks().getFirst();
				String words = GuildWork.words(level, trial);
				helper.assertTrue(trial.isTrial() && !GuildWork.isReady(player, trial) && !words.contains("null") && !words.contains("  "), "Trial of " + craft + " for " + rank + ": " + words);
				GuildScenes.fetch(player, trial);
				helper.assertTrue(GuildScenes.replies(player, site, craft).contains("give"), "Does not see what they brought for " + trial);
				GuildScenes.say(player, site, craft, "give");
				helper.assertValueEqual(rank, GuildData.of(player).rank(id), "the rank of " + craft);
				helper.assertValueEqual(rank.secrets(), GuildData.of(player).secrets().size(), "secrets of a " + rank);
			}
			helper.assertTrue(GuildData.of(player).secrets().containsAll(chapter.guild().secrets()), "Other secrets");

			GuildScenes.broke(player);
			for (GuildTask task : GuildWork.offers(player, chapter, site)) {
				int before = Money.of(player), honor = GuildData.of(player).place(id).orElseThrow().honor();
				helper.assertTrue(GuildScenes.say(player, site, craft, "take:" + task.id()) != null && GuildScenes.say(player, site, craft, "take:" + task.id()) == null, "Can not take " + task + " once");
				helper.assertTrue(GuildModule.promises(player, StoryModule.storyOf(level).orElseThrow()).size() == 1, "Not in the journal");
				GuildScenes.fetch(player, task);
				String words = GuildWork.finish(player, chapter, task);
				helper.assertTrue(words != null && Money.of(player) == before + Coins.silver(task.pay()) && GuildData.of(player).place(id).orElseThrow().honor() == honor + task.honor(), "No thanks for " + task + ": " + words);
			}
			helper.assertTrue(GuildWork.offers(player, chapter, site).isEmpty(), "The same work twice");
			GuildScenes.say(player, site, craft, "gone");
			helper.assertTrue(GuildData.of(player).rank(id) == null && GuildData.of(player).secrets().size() == 3, "Leaving takes the secrets, or does nothing");
			leave(player);
		}
		helper.succeed();
	}

	@GameTest(environment = GUILDS, maxTicks = 200)
	public void theCouncilDoesWhatItsHeadSays(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		Chapter first = StoryModule.guilds(level).stream().filter(c -> !c.guild().craft().isSecret() && c.motions().stream().anyMatch(m -> m.kind() == Motion.Kind.WAGES)).findFirst().orElseThrow();
		Craft craft = first.guild().craft();
		int id = first.guild().id(), site = first.houses().getFirst();
		ServerPlayer player = enter(helper, level, GuildScenes.middle(level, site));
		GuildScenes.broke(player);
		GuildScenes.join(player, site, craft, GuildRank.MASTER);
		String hero = Legends.nameOf(player);
		helper.assertTrue(GuildScenes.say(player, site, craft, "lead").startsWith("Whoever wants"), "Beggars lead guilds");
		Money.give(player, Coins.silver(50));
		GuildScenes.say(player, site, craft, "lead");
		helper.assertTrue(GuildModule.chapter(level, id).hero().equals(hero) && Money.of(player) == 0, "Nobody leads it");
		Motion open = GuildModule.chapter(level, id).motions().stream().filter(m -> m.kind() == Motion.Kind.WAGES).findFirst().orElseThrow();
		helper.assertTrue(GuildScenes.say(player, site, craft, "vote:" + open.kind() + ":" + open.target()) != null, "No vote");
		helper.assertTrue(GuildScenes.say(player, site, craft, "vote:" + open.kind() + ":" + open.target()) == null, "Votes twice");
		GrowthScenes.pass(level, 1);
		helper.assertTrue(GuildModule.chapter(level, id).wages(), "They do not pay better: " + GuildModule.chapter(level, id));
		GuildScenes.say(player, site, craft, "dues");
		int share = GuildModule.chapter(level, id).feud() ? 4 : 8;
		helper.assertValueEqual(Coins.silver(share), Money.of(player), "the share of its head");
		GuildScenes.say(player, site, craft, "dues");
		helper.assertValueEqual(Coins.silver(share), Money.of(player), "the share, asked for twice");
		GuildScenes.say(player, site, craft, "gone");
		helper.assertTrue(GuildModule.chapter(level, id).hero().isEmpty(), "Still leads it");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = GUILDS, maxTicks = 200)
	public void theBookOfARivalHasConsequences(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		Chapter mine = StoryModule.guilds(level).stream().filter(c -> c.guild().craft() == Craft.SMITHS && GuildModule.chapter(level, c.guild().rival()) != null && !GuildModule.chapter(level, c.guild().rival()).houses().isEmpty()).findFirst().orElseThrow();
		Chapter rival = GuildModule.chapter(level, mine.guild().rival());
		int site = mine.houses().getFirst(), theirs = rival.houses().getFirst(), id = mine.guild().id();
		Craft craft = rival.guild().craft();
		ServerPlayer player = enter(helper, level, GuildScenes.middle(level, site));
		GuildScenes.broke(player);
		GuildScenes.join(player, site, Craft.SMITHS, GuildRank.FELLOW);
		GuildTask task = new GuildTask("test", GuildTask.Kind.LEDGER, id, site, "", 1, theirs, 12, 20, null);
		GuildData.change(player, m -> {
			m.take(task);
			return null;
		});
		helper.assertTrue(GuildScenes.say(player, site, Craft.SMITHS, "give") == null, "Pays for nothing");
		GuildScenes.fetch(player, task);
		GuildScenes.say(player, site, Craft.SMITHS, "give");
		helper.assertTrue(GuildData.of(player).isBanned(rival.guild().id()), "They do not mind");
		helper.assertTrue(GuildData.of(player).secrets().stream().anyMatch(rival.guild().secrets()::contains), "Nothing learned: " + GuildData.of(player).secrets());
		helper.assertValueEqual(Set.of("sorry"), GuildScenes.replies(player, theirs, craft), "what a thief can say to them");
		GuildScenes.broke(player);
		GuildScenes.say(player, theirs, craft, "sorry");
		helper.assertTrue(GuildData.of(player).isBanned(rival.guild().id()), "Forgives for nothing");
		Money.give(player, Coins.silver(20));
		GuildScenes.say(player, theirs, craft, "sorry");
		helper.assertTrue(!GuildData.of(player).isBanned(rival.guild().id()) && Money.of(player) == 0, "Does not forgive");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = GUILDS, maxTicks = 3000)
	public void aLockGivesWhatIsBehindIt(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		int site = GuildScenes.town(level, Craft.HUNTERS);
		BlockPos middle = GuildScenes.middle(level, site), spot = middle.above(60);
		ServerPlayer player = enter(helper, level, spot);
		player.setNoGravity(true);
		GuildScenes.broke(player);
		int civ = StoryModule.storyOf(level).orElseThrow().history().site(site).orElseThrow().civId();
		level.setBlockAndUpdate(spot.north(), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
		var chest = level.getBlockEntity(spot.north());
		ItemStack tools = new ItemStack(GuildModule.TOOLS);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tools);
		helper.assertTrue(!Thievery.begin(player, chest), "Picks a chest that belongs to nobody");
		Crime.markOwned(chest, civ);
		helper.assertTrue(Thievery.begin(player, chest) && GuildScenes.work(player), "The lock does not open");
		helper.assertTrue(GuildScenes.count(player) == 1 && player.getMainHandItem().getDamageValue() > 0, "Nothing behind it, or tools that last forever");
		long day = GuildData.today(level);
		helper.assertTrue(GuildData.of(player).heat(site, day) > 0 && GuildData.of(player).heat(site, day) < Heat.SEARCH, "Nobody saw it, but heat is " + GuildData.of(player).heat(site, day));
		helper.assertTrue(GuildData.of(player).knowsAnyDen(), "Thieves do not notice them");
		Thievery.begin(player, chest);
		helper.assertTrue(!GuildScenes.work(player), "The same lock gives twice");

		ValuableItem.Loot loot = player.getInventory().getItem(slot(player)).get(ValuableItem.TYPE);
		helper.assertValueEqual(site, loot.site(), "where it was stolen");
		helper.assertTrue(Thievery.fence(player, site).contains("another town") && Money.of(player) == Coins.silver(Math.max(1, (int) Math.round(loot.worth() * 0.5))), "Fences pay " + Money.of(player) + " for " + loot);
		GuildScenes.broke(player);
		for (int i = 0; i < 8; i++) player.getInventory().add(GuildScenes.loot(6, -1));
		Thievery.fence(player, site);
		helper.assertTrue(GuildScenes.count(player) >= 3 && Money.of(player) <= Coins.silver(Thievery.FENCES + 6), "Fences are a gold mine: " + Money.of(player) + " and " + GuildScenes.count(player) + " left");

		// Now the town talks, and a guard comes by.
		GuildScenes.broke(player);
		player.getInventory().add(GuildScenes.loot(6, site));
		player.getInventory().add(GuildScenes.loot(6, -1));
		Mob guard = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
		guard.setPos(player.getX() + 2, player.getY(), player.getZ());
		guard.setNoAi(true);
		guard.setNoGravity(true);
		MobRoles.joinCivilization(guard, civ, "HUMAN");
		level.addFreshEntity(guard);
		helper.assertTrue(!Thievery.search(player), "Searches honest people");
		GuildData.change(player, m -> {
			m.setHeat(site, day, 60);
			return null;
		});
		helper.assertTrue(Thievery.search(player), "Does not search a thief");
		helper.assertValueEqual(1, GuildScenes.count(player), "pieces that are left after a search");
		guard.discard();
		Money.give(player, Coins.silver(50));
		GuildScenes.join(player, GuildScenes.town(level, Craft.THIEVES), Craft.THIEVES, GuildRank.PRENTICE);
		GuildScenes.say(player, GuildScenes.town(level, Craft.THIEVES), Craft.THIEVES, "cool:" + site);
		helper.assertValueEqual(0, GuildData.of(player).heat(site, day), "talk that somebody paid for");
		level.removeBlock(spot.north(), false);
		leave(player);
		helper.succeed();
	}

	private static int slot(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) if (player.getInventory().getItem(slot).has(ValuableItem.TYPE)) return slot;
		throw new IllegalStateException("No loot");
	}
}
