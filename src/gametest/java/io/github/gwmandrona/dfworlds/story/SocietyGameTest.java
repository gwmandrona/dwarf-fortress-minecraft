package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Fellowship;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Mood;
import io.github.gwmandrona.dfworlds.society.Need;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.society.Tastes;
import io.github.gwmandrona.dfworlds.society.Tie;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Makes friends and enemies among the people of the sample world, on a real server. */
public class SocietyGameTest {
	private record Guest(ServerPlayer player, StoryLevel story, HistoricalFigure host) {
		ServerLevel level() { return player.level(); }
		void say(String reply) { new Conversation(level(), story, player).reply(host, reply); }
		void greet() { new Conversation(level(), story, player).talk(host); }
		Regard regard() { return Society.regardOf(player, host.id()); }
	}

	/** Puts a player into the exported world, high above any town. */
	private static Guest visit(GameTestHelper helper, Predicate<HistoricalFigure> host) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		ServerLevel export = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		StoryLevel story = StoryModule.storyOf(export).orElseThrow();
		HistoricalFigure person = story.world().figures().stream().filter(f -> f.isAlive() && !f.deity() && !f.force() && !Beasts.isBeast(f) && f.race().equals("HUMAN"))
			.filter(f -> story.history().homeOf(f).isPresent() && !Outlaws.isBandit(story.history(), f) && !story.residents().isLeader(f))
			.filter(f -> story.questMaker().open(StoryData.of(export).deeds()).stream().noneMatch(q -> q.giverId() == f.id())).filter(host).findFirst().orElseThrow();
		player.teleportTo(export, 0.5, 300, 0.5, Set.of(), 0, 0, true);
		player.setNoGravity(true);
		return new Guest(player, story, person);
	}

	private static void leave(GameTestHelper helper, Guest guest) {
		guest.level().getServer().getPlayerList().remove(guest.player());
		helper.succeed();
	}

	private static AdventurerView.Person page(Guest guest) {
		return AdventurerViews.of(guest.player(), StoryModule.storyOf(guest.level()).orElseThrow()).people().stream()
			.filter(p -> p.figureId() == guest.host().id()).findFirst().orElse(null);
	}

	@GameTest
	public void talkAndGiftsMakeFriends(GameTestHelper helper) {
		Guest guest = visit(helper, f -> f.id() % 5 == 0);
		int id = guest.host().id();
		helper.assertTrue(page(guest) == null, "The journal lists a stranger");
		guest.greet();
		guest.greet();
		helper.assertValueEqual(2, guest.regard().score(), "friendship after talking twice in one day");
		helper.assertTrue(page(guest).ties().isEmpty() && page(guest).likes().isEmpty(), "The journal knows what nobody told");
		guest.say("about");
		guest.say("ties");
		guest.say("taste");
		helper.assertFalse(page(guest).likes().isEmpty(), "The journal does not say what they like");

		ItemStack favorite = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(Tastes.of(guest.host()).item())), 3);
		guest.player().setItemInHand(InteractionHand.MAIN_HAND, favorite);
		guest.say("gift");
		guest.say("gift");
		helper.assertValueEqual(2, guest.player().getMainHandItem().getCount(), "gifts left after two on one day");
		helper.assertValueEqual(2 + Tastes.FAVORITE, guest.regard().score(), "friendship after a gift");
		helper.assertValueEqual(List.of("You gave me a gift."), page(guest).memories(), "memories");
		helper.assertTrue(Society.thoughtsOf(guest.level(), id).stream().anyMatch(t -> t.key().equals("gift")), "The gift left them cold");
		guest.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
		guest.say("gift");
		helper.assertValueEqual(1, guest.player().getMainHandItem().getCount(), "dirt left");
		leave(helper, guest);
	}

	@GameTest
	public void friendsComeAlongAndTheStruckDoNot(GameTestHelper helper) {
		Guest guest = visit(helper, f -> f.id() % 5 == 1 && guestIsGrown(f));
		Villager body = (Villager) NamedCreatures.spawn(guest.level(), new BlockPos(3, 300, 0), guest.host());
		body.setNoGravity(true);
		helper.assertValueEqual(Fellowship.Answer.STRANGER, Companions.ask(guest.player(), body, guest.host(), false), "answer to a stranger");
		Society.befriend(guest.player(), guest.host().id(), 50, "");
		helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(guest.player(), body, guest.host(), false), "answer to a friend");
		Companions.part(body);
		int liked = guest.regard().score();
		body.hurtServer(guest.level(), guest.player().damageSources().playerAttack(guest.player()), 1);
		helper.assertTrue(guest.regard().score() < liked && guest.regard().memories().contains("You struck me."), "They forgave the blow");
		Society.befriend(guest.player(), guest.host().id(), -100, "");
		guest.say("ties");
		helper.assertFalse(guest.regard().toldTies(), "They still talk about themselves");
		body.discard();
		leave(helper, guest);
	}

	private static boolean guestIsGrown(HistoricalFigure figure) { return figure.birthYear() < 100; }

	@GameTest
	public void aDeathIsMourned(GameTestHelper helper) {
		Guest guest = visit(helper, f -> f.id() % 5 == 2 && f.figureLinks().stream().anyMatch(l -> l.type().equals("spouse")));
		ServerLevel level = guest.level();
		Tie spouse = Society.tiesOf(level, guest.host().id()).stream().filter(t -> t.kind() == Tie.Kind.SPOUSE).findFirst().orElseThrow();
		Mob body = NamedCreatures.spawn(level, new BlockPos(6, 300, 0), guest.host());
		// Whoever was miserable before, because other tests let time pass, could not feel worse.
		for (Need need : Need.values()) Society.satisfy(level, spouse.other(), need);
		Mood before = Society.moodOf(level, spouse.other());
		body.hurtServer(level, guest.player().damageSources().playerAttack(guest.player()), 100_000);
		helper.assertTrue(Society.moodOf(level, spouse.other()).compareTo(before) < 0, "Nobody mourns");
		helper.assertValueEqual(Regard.Rank.HATED, Society.regardOf(guest.player(), spouse.other()).rank(), "what the family thinks");
		// The other tests need them alive.
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		leave(helper, guest);
	}

	@GameTest
	public void aFriendOfBothEndsAQuarrel(GameTestHelper helper) {
		Guest guest = visit(helper, f -> f.id() % 5 == 4 && f.relationships().isEmpty());
		ServerLevel level = guest.level();
		int id = guest.host().id(), home = guest.story().history().homeOf(guest.host()).orElseThrow().id();
		int rival = guest.story().residents().of(home).stream().filter(f -> f.id() != id && Society.tiesOf(level, id).stream().noneMatch(t -> t.other() == f.id()))
			.findFirst().orElseThrow().id();
		Society.changeBond(level, id, rival, -60 - Society.bond(level, id, rival));
		guest.say("ties");
		// They may have invented rivals too, but only the first of them is offered.
		Society.tiesOf(level, id).stream().filter(t -> t.kind() == Tie.Kind.GRUDGE && t.other() != rival).forEach(t -> Society.changeBond(level, id, t.other(), 100));
		Society.befriend(guest.player(), id, 20, "");
		guest.say("peace");
		helper.assertTrue(Society.bond(level, id, rival) < 0, "A stranger to one of them ended the quarrel");
		Society.befriend(guest.player(), rival, 20, "");
		int before = guest.regard().score();
		guest.say("peace");
		helper.assertTrue(Society.bond(level, id, rival) > 0, "They still quarrel");
		helper.assertTrue(guest.regard().score() > before, "They are not grateful");
		leave(helper, guest);
	}

	@GameTest
	public void bondsCanChange(GameTestHelper helper) {
		Guest guest = visit(helper, f -> f.id() % 5 == 3 && f.relationships().stream().anyMatch(r -> r.type().contains("grudge")));
		ServerLevel level = guest.level();
		int id = guest.host().id();
		int rival = Society.tiesOf(level, id).stream().filter(t -> t.kind() == Tie.Kind.GRUDGE).findFirst().orElseThrow().other();
		helper.assertTrue(Society.bond(level, id, rival) < 0 && Society.bond(level, id, rival) == Society.bond(level, rival, id), "The grudge has two sides");
		Society.changeBond(level, id, rival, 100);
		helper.assertTrue(Society.tiesOf(level, rival).stream().anyMatch(t -> t.other() == id && t.kind() == Tie.Kind.FRIEND), "The grudge was not mended");
		Society.changeBond(level, id, rival, -100);
		Society.satisfy(level, id, Need.COMPANY);
		helper.assertValueEqual(0, Society.needOf(level, id, Need.COMPANY), "need for company");
		leave(helper, guest);
	}
}
