package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.living.Estate;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Favor;
import io.github.gwmandrona.dfworlds.living.Order;
import io.github.gwmandrona.dfworlds.living.Order.Kind;
import io.github.gwmandrona.dfworlds.living.Reign.Rate;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.ui.HudView;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Serves the humans of the sample world until they make the player their ruler. Each test has its own environment, because they move history on. */
public class ReignGameTest {
	private static final int HUMANS = 1, GOBLINS = 3;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static MoodGameTest.Scene scene(GameTestHelper helper) {
		LivingGameTest.export(helper).getDataStorage().set(ReignData.TYPE, new ReignData());
		return MoodGameTest.prepare(helper, "town");
	}

	private static void leave(MoodGameTest.Scene scene) {
		scene.people().forEach(Mob::discard);
		scene.level().getServer().getPlayerList().remove(scene.player());
		LivingGameTest.startOverWithoutDeeds(scene.level());
	}

	private static void respect(ServerPlayer player, int civ, int standing) { Standing.change(player, civ, standing - Standing.of(player, civ)); }

	private static int goblinRuler(StoryLevel story) { return story.world().entity(GOBLINS).assignments().getFirst().figureId(); }

	/** So many beasts, slain for this town. The demon who rules the goblins is not among them, because that throne is another story. */
	private static void slayBeasts(MoodGameTest.Scene scene, int town, int count) {
		StoryLevel story = scene.living().story();
		List<Integer> dead = StoryData.of(scene.level()).deeds().stream().map(Deed::subjectId).toList();
		story.world().figures().stream().filter(f -> f.isAlive() && Beasts.isBeast(f) && f.id() != goblinRuler(story) && !dead.contains(f.id())).limit(count).toList()
			.forEach(f -> StoryData.of(scene.level()).add(new Deed(Deed.Kind.SLEW, f.id(), town, story.year(), Legends.nameOf(scene.player()))));
		scene.living().catchUp();
	}

	private static Answer say(MoodGameTest.Scene scene, HistoricalFigure speaker, int site, String id) {
		Answer answer = scene.living().reigns().answer(scene.player(), speaker, site, Reigns.REPLY + id);
		check(answer != null, speaker.name() + " has no answer to " + id);
		return answer;
	}

	private static boolean offers(Answer answer, String id) { return answer.replies() != null && answer.replies().stream().anyMatch(r -> r.id().startsWith(Reigns.REPLY + id)); }

	private static Estate estate(MoodGameTest.Scene scene) { return scene.living().reigns().of(scene.player()).orElseThrow(() -> new IllegalStateException("They serve nobody")); }

	private static RealmView view(MoodGameTest.Scene scene) { return scene.living().reigns().view(scene.player()); }

	/** The button on the page that gives this order, or null. */
	private static RealmView.Button button(MoodGameTest.Scene scene, String action) {
		RealmView view = view(scene);
		return Stream.concat(view.rows().stream(), view.towns().stream()).flatMap(r -> r.buttons().stream()).filter(b -> b.action().equals(action)).findFirst().orElse(null);
	}

	private static void click(MoodGameTest.Scene scene, String action) {
		RealmView.Button button = button(scene, action);
		check(button != null && button.enabled(), "Nobody can click " + action + ": " + button);
		scene.living().reigns().act(scene.player(), action);
	}

	private static List<Integer> leaders(MoodGameTest.Scene scene, int town) {
		return scene.living().story().residents().of(town).stream().filter(f -> scene.living().reigns().reply(scene.player(), f).isPresent()).map(HistoricalFigure::id).toList();
	}

