package io.github.gwmandrona.dfworlds.sound;

import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Checks that the server knows what there is to hear in the places of the sample world. */
public class SoundGameTest {
	private static ServerLevel export(GameTestHelper helper) {
		return helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
	}

	private static void go(ServerPlayer player, ServerLevel level, BlockPos to) {
		level.getChunkAt(to);
		player.teleportTo(level, to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.of(), 0, 0, true);
	}

	@GameTest
	public void everyPlaceHasItsSounds(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		helper.assertTrue(SoundModule.around(player).equals(Surroundings.NOTHING), "An ordinary world makes sounds");
		ServerLevel level = export(helper);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		StoryLevel.PlacedPlot tavern = story.places().stream().filter(p -> !p.plan().underground()).flatMap(p -> story.plotsOf(p.site().id()).stream())
			.filter(p -> p.plot().use() == TownPlan.Use.TAVERN && !SoundModule.bandOf(level, story, p.place().site()).race().equals("GOBLIN")).findFirst().orElseThrow();
		go(player, level, tavern.at(0, 1, 0));
		Surroundings inTown = SoundModule.around(player);
		helper.assertTrue(inTown.kind() == Surroundings.Kind.TOWN, "Not in town: " + inTown);
		long hour = Math.floorMod(level.getDefaultClockTime(), 24_000L);
		boolean open = hour >= 11_000 && hour < 16_000, talks = inTown.spots().stream().anyMatch(s -> s.what() == Ambience.TAVERN);
		helper.assertTrue(open == talks || StoryModule.isAttacked(level, tavern.place().site().id()), "At " + hour + ": " + inTown);
		go(player, level, new BlockPos(tavern.x(), story.ground().at(tavern.x(), tavern.z()) - 40, tavern.z()));
		helper.assertTrue(SoundModule.around(player).kind() == Surroundings.Kind.CAVERNS, "Not below: " + SoundModule.around(player));
		StoryLevel.PlacedSite halls = story.places().stream().filter(p -> p.plan().underground() && p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		go(player, level, new BlockPos(halls.centerX(), halls.hallY() + 1, halls.centerZ()));
		helper.assertTrue(SoundModule.around(player).kind() == Surroundings.Kind.HALLS, "Not in the halls: " + SoundModule.around(player));
		level.getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
