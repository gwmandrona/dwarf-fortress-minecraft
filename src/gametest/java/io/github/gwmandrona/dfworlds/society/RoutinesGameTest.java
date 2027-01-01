package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;

/** Sends people on errands in a copy of a town, on a real server. Apart from other tests, which look for the same people. */
public class RoutinesGameTest {
	/** High above the other copies of the towns. */
	private static final int HEIGHT = 230;

	@GameTest(environment = "dfworlds-test:town_life", maxTicks = 4000)
	public void theThirstyGoToTheTavern(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> HEIGHT, (x, z) -> HEIGHT, (x, z) -> OptionalInt.empty());
		StoryLevel.PlacedPlot tavern = story.places().stream().filter(p -> !p.plan().underground()).flatMap(p -> story.plotsOf(p.site().id()).stream())
			.filter(p -> p.plot().use() == TownPlan.Use.TAVERN).findFirst().orElseThrow();
		StoryLevel.PlacedSite town = tavern.place();
		LivingGameTest.raise(level, story, town);
		// Behind the back wall, so that they have to find the door.
		int hx = tavern.plot().width() / 2, hz = tavern.plot().depth() / 2;
		BlockPos street = tavern.at(0, 1, -hz - 2);
		for (BlockPos pos : BlockPos.betweenClosed(tavern.at(-hx - 4, 0, -hz - 4), tavern.at(hx + 4, 0, hz + 4))) {
			if (level.getBlockState(pos).isAir()) level.setBlock(pos.immutable(), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		}
		List<HistoricalFigure> residents = story.residents().of(town.site().id()).stream().filter(f -> !Needs.isChild(f, story.year())).toList();
		HistoricalFigure person = residents.getFirst();
		Villager villager = (Villager) NamedCreatures.spawn(level, street, person);
		int id = person.id();
		SocietyData.of(level).watch(id, level.getGameTime(), (int) Need.DRINK.ticksTo(Need.UNMET));
		int thirst = Society.needOf(level, id, Need.DRINK);
		helper.assertTrue(thirst > 90, "Not thirsty: " + thirst);
		Map<Integer, Villager> people = Map.of(id, villager);
		helper.runAfterDelay(20, () -> helper.assertTrue(Routines.go(level, story.plotsOf(town.site().id()), people, id, Need.DRINK), "No way to the tavern"));
		boolean[] inside = new boolean[1];
		helper.onEachTick(() -> {
			if (level.getGameTime() % 20 != 0 || helper.getTick() < 25) return;
			Routines.goOn(level, people);
			// Who falls asleep on the way forgets where they were going.
			if (!inside[0] && !Routines.isOut(villager)) Routines.go(level, story.plotsOf(town.site().id()), people, id, Need.DRINK);
			inside[0] |= Math.abs(villager.getX() - tavern.x()) < tavern.plot().width() / 2.0 && Math.abs(villager.getZ() - tavern.z()) < tavern.plot().depth() / 2.0;
		});
		helper.succeedWhen(() -> {
			helper.assertTrue(helper.getTick() > 40 && !Routines.isOut(villager), "Still out");
			helper.assertTrue(inside[0], "Never got inside, but to " + villager.blockPosition() + " and not " + tavern.at(0, 1, 0));
			helper.assertTrue(Society.needOf(level, id, Need.DRINK) < 20, "Still thirsty, at " + villager.blockPosition() + " in the tavern at " + tavern.at(0, 1, 0) + " with the door " + tavern.at(0, 1, hz));
			villager.discard();
		});
	}

	@GameTest(environment = "dfworlds-test:town_meetings")
	public void meetingsChangeWhatPeopleThink(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		// These people may have met in another test today, and only the first meeting of a day counts.
		forget(level);
		StoryLevel story = LivingGameTest.copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryLevel.PlacedSite town = story.places().stream().filter(p -> story.residents().of(p.site().id()).size() >= 6).findFirst().orElseThrow();
		List<HistoricalFigure> residents = story.residents().of(town.site().id());
		int a = residents.get(0).id(), b = residents.get(1).id(), c = residents.get(2).id();
		Villager[] bodies = new Villager[3];
		for (int i = 0; i < 3; i++) {
			bodies[i] = (Villager) NamedCreatures.spawn(level, new BlockPos(40 + i, 300, 40), residents.get(i));
			bodies[i].setNoAi(true);
		}
		Society.changeBond(level, a, b, 10 - Society.bond(level, a, b));
		Society.changeBond(level, a, c, -50 - Society.bond(level, a, c));
		Routines.talk(level, a, bodies[0], b, bodies[1]);
		helper.assertValueEqual(13, Society.bond(level, a, b), "bond after a chat");
		Routines.talk(level, a, bodies[0], b, bodies[1]);
		helper.assertValueEqual(13, Society.bond(level, a, b), "bond after two chats on one day");
		helper.assertValueEqual(0, Society.needOf(level, a, Need.COMPANY), "need for company after a chat");
		Routines.talk(level, a, bodies[0], c, bodies[2]);
		helper.assertValueEqual(-52, Society.bond(level, a, c), "bond after a quarrel");
		helper.assertTrue(Society.thoughtsOf(level, c).stream().anyMatch(t -> t.key().equals("quarrel:" + a)), "The quarrel is forgotten");
		for (Villager body : bodies) body.discard();
		helper.succeed();
	}

	/** Clears what earlier tests did to people: their moods, and whom they met. */
	public static void forget(ServerLevel level) { level.getDataStorage().set(SocietyData.TYPE, new SocietyData()); }
}
