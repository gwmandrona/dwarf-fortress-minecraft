package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.*;
import io.github.gwmandrona.dfworlds.living.Calling;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Faiths;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Listens to a prophet, founds a faith and finds a cult in the sample world. Each test has its own environment, because they move history on. */
public class CreedGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static MoodGameTest.Scene scene(GameTestHelper helper, String type) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, type);
		rules(scene.level(), true);
		return scene;
	}

	private static void rules(ServerLevel level, boolean on) {
		level.getGameRules().set(HistoryRules.FAITHS, on, level.getServer());
		level.getGameRules().set(WorldSettings.CULTS, on, level.getServer());
	}

	private static void leave(MoodGameTest.Scene scene) {
		rules(scene.level(), false);
		scene.people().forEach(Mob::discard);
		scene.level().getServer().getPlayerList().remove(scene.player());
		LivingGameTest.startOverWithoutDeeds(scene.level());
	}

	private static Answer say(MoodGameTest.Scene scene, HistoricalFigure speaker, String id) {
		Answer answer = scene.living().creeds().answer(scene.player(), speaker, scene.town().site().id(), Creeds.REPLY + id);
		check(answer != null, speaker.name() + " has no answer to " + id);
		return answer;
	}

	private static boolean offers(Answer answer, String id) { return answer.replies() != null && answer.replies().stream().anyMatch(r -> r.id().startsWith(Creeds.REPLY + id)); }

	private static List<Display> shown(MoodGameTest.Scene scene) {
		return scene.level().getEntitiesOfClass(Display.class, new AABB(scene.player().blockPosition()).inflate(120), d -> d.isAlive() && d.entityTags().contains("dfworlds.faith"));
	}

	private static String words(RealmView view) { return String.join("\n", Stream.concat(view.rows().stream(), view.towns().stream()).map(RealmView.Row::text).toList()); }

	@GameTest
	public void thePageSurvivesSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		RealmPayloads.ShowFaith show = new RealmPayloads.ShowFaith(new RealmView(List.of(RealmView.Row.of(RealmView.Look.HEADING, "Your faith"),
			new RealmView.Row(RealmView.Look.PLAIN, "", List.of(new RealmView.Button("Turn away", "leave", "", true, true)))), List.of()),
			new Borders(2, 2, List.of(new Borders.Realm("The order of ash", 0x112233)), List.of(-1, 3, 0, 1)));
		RealmPayloads.ShowFaith.CODEC.encode(buffer, show);
		check(show.equals(RealmPayloads.ShowFaith.CODEC.decode(buffer)) && buffer.readableBytes() == 0, "It arrives as something else");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:creeds", maxTicks = 4000)
	public void aProphetPreachesAndAPlayerWinsTheTown(GameTestHelper helper) {
		MoodGameTest.Scene scene = scene(helper, "town");
		ServerPlayer player = scene.player();
		ServerLevel level = scene.level();
		int town = scene.town().site().id();
		CurseGameTest.skipTo(level, 2_500, false);
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			check(scene.living().stirFaith(town, false).stream().anyMatch(e -> e.isType(Events.PROPHET)), "Nobody hears a god");
			Faiths.Prophet prophet = scene.living().creeds().faiths().prophetIn(town).orElseThrow(() -> new IllegalStateException("The prophet is elsewhere"));
			check(StoryModule.isPreachedAt(level, town), "Nobody preaches");
			scene.living().creeds().rites().callSermon(town);
			check(scene.living().creeds().sermon(prophet).size() > 4, "Few words");
		}).thenWaitUntil(() -> {
			// Those who were in the middle of something come later.
			helper.assertTrue(!shown(scene).isEmpty(), "No banner on the square");
			long listeners = scene.people().stream().filter(m -> m instanceof Villager && Routines.isStill(m) && m.distanceToSqr(scene.town().centerX() + 0.5, m.getY(), scene.town().centerZ() + 0.5) < 100).count();
			helper.assertTrue(listeners >= 4, "Only " + listeners + " on the square");
		}).thenIdle(20).thenExecute(() -> {
			Creeds creeds = scene.living().creeds();
			Faiths.Prophet prophet = creeds.faiths().prophetIn(town).orElseThrow();
			HistoricalFigure speaker = scene.living().story().world().figure(prophet.figure());
			check(words(creeds.view(player)).toLowerCase().contains(speaker.name().toLowerCase()), "The page does not know the prophet: " + words(creeds.view(player)));
			check(!creeds.cares(player).isEmpty(), "The screen does not tell");
			check(creeds.question(player, speaker, new TalkView.Reply("faith", "")).id().equals(Creeds.REPLY + "ask"), "Nobody can ask them");
			check(offers(say(scene, speaker, "ask"), "take:") && offers(say(scene, speaker, "ask"), "dispute"), "Nothing to say to them");
			int before = creeds.faiths().known(town).of(prophet.creed());
			say(scene, speaker, "dispute");
			check(creeds.faiths().known(town).of(prophet.creed()) <= before, "Disputing helps them");
			say(scene, speaker, "take:" + prophet.creed());
			check(creeds.faiths().of(Legends.nameOf(player)).filter(c -> c.id() == prophet.creed()).isPresent(), "They did not take it");
			check(player.getInventory().hasAnyMatching(s -> s.getHoverName().getString().startsWith("Banner of")), "No banner");
			// Talks to everyone in town. Friends are more likely to listen, and one of them has to.
			int left = creeds.faiths().known(town).of(prophet.creed());
			for (HistoricalFigure someone : scene.living().story().residents().of(town).stream().limit(24).toList()) {
				if (scene.living().story().history().gods().faithOf(someone) != prophet.creed() && offers(creeds.faith(player, someone, town), "word")) {
					Society.befriend(player, someone.id(), 90, "A friend.");
					say(scene, someone, "word");
				}
			}
			check(creeds.faiths().known(town).of(prophet.creed()) > left, "Nobody listened to the player");
			check(!creeds.describe(town).isEmpty(), "The journal knows nothing");

			// A god lets them found their own.
			int god = scene.living().story().history().gods().patron(scene.living().story().world().site(town)).orElseThrow().id();
			creeds.act(player, "found:" + god + ":BREAD");
			check(creeds.faiths().creeds().values().stream().noneMatch(c -> !c.hero().isEmpty()), "Anyone can found a faith");
			Faith.please(player, god, 70);
			check(creeds.view(player).rows().stream().flatMap(r -> r.buttons().stream()).anyMatch(b -> b.enabled() && b.action().equals("found:" + god + ":BREAD")), "No button: " + words(creeds.view(player)));
			creeds.act(player, "found:" + god + ":BREAD");
			Creed own = creeds.faiths().of(Legends.nameOf(player)).orElseThrow();
			check(own.hero().equals(Legends.nameOf(player)) && own.tenet() == Tenet.BREAD, "Not theirs: " + own);
			for (int i = 0; i < 8; i++) scene.living().preach(Legends.nameOf(player), Calling.preach(own.id(), town, 10));
			check(creeds.faiths().known(town).temple() == own.id(), "The temple did not turn: " + creeds.faiths().known(town));
			check(words(creeds.view(player)).contains("It has the temple in"), words(creeds.view(player)));
			check(!creeds.map(player).realms().isEmpty(), "The map shows nothing");
			var source = level.getServer().createCommandSourceStack().withEntity(player).withPosition(player.position()).withLevel(level);
			level.getServer().getCommands().performPrefixedCommand(source, "df faith war");
			check(!creeds.faiths().wars().isEmpty(), "No holy war");
			check(words(creeds.view(player)).contains(" against "), "The page does not tell of the war");
		}).thenWaitUntil(() -> {
			BlockPos altar = Temples.altarsOf(scene.living().story(), scene.town()).getFirst();
			helper.assertTrue(shown(scene).stream().anyMatch(d -> d.blockPosition().closerThan(altar, 2.5)), "No banner in the temple");
		}).thenExecute(() -> {
			Creeds creeds = scene.living().creeds();
			creeds.act(player, "leave");
			check(creeds.faiths().of(Legends.nameOf(player)).isEmpty(), "They cannot leave");
			leave(scene);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:cults", maxTicks = 4000)
	public void aCultMeetsAtNightAndIsFoundOut(GameTestHelper helper) {
		MoodGameTest.Scene scene = scene(helper, "hamlet");
		ServerPlayer player = scene.player();
		ServerLevel level = scene.level();
		int town = scene.town().site().id();
		CurseGameTest.skipTo(level, 15_000, false);
		helper.onEachTick(scene::keepQuiet);
		Faiths.Cult[] cult = new Faiths.Cult[1];
		BlockPos[] fire = new BlockPos[1];
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			check(!scene.living().stirFaith(town, true).isEmpty(), "Nobody is afraid");
			cult[0] = scene.living().creeds().faiths().cultIn(town).orElseThrow(() -> new IllegalStateException("The cult is elsewhere: " + scene.living().creeds().faiths().cults()));
			// Out of their sight.
			player.teleportTo(level, player.getX(), player.getY() + 60, player.getZ(), Set.of(), 0, 90, false);
			player.setNoGravity(true);
		}).thenWaitUntil(() -> helper.assertTrue(!shown(scene).isEmpty() && members(scene).size() > 0, "No fire burns")).thenExecute(() -> {
			HistoricalFigure leader = scene.living().story().world().figure(cult[0].leader());
			check(!Stream.of("fire", "tell").anyMatch(id -> scene.living().creeds().answer(player, leader, town, Creeds.REPLY + id) != null), "Strangers know");
			Mob member = members(scene).getFirst();
			player.teleportTo(level, member.getX() + 8, member.getY(), member.getZ(), Set.of(), 90, 0, false);
			player.setNoGravity(false);
		}).thenWaitUntil(() -> helper.assertTrue(scene.living().creeds().question(player, scene.living().story().world().figure(cult[0].leader()), new TalkView.Reply("faith", "")).id().endsWith("fire"), "They saw nothing"))
			.thenExecute(() -> {
				check(!members(scene).isEmpty(), "They fled from someone far away");
				Display.BlockDisplay flame = (Display.BlockDisplay) shown(scene).stream().filter(d -> d instanceof Display.BlockDisplay).findFirst().orElseThrow();
				check(flame.getBlockState().is(Blocks.SOUL_CAMPFIRE) && level.getBlockState(flame.blockPosition()).is(Blocks.LIGHT), "It gives no light: " + flame.getBlockState());
				fire[0] = flame.blockPosition();
				Mob member = members(scene).getFirst();
				player.teleportTo(level, member.getX() + 1, member.getY(), member.getZ(), Set.of(), 90, 0, false);
			}).thenWaitUntil(() -> helper.assertTrue(members(scene).isEmpty() && shown(scene).isEmpty(), "They do not mind")).thenExecute(() -> {
				check(level.getBlockState(fire[0]).isAir(), "The light stays");
				Creeds creeds = scene.living().creeds();
				HistoricalFigure leader = scene.living().story().world().figure(cult[0].leader());
				check(offers(say(scene, leader, "fire"), "hush"), "They do not pay");
				say(scene, leader, "hush");
				check(player.getInventory().countItem(Items.EMERALD) > 0 && !offers(say(scene, leader, "fire"), "hush"), "They pay every time");
				HistoricalFigure other = scene.living().story().residents().of(town).stream().filter(f -> !creeds.isMember(f, cult[0])).findFirst().orElseThrow();
				int civ = Standing.peopleOf(level, scene.town().site().ownerId()), before = Standing.of(player, civ);
				check(offers(say(scene, other, "tell"), "told"), "Nobody wants to know");
				say(scene, other, "told");
				check(creeds.faiths().cultIn(town).isEmpty() && Standing.of(player, civ) > before, "Nothing came of it");
				check(!scene.living().story().world().figure(cult[0].leader()).isAlive(), "Their leader got away");
				leave(scene);
			}).thenSucceed();
	}

	private static List<Mob> members(MoodGameTest.Scene scene) { return scene.people().stream().filter(m -> m.entityTags().contains("dfworlds.rite")).toList(); }
}
