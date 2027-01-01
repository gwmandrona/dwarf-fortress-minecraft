package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Foes;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomData;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.doom.Goods;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.doom.Truth;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.hunt.Quarries;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.MoodGameTest.Scene;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Lets the great threat of a world rise in a real level, and ends it in each of the ways that a player has. */
public class ThreatGameTest {
	private static Scene prepare(GameTestHelper helper) {
		Scene scene = MoodGameTest.prepare(helper, "hillocks");
		scene.level().getGameRules().set(WorldSettings.GREAT_THREAT, true, scene.level().getServer());
		return scene;
	}

	private static void close(Scene scene, BlockPos... places) {
		ServerLevel level = scene.level();
		threat(scene).fight().close();
		level.getGameRules().set(WorldSettings.GREAT_THREAT, false, level.getServer());
		for (BlockPos place : places) {
			force(level, place, false);
			hostNear(level, place).forEach(Mob::discard);
			// Other tests have their towns at the same height.
			for (BlockPos pos : BlockPos.betweenClosed(place.offset(-36, -3, -36), place.offset(36, 28, 36))) if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
		}
		DoomData.of(level).about(-1);
		scene.close();
	}

	private static Threat threat(Scene scene) { return scene.living().threat(); }
	private static Doom doom(Scene scene) { return scene.living().doom(); }

	private static void force(ServerLevel level, BlockPos middle, boolean forced) {
		for (int x = middle.getX() - 40 >> 4; x <= middle.getX() + 40 >> 4; x++) for (int z = middle.getZ() - 40 >> 4; z <= middle.getZ() + 40 >> 4; z++) level.setChunkForced(x, z, forced);
	}