	@GameTest
	public void theRealmSurvivesSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		RealmPayloads.Show show = new RealmPayloads.Show(new RealmView(List.of(RealmView.Row.of(RealmView.Look.HEADING, "Queen Zasit"),
			new RealmView.Row(RealmView.Look.BAD, "", List.of(new RealmView.Button("Declare war", "war:3", "Think twice.", true, true)))), List.of()));
		RealmPayloads.Show.CODEC.encode(buffer, show);
		check(show.equals(RealmPayloads.Show.CODEC.decode(buffer)) && buffer.readableBytes() == 0, "It arrives as something else");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:reign", maxTicks = 1200)
	public void aServantBecomesTheRuler(GameTestHelper helper) {
		MoodGameTest.Scene scene = scene(helper);
		ServerPlayer player = scene.player();
		ServerLevel level = scene.level();
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			LivingWorld living = scene.living();
			Reigns reigns = living.reigns();
			int home = scene.town().site().id();
			HistoricalFigure ruler = living.story().world().figure(living.story().world().entity(HUMANS).assignments().getFirst().figureId());
			respect(player, HUMANS, 0);
			check(view(scene).towns().size() > 2 && button(scene, "empty") == null, "The page does not tell how to begin: " + view(scene));
			check(!offers(say(scene, ruler, home, "ask"), "swear"), "They take anyone");
			say(scene, ruler, home, "swear");
			check(reigns.of(player).isEmpty(), "They took somebody they do not trust");
			respect(player, HUMANS, 45);
			check(offers(say(scene, ruler, home, "ask"), "swear"), "They refuse");
			// Through the whole conversation, as players do it.
			new Conversation(level, living.story(), player, scene.body(ruler.id())).reply(ruler, Reigns.REPLY + "swear");
			check(estate(scene).reign().civ() == HUMANS && reigns.serves(player, HUMANS) && !reigns.serves(player, GOBLINS), "They serve nobody");
			check(StoryData.of(level).journal(player.getUUID()).knownEvents().size() > 0, "The journal knows nothing of it");

			check(!offers(say(scene, ruler, home, "land"), "grant"), "Land for a nobody");
			say(scene, ruler, home, "take:" + estate(scene).free().getFirst() + ":feminine");
			check(estate(scene).reign().fiefs().isEmpty(), "A client can take what it likes");
			slayBeasts(scene, home, 2);
			check(offers(say(scene, ruler, home, "land"), "grant"), "No land for a hero: " + say(scene, ruler, home, "land"));
			int land = estate(scene).free().getFirst();
			Answer form = say(scene, ruler, home, "grant:" + land);
			check(form.replies().stream().anyMatch(r -> r.text().contains("baroness")) && form.replies().stream().anyMatch(r -> r.text().contains("baron.")), "They ask: " + form);
			check(say(scene, ruler, home, "take:" + land + ":feminine").words().contains("Baroness"), "No title");
			check(estate(scene).reign().fiefs().containsKey(land), "No land");
			check(view(scene).rows().getFirst().text().equals("Baroness " + Legends.nameOf(player)), "The page says " + view(scene).rows().getFirst());

			// Taxes.
			check(button(scene, "feast:" + land) != null && !button(scene, "feast:" + land).enabled(), "A feast for nothing");
			click(scene, "tax:" + land + ":LOW");
			click(scene, "tax:" + land + ":USUAL");
			click(scene, "tax:" + land + ":HIGH");
			check(estate(scene).reign().fiefs().get(land).rate() == Rate.HIGH, "The taxes stayed");
			int due = estate(scene).landTax();
			check(due > 0, "A town pays nothing");
			living.passNow(1);
			if (estate(scene).reign().fiefs().containsKey(land)) check(reigns.coffers(player) > 0, "Nobody brought the taxes");
			int coffers = reigns.coffers(player);
			player.addItem(new ItemStack(Items.EMERALD, 64));
			check(!button(scene, "fill").enabled(), "The coffers are here, in a town of somebody else");
			reigns.act(player, "fill");
			check(Purse.count(player, Items.EMERALD) == 64, "They went into coffers far away");

			// Another town's leader, who owes the player nothing yet.
			int other = estate(scene).free().stream().filter(s -> s != home).findFirst().orElseThrow();
			List<Integer> leader = leaders(scene, other);
			check(leader.size() == 1, "In " + other + ", these speak for the town: " + leader);
			HistoricalFigure speaker = living.story().world().figure(leader.getFirst());
			respect(player, HUMANS, 45);
			say(scene, speaker, other, "back");
			check(!estate(scene).reign().backers().contains(other), "They risk their neck for a stranger");
			respect(player, HUMANS, 90);
			check(offers(say(scene, speaker, other, "back"), "gift"), "They cannot be bought");
			say(scene, speaker, other, "gift");
			check(estate(scene).reign().backers().contains(other) && Purse.count(player, Items.EMERALD) == 64 - Favor.GIFT_COST, "They took the emeralds for nothing");
			check(leaders(scene, other).isEmpty(), "They can be asked twice");

			// The throne.
			while (estate(scene).backing() < estate(scene).needed()) {
				int next = estate(scene).free().stream().filter(s -> !estate(scene).reign().backers().contains(s)).findFirst().orElseThrow();
				check(!offers(say(scene, ruler, home, "down"), "crown"), "They step down too early");
				living.rule(Legends.nameOf(player), Order.of(Kind.BACK, next));
			}
			check(offers(say(scene, ruler, home, "down"), "crown"), "They do not step down");
			say(scene, ruler, home, "crown:feminine");
			check(estate(scene).reign().crowned() && reigns.reply(player, ruler).isEmpty(), "Somebody else rules");
			check(!reigns.holds(player, home).isEmpty() && reigns.holds(player, 11).isEmpty(), "They hold the wrong towns");
			respect(player, HUMANS, 50);

			// The capital is theirs, so the coffers are here now.
			for (int i = 0; i < 4; i++) {
				player.addItem(new ItemStack(Items.EMERALD, 16));
				click(scene, "fill");
			}
			check(reigns.coffers(player) == coffers + 64, "In the coffers: " + reigns.coffers(player));
			int loyalty = estate(scene).reign().realm().loyalty();
			click(scene, "feast:" + home);
			check(estate(scene).reign().realm().loyalty() > loyalty && reigns.coffers(player) == coffers + 64 - Kind.FEAST.cost(), "A sad feast");
			reigns.act(player, "feast:" + home);
			check(reigns.coffers(player) == coffers + 64 - Kind.FEAST.cost(), "They paid for a second feast that nobody held");

			// War and peace.
			if (!estate(scene).others().isEmpty()) {
				int enemy = estate(scene).others().getFirst(), regard = Standing.of(player, enemy);
				check(button(scene, "war:" + enemy).grave(), "One click starts a war");
				click(scene, "war:" + enemy);
				check(estate(scene).foes().stream().anyMatch(f -> f.civ() == enemy) && Standing.of(player, enemy) < regard, "Nobody minds");
				check(living.since().stream().anyMatch(e -> e.isType(Events.WAR) && Legends.nameOf(player).equals(e.fields().get(Events.PLAYER))), "Nobody will remember who started it");
			}
			estate(scene).foes().stream().flatMap(f -> f.targets().stream()).findFirst().ifPresent(target -> {
				int before = reigns.coffers(player);
				click(scene, "march:" + target);
				check(living.campaigns().stream().anyMatch(c -> c.targetId() == target) && reigns.coffers(player) == before - Kind.MARCH.cost(), "No army set out");
			});
			for (String order : List.of("grant:" + home, "back:" + home, "heir:-1", "crown:3:masculine", "nonsense")) reigns.act(player, order);
			check(estate(scene).reign().fiefs().size() <= 1 && estate(scene).reign().civ() == HUMANS, "A client can order anything");

			// Whoever asks too much hears of it before it is too late.
			for (Rate rate : List.of(Rate.HIGH, Rate.CRUSHING)) click(scene, "tax:-1:" + rate.name());
			int seasons = 0;
			while (reigns.of(player).isPresent() && reigns.cares(player).stream().noneMatch(c -> c.title().equals("Unrest")) && seasons++ < 40) living.passNow(1);
			check(reigns.of(player).isPresent() && reigns.cares(player).stream().filter(c -> c.title().equals("Unrest")).allMatch(c -> c.mood() == HudView.Mood.BAD), "No warning on the screen");
			reigns.print(player);
			var saved = ReignData.TYPE.codec().encodeStart(com.mojang.serialization.JsonOps.INSTANCE, ReignData.of(level)).getOrThrow();
			check(ReignData.TYPE.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, saved).getOrThrow().coffers(Legends.nameOf(player)) == reigns.coffers(player), "The coffers are not saved");
			click(scene, "abdicate:-1");
			check(reigns.of(player).isEmpty() && reigns.cares(player).isEmpty(), "They still rule");
			leave(scene);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:reign_goblins", maxTicks = 600)
	public void goblinsFollowTheirRulersSlayer(GameTestHelper helper) {
		MoodGameTest.Scene scene = scene(helper);
		ServerPlayer player = scene.player();
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			LivingWorld living = scene.living();
			StoryLevel story = living.story();
			int ruler = goblinRuler(story);
			respect(player, GOBLINS, -60);
			check(button(scene, "crown:" + GOBLINS + ":masculine") == null, "The throne is not empty");
			StoryData.of(scene.level()).add(new Deed(Deed.Kind.SLEW, ruler, 13, story.year(), Legends.nameOf(player)));
			living.catchUp();
			click(scene, "crown:" + GOBLINS + ":masculine");
			check(estate(scene).reign().crowned() && living.reigns().serves(player, GOBLINS), "They follow somebody else");
			check(Standing.of(player, GOBLINS) >= 50, "They still hate their ruler");
			check(button(scene, "crown:" + GOBLINS + ":masculine") == null, "The throne is still empty");
			leave(scene);
		}).thenSucceed();
	}
}
