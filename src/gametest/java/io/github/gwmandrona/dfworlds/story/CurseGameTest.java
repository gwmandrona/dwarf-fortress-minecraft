package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.curse.Casebook;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.curse.Moon;
import io.github.gwmandrona.dfworlds.curse.WereKind;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

/** Follows a vampire through a town, and werebeasts through a night of the full moon. */
public class CurseGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** Moves the sun on to a time of day, on a day that has a full moon or not. Tests with their own environment run alone, so nobody minds. */
	public static void skipTo(ServerLevel level, int time, boolean fullMoon) {
		long now = level.getDefaultClockTime(), day = Moon.day(now) + (time > now % Moon.DAY ? 0 : 1);
		while (Moon.isFullOn(day) != fullMoon) day++;
		long ahead = day * Moon.DAY + time - now;
		level.dimensionType().defaultClock().ifPresent(clock -> level.clockManager().addTicks(clock, (int) ahead));
	}

	private static VampireCase hunt(ServerLevel level) {
		return CurseData.of(level).hunt().orElseThrow(() -> new IllegalStateException("No vampire hunts"));
	}

	/** For the client test, which cannot see this from its package: the vampire's body, or null. */
	public static Entity vampireIn(ServerLevel level) {
		return CurseData.of(level).hunt().map(h -> bodyOf(level, h.mask())).orElse(null);
	}

	/** Someone who has seen that the vampire never eats. */
	public static Entity witnessIn(ServerLevel level) {
		Casebook book = hunt(level).book();
		return hunt(level).town().stream().filter(w -> book.of(w.id()).kind() == Casebook.Kind.NEVER_EATS).map(w -> bodyOf(level, w.id())).findFirst().orElseThrow();
	}

	private static Entity bodyOf(ServerLevel level, int figure) {
		return level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && Inhabitants.figureId(v) == figure).stream().findFirst().orElse(null);
	}

	/** As if someone in town had survived a bite a month ago. */
	public static void biteSomeone(ServerLevel level, Entity person) {
		CurseData.of(level).bite(Inhabitants.figureId(person), WereKind.WEREWOLF);
	}

	public static boolean hasKilled(ServerLevel level) {
		return CurseData.of(level).hunt().filter(h -> !h.victims().isEmpty()).isPresent();
	}

	private static void forget(ServerLevel level) {
		CurseData.of(level).setHunt(null);
		CurseData.of(level).setVampireWait(-1);
	}

	/** What a vampire is up to, for when a hunt does not end as it should. */
	private static String hunting(MoodGameTest.Scene scene) {
		VampireCase now = CurseData.of(scene.level()).hunt().orElse(null);
		if (now == null) return "The hunt is over";
		return now.mask() + " hunts from day " + now.nextNight() + ", loose " + now.loose() + ", victims " + now.victims() + ", clock " + scene.level().getDefaultClockTime() + ", raid " + scene.living().raids().isUnderWay()
			+ ", history free " + scene.living().canGoOn() + ", players at " + scene.level().players().stream().map(p -> p.blockPosition().toShortString()).toList()
			+ ", people " + scene.people().stream().map(m -> Inhabitants.figureId(m) + " at " + m.blockPosition().toShortString() + (Inhabitants.figureId(m) == now.mask() ? " " + m.entityTags() : "")).toList();
	}

	/** What the change under a full moon depends on, for when it does not come. */
	private static String whyNot(MoodGameTest.Scene scene, int id) {
		ServerLevel level = scene.level();
		LivingWorld living = scene.living();
		BlockPos at = scene.player().blockPosition();
		Mob body = scene.body(id);
		return body + " " + body.entityTags() + ", baby " + body.isBaby() + ", curse " + living.werebeasts().curseOf(id) + ", clock " + level.getDefaultClockTime()
			+ ", rule " + level.getGameRules().get(HistoryRules.WEREBEASTS) + ", strength " + level.getGameRules().get(WorldSettings.WEREBEAST_STRENGTH)
			+ ", town " + scene.town().site().id() + ", player at " + at + " in " + living.story().placeAt(at.getX(), at.getZ()).map(p -> p.site().id() + " " + p.plan().fate().kind())
			+ ", bodies " + scene.people().stream().filter(m -> Inhabitants.figureId(m) == id).count();
	}

	private static Mob spawn(ServerLevel level, EntityType<? extends Mob> type, BlockPos pos) {
		Mob mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		level.addFreshEntity(mob);
		return mob;
	}

	private static void eat(ServerPlayer player, ItemStack food) {
		food.finishUsingItem(player.level(), player);
	}

	@GameTest(environment = "dfworlds-test:vampire", maxTicks = 3000)
	public void aVampireKillsUntilSomeoneSeesThroughThem(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "town");
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		forget(level);
		int[] kept = new int[1];
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			skipTo(level, 6000, false);
			check(scene.living().vampires().hunt(scene.town()), "Nobody comes");
			// Far enough away that nobody looks on.
			player.teleportTo(level, scene.town().centerX() + scene.town().plan().radius() + 20, 261, scene.town().centerZ() + 0.5, Set.of(), -90, 0, false);
		}).thenWaitUntil(() -> helper.assertTrue(vampireIn(level) != null || CurseData.of(level).hunt().isEmpty() && scene.living().vampires().hunt(scene.town()), "No vampire yet"))
			.thenWaitUntil(() -> helper.assertTrue(vampireIn(level) != null, "The vampire has no body"))
			.thenExecute(() -> {
				HistoricalFigure mask = scene.living().story().world().figure(hunt(level).mask());
				check(Curses.isMask(mask), "The vampire hides behind a real person");
				check(scene.body(mask.id()) instanceof Villager v && v.entityTags().contains(Curses.MASK_TAG), "They do not look like the others");
				check(!scene.living().vampires().isTheTalkOf(scene.town().site().id()), "People talk about deaths that did not happen");
				skipTo(level, 14_100, false);
				check(hunt(level).nextNight() <= Moon.day(level.getDefaultClockTime()), "They wait for another night");
				// Everyone lies still, as they would in bed. The vampire has somewhere to be.
				// Apart from each other, because people who stand in a queue block the way to each other.
				List<Mob> still = scene.people().stream().filter(m -> Inhabitants.figureId(m) != mask.id()).toList();
				for (int i = 0; i < still.size(); i++) {
					still.get(i).getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
					still.get(i).teleportTo(scene.town().centerX() + 0.5 + 4 * (i % 5 - 2), 261, scene.town().centerZ() + 0.5 + 4 * (i / 5 - 1));
				}
			})
			.thenWaitUntil(() -> helper.assertTrue(hasKilled(level), "Nobody died. " + hunting(scene)))
			.thenExecute(() -> {
				check(level.getDefaultClockTime() % Moon.DAY < 21_000, "The vampire never got there");
				VampireCase now = hunt(level);
				int victim = now.victims().getFirst(), site = scene.town().site().id();
				check(StoryData.of(level).has(Deed.Kind.DRAINED, victim) && !StoryData.of(level).has(Deed.Kind.DIED, victim), "Counted wrongly");
				check(scene.people().stream().noneMatch(m -> Inhabitants.figureId(m) == victim), "They still walk about: " + scene.people().stream().filter(m -> Inhabitants.figureId(m) == victim).map(m -> m + " " + m.entityTags() + m.getHealth()).toList());
				Vampires vampires = scene.living().vampires();
				check(vampires.isTheTalkOf(site) && vampires.gossip(site).isPresent(), "Nobody talks about it");
				var saved = CurseData.CODEC.encodeStart(JsonOps.INSTANCE, CurseData.of(level)).getOrThrow();
				check(CurseData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().hunt().equals(CurseData.of(level).hunt()), "The hunt was not saved");
				List<HistoricalFigure> others = now.town().stream().map(w -> scene.living().story().world().figure(w.id())).filter(f -> f.id() != now.mask()).toList();
				for (HistoricalFigure witness : others) vampires.answer(player, witness, Vampires.DEATHS).orElseThrow();
				check(vampires.notes(player, site).size() == others.size() + 1, "The journal forgets");
				check(others.stream().filter(f -> now.book().of(f.id()).isSign()).count() >= 2, "It cannot be worked out");
				int standing = Standing.of(player, scene.town().site().ownerId());
				check(vampires.answer(player, others.getFirst(), "vampire:surely").orElseThrow().words().startsWith("How dare you"), "The wrong one did not mind");
				check(Society.friendship(player, others.getFirst().id()) < 0 && Standing.of(player, scene.town().site().ownerId()) < standing, "Slander is free");
				check(vampires.answer(player, others.get(1), "vampire:surely").orElseThrow().words().contains("tomorrow"), "Anyone can be accused all day");
				skipTo(level, 6000, false);
				HistoricalFigure mask = scene.living().story().world().figure(now.mask());
				kept[0] = Curses.vampireBehind(mask);
				check(vampires.answer(player, mask, Vampires.DEATHS).orElseThrow().words().contains("I was with"), "They do not lie");
				check(vampires.answer(player, mask, "vampire:surely").isEmpty(), "They talk their way out");
				check(scene.people().stream().noneMatch(m -> Inhabitants.figureId(m) == mask.id()), "The mask is still there");
				check(scene.body(kept[0]) instanceof Vindicator v && v.entityTags().contains(Curses.VAMPIRE_TAG) && v.getMaxHealth() == 60, "No vampire appeared");
				check(StoryData.of(level).has(Deed.Kind.UNMASKED, mask.id()) && vampires.scene().isEmpty(), "The case is still open");
				int before = Standing.of(player, scene.town().site().ownerId());
				scene.body(kept[0]).hurtServer(level, level.damageSources().playerAttack(player), 10_000);
				check(Money.of(player) / 10 == Prices.VAMPIRE && Standing.of(player, scene.town().site().ownerId()) > before, "No thanks");
				check(!level.getEntitiesOfClass(ItemEntity.class, new AABB(scene.town().centerX() - 90, 200, scene.town().centerZ() - 90, scene.town().centerX() + 90, 320, scene.town().centerZ() + 90),
					i -> i.getItem().is(Items.HONEY_BOTTLE)).isEmpty(), "No blood");
				scene.living().passNow(1);
				check(!scene.living().story().world().figure(kept[0]).isAlive() && !scene.living().story().world().figure(mask.id()).isAlive()
					&& !scene.living().story().world().figure(victim).isAlive(), "History tells it differently");
				forget(level);
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:vampire_seen", maxTicks = 2000)
	public void aBlowOrASharpEyeUnmasksThemToo(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "town");
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		forget(level);
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			skipTo(level, 6000, false);
			check(scene.living().vampires().hunt(scene.town()), "Nobody comes");
		}).thenWaitUntil(() -> helper.assertTrue(vampireIn(level) != null, "No vampire yet"))
			.thenExecute(() -> {
				Mob mask = scene.body(hunt(level).mask());
				int vampire = Curses.vampireBehind(scene.living().story().world().figure(hunt(level).mask())), standing = Standing.of(player, scene.town().site().ownerId());
				String before = "health " + mask.getHealth() + ", safe for " + mask.getInvulnerableTime() + " ticks, removed " + mask.isRemoved();
				// Whoever was hurt a moment ago, by a fall for example, cannot be hurt again at once.
				mask.setInvulnerableTime(0);
				boolean hit = mask.hurtServer(level, level.damageSources().playerAttack(player), 1);
				check(scene.body(vampire) instanceof Vindicator, "A blow does not unmask them: hit " + hit + ", " + before + ", now " + mask.getHealth() + ", " + scene.body(vampire));
				check(Standing.of(player, scene.town().site().ownerId()) == standing, "Striking a vampire is a crime");
				scene.body(vampire).discard();
				forget(level);
				// They get away, and history sends them back under another name.
				scene.living().passNow(1);
				check(scene.living().vampires().hunt(scene.town()), "Nobody comes back");
			})
			.thenWaitUntil(() -> helper.assertTrue(vampireIn(level) != null, "No second vampire"))
			.thenExecute(() -> {
				skipTo(level, 14_100, false);
				scene.people().stream().filter(m -> Inhabitants.figureId(m) != hunt(level).mask()).forEach(m -> m.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0));
				Mob mask = scene.body(hunt(level).mask());
				helper.onEachTick(() -> {
					if (!mask.isAlive()) return;
					// Follows them everywhere, and never looks away.
					player.teleportTo(level, mask.getX() + 6, 262, mask.getZ(), Set.of(), 90, 0, false);
				});
			})
			.thenWaitUntil(() -> helper.assertTrue(CurseData.of(level).hunt().filter(VampireCase::loose).isPresent(), "Nobody was caught. " + hunting(scene)))
			.thenExecute(() -> {
				check(hunt(level).victims().isEmpty(), "The victim died all the same");
				forget(level);
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:werebeast", maxTicks = 1200)
	public void theFullMoonTurnsThoseWhoWereBitten(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "town");
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		forget(level);
		int[] id = new int[1];
		Mob[] sheep = new Mob[1];
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			skipTo(level, 6000, false);
			id[0] = Inhabitants.figureId(scene.people().stream().filter(m -> m instanceof Villager v && !v.isBaby()).findFirst().orElseThrow());
			CurseData.of(level).bite(id[0], WereKind.WEREWOLF);
			Affliction.bite(player, WereKind.WEREBEAR);
			check(Affliction.title(player).equals("werebear"), "Not cursed");
			skipTo(level, 13_100, true);
		}).thenWaitUntil(() -> helper.assertTrue(scene.body(id[0]).getType() == EntityTypes.WOLF, "They stay a villager: " + whyNot(scene, id[0])))
			.thenExecute(() -> {
				Mob wolf = scene.body(id[0]);
				check(wolf.entityTags().contains(Curses.WERE_TAG) && wolf.getScale() > 1.5, "Just a dog");
				float full = wolf.getHealth();
				ItemStack iron = new ItemStack(Items.IRON_SWORD), gold = new ItemStack(Items.GOLDEN_SWORD);
				player.setItemInHand(InteractionHand.MAIN_HAND, iron);
				wolf.hurtServer(level, level.damageSources().playerAttack(player), 6);
				float plain = full - wolf.getHealth();
				wolf.setHealth(full);
				wolf.damageCooldownTime = 0;
				player.setItemInHand(InteractionHand.MAIN_HAND, gold);
				wolf.hurtServer(level, level.damageSources().playerAttack(player), 6);
				check(full - wolf.getHealth() > plain * 1.8, "Gold does no more than iron: " + plain + " and " + (full - wolf.getHealth()));
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				sheep[0] = spawn(level, EntityTypes.SHEEP, player.blockPosition().east());
				// It would run from the wolf, out of the player's reach.
				sheep[0].setNoAi(true);
			})
			.thenWaitUntil(() -> helper.assertTrue(Affliction.isChanged(player) && !sheep[0].isAlive() || sheep[0].getHealth() < sheep[0].getMaxHealth(), "The player stays calm"))
			.thenExecute(() -> {
				check(player.getScale() > 1.2, "No bigger than before");
				skipTo(level, 1000, false);
			})
			.thenWaitUntil(() -> helper.assertTrue(!Affliction.isChanged(player) && scene.body(id[0]) instanceof Villager, "Nobody turns back"))
			.thenExecute(() -> {
				check(player.getScale() == 1 && scene.people().stream().noneMatch(m -> m.entityTags().contains(Curses.WERE_TAG)), "Something is left of the beast");
				check(scene.people().stream().filter(m -> Inhabitants.figureId(m) == id[0]).count() == 1, "There are two of them: " + scene.people().stream().filter(m -> Inhabitants.figureId(m) == id[0]).map(m -> m + " " + m.entityTags() + m.tickCount).toList());
				eat(player, new ItemStack(Items.GOLDEN_APPLE));
				check(!Affliction.title(player).isEmpty(), "An apple alone cures it");
				player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
				eat(player, new ItemStack(Items.GOLDEN_APPLE));
				check(Affliction.title(player).isEmpty(), "Not cured");
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:vampire_player", maxTicks = 400)
	public void whoeverDrinksTheBloodLivesOnBlood(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "town");
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		forget(level);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			skipTo(level, 6000, false);
			player.getFoodData().setFoodLevel(6);
			ItemStack blood = Affliction.blood();
			check(blood.getHoverName().getString().equals("Vampire's Blood"), "Named wrongly");
			eat(player, blood);
			check(Affliction.isVampire(player) && Affliction.title(player).equals("vampire"), "Nothing happened");
			player.getFoodData().setFoodLevel(6);
			eat(player, new ItemStack(Items.COOKED_BEEF));
			check(player.getFoodData().getFoodLevel() == 6, "Food still fills");
			Mob zombie = spawn(level, EntityTypes.ZOMBIE, player.blockPosition().west(3));
			player.getAbilities().invulnerable = false;
			check(!zombie.canAttack(player), "The dead attack their own");
			zombie.discard();
			Mob cow = spawn(level, EntityTypes.COW, player.blockPosition().east());
			player.setShiftKeyDown(true);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			UseEntityCallback.EVENT.invoker().interact(player, level, InteractionHand.MAIN_HAND, cow, null);
			check(player.getFoodData().getFoodLevel() == 12 && cow.getHealth() < cow.getMaxHealth(), "No blood: " + player.getFoodData().getFoodLevel());
			player.setShiftKeyDown(false);
			cow.discard();
		}).thenIdle(15).thenExecute(() -> {
			check(player.hasEffect(MobEffects.NIGHT_VISION) && player.getAttributeValue(Attributes.ATTACK_DAMAGE) > 3, "No stronger than before");
			player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
			eat(player, new ItemStack(Items.GOLDEN_APPLE));
			check(!Affliction.isVampire(player) && player.getAttribute(Attributes.ATTACK_DAMAGE).getModifiers().stream().noneMatch(m -> m.id().getNamespace().equals("dfworlds")), "Not cured");
			scene.close();
		}).thenSucceed();
	}
}
