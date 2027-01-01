package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

/** The guards of a town. Uses the same town as the tests for its daily life, so it runs apart from them. */
public class WatchGameTest {
	@GameTest(environment = "dfworlds-test:watch", maxTicks = 300)
	public void guardsGoFromPostToPost(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		StoryLevel story = LivingGameTest.copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryLevel.PlacedSite town = story.places().stream().filter(p -> !p.plan().underground() && p.plan().fate().kind() == SiteFate.Kind.STANDING && !Goods.peopleOf(story.history(), p.site()).equals("GOBLIN")
			&& story.plotsOf(p.site().id()).size() >= 8 && !story.residents().of(p.site().id()).isEmpty()).findFirst().orElseThrow();
		LivingGameTest.raise(level, story, town);
		// Nobody can be found in chunks that were only just loaded.
		helper.runAfterDelay(40, () -> check(helper, level, story, town));
	}

	private static void check(GameTestHelper helper, ServerLevel level, StoryLevel story, StoryLevel.PlacedSite town) {
		StoryData told = new StoryData();
		Watch.update(level, story, told, town, List.of());
		List<Mob> guards = here(level, town);
		helper.assertTrue(!guards.isEmpty() && guards.size() <= 4, guards.size() + " guards");
		helper.assertTrue(guards.stream().allMatch(g -> MobRoles.of(g) == Role.GUARD && MobRoles.civilizationOf(g) == Goods.civilizationOf(story.history(), town.site())), "They serve somebody else");
		// Whoever kills them has a day without guards.
		Watch.update(level, story, told, town, List.of());
		helper.assertValueEqual(guards.size(), here(level, town).size(), "guards after a second look");
		for (int i = 0; i < 40; i++) Watch.update(level, story, told, town, guards);
		helper.assertTrue(guards.stream().allMatch(March::isMarching), "Somebody has no post");
		guards.forEach(Mob::discard);
		helper.succeed();
	}

	private static List<Mob> here(ServerLevel level, StoryLevel.PlacedSite town) {
		return level.getEntitiesOfClass(Mob.class, new AABB(new BlockPos(town.centerX(), 200, town.centerZ())).inflate(town.plan().radius() + 20, 200, town.plan().radius() + 20), m -> m.entityTags().contains(NamedCreatures.WATCH_TAG));
	}
}