	private static List<Mob> hostNear(ServerLevel level, BlockPos pos) { return level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(40), m -> m.isAlive() && (m.entityTags().contains(Foes.HOST) || m.entityTags().contains(Foes.FOE))); }

	/** Has a place stand, and puts the player beside its middle. */
	private static BlockPos visit(Scene scene, int hold, int beside) {
		Doom.Spot at = threat(scene).spot(hold);
		force(scene.level(), new BlockPos(at.x(), 200, at.z()), true);
		BlockPos middle = threat(scene).raise(hold);
		scene.player().teleportTo(scene.level(), middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + beside + 0.5, Set.of(), 0, 0, false);
		return middle;
	}

	private static String talk(Scene scene, HistoricalFigure speaker, String reply) {
		Answer answer = ThreatTalk.answer(threat(scene), scene.player(), speaker, scene.town().site().id(), "doom." + reply);
		return answer == null ? "nothing" : answer.words();
	}

	@GameTest(environment = "dfworlds-test:threat_bodies", maxTicks = 400)
	public void everyThreatHasABodyAndAWeakness(GameTestHelper helper) {
		Scene scene = prepare(helper);
		ServerLevel level = scene.level();
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			for (Origin origin : Origin.values()) {
				StoryLevel story = scene.living().story();
				HistoricalFigure figure = story.world().figures().stream().filter(f -> origin == Origin.GOD ? f.deity() : origin == Origin.BEAST ? Beasts.isBeast(f) : !f.deity()).findFirst().orElseThrow();
				Doom doom = new Doom(1, origin, figure.id(), -1, "the Test", -1, -1, new Doom.Spot(0, 0), 90, 5, List.of(), Set.of(), Set.of(), 0, -1, "", Doom.Fate.GROWING);
				Mob foe = Foes.spawnFoe(level, scene.player().blockPosition().above(), doom, 480);
				helper.assertTrue(foe != null && foe.getHealth() == 480, origin + " has no body, or the wrong health");
				helper.assertTrue(Quarries.of(foe) != null && Quarries.of(foe).id().equals(Foes.speciesOf(story.world(), doom, figure).id()), origin + " is no quarry");
				foe.discard();
				for (int i = 0; i < 6; i++) {
					Mob host = Foes.spawnHost(level, scene.player().blockPosition().above(), origin);
					helper.assertTrue(host != null && host.entityTags().contains(Foes.HOST), origin + " has no host");
					host.discard();
				}
			}
			close(scene);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:threat_slain", maxTicks = 2400)
	public void aThreatRisesAndCanBeSlain(GameTestHelper helper) {
		Scene scene = prepare(helper);
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		int town = scene.town().site().id();
		BlockPos[] places = new BlockPos[2];
		int[] before = new int[2];
		GameTestSequence story = helper.startSequence().thenIdle(20).thenExecute(() -> {
			helper.assertTrue(ThreatPage.view(player).rows().getFirst().text().equals("No great threat"), "There is a threat before it began");
			scene.living().hasten(Origin.BEAST, 3, WorldScale.of(scene.living().story().world()).tileAt(scene.town().centerX() + 600, scene.town().centerZ()));
			Doom doom = doom(scene);
			helper.assertTrue(doom != null && doom.stage() == 3 && doom.standing().size() == 1, "It did not begin: " + doom);
			helper.assertTrue(StoryModule.isThreat(level, doom.figure()), "Nobody knows who it is");
			// What people say, and what they do.
			HistoricalFigure leader = scene.living().story().residents().of(town).stream().filter(f -> scene.living().story().residents().isLeader(f)).findFirst().orElse(scene.living().story().residents().of(town).getFirst());
			helper.assertTrue(talk(scene, leader, "ask").contains(threat(scene).foeName()), talk(scene, leader, "ask"));
			String lore = talk(scene, leader, "lore");
			helper.assertTrue(lore.contains("They may know in") || doom.loreOf(town) != null, lore);
			helper.assertTrue(talk(scene, leader, "holds").contains("on your map"), talk(scene, leader, "holds"));
			helper.assertTrue(talk(scene, leader, "give").equals("That is not all of it."), "They take nothing for everything");
			for (Goods goods : Goods.forTown(doom.id(), town)) for (int left = goods.count(); left > 0; left -= 16) player.getInventory().add(new ItemStack(Purse.item(goods.item()), Math.min(16, left)));
			String thanks = talk(scene, leader, "give");
			helper.assertTrue(doom(scene).ready().contains(town), "The town is not ready: " + thanks);
			if (scene.living().story().residents().isLeader(leader)) {
				String word = talk(scene, leader, "pact");
				helper.assertTrue(doom(scene).allies().size() == 1, "No pact: " + word);
			}
			player.getInventory().clearContent();
			for (Truth truth : Truth.values()) threat(scene).learn(player, truth);
			helper.assertTrue(ThreatPage.view(player).rows().stream().noneMatch(r -> r.text().startsWith("Ask in towns")), "The journal does not know what was learned");
			places[0] = visit(scene, doom.standing().getFirst().id(), 14);
		}).thenWaitUntil(() -> helper.assertTrue(!hostNear(level, places[0]).isEmpty(), "Nobody guards the foothold")).thenExecute(() -> {
			int hold = doom(scene).standing().getFirst().id();
			BlockPos heart = ThreatPlaces.heart(places[0], hold);
			helper.assertTrue(level.getBlockState(heart).is(DoomModule.HEART), "There is " + level.getBlockState(heart));
			player.gameMode.destroyBlock(heart);
			helper.assertTrue(level.getBlockState(heart).is(DoomModule.HEART), "It broke while they guard it");
			hostNear(level, places[0]).forEach(Mob::discard);
			before[0] = Money.of(player);
			player.gameMode.destroyBlock(heart);
			helper.assertTrue(doom(scene).standing().isEmpty() && level.getBlockState(heart).isAir(), "The foothold still stands");
			helper.assertTrue(Money.of(player) > before[0], "Nobody paid for it");
			helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(4), i -> i.getItem().is(DoomModule.SHARD)).size() == 1, "No shard");
			places[1] = visit(scene, DoomData.SEAT, 10);
		}).thenWaitUntil(() -> helper.assertTrue(threat(scene).fight().isOn(), "It sleeps")).thenIdle(20).thenExecute(() -> {
			ThreatFight fight = threat(scene).fight();
			Mob foe = fight.foe();
			helper.assertTrue(foe.getMaxHealth() == doom(scene).health(), "Its health is " + foe.getMaxHealth());
			foe.hurtServer(level, level.damageSources().playerAttack(player), foe.getHealth() * 0.5F);
			helper.assertTrue(foe.isAlive(), "One blow was enough");
		}).thenIdle(5).thenExecute(() -> {
			Mob foe = threat(scene).fight().foe();
			float health = foe.getHealth();
			foe.hurtServer(level, level.damageSources().magic(), 30);
			helper.assertTrue(health - foe.getHealth() < 6, "Its host does not shield it");
			helper.assertTrue(threat(scene).fight().shake(player), "The shard does nothing");
			before[1] = scene.living().since().size();
			foe.damageCooldownTime = 0;
			foe.hurtServer(level, level.damageSources().playerAttack(player), 10_000);
			Doom doom = doom(scene);
			helper.assertTrue(doom.isOver() && doom.fate() == Doom.Fate.SLAIN, "It is not over: " + doom);
			helper.assertTrue(!threat(scene).fight().isOn() && threat(scene).doom() == null, "The fight goes on");
			helper.assertTrue(scene.living().since().stream().anyMatch(e -> e.isType(Events.DOOM_OVER) && History.text(e, Events.PLAYER).equals(Legends.nameOf(player))), "Nobody will remember who did it");
			scene.living().passNow(2);
			helper.assertTrue(doom(scene).isOver(), "It came back at once");
		});
		story.thenIdle(25).thenExecute(() -> close(scene, places)).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:threat_bound", maxTicks = 2400)
	public void fourShardsBindAThreat(GameTestHelper helper) {
		Scene scene = prepare(helper);
		ServerPlayer player = scene.player();
		BlockPos[] places = new BlockPos[1];
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			scene.living().hasten(Origin.KING, 2, null);
			if (doom(scene) == null) scene.living().hasten(null, 2, null);
			places[0] = visit(scene, DoomData.SEAT, 20);
			for (int i = 0; i < 4; i++) {
				BlockPos anchor = ThreatPlaces.anchor(places[0], i);
				helper.assertTrue(scene.level().getBlockState(anchor).is(Blocks.CRYING_OBSIDIAN), "Anchor " + i + " is " + scene.level().getBlockState(anchor));
				helper.assertTrue(threat(scene).fight().use(player, anchor, new ItemStack(DoomModule.SHARD)) && scene.level().getBlockState(anchor).is(Blocks.SEA_LANTERN), "Anchor " + i + " does not burn");
			}
			player.teleportTo(places[0].getX() + 0.5, places[0].getY() + 1, places[0].getZ() + 9.5);
		}).thenWaitUntil(() -> helper.assertTrue(threat(scene).fight().vigilLeft() >= 0, "Nothing closes around it"))
			.thenWaitUntil(() -> helper.assertTrue(doom(scene).fate() == Doom.Fate.BOUND, threat(scene).fight().vigilLeft() + " ticks are left"))
			.thenIdle(5).thenExecute(() -> close(scene, places)).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:threat_peace", maxTicks = 2400)
	public void aTokenLaysAThreatToRest(GameTestHelper helper) {
		Scene scene = prepare(helper);
		ServerPlayer player = scene.player();
		BlockPos[] places = new BlockPos[1];
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			scene.living().hasten(Origin.GOD, 2, null);
			if (doom(scene) == null) scene.living().hasten(null, 2, null);
			places[0] = visit(scene, DoomData.SEAT, 5);
			ItemStack token = DoomModule.token(doom(scene));
			BlockPos altar = ThreatPlaces.heart(places[0], DoomData.SEAT);
			helper.assertTrue(scene.level().getBlockState(altar).is(Blocks.LODESTONE), "The altar is " + scene.level().getBlockState(altar));
			helper.assertTrue(threat(scene).fight().use(player, altar, token) && token.isEmpty(), "It was not taken");
		}).thenIdle(5).thenExecute(() -> {
			Mob foe = threat(scene).fight().foe();
			foe.hurtServer(scene.level(), scene.level().damageSources().playerAttack(player), 100);
			helper.assertTrue(foe.getHealth() == foe.getMaxHealth(), "It can be hurt while it listens");
		}).thenWaitUntil(() -> helper.assertTrue(doom(scene).fate() == Doom.Fate.APPEASED, threat(scene).fight().vigilLeft() + " ticks are left"))
			.thenIdle(5).thenExecute(() -> close(scene, places)).thenSucceed();
	}

	/** For the client test, which cannot see all of this. */
	public static void begin(ServerLevel level, Origin origin, int stage) { StoryModule.livingOf(level).orElseThrow().hasten(origin, stage, null); }

	/** For the client test. Takes a player to the seat, or to a foothold. */
	public static boolean visit(ServerPlayer player, boolean seat) {
		Threat threat = Threat.at(player).orElseThrow();
		if (!seat && threat.doom().standing().isEmpty()) threat.living().hasten(null, 2, WorldScale.of(threat.story().world()).tileAt(player.getBlockX() + 200, player.getBlockZ()));
		return ThreatCommands.go(threat, player, seat ? DoomData.SEAT : threat.doom().standing().getFirst().id());
	}

	/** For the client test. The threat is over, so that another one can begin. */
	public static void end(ServerLevel level) {
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		if (living.threat().doom() != null) living.defy("Nobody", io.github.gwmandrona.dfworlds.doom.Defiance.of(io.github.gwmandrona.dfworlds.doom.Defiance.Kind.BIND));
	}

	/** For the client test: the threat itself, or null while it sleeps. */
	public static Mob foe(ServerLevel level) { return StoryModule.livingOf(level).orElseThrow().threat().fight().foe(); }

	/** For the client test. Gives what the threat comes from, and lets the player know everything about it. */
	public static Origin learn(ServerPlayer player) {
		Threat threat = Threat.at(player).orElseThrow();
		if (threat.doom() == null) return null;
		for (Truth truth : Truth.values()) threat.learn(player, truth);
		return threat.doom().origin();
	}

	/** For the client test: the middle of the floor. */
	public static BlockPos middle(ServerLevel level, boolean seat) {
		Threat threat = StoryModule.livingOf(level).orElseThrow().threat();
		return threat.data().place(seat ? DoomData.SEAT : threat.doom().standing().getFirst().id());
	}
}
