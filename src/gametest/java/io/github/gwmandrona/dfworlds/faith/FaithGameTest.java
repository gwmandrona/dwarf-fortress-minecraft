package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Prays, offers and sins in the temples of the sample world, on a real server. */
public class FaithGameTest {
	private static final String APART = "dfworlds-test:shrine";
	/** Ashenlantern, a human town with a temple to a goddess of sun and agriculture, whose gift is fire resistance. */
	private static final int TOWN = 5;
	/** Frozenbarrel, a dwarven fortress with a temple deep in its halls. */
	private static final int FORTRESS = 1;

	private record Visit(ServerPlayer player, StoryLevel story, StoryLevel.PlacedPlot temple, BlockPos altar, HistoricalFigure god) {
		ServerLevel level() {
			return player.level();
		}

		/** Uses the altar as a click would. Players of tests do not have the mod's screens, so this is a prayer. */
		void useAltar() {
			player.gameMode.useItemOn(player, level(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(altar), Direction.SOUTH, altar, false));
		}

		Shrine shrine() {
			return new Shrine(player, altar, god);
		}

		Devotion devotion() {
			return Faith.of(player, god.id());
		}
	}

	private static Visit visit(GameTestHelper helper, int site) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		ServerLevel export = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		StoryLevel story = StoryModule.storyOf(export).orElseThrow();
		StoryLevel.PlacedPlot temple = story.plotsOf(site).stream().filter(p -> Temples.godOf(story, p).isPresent()
			&& p.plot().use() == TownPlan.Use.TEMPLE).findFirst().orElseThrow();
		BlockPos altar = Temples.altarOf(temple);
		export.getChunkAt(altar);
		player.teleportTo(export, altar.getX() + 0.5, altar.getY(), altar.getZ() + 2.5, Set.of(), 180, 0, true);
		return new Visit(player, story, temple, altar, Temples.godOf(story, temple).orElseThrow());
	}

	private static void leave(GameTestHelper helper, Visit visit) {
		visit.level().getServer().getPlayerList().remove(visit.player());
		helper.succeed();
	}

	@GameTest
	public void everyGodHasRealEffectsAndGifts(GameTestHelper helper) {
		for (Domain domain : Domain.values()) {
			for (String effect : List.of(domain.blessing(), domain.curse())) {
				helper.assertTrue(BuiltInRegistries.MOB_EFFECT.containsKey(Identifier.withDefaultNamespace(effect)), "Minecraft has no " + effect);
			}
			helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(domain.gift())), "Minecraft has no " + domain.gift());
		}
		for (String item : Domain.likedBy(List.of("war", "metals", "plants", "water", "sun", "death", "wind", "mercy", "music"))) {
			helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(item)), "Minecraft has no " + item);
		}
		helper.succeed();
	}

	@GameTest
	public void shrinesSurviveSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		ShrinePayloads.Show show = new ShrinePayloads.Show(new ShrineView(-3, -40, 5000, "Dakri", "goddess of mountains", "iron_ingot", -30,
			"is angry with you", "It is quiet here.", List.of(new TalkView.Reply("pray", "Pray."))));
		ShrinePayloads.Show.CODEC.encode(buffer, show);
		helper.assertValueEqual(show, ShrinePayloads.Show.CODEC.decode(buffer), "view");
		ShrinePayloads.Act act = new ShrinePayloads.Act(new BlockPos(1, -2, 3), "pray");
		ShrinePayloads.Act.CODEC.encode(buffer, act);
		helper.assertValueEqual(act, ShrinePayloads.Act.CODEC.decode(buffer), "act");
		helper.assertValueEqual(0, buffer.readableBytes(), "bytes left over");
		helper.succeed();
	}

	@GameTest(environment = APART, maxTicks = 1200)
	public void prayersAreBlessedOnceTheGodKnowsThePlayer(GameTestHelper helper) {
		Visit visit = visit(helper, TOWN);
		ServerPlayer player = visit.player();
		helper.assertTrue(Temples.hasAltar(visit.level(), visit.altar()), "There is no altar but " + visit.level().getBlockState(visit.altar()));
		visit.useAltar();
		helper.assertValueEqual(5, visit.devotion().favor(), "favor after a prayer");
		visit.useAltar();
		helper.assertValueEqual(5, visit.devotion().favor(), "favor after a second prayer on one day");
		helper.assertFalse(player.hasEffect(MobEffects.FIRE_RESISTANCE), "Blessed too soon");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT, 5));
		visit.shrine().offer();
		helper.assertValueEqual(15, visit.devotion().favor(), "favor after an offering");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "The gold is still there");
		// As if it were tomorrow.
		Devotion now = visit.devotion();
		Faith.set(player, visit.god().id(), new Devotion(now.favor(), now.prayed() - 1, now.offered(), now.given(), now.cast(), now.warned(), now.cursedUntil()));
		visit.useAltar();
		helper.assertTrue(player.hasEffect(MobEffects.FIRE_RESISTANCE), "No blessing");
		leave(helper, visit);
	}

	@GameTest(environment = APART, maxTicks = 1200)
	public void keepsakesAreNotTaken(GameTestHelper helper) {
		Visit visit = visit(helper, TOWN);
		ItemStack keepsake = new ItemStack(Items.GOLD_INGOT);
		keepsake.set(DataComponents.CUSTOM_NAME, Component.literal("Urist's lucky ingot"));
		for (ItemStack held : List.of(keepsake, new ItemStack(Items.COBBLESTONE, 64), ItemStack.EMPTY)) {
			visit.player().setItemInHand(InteractionHand.MAIN_HAND, held);
			int count = held.getCount();
			visit.shrine().offer();
			helper.assertValueEqual(count, visit.player().getMainHandItem().getCount(), "things left in hand");
		}
		helper.assertValueEqual(0, visit.devotion().favor(), "favor");
		leave(helper, visit);
	}

	/** Breaks the altar, suffers for it, puts it back and makes amends. */
	@GameTest(environment = APART, maxTicks = 1200)
	public void brokenAltarsAreAvengedUntilThePlayerAtones(GameTestHelper helper) {
		Visit visit = visit(helper, FORTRESS);
		ServerPlayer player = visit.player();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		helper.assertTrue(player.gameMode.destroyBlock(visit.altar()), "The altar did not break");
		helper.assertTrue(visit.devotion().isCursed(Faith.day(visit.level())), "Nobody was offended");
		helper.assertTrue(player.hasEffect(MobEffects.MINING_FATIGUE), "The curse does nothing");
		helper.assertFalse(Temples.tell(player, visit.story(), visit.god(), FORTRESS).contains(Names.title(visit.temple().plot().name())),
			"Someone still sends people to the broken altar");
		player.removeAllEffects();
		helper.runAfterDelay(1, () -> helper.succeedWhen(() -> {
			helper.assertTrue(player.hasEffect(MobEffects.MINING_FATIGUE), "Milk cured the curse for good");
			visit.level().setBlockAndUpdate(visit.altar(), net.minecraft.world.level.block.Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
			Devotion now = visit.devotion();
			Faith.set(player, visit.god().id(), new Devotion(-8, now.prayed(), now.offered(), now.given(), now.cast(), now.warned(), now.cursedUntil()));
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 64));
			visit.shrine().offer();
			helper.assertFalse(visit.devotion().isCursed(Faith.day(visit.level())) || player.hasEffect(MobEffects.MINING_FATIGUE), "Not forgiven");
			helper.assertValueEqual(44, player.getMainHandItem().getCount(), "ingots left");
			visit.level().getServer().getPlayerList().remove(player);
		}));
	}

	@GameTest(environment = APART, maxTicks = 1200)
	public void bloodshedInATempleIsASin(GameTestHelper helper) {
		Visit visit = visit(helper, TOWN);
		for (boolean inside : new boolean[] {false, true}) {
			Villager victim = EntityTypes.VILLAGER.create(visit.level(), null, visit.altar().south(3).above(inside ? 0 : 80),
				net.minecraft.world.entity.EntitySpawnReason.EVENT, false, false);
			MobRoles.joinCivilization(victim, 1, "HUMAN");
			visit.level().addFreshEntity(victim);
			victim.hurtServer(visit.level(), visit.player().damageSources().playerAttack(visit.player()), 100);
			helper.assertValueEqual(inside, visit.devotion().isAngry(), "anger after a murder " + (inside ? "in" : "outside") + " the temple");
		}
		leave(helper, visit);
	}

	@GameTest(environment = APART, maxTicks = 1200)
	public void theDieGivesWhatItShows(GameTestHelper helper) {
		Visit visit = visit(helper, TOWN);
		ServerPlayer player = visit.player();
		player.setHealth(3);
		visit.shrine().cast(20);
		helper.assertValueEqual(player.getMaxHealth(), player.getHealth(), "health after a miracle");
		helper.assertValueEqual(1, player.getEffect(MobEffects.FIRE_RESISTANCE).getAmplifier(), "strength of the blessing");
		visit.shrine().cast(20);
		helper.assertFalse(visit.devotion().isAngry(), "No warning came first");
		visit.shrine().cast(20);
		helper.assertTrue(visit.devotion().isAngry() && player.hasEffect(MobEffects.WEAKNESS) && !player.hasEffect(MobEffects.FIRE_RESISTANCE),
			"Impatience was not punished");
		Faith.set(player, visit.god().id(), Devotion.NONE);
		visit.shrine().cast(17);
		helper.assertValueEqual(2, player.getInventory().countItem(Items.BLAZE_POWDER), "gifts");
		leave(helper, visit);
	}

	@GameTest(environment = APART, maxTicks = 1200)
	public void peopleSayWhereToPray(GameTestHelper helper) {
		Visit visit = visit(helper, TOWN);
		StoryLevel story = visit.story();
		HistoricalFigure someone = story.residents().of(TOWN).getFirst();
		String words = Temples.tell(visit.player(), story, someone, TOWN);
		helper.assertTrue(words.contains(Names.title(visit.god().name()) + ", goddess of sun and agriculture. ") && words.contains("right here"), "Wrong: " + words);
		List<String> journal = Temples.describe(visit.player(), story, story.place(TOWN).orElseThrow());
		helper.assertTrue(journal.size() == 1 && journal.getFirst().endsWith("who does not know you yet."), "Wrong: " + journal);
		leave(helper, visit);
	}
}
