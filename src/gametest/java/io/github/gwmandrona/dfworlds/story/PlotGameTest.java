package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.plot.Clue;
import io.github.gwmandrona.dfworlds.plot.Crime;
import io.github.gwmandrona.dfworlds.plot.Plot;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Follows a villain's trail through three towns. */
public class PlotGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** A world without a trail, in which villains are about. */
	private static MoodGameTest.Scene prepare(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "town");
		scene.level().getDataStorage().set(PlotData.TYPE, new PlotData());
		// Only now, so that this level's story uses the new data.
		StoryModule.setSource(sourceOf(scene));
		scene.level().getGameRules().set(HistoryRules.VILLAINS, true, scene.level().getServer());
		return scene;
	}

	private static java.util.function.Function<ServerLevel, java.util.Optional<StoryLevel>> sourceOf(MoodGameTest.Scene scene) {
		StoryLevel story = scene.living().story();
		return l -> l == scene.level() ? java.util.Optional.of(story) : StoryModule.EXPORTS.apply(l);
	}

	private static void close(MoodGameTest.Scene scene) {
		ServerLevel level = scene.level();
		level.getGameRules().set(HistoryRules.VILLAINS, false, level.getServer());
		level.getDataStorage().set(PlotData.TYPE, new PlotData());
		level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.entityTags().contains(Plots.KILLER_TAG)).forEach(Mob::discard);
		scene.close();
	}

	private static PlotCase now(ServerLevel level) {
		return PlotData.of(level).now().orElseThrow(() -> new IllegalStateException("There is no trail"));
	}

	private static HistoricalFigure figure(MoodGameTest.Scene scene, int id) { return scene.living().story().world().figure(id); }

	/** For the client test: has a villain strike in the town the player is in or near it, and gives the town, or -1. */
	public static boolean strike(ServerPlayer player) {
		return StoryModule.livingOf(player.level()).orElseThrow().intrigues().strikeNear(player);
	}

	/** Also for the client test: the town of a crime whose trail is open, or -1. */
	public static int crimeScene(ServerLevel level) {
		return PlotData.of(level).now().map(n -> n.scene().site()).orElseGet(() -> StoryModule.livingOf(level).orElseThrow().since().stream()
			.filter(e -> Crime.of(e).isPresent()).map(e -> History.id(e, History.SITE)).reduce((a, b) -> b).orElse(-1));
	}

	/** Someone there who has something to tell, or the culprit. */
	public static int figureToAsk(ServerLevel level, boolean culprit) {
		return PlotData.of(level).now().map(n -> culprit ? n.scene().culprit() : n.scene().nextWitness(-1).orElse(-1)).orElse(-1);
	}

	/** Has a player ask everybody, as if they had walked from house to house. */
	public static void askAll(ServerPlayer player) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		for (int person : now(player.level()).scene().people()) living.intrigues().answer(player, living.story().world().figure(person), Plots.ASK);
	}

	/** Everyone in town tells what they know, and what they say fits one person. */
	private static void askAround(MoodGameTest.Scene scene) {
		Plots plots = scene.living().intrigues();
		PlotCase.Scene town = now(scene.level()).scene();
		check(plots.isTheTalkOf(town.site()), "Nobody talks about it");
		check(town.people().contains(town.culprit()) && town.people().size() >= 2, "Nobody to suspect");
		askAll(scene.player());
		PlotCase.Scene after = now(scene.level()).scene();
		check(after.known().size() == after.trail().size() && after.isProven(), "Not everything was told: " + after);
		check(after.toldBy(after.culprit()).isEmpty(), "The culprit gave themselves away");
		AdventurerView.Inquiry page = AdventurerViews.of(scene.player(), scene.living().story()).inquiry();
		check(page.clues().size() == after.trail().size() && page.asked() == page.people() && !page.town().isEmpty(), "The journal forgets: " + page);
		check(after.known().stream().map(Clue::note).noneMatch(String::isBlank), "An empty clue");
	}

	private static String answer(MoodGameTest.Scene scene, int figure, String id) {
		return scene.living().intrigues().answer(scene.player(), figure(scene, figure), Plots.REPLY + id).map(Moods.Answer::words).orElse("");
	}

	private static void settle(MoodGameTest.Scene scene) {
		// Waits for what was written into history.
		scene.living().inspire(-1, new java.util.Random());
	}

	private static HistoricalEvent crimeOf(MoodGameTest.Scene scene) {
		return scene.living().since().stream().filter(e -> Crime.of(e).isPresent()).findFirst().orElseThrow(() -> new IllegalStateException("No crime"));
	}

	@GameTest(environment = "dfworlds-test:plots", maxTicks = 1200)
	public void aTrailLeadsFromTheDeedToTheVillain(GameTestHelper helper) {
		MoodGameTest.Scene scene = prepare(helper);
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		int[] villain = new int[1];
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			Plots plots = scene.living().intrigues();
			check(plots.strikeNear(player), "Nobody can strike");
			settle(scene);
			HistoricalEvent crime = crimeOf(scene);
			int site = History.id(crime, History.SITE), hand = crime.fields().getInt(Crime.HAND);
			check(plots.isTheTalkOf(site) && (site == scene.town().site().id() || plots.gossip(site).isPresent()), "Nobody talks about it");
			check(AdventurerViews.of(player, scene.living().story()).inquiry() == null, "The journal knows before the player does");
			HistoricalFigure any = scene.living().story().residents().of(site).stream().filter(f -> f.id() != hand).findFirst().orElseThrow();
			check(answer(scene, any.id(), "surely").contains("Is that all you have"), "A guess is enough");
			askAround(scene);
			Plot plot = scene.living().plots().stream().filter(p -> p.villain() == now(level).villain()).findFirst().orElseThrow();
			villain[0] = plot.villain();

			var saved = PlotData.CODEC.encodeStart(JsonOps.INSTANCE, PlotData.of(level)).getOrThrow();
			check(PlotData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().now().equals(PlotData.of(level).now()), "The trail was not saved");

			int innocent = now(level).scene().people().stream().filter(p -> p != hand).findFirst().orElseThrow();
			check(answer(scene, innocent, "surely").startsWith("How dare you") && Society.friendship(player, innocent) < 0, "The wrong one did not mind");
			check(answer(scene, hand, "surely").contains("tomorrow"), "Anyone can be accused all day");
			CurseGameTest.skipTo(level, 18_000, false);
			CurseGameTest.skipTo(level, 6000, false);
			check(!answer(scene, hand, "fight").isEmpty() && now(level).scene().stage() == PlotCase.Stage.HAND, "A made-up reply skips the trail");
			String confession = answer(scene, hand, "surely");
			check(confession.startsWith("Lower your voice"), confession);
			check(now(level).scene().stage() == PlotCase.Stage.LIEUTENANT && now(level).scene().site() != site && now(level).scene().known().size() == 1, "The trail goes nowhere");
			check(answer(scene, hand, "guards").contains("Then I will tell them"), "No guards");
			settle(scene);
			check(Money.of(player) / 10 == Prices.HENCHMAN, "No reward");
			check(scene.living().since().stream().anyMatch(e -> e.isType("hf convicted") && e.fields().getInt("convicted_hfid") == hand), "Nobody hears of it");

			// Years go by, and everyone the trail leads to is still there.
			int lieutenant = now(level).scene().culprit(), home = now(level).scene().site();
			scene.living().passNow(4);
			check(figure(scene, lieutenant).isAlive() && figure(scene, villain[0]).isAlive() && scene.living().plots().stream().anyMatch(p -> p.villain() == villain[0]), "History ends the hunt");
			check(StoryModule.trailOf(player).filter(p -> p.site().id() == home).isPresent() || home == scene.town().site().id(), "The compass does not know the way");
			askAround(scene);
			check(answer(scene, lieutenant, "surely").contains("The one who gives the orders lives in"), "They do not talk");
			check(answer(scene, lieutenant, "spare").contains("I will not forget this") && Society.friendship(player, lieutenant) > 0, "No thanks");
			settle(scene);
			check(now(level).scene().stage() == PlotCase.Stage.VILLAIN && now(level).scene().culprit() == villain[0], "Not the villain");
			check(!AdventurerViews.of(player, scene.living().story()).inquiry().motive().isEmpty(), "Nobody knows why");
			askAround(scene);
			var last = scene.living().intrigues().answer(player, figure(scene, villain[0]), "plot:surely").orElseThrow();
			check(last.replies().size() == 2, "No bribe is offered: " + last);

			// Other tests may have left them somewhere, in a town whose land is loaded.
			level.getEntities(EntityTypeTest.forClass(Mob.class), m -> Inhabitants.figureId(m) == villain[0]).forEach(Mob::discard);
			scene.living().embodied(villain[0], now(level).scene().site());
			Inhabitants.embody(level, scene.living().story(), scene.living().story().place(now(level).scene().site()).orElseThrow(), figure(scene, villain[0]),
				new BlockPos(scene.town().centerX() + 3, 261, scene.town().centerZ() + 3));
		}).thenIdle(3).thenExecute(() -> {
			check(scene.body(villain[0]) instanceof Villager, "The villain has no body");
			check(answer(scene, villain[0], "fight").isEmpty(), "They talk on");
			check(scene.body(villain[0]) instanceof Vindicator && now(level).loose(), "They do not fight");
			check(level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.entityTags().contains(Plots.KILLER_TAG)).size() == 2, "They are alone");
			int standing = Standing.of(player, scene.living().story().world().site(now(level).scene().site()).ownerId());
			int site = now(level).scene().site();
			scene.body(villain[0]).hurtServer(level, level.damageSources().playerAttack(player), 10_000);
			settle(scene);
			check(PlotData.of(level).now().isEmpty() && scene.living().plots().stream().noneMatch(p -> p.villain() == villain[0]), "The plot goes on");
			check(!figure(scene, villain[0]).isAlive(), "The villain lives");
			check(Money.of(player) / 10 == Prices.HENCHMAN + Prices.VILLAIN, "No reward: " + Money.of(player) / 10);
			check(Standing.of(player, scene.living().story().world().site(site).ownerId()) > standing, "Nobody is thankful");
			check(scene.living().since().stream().anyMatch(e -> e.isType(Events.EXPOSED) && e.fields().getInt("hfid") == villain[0] && e.fields().has(Events.PLAYER)), "History does not tell it");
			check(scene.living().since().stream().filter(e -> e.isType("hf died") && e.fields().getInt("hfid") == villain[0]).count() == 1, "They died twice");
			check(level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.entityTags().contains(Plots.KILLER_TAG)).isEmpty(), "The cutthroats stay");
			close(scene);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:plots_ends", maxTicks = 1200)
	public void aTrailCanEndInOtherWays(GameTestHelper helper) {
		MoodGameTest.Scene scene = prepare(helper);
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			Plots plots = scene.living().intrigues();
			check(plots.strikeNear(player), "Nobody can strike");
			settle(scene);
			int site = History.id(crimeOf(scene), History.SITE), hand = crimeOf(scene).fields().getInt(Crime.HAND);
			answer(scene, hand, "ask");
			int villain = now(level).villain();
			// Whoever did it dies before they can talk, but not without a trace.
			StoryData.of(level).add(new Deed(Deed.Kind.DIED, hand, site, scene.living().story().year(), ""));
			Mob dead = scene.people().getFirst();
			List<String> tags = dead.entityTags().stream().filter(t -> t.startsWith("dfworlds.figure.")).toList();
			tags.forEach(dead::removeTag);
			dead.addTag("dfworlds.figure." + hand);
			plots.died(dead, null);
			dead.discard();
			check(now(level).scene().stage() == PlotCase.Stage.LIEUTENANT && now(level).judged() == -1, "The trail is lost");
			int known = now(level).scene().known().size();
			// Whoever finds no place to stand stays away.
			check(java.util.stream.IntStream.range(0, 5).anyMatch(i -> plots.sendKillers(player)), "No killers come");
			List<? extends Mob> killers = level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.entityTags().contains(Plots.KILLER_TAG));
			check(killers.size() == 1 || killers.size() == 2, killers.size() + " killers");
			killers.getFirst().hurtServer(level, level.damageSources().playerAttack(player), 10_000);
			check(now(level).scene().known().size() == known + 1, "The killer knew nothing");
			killers.forEach(Mob::discard);

			askAll(player);
			answer(scene, now(level).scene().culprit(), "surely");
			askAll(player);
			check(now(level).scene().stage() == PlotCase.Stage.VILLAIN, "Not the villain");
			check(answer(scene, villain, "bribe").contains("A sensible choice") && Money.of(player) / 10 == Prices.BRIBE, "No bribe");
			check(PlotData.of(level).now().isEmpty() && PlotData.of(level).hasPaid(villain) && scene.living().plots().stream().anyMatch(p -> p.villain() == villain), "The plot is over");

			// Six quiet seasons, and nobody remembers anything.
			scene.living().passNow(1);
			PlotCase.Scene cold = new PlotCase.Scene(PlotCase.Stage.HAND, site, villain, List.of(villain), List.of(), List.of(), List.of());
			PlotData.of(level).set(PlotCase.open(villain, "the fire", cold, scene.living().seasons() - 7));
			plots.tick(20);
			check(PlotData.of(level).now().isEmpty(), "The trail never goes cold");
			level.getGameRules().set(HistoryRules.VILLAINS, false, level.getServer());
			check(!plots.strikeNear(player) && !plots.isTheTalkOf(site), "The setting does nothing");
			close(scene);
		}).thenSucceed();
	}
}
