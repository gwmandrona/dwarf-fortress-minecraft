package io.github.gwmandrona.dfworlds.job;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.kitchen.KitchenScenes;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.MoodGameTest;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Takes every kind of work in towns of the sample world. */
public class JobGameTest {
	/** The longest reply that a client can send back. */
	private static final int LONGEST_REPLY = 100;

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private record Day(MoodGameTest.Scene scene, Town town) {
		ServerPlayer player() {
			return scene.player();
		}

		ServerLevel level() {
			return scene.level();
		}

		JobData data() {
			return JobData.of(level());
		}

		HistoricalFigure boss(Job job) {
			return Bosses.of(town, job).orElseThrow();
		}

		Answer say(HistoricalFigure speaker, String id) {
			return Jobs.answer(player(), town.story(), speaker, town.id(), id);
		}

		/** Hands a task to the player that may not be on offer today. */
		Shift give(Job job, Draft draft) {
			Post post = new Post(job, town.id(), java.util.Optional.empty());
			Assignment task = Assignment.of(job + ":test", draft, 50);
			task = Work.of(task).plan(town, boss(job), task, new Random(4));
			check(task != null, "There is nobody for " + draft);
			task = Work.of(task).begin(player(), town, task);
			return new Shift(player(), town, post, task).save(task);
		}

		Shift now(Job job) {
			Post post = data().worker(player().getUUID()).post(job).orElseThrow();
			return new Shift(player(), town, post, post.task().orElseThrow(() -> new IllegalStateException("The task is over")));
		}

		boolean isBusy(Job job) {
			return data().worker(player().getUUID()).post(job).flatMap(Post::task).isPresent();
		}

		void goTo(BlockPos pos) {
			player().teleportTo(level(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 0, 0, false);
		}

		void close() {
			Jobs.forget(player());
			level().getDataStorage().set(JobData.TYPE, new JobData());
			scene.close();
		}
	}

	private static Day day(MoodGameTest.Scene scene) {
		scene.keepQuiet();
		scene.level().getDataStorage().set(JobData.TYPE, new JobData());
		StoryLevel story = StoryModule.storyOf(scene.level()).orElseThrow();
		Money.take(scene.player(), Money.of(scene.player()));
		return new Day(scene, Town.of(scene.level(), story, scene.town().site().id()).orElseThrow());
	}

	/** Every offer that anyone can ever get can be read, done and paid. */
	@GameTest(environment = "dfworlds-test:jobs", maxTicks = 600)
	public void everyTownHasWorkThatCanBeDone(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		level.getDataStorage().set(JobData.TYPE, new JobData());
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		Set<Job> wanted = new HashSet<>();
		for (StoryLevel.PlacedSite place : story.places()) {
			Town town = Town.of(level, story, place.site().id()).orElse(null);
			if (town == null || town.adults().isEmpty()) {
				continue;
			}
			List<Job> openings = Jobs.openings(town);
			check(openings.isEmpty() == town.race().equals("GOBLIN"), town.name() + " looks for " + openings);
			for (Job job : openings) {
				wanted.add(job);
				check(town.adults().contains(Bosses.of(town, job).orElseThrow()), "Nobody hands out the work of " + job);
				for (Rank rank : Rank.values()) {
					Openings.Town about = Jobs.describe(town);
					JobData.of(level).earn(player.getUUID(), job, rank.from() - JobData.of(level).worker(player.getUUID()).points(job));
					for (int seed = 0; seed < 12; seed++) {
						for (Draft draft : Offers.of(job, rank, about, new Random(seed))) {
							if (draft.isForGoods() && draft.kind() != Kind.HERD) {
								check(Purse.item(draft.what()) != Items.AIR, "There is no " + draft.what());
								check(io.github.gwmandrona.dfworlds.trade.Appraisal.of(level, new ItemStack(Purse.item(draft.what()))).worth() > 0, draft.what() + " is worth nothing");
							}
						}
					}
					List<Assignment> offers = Jobs.offers(player, town, job);
					check(!offers.isEmpty() && offers.equals(Jobs.offers(player, town, job)), "The offers change while you look");
					for (Assignment offer : offers) {
						check(offer.pay() > 5 && offer.pay() <= 450, offer.heading() + " pays " + offer.pay());
						check(!(offer.title() + offer.text()).contains("%"), offer.text());
						check(("job:" + job + ":take:" + offer.id()).length() < LONGEST_REPLY, "Too long to send: " + offer.id());
					}
				}
			}
		}
		check(wanted.size() >= 6, "Only wanted: " + wanted);
		level.getDataStorage().set(JobData.TYPE, new JobData());
		level.getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:jobs", maxTicks = 600)
	public void ordersArePaidAndRanksKept(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			Day day = day(scene);
			ServerPlayer player = day.player();
			int home = day.town().id();
			Job job = Jobs.openings(day.town()).getFirst();
			HistoricalFigure boss = day.boss(job);
			Notice notice = NoticeBoard.at(day.level(), day.town().story(), home, player).stream().filter(n -> n.title().equals(job.heading() + " wanted")).findFirst().orElseThrow();
			String told = new JobNotices().accept(player, day.town().story(), home, notice.id().substring("job:".length()));
			check(told != null && day.data().worker(player.getUUID()).post(job, home).isPresent(), "Not hired: " + told);
			check(NoticeBoard.at(day.level(), day.town().story(), home, player).stream().anyMatch(n -> n.id().contains("task")), "No tasks on the board");
			check(day.say(boss, "job").replies().size() >= 4, "The employer has nothing to say");

			// One of today's, from the employer.
			Assignment offer = Jobs.offers(player, day.town(), job).getFirst();
			day.say(boss, "job:" + job + ":take:" + offer.id());
			check(day.isBusy(job) && Jobs.offers(player, day.town(), job).stream().noneMatch(o -> o.id().equals(offer.id())), "The task was not taken");
			check(AdventurerViews.of(player, day.town().story()).promises().stream().anyMatch(p -> p.title().equals(offer.heading()) && p.state() == AdventurerView.State.OPEN), "Not in the journal");
			Set<Integer> sites = new HashSet<>(), figures = new HashSet<>();
			Jobs.shield(day.level(), sites, figures);
			check(sites.contains(home) && figures.contains(boss.id()), "The employer is not kept safe");
			day.say(boss, "job:" + job + ":drop");
			check(!day.isBusy(job), "Still at it");

			// Bread, in two trips.
			day.give(job, new Draft(Kind.BRING, "bread", 16, 12, false, "Bread", "Bread."));
			player.getInventory().clearContent();
			player.addItem(new ItemStack(Items.BREAD, 10));
			day.say(boss, "job:" + job + ":done");
			check(day.now(job).task().done() == 10 && player.getInventory().isEmpty() && Money.of(player) == 0, "The first trip does not count");
			player.addItem(new ItemStack(Items.BREAD, 10));
			day.say(boss, "job:" + job + ":done");
			check(!day.isBusy(job) && player.getInventory().countItem(Items.BREAD) == 4 && Money.of(player) == 50, "Paid " + Money.of(player));
			check(day.data().worker(player.getUUID()).points(job) == 1 && Society.friendship(player, boss.id()) != 0, "Nobody noticed");

			// Made by hand, and well.
			day.give(job, new Draft(Kind.CRAFT, "iron_sword", 1, 12, false, "A sword for %s", "%s wants one."));
			player.addItem(new ItemStack(Items.IRON_SWORD));
			player.addItem(Workmanship.mark(new ItemStack(Items.IRON_SWORD), Quality.SUPERIOR, Legends.nameOf(player)));
			day.say(boss, "job:" + job + ":done");
			check(Money.of(player) == 100 + 30 && player.getInventory().countItem(Items.IRON_SWORD) == 1, "Good work brings " + Money.of(player));

			// Two cows on a lead, and one that is not.
			day.give(job, new Draft(Kind.HERD, "cow", 2, 12, false, "Cows", "Cows."));
			for (int i = 0; i < 3; i++) {
				Cow cow = EntityTypes.COW.create(day.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				cow.setPos(player.position());
				day.level().addFreshEntity(cow);
				if (i < 2) {
					cow.setLeashedTo(player, true);
				}
			}
			day.say(boss, "job:" + job + ":done");
			List<Cow> left = day.level().getEntitiesOfClass(Cow.class, player.getBoundingBox().inflate(4));
			check(!day.isBusy(job) && left.size() == 1, left.size() + " cows are left");
			left.forEach(Cow::discard);

			// Ore, but not twice the same.
			day.give(job, new Draft(Kind.PROSPECT, "ore", 2, 40, false, "Ore", "Ore."));
			for (var ore : List.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.STONE)) {
				Work.ALL.get(Kind.PROSPECT).broke(day.now(job), player.blockPosition(), ore.defaultBlockState());
			}
			check(day.now(job).task().done() == 1, "Counted " + day.now(job).task().notes());
			Work.ALL.get(Kind.PROSPECT).broke(day.now(job), player.blockPosition(), Blocks.COAL_ORE.defaultBlockState());
			day.say(boss, "job:" + job + ":done");
			check(!day.isBusy(job), "The report was not taken");

			// A second job, but no third one before they are a master.
			List<Job> all = List.of(Job.values());
			Job second = all.stream().filter(j -> j != job).findFirst().orElseThrow(), third = all.stream().filter(j -> j != job && j != second).findFirst().orElseThrow();
			day.data().put(player.getUUID(), new Post(second, home, java.util.Optional.empty()));
			check(day.data().worker(player.getUUID()).posts().size() == day.data().worker(player.getUUID()).slots(), "There is room for more");
			for (Job open : Jobs.openings(day.town())) {
				Jobs.hire(player, day.town(), open);
			}
			check(day.data().worker(player.getUUID()).posts().size() == 2, "Three jobs at once");
			day.data().earn(player.getUUID(), job, Rank.MASTER.from());
			day.data().put(player.getUUID(), new Post(third, home, java.util.Optional.empty()));
			check(day.data().worker(player.getUUID()).slots() == 3 && Jobs.discount(player, home) < 1 && Jobs.discount(player, home + 1) == 1, "A master has nothing from it");

			var saved = JobData.codec().encodeStart(JsonOps.INSTANCE, day.data()).getOrThrow();
			check(JobData.codec().encodeStart(JsonOps.INSTANCE, JobData.codec().parse(JsonOps.INSTANCE, saved).getOrThrow()).getOrThrow().equals(saved), "Not saved");
			FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
			RealmPayloads.ShowWork page = new RealmPayloads.ShowWork(JobPage.view(player, day.town().story()));
			RealmPayloads.ShowWork.CODEC.encode(buffer, page);
			check(page.equals(RealmPayloads.ShowWork.CODEC.decode(buffer)) && page.view().rows().size() > 6, "The page arrives as something else");

			int friendship = Society.friendship(player, boss.id()), points = day.data().worker(player.getUUID()).points(job);
			JobPage.act(player, day.town().story(), "quit " + job);
			check(day.data().worker(player.getUUID()).post(job).isEmpty() && Society.friendship(player, boss.id()) < friendship && day.data().worker(player.getUUID()).points(job) == points, "Leaving means nothing, or too much");
			Jobs.forget(player);
			check(day.data().worker(player.getUUID()).posts().isEmpty() && day.data().worker(player.getUUID()).points(job) == 0, "The next character has a job already");
			day.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:jobs_guard", maxTicks = 600)
	public void guardsAndCouriersMeetPeople(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			Day day = day(scene);
			ServerPlayer player = day.player();
			HistoricalFigure captain = day.boss(Job.GUARD);
			Work rounds = Work.ALL.get(Kind.PATROL);
			Shift shift = day.give(Job.GUARD, new Draft(Kind.PATROL, "", 3, 45, false, "Rounds", "Rounds."));
			check(shift.task().spots().size() == 3 && Jobs.goals(player).size() == 3, "Nowhere to go");
			for (BlockPos spot : shift.task().spots()) {
				day.goTo(spot);
				rounds.tick(day.now(Job.GUARD));
			}
			check(day.now(Job.GUARD).task().notes("at:") == 3 && !rounds.isReady(day.now(Job.GUARD).task()), "Nothing ever happens: " + day.now(Job.GUARD).task().notes());
			// Whatever it was, begin again with one of each.
			day.goTo(new BlockPos(day.town().place().centerX(), player.getBlockY(), day.town().place().centerZ()));
			rounds.end(day.now(Job.GUARD));
			day.now(Job.GUARD).save(day.now(Job.GUARD).task().noted(List.of("at:0", "at:1", "at:2")));
			check(Rounds.quarrel(day.now(Job.GUARD), day.now(Job.GUARD).bodies()), "Everybody agrees");
			String[] two = day.now(Job.GUARD).task().note("quarrel:").split(":");
			HistoricalFigure angry = day.town().story().world().figure(Integer.parseInt(two[0]));
			int bond = Society.bond(day.level(), angry.id(), Integer.parseInt(two[1]));
			check(Jobs.greet(player, angry).replies().size() == 3 && Jobs.greet(player, captain.equals(angry) ? day.town().story().world().figure(Integer.parseInt(two[1])) : captain) == null, "The wrong one is angry");
			day.say(angry, "job.calm:1");
			check(Society.bond(day.level(), angry.id(), Integer.parseInt(two[1])) >= bond && rounds.isReady(day.now(Job.GUARD).task()), "Still at each other's throats");
			Rounds.purse(day.now(Job.GUARD), day.now(Job.GUARD).bodies());
			HistoricalFigure owner = day.town().story().world().figure(Integer.parseInt(day.now(Job.GUARD).task().note("purse:")));
			day.say(owner, "job.purse");
			Rounds.thief(day.now(Job.GUARD), player.blockPosition());
			Mob thief = (Mob) day.now(Job.GUARD).entity(day.now(Job.GUARD).task().note("thief:"));
			check(thief != null && !rounds.isReady(day.now(Job.GUARD).task()), "No thief");
			thief.hurtServer(day.level(), player.damageSources().playerAttack(player), 1000);
			check(rounds.isReady(day.now(Job.GUARD).task()), "The thief still counts: " + day.now(Job.GUARD).task().notes());
			day.say(captain, "job:GUARD:done");
			check(!day.isBusy(Job.GUARD) && Money.of(player) == 50, "Paid " + Money.of(player));

			// Eight monsters, and a cow that does not count.
			Work watch = Work.ALL.get(Kind.HUNT);
			day.give(Job.GUARD, new Draft(Kind.HUNT, Offers.MONSTERS, 2, 60, false, "Watch", "Watch."));
			for (var type : List.of(EntityTypes.COW, EntityTypes.ZOMBIE, EntityTypes.SPIDER)) {
				Mob mob = type.create(day.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				mob.setPos(player.position());
				watch.died(day.now(Job.GUARD), mob, true);
				watch.died(day.now(Job.GUARD), mob, false);
			}
			check(day.now(Job.GUARD).task().done() == 2, "Counted " + day.now(Job.GUARD).task().done());
			day.say(captain, "job:GUARD:done");

			Shift letter = day.give(Job.COURIER, new Draft(Kind.DELIVER, Offers.NEAR, 1, 15, false, "A letter for %s", "Go."));
			HistoricalFigure receiver = day.town().story().world().figure(letter.task().who());
			check(player.getInventory().countItem(Items.PAPER) == 1, "No letter");
			Money.take(player, Money.of(player));
			check(Jobs.greet(player, receiver) != null, "They do not see it");
			Answer read = day.say(receiver, "job.give");
			check(read != null && !day.isBusy(Job.COURIER) && player.getInventory().countItem(Items.PAPER) == 0 && Money.of(player) == letter.task().pay(), "Not delivered: " + read);
			if (!Errands.townsAround(day.town()).isEmpty()) {
				Shift far = day.give(Job.COURIER, new Draft(Kind.DELIVER, Offers.FAR, 1, 15, true, "A letter for %s", "Go."));
				check(far.task().where() != day.town().id() && far.task().due() > day.level().getDefaultClockTime() && far.task().pay() > letter.task().pay(), "It goes nowhere");
				JobPage.act(player, day.town().story(), "drop COURIER");
				check(!day.isBusy(Job.COURIER) && player.getInventory().countItem(Items.PAPER) == 0, "The letter is still there");
			}
			day.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:jobs_road", maxTicks = 600)
	public void outlawsAndBeastsAreFound(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper);
		Day[] now = new Day[1];
		Mob[] outlaw = new Mob[1];
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			Day day = now[0] = day(scene);
			ServerPlayer player = day.player();
			Work hunt = Work.ALL.get(Kind.WANTED);
			Shift shift = day.give(Job.BOUNTY_HUNTER, new Draft(Kind.WANTED, "", 1, 120, false, "Wanted: %s", "%s."));
			check(day.town().place().distance(shift.task().spots().getFirst().getX(), shift.task().spots().getFirst().getZ()) > 150, "Around the corner");
			// Closer, because the ground of this test ends somewhere.
			shift.save(shift.task().at(List.of(player.blockPosition().offset(6, 0, 0))));
			hunt.tick(day.now(Job.BOUNTY_HUNTER));
			outlaw[0] = (Mob) day.now(Job.BOUNTY_HUNTER).entity(day.now(Job.BOUNTY_HUNTER).task().note("outlaw:"));
			check(outlaw[0] != null && outlaw[0].getName().getString().equals(shift.task().name()), "Nobody is there");
			check(!hunt.canHandIn(day.now(Job.BOUNTY_HUNTER)), "Free outlaws count");
			outlaw[0].setNoAi(true);
			outlaw[0].setHealth(9);
			player.getInventory().clearContent();
			outlaw[0].hurtServer(day.level(), player.damageSources().playerAttack(player), 2);
			check(Surrender.hasSurrendered(outlaw[0]), "They fight on with " + outlaw[0].getHealth());
			UseEntityCallback.EVENT.invoker().interact(player, day.level(), InteractionHand.MAIN_HAND, outlaw[0], null);
			check(day.now(Job.BOUNTY_HUNTER).task().notes().contains("bound"), "Not bound");
			outlaw[0].setNoAi(false);
			day.goTo(player.blockPosition().offset(-16, 0, 0));
		}).thenIdle(100).thenExecute(() -> {
			Day day = now[0];
			ServerPlayer player = day.player();
			check(outlaw[0].isAlive() && outlaw[0].distanceTo(player) < 9, "They do not follow, and are " + outlaw[0].distanceTo(player) + " away");
			day.say(day.boss(Job.BOUNTY_HUNTER), "job:BOUNTY_HUNTER:done");
			check(!day.isBusy(Job.BOUNTY_HUNTER) && outlaw[0].isRemoved() && Money.of(player) == 75, "Alive brings " + Money.of(player));

			Work track = Work.ALL.get(Kind.TRACK);
			Shift trail = day.give(Job.HUNTER, new Draft(Kind.TRACK, "wolf", 2, 90, false, "Track", "Track."));
			check(trail.task().spots().size() == 3, "A trail of " + trail.task().spots());
			BlockPos here = player.blockPosition();
			trail.save(trail.task().at(List.of(here, here.offset(12, 0, 0), here.offset(12, 0, 12))));
			track.tick(day.now(Job.HUNTER));
			check(day.now(Job.HUNTER).task().done() == 1, "No tracks");
			day.goTo(here.offset(12, 0, 0));
			track.tick(day.now(Job.HUNTER));
			track.tick(day.now(Job.HUNTER));
			Mob beast = (Mob) day.now(Job.HUNTER).entity(day.now(Job.HUNTER).task().note("beast:"));
			check(beast != null && beast.getMaxHealth() > 40 && !track.isReady(day.now(Job.HUNTER).task()), "No beast");
			beast.hurtServer(day.level(), player.damageSources().playerAttack(player), 1000);
			check(track.isReady(day.now(Job.HUNTER).task()), "It lives on");
			day.say(day.boss(Job.HUNTER), "job:HUNTER:done");
			check(!day.isBusy(Job.HUNTER) && Money.of(player) == 125, "Paid " + Money.of(player));
			day.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:jobs_tavern", maxTicks = 4000)
	public void guestsComeOrderAndGoHome(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "town");
		Day[] now = new Day[1];
		Set<Integer> served = new HashSet<>();
		int[] turned = {0};
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			Day day = now[0] = day(scene);
			StoryLevel.PlacedPlot tavern = Evenings.tavernOf(day.town()).orElseThrow();
			// The town hangs in the air without its houses.
			for (int x = -4; x <= 4; x++) {
				for (int z = -3; z <= 3; z++) {
					day.level().setBlock(tavern.at(x, 0, z), Blocks.STONE.defaultBlockState(), 2);
				}
			}
			day.goTo(tavern.at(0, 1, 0));
			day.give(Job.INNKEEPER, new Draft(Kind.SERVE, "", 3, 45, false, "Guests", "Guests."));
		}).thenWaitUntil(() -> {
			Day day = now[0];
			if (!day.isBusy(Job.INNKEEPER)) {
				return;
			}
			Shift shift = day.now(Job.INNKEEPER);
			for (Villager guest : shift.bodies()) {
				HistoricalFigure figure = day.town().story().world().figure(Inhabitants.figureId(guest));
				if (Jobs.greet(day.player(), figure) != null) {
					int menu = Menu.of(day.town().race()).size(), right = Menu.usual(figure.id(), menu);
					// One gets the wrong thing, one the right one, and one something that the player cooked.
					int turn = turned[0]++;
					if (turn == 2) day.player().setItemInHand(InteractionHand.MAIN_HAND, KitchenScenes.dishFor(day.level(), figure, true, 1));
					day.say(figure, turn == 2 ? "job.serve:own" : "job.serve:" + (turn == 0 ? (right + 1) % menu : right));
					served.add(figure.id());
					check(!guest.entityTags().contains(Evenings.GUEST_TAG), "They have to stay");
				}
			}
			helper.assertTrue(!day.isBusy(Job.INNKEEPER), "Served " + served.size() + ", with " + shift.bodies().size() + " people about");
		}).thenExecute(() -> {
			Day day = now[0];
			// Two of three were happy, and both paid extra for quick service, most of all for a dish they love.
			check(served.size() == 3 && Money.of(day.player()) == Math.round(50 * 2 / 3.0) + 14, "The evening brought " + Money.of(day.player()));
			check(served.stream().filter(f -> day.data().worker(day.player().getUUID()).knowsTasteOf(f)).count() == 1, "Nobody will be known next time");
			day.close();
		}).thenSucceed();
	}
}
