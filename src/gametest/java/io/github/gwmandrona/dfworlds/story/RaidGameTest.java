package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Raid;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Fights raids in a town that a player is in. It has the level to itself, because the player there would disturb others. */
public class RaidGameTest {
	private static final int GROUND = 200;

	private record Battle(ServerLevel level, StoryLevel.PlacedSite town, ServerPlayer player, LivingData data, Raid raid) {
		LivingWorld living() { return StoryModule.livingOf(level).orElseThrow(); }

		List<Mob> tagged(String tag) {
			AABB area = new AABB(new BlockPos(town.centerX(), GROUND, town.centerZ())).inflate(town.plan().radius() + 60, 400, town.plan().radius() + 60);
			return level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && m.entityTags().contains(tag));
		}

		void hurt(Mob mob, float amount) {
			mob.hurtServer(level, level.damageSources().playerAttack(player), amount);
		}

		HistoricalEvent attack() {
			return living().since().stream().filter(e -> History.id(e, "site_id") == raid.siteId() && !History.text(e, "held").isEmpty())
				.reduce((a, b) -> b).orElseThrow(() -> new IllegalStateException("The raid is not in history"));
		}

		void close() {
			LivingGameTest.startOver(level);
			for (String tag : List.of("dfworlds.raider", "dfworlds.defender")) tagged(tag).forEach(Mob::discard);
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** A raid on a town high above the land, with a player standing in it. */
	private static Battle prepare(GameTestHelper helper, boolean beast) {
		ServerLevel level = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		LivingData data = new LivingData();
		level.getDataStorage().set(LivingData.TYPE, data);
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> GROUND, (x, z) -> GROUND, (x, z) -> OptionalInt.empty());
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		StoryLevel.PlacedSite town = null;
		// Peace does not last long, but the export can begin with it.
		for (int season = 0; season < 200 && town == null; season++) {
			for (StoryLevel.PlacedSite place : living.story().places()) {
				if (place.plan().underground() || place.plan().fate().kind() != SiteFate.Kind.STANDING || !living.raidNow(place.site().id())) continue;
				Raid raid = data.assault().orElseThrow().raid();
				if (raid.isBeast() == beast && (beast || raid.leaderId() >= 0)) {
					town = place;
					break;
				}
				data.setAssault(null);
			}
			if (town == null) living.passNow(1);
		}
		check(town != null, "Nobody to send");
		int reach = town.plan().radius() + 40;
		for (int cx = town.centerX() - reach >> 4; cx <= town.centerX() + reach >> 4; cx++) {
			for (int cz = town.centerZ() - reach >> 4; cz <= town.centerZ() + reach >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				level.setBlock(new BlockPos(town.centerX() + x, GROUND, town.centerZ() + z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
			}
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		player.teleportTo(level, town.centerX() + 0.5, GROUND + 1, town.centerZ() + 0.5, Set.of(), 0, 0, false);
		return new Battle(level, town, player, data, data.assault().orElseThrow().raid());
	}

	@GameTest(environment = "dfworlds-test:raids", maxTicks = 1200)
	public void raidsAreFoughtInTheTownAndRemembered(GameTestHelper helper) {
		Battle won = prepare(helper, false);
		int before = Standing.of(won.player(), won.raid().defenderId());
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(won.data().assault().orElseThrow().hasArrived(), "Nobody came"))
			.thenExecute(() -> {
				List<Mob> raiders = won.tagged("dfworlds.raider");
				check(raiders.size() == won.raid().size(), raiders.size() + " came, not " + won.raid().size() + ": " + won.data().assault() + " " + raiders);
				check(!won.tagged("dfworlds.defender").isEmpty(), "Nobody defends the town");
				check(raiders.stream().allMatch(m -> m.distanceTo(won.player()) > 20), "Raiders appeared next to the player");
				check(raiders.stream().anyMatch(m -> Inhabitants.figureId(m) == won.raid().leaderId()), "The leader stayed at home");
				var saved = LivingData.CODEC.encodeStart(JsonOps.INSTANCE, won.data()).getOrThrow();
				check(LivingData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().assault().equals(won.data().assault()), "The raid was not saved");
			})
			.thenIdle(60)
			.thenExecute(() -> won.tagged("dfworlds.raider").forEach(m -> won.hurt(m, 10_000)))
			.thenWaitUntil(() -> helper.assertTrue(won.data().assault().isEmpty() && won.living().since().stream().anyMatch(e -> !History.text(e, "held").isEmpty()), "The raid goes on without raiders"))
			.thenExecute(() -> {
				HistoricalEvent attack = won.attack();
				check(History.text(attack, "held").equals("true") && History.text(attack, "helper").equals("survivor"), "Told wrongly: " + attack);
				check(!won.living().story().world().figure(won.raid().leaderId()).isAlive(), "The leader lives on in history");
				check(Standing.of(won.player(), won.raid().defenderId()) > before, "No thanks for the help");
				won.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:raids_strength", maxTicks = 1200)
	public void strongerRaidsBringMoreEnemies(GameTestHelper helper) {
		ServerLevel anywhere = helper.getLevel();
		anywhere.getGameRules().set(WorldSettings.RAID_STRENGTH, Strength.HIGH, anywhere.getServer());
		Battle battle;
		try {
			battle = prepare(helper, false);
		} finally {
			anywhere.getGameRules().set(WorldSettings.RAID_STRENGTH, Strength.USUAL, anywhere.getServer());
		}
		// Six are the fewest that usually come.
		check(battle.raid().size() >= 9, "Only " + battle.raid().size() + " are on their way");
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(battle.data().assault().orElseThrow().hasArrived(), "Nobody came"))
			.thenExecute(() -> {
				List<Mob> raiders = battle.tagged("dfworlds.raider");
				check(raiders.size() == battle.raid().size(), raiders.size() + " came, not " + battle.raid().size() + ": " + battle.data().assault() + " " + raiders);
				battle.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:raids_lost", maxTicks = 1200)
	public void aTownThatNobodyHelpsIsLost(GameTestHelper helper) {
		Battle lost = prepare(helper, false);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(lost.data().assault().orElseThrow().hasArrived(), "Nobody came"))
			.thenExecute(() -> {
				lost.tagged("dfworlds.defender").forEach(Mob::discard);
				lost.data().setAssault(lost.data().assault().orElseThrow().fighting(5 * 60 * 20));
			})
			.thenWaitUntil(() -> helper.assertTrue(lost.data().assault().isEmpty() && lost.living().since().stream().anyMatch(e -> !History.text(e, "held").isEmpty()), "The raid does not end"))
			.thenExecute(() -> {
				check(History.text(lost.attack(), "held").equals("false"), "Told wrongly: " + lost.attack());
				check(lost.living().since().stream().anyMatch(e -> List.of(Events.PLUNDERED, Events.SEIZED).contains(e.type())
					&& History.id(e, "site_id") == lost.raid().siteId()), "Losing cost nothing");
				check(lost.living().story().world().figure(lost.raid().leaderId()).isAlive(), "The leader died");
				lost.player().teleportTo(lost.level(), lost.town().centerX() + 3000, GROUND, lost.town().centerZ() + 3000, Set.of(), 0, 0, false);
			})
			.thenExecute(() -> {
				// Upkeep looks every hundred ticks.
				helper.onEachTick(() -> {
					if (StoryModule.livingOf(lost.level()).orElseThrow().story().place(lost.raid().siteId()).isPresent()) {
						lost.living().upkeep().visit(lost.level(), lost.living().story(), lost.living().story().place(lost.raid().siteId()).orElseThrow());
					}
				});
			})
			.thenWaitUntil(() -> helper.assertTrue(lost.tagged("dfworlds.raider").isEmpty(), "The raiders stay for ever"))
			.thenExecute(lost::close).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:raids_beast", maxTicks = 1200)
	public void aBeastLeavesWhenItIsHurtEnough(GameTestHelper helper) {
		Battle hunt = prepare(helper, true);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(hunt.data().assault().orElseThrow().hasArrived(), "Nothing came"))
			.thenExecute(() -> {
				Mob beast = hunt.tagged("dfworlds.raider").getFirst();
				hunt.hurt(beast, 1);
				beast.setHealth(beast.getMaxHealth() * 0.2F);
			})
			.thenWaitUntil(() -> helper.assertTrue(hunt.data().assault().isEmpty() && hunt.living().since().stream().anyMatch(e -> !History.text(e, "held").isEmpty()), "The beast does not give up"))
			.thenExecute(() -> {
				HistoricalEvent attack = hunt.attack();
				check(attack.type().equals(Events.BEAST_ATTACKED) && History.text(attack, "held").equals("true")
					&& History.text(attack, "helper").equals("survivor"), "Told wrongly: " + attack);
				check(hunt.living().story().world().figure(hunt.raid().leaderId()).isAlive(), "The beast died");
				hunt.close();
			}).thenSucceed();
	}
}
