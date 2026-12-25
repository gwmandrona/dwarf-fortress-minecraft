package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.embark.EmbarkModule;
import io.github.gwmandrona.dfworlds.embark.Loadout;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.embark.Peoples;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.legend.LegendView;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.LegendPayloads;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.AABB;

/** Plays one character after another in the sample world. Each test has its own environment, because they move history on. */
public class LegendGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** Someone who has just set out from a human town, under this name. */
	private static ServerPlayer adventurer(GameTestHelper helper, String name) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		player.teleportTo(level, 0.5, 200, 0.5, Set.of(), 0, 0, true);
		EmbarkModule.startChoosing(player);
		check(EmbarkModule.setOut(player, town(level), Loadout.usual("HUMAN"), name), "The choice was refused");
		player.getAbilities().invulnerable = true;
		// The test server does not wait for the land otherwise.
		StoryLevel.PlacedSite home = StoryModule.storyOf(level).orElseThrow().place(Origins.of(player).orElseThrow().siteId()).orElseThrow();
		int reach = home.plan().radius() + 32;
		for (int cx = home.centerX() - reach >> 4; cx <= home.centerX() + reach >> 4; cx++) {
			for (int cz = home.centerZ() - reach >> 4; cz <= home.centerZ() + reach >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		return player;
	}

	private static int town(ServerLevel level) {
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		return new Peoples(story.history(), story.residents()).living().stream().filter(p -> p.race().equals("HUMAN")).findFirst().orElseThrow().homes().getFirst().siteId();
	}

	private static LivingWorld living(ServerPlayer player) { return StoryModule.livingOf(player.level()).orElseThrow(); }

	/** Two beasts at once, which is more than a town can ever repay. */
	private static void becomeAHero(ServerPlayer player, int town) {
		StoryLevel story = living(player).story();
		story.world().figures().stream().filter(f -> f.isAlive() && Beasts.isBeast(f)).limit(2).toList()
			.forEach(f -> StoryData.of(player.level()).add(new Deed(Deed.Kind.SLEW, f.id(), town, story.year(), Legends.nameOf(player))));
	}

	private static void leave(ServerPlayer player) {
		ServerLevel level = player.level();
		level.getServer().getPlayerList().remove(player);
		LivingGameTest.startOverWithoutDeeds(LivingGameTest.exportOf(level.getServer()));
	}

	private static List<LegendData.Monument> monuments(ServerLevel level, LegendData.Kind kind, String hero) {
		return LegendData.of(level).monuments().stream().filter(m -> m.kind() == kind && m.hero().equals(hero)).toList();
	}

	private static String sign(ServerLevel level, BlockPos pos) {
		StringBuilder words = new StringBuilder();
		for (Component line : ((SignBlockEntity) level.getBlockEntity(pos)).getText(SignTextSlot.FRONT).getMessages(false)) words.append(line.getString()).append(' ');
		return words.toString().replaceAll("\\s+", " ").strip();
	}

	@GameTest
	public void theLegendSurvivesSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		LegendPayloads.Show show = new LegendPayloads.Show(new LegendView("Zasit", "the Dragonslayer", "A living legend", List.of("In the year 125, you slew a dragon."), List.of("Oakhall"),
			List.of(new LegendView.Past("Urist", "Lives in Oakhall.")), "Not in the middle of a fight."));
		LegendPayloads.Show.CODEC.encode(buffer, show);
		check(show.equals(LegendPayloads.Show.CODEC.decode(buffer)) && buffer.readableBytes() == 0, "It arrives as something else");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:legend", maxTicks = 20_000)
	public void aHeroIsHonoredAndRetires(GameTestHelper helper) {
		ServerPlayer player = adventurer(helper, "Zasit  Stoutheart!");
		ServerLevel level = player.level();
		String hero = "Zasit Stoutheart";
		int town = Origins.of(player).orElseThrow().siteId();
		check(Legends.nameOf(player).equals(hero), "They are called " + Legends.nameOf(player));
		becomeAHero(player, town);
		living(player).passNow(1);
		check(living(player).since().stream().anyMatch(e -> e.isType(Events.STATUE)), "Nobody wants to put up a statue");
		ItemStack heirloom = new ItemStack(Items.DIAMOND_SWORD);
		heirloom.set(DataComponents.CUSTOM_NAME, Component.literal("Old Faithful"));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(!monuments(level, LegendData.Kind.STATUE, hero).isEmpty(), "No statue stands in the town"))
			.thenExecute(() -> {
				BlockPos block = monuments(level, LegendData.Kind.STATUE, hero).getFirst().pos();
				check(level.getBlockState(block).is(Blocks.CHISELED_STONE_BRICKS) && level.getBlockState(block.below().east()).is(Blocks.STONE_BRICK_SLAB), "The statue has no base");
				BlockPos plate = level.getBlockState(block.north()).is(Blocks.OAK_WALL_SIGN) ? block.north() : block.south();
				String words = sign(level, plate);
				check(words.startsWith(hero + " the ") && words.contains("In the year "), "The sign says: " + words);
				check(living(player).monuments().read(player, plate) && living(player).monuments().read(player, block), "Nobody can read it");
				check(StoryData.of(level).journal(player.getUUID()).knownEvents().size() >= 2, "Reading it taught nothing");
			})
			.thenWaitUntil(() -> {
				BlockPos block = monuments(level, LegendData.Kind.STATUE, hero).getFirst().pos();
				List<ArmorStand> stands = level.getEntitiesOfClass(ArmorStand.class, new AABB(block.above()), stand -> true);
				helper.assertTrue(stands.size() == 1, "There are " + stands.size() + " figures on the base");
				helper.assertTrue(stands.getFirst().getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD) && stands.getFirst().isInvulnerable(), "The figure has no head");
			})
			.thenExecute(() -> {
				LegendView view = Legends.view(player).orElseThrow();
				check(view.name().equals(hero) && view.deeds().size() == 2 && view.statues().size() == 1 && view.byname().startsWith("the ") && view.before().isEmpty(), "Shown wrongly: " + view);
				check(view.deeds().getFirst().contains(", you slew "), "Told wrongly: " + view.deeds());
				check(view.problem().isEmpty(), view.problem());
				player.getInventory().add(heirloom.copy());
				PlayerSkills.practice(player, Skill.SWORDSMAN, 5000);
				check(Legends.retire(player).isEmpty(), "They cannot retire");

				// Without the mod in their own game, the player goes on at once.
				LegendData.Past past = LegendData.of(level).pastOf(player.getUUID()).getFirst();
				check(past.name().equals(hero) && !past.died() && past.kept().stream().anyMatch(s -> s.is(Items.DIAMOND_SWORD)), "Remembered wrongly: " + past);
				check(!Origins.isChoosing(player) && Origins.of(player).isEmpty(), "The next one is not an outsider");
				check(!Legends.nameOf(player).equals(hero) && !Legends.nameOf(player).isBlank(), "The next one has the same name");
				check(player.getInventory().countItem(Items.DIAMOND_SWORD) == 0 && PlayerSkills.of(player).equals(SkillSheet.EMPTY), "The next one has what the last one had");
				check(StoryData.of(level).journal(player.getUUID()).knownEvents().isEmpty(), "The next one knows what the last one knew");
				check(player.getInventory().countItem(Items.WRITTEN_BOOK) == 1, "There are " + player.getInventory().countItem(Items.WRITTEN_BOOK) + " guides");

				HistoricalFigure retired = living(player).story().world().figure(past.figure());
				check(retired.isAlive() && Legend.isHero(retired) && living(player).story().history().homeOf(retired).orElseThrow().id() == town, "They do not live in the town");
				check(Legend.of(living(player).story().history(), living(player).since(), hero).feats().size() == 2, "Their deeds are forgotten");
				LegendView next = Legends.view(player).orElseThrow();
				check(next.deeds().isEmpty() && next.before().getFirst().name().startsWith(hero + " the ") && next.before().getFirst().fate().startsWith("Lives in "), "Shown wrongly: " + next);

				EmbarkModule.startChoosing(player);
				check(!EmbarkModule.setOut(player, town, Loadout.usual("HUMAN"), "zasit stoutheart") && Origins.isChoosing(player), "Two have the same name");
				check(EmbarkModule.setOut(player, town, Loadout.usual("HUMAN"), "Olon"), "Refused");
				check(Legends.nameOf(player).equals("Olon") && Standing.of(player, Origins.of(player).orElseThrow().civId()) > 0, "Olon is not Olon");

				var ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
				LegendData loaded = LegendData.TYPE.codec().parse(ops, LegendData.TYPE.codec().encodeStart(ops, LegendData.of(level)).getOrThrow()).getOrThrow();
				LegendData.Past again = loaded.pastOf(player.getUUID()).getFirst();
				check(loaded.name(player.getUUID()).orElseThrow().equals("Olon") && loaded.monuments().equals(LegendData.of(level).monuments()), "Names and statues are not saved");
				check(ItemStack.listMatches(again.kept(), LegendData.of(level).pastOf(player.getUUID()).getFirst().kept()), "What they keep is not saved");
			})
			.thenWaitUntil(() -> helper.assertTrue(body(level, player, hero) != null, "They cannot be met in the town"))
			.thenExecute(() -> {
				int figure = LegendData.of(level).pastOf(player.getUUID()).getFirst().figure();
				Mob body = body(level, player, hero);
				check(body.hasCustomName() && body.getCustomName().getString().contains("Zasit"), "They are called " + body.getCustomName());
				check(Legends.gossip(player, living(player), living(player).story().world().figure(figure), town).isPresent(), "They have nothing to say to the player");
				check(Legends.keepsThingsFor(player, figure), "They kept nothing");
				Legends.handOver(player, figure);
				check(player.getInventory().countItem(Items.DIAMOND_SWORD) == 1 && !Legends.keepsThingsFor(player, figure), "The sword was not handed over");
				Legends.handOver(player, figure);
				check(player.getInventory().countItem(Items.DIAMOND_SWORD) == 1, "The sword was handed over twice");
				takeDown(level, living(player).story(), monuments(level, LegendData.Kind.STATUE, hero).getFirst().pos());
				StoryGameTest.checkStreets(level, living(player).story(), living(player).story().place(town).orElseThrow());
				// Their id is given to somebody else in the history of the next test.
				body.discard();
				leave(player);
			}).thenSucceed();
	}

	/** All tests share this town, and others look for a free square in it. */
	private static void takeDown(ServerLevel level, StoryLevel story, BlockPos block) {
		level.getEntitiesOfClass(ArmorStand.class, new AABB(block.above()), stand -> true).forEach(Entity::discard);
		for (int x = block.getX() - 1; x <= block.getX() + 1; x++) {
			for (int z = block.getZ() - 1; z <= block.getZ() + 1; z++) {
				for (int y = block.getY(); y > story.dry().at(x, z); y--) level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
			}
		}
	}

	private static Mob body(ServerLevel level, ServerPlayer player, String hero) {
		int figure = LegendData.of(level).pastOf(player.getUUID()).getFirst().figure();
		return level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(96), m -> Inhabitants.figureId(m) == figure).stream().findFirst().orElse(null);
	}

	@GameTest(environment = "dfworlds-test:legend_death", maxTicks = 2000)
	public void deathCanBeFinal(GameTestHelper helper) {
		ServerPlayer player = adventurer(helper, "Rimtar Ashbeard");
		ServerLevel level = player.level();
		int town = Origins.of(player).orElseThrow().siteId();
		player.getAbilities().invulnerable = false;
		player.getInventory().add(new ItemStack(Items.GOLDEN_APPLE, 3));
		var rules = level.getGameRules();
		helper.startSequence().thenIdle(40).thenExecute(() -> {
			// With the setting off, death is what it is in Minecraft.
			Legends.dying(player, player.damageSources().fall());
			check(LegendData.of(level).pastOf(player.getUUID()).isEmpty() && !Origins.isChoosing(player), "The setting is off, but death was final");
			rules.set(WorldSettings.FINAL_DEATH, true, level.getServer());
			// A player whose game has not loaded yet cannot be hurt.
			player.setHealth(0);
			player.die(player.damageSources().fall());
			rules.set(WorldSettings.FINAL_DEATH, false, level.getServer());
			check(player.isDeadOrDying(), "They live");
			LegendData.Past past = LegendData.of(level).pastOf(player.getUUID()).getFirst();
			check(past.died() && past.kept().isEmpty() && !living(player).story().world().figure(past.figure()).isAlive(), "Not dead in history: " + past);
			BlockPos stone = monuments(level, LegendData.Kind.GRAVE, past.name()).getFirst().pos();
			StoryLevel.PlacedSite place = living(player).story().place(town).orElseThrow();
			check(place.distance(stone.getX(), stone.getZ()) > place.plan().radius(), "The grave is among the houses");
			check(sign(level, stone.south()).startsWith("Rimtar Ashbeard Died in the year"), "The headstone says: " + sign(level, stone.south()));
			List<ItemStack> goods = new ArrayList<>();
			for (int z = 1; z <= 2; z++) {
				Container barrel = (Container) level.getBlockEntity(stone.offset(0, -1, z));
				for (int slot = 0; slot < barrel.getContainerSize(); slot++) if (!barrel.getItem(slot).isEmpty()) goods.add(barrel.getItem(slot));
			}
			check(goods.stream().anyMatch(s -> s.is(Items.GOLDEN_APPLE) && s.getCount() == 3) && goods.stream().anyMatch(s -> s.is(Items.WRITTEN_BOOK)), "In the grave lies " + goods);
			check(living(player).monuments().read(player, stone), "The headstone cannot be read");
			ServerPlayer next = level.getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
			check(Origins.isChoosing(next), "Nobody new has to be chosen");
			// The world of the export is not the one where players begin here.
			next.teleportTo(level, 0.5, 200, 0.5, Set.of(), 0, 0, true);
			EmbarkModule.beginAnew(next);
			check(!Legends.nameOf(next).equals("Rimtar Ashbeard") && Origins.of(next).isEmpty() && !Origins.isChoosing(next), "Nobody new set out");
			check(next.getInventory().countItem(Items.GOLDEN_APPLE) == 0, "The dead gave something away");
			check(Legends.view(next).orElseThrow().before().getFirst().fate().startsWith("Died in the year"), "Shown wrongly");
			leave(next);
		}).thenSucceed();
	}
}
