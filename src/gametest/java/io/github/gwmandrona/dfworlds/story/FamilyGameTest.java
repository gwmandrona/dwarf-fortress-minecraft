package io.github.gwmandrona.dfworlds.story;

import static io.github.gwmandrona.dfworlds.story.FamilyScenes.*;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/** Sees children of the sample world grow up. Each test has its own environment, because they move history on. */
public class FamilyGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** A player in a town where the families of {@link FamilyScenes} live. */
	private static ServerPlayer visit(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		moveIn(level);
		StoryLevel.PlacedSite town = living(level).story().place(TOWN).orElseThrow();
		// The test server does not wait for the land otherwise.
		int reach = town.plan().radius() + 32;
		for (int cx = town.centerX() - reach >> 4; cx <= town.centerX() + reach >> 4; cx++) {
			for (int cz = town.centerZ() - reach >> 4; cz <= town.centerZ() + reach >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		player.teleportTo(level, town.centerX() + 0.5, town.gateY() + 40, town.centerZ() + 0.5, Set.of(), 0, 0, true);
		player.setNoGravity(true);
		player.getAbilities().invulnerable = true;
		return player;
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		ServerLevel level = player.level();
		level.getServer().getPlayerList().remove(player);
		LivingGameTest.startOverWithoutDeeds(level);
		helper.succeed();
	}

	private static HistoricalFigure figure(ServerLevel level, int id) { return living(level).story().world().figure(id); }

	private static AdventurerView.Person page(ServerPlayer player, int figure) {
		return AdventurerViews.of(player, living(player.level()).story()).people().stream().filter(p -> p.figureId() == figure).findFirst().orElseThrow();
	}

	@GameTest(environment = "dfworlds-test:families", maxTicks = 20_000)
	public void theSmithsDaughterTakesOver(GameTestHelper helper) {
		ServerPlayer player = visit(helper);
		ServerLevel level = player.level();
		helper.startSequence()
			.thenWaitUntil(() -> {
				for (int id : List.of(GRANDFATHER, SMITH, HUSBAND, DAUGHTER, SON)) helper.assertTrue(body(level, id) != null, figure(level, id).name() + " is not in the town");
			})
			.thenExecute(() -> {
				Villager daughter = body(level, DAUGHTER), son = body(level, SON);
				check(daughter.isBaby() && son.isBaby() && !body(level, SMITH).isBaby(), "Children look like adults");
				check(body(level, SMITH).getVillagerData().profession().unwrapKey().orElseThrow() != VillagerProfession.NONE, "The smith has no trade");
				check(living(level).story().residents().of(TOWN).stream().anyMatch(f -> f.id() == GOBLIN)
					&& Inhabitants.peopleOf(living(level).story(), StoryData.of(level), TOWN).stream().noneMatch(f -> f.id() == GOBLIN), "A goblin child would have to fight");
				// Nobody can hurt a child or go after it, and it does not leave home with a stranger.
				son.hurtServer(level, player.damageSources().playerAttack(player), 5);
				son.hurtServer(level, level.damageSources().lava(), 5);
				check(son.getHealth() == son.getMaxHealth(), "The child was hurt");
				Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
				check(!zombie.canAttack(son) && zombie.canAttack(body(level, HUSBAND)), "Zombies go after children");
				Society.befriend(player, DAUGHTER, 60, "");
				Society.befriend(player, SMITH, 60, "");
				check(!Companions.isCompanion(level, DAUGHTER), "A child came along");
				check(Lineage.calling(living(level).story().history(), figure(level, DAUGHTER)).startsWith("I help my mother, Adil Ironhand"), "She does not help at the forge");
				check(new PersonalTalk(level, living(level).story(), player).introduction(figure(level, SON)).endsWith("My mother, Adil Ironhand, told me about you. "), "The son never heard of the player");
				// Old age, so far as anyone knows.
				body(level, SMITH).hurtServer(level, level.damageSources().genericKill(), 100_000);
				pass(level, 8);
				check(living(level).since().stream().anyMatch(e -> e.isType(Events.GREW_UP) && e.fields().getInt("hfid") == DAUGHTER), "She did not come of age: " + figure(level, DAUGHTER));
				check(living(level).since().stream().filter(e -> StoryData.of(level).journal(player.getUUID()).knownEvents().contains(e.id()))
					.anyMatch(e -> e.fields().getInt("hfid") == DAUGHTER), "Nobody told her friend");
				check(figure(level, DAUGHTER).associatedType().equals("blacksmith"), "She became a " + figure(level, DAUGHTER).associatedType());
			})
			.thenWaitUntil(() -> {
				Villager daughter = body(level, DAUGHTER);
				helper.assertTrue(daughter != null && !daughter.isBaby(), "She still looks like a child");
				helper.assertTrue(daughter.getVillagerData().profession().is(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION,
					net.minecraft.resources.Identifier.withDefaultNamespace(Goods.tradeOf(figure(level, DAUGHTER))))), "She does not work as a smith");
				helper.assertTrue(body(level, SON).isBaby(), "Her brother grew up too");
			})
			.thenExecute(() -> {
				ask(player, DAUGHTER, "");
				check(page(player, DAUGHTER).family().isEmpty(), "The journal knows a family nobody told of");
				ask(player, DAUGHTER, "ties");
				AdventurerView.Person page = page(player, DAUGHTER);
				check(page.age().equals("blacksmith, 19"), "The journal says: " + page.age());
				check(page.family().stream().anyMatch(r -> r.relation().equals("grandfather")) && page.family().stream().anyMatch(r -> r.relation().equals("brother") && r.alive())
					&& page.family().stream().anyMatch(r -> r.relation().equals("mother") && !r.alive()), "The family tree is " + page.family());
				leave(helper, player);
			});
	}

	@GameTest(environment = "dfworlds-test:families_heir", maxTicks = 20_000)
	public void theHeirRemembersWhoKilledTheRuler(GameTestHelper helper) {
		ServerPlayer player = visit(helper);
		ServerLevel level = player.level();
		int ruler = ruler(level);
		String name = Names.within(figure(level, ruler).name());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(body(level, HEIR) != null && body(level, ruler) != null, "The ruler and the heir are not in the town"))
			.thenExecute(() -> {
				slay(player, ruler);
				pass(level, 1);
				check(!figure(level, ruler).isAlive(), "The ruler is alive");
				check(ruler(level) != HEIR, "A child rules");
				check(ruler(level) >= 0, "Nobody rules until the heir is grown");
				pass(level, 7);
				check(ruler(level) == HEIR, "Someone else rules: " + ruler(level));
				check(Society.regardOf(player, HEIR).rank() == Regard.Rank.HATED, "The heir does not mind");
				String said = Society.accusation(player, figure(level, HEIR)).orElseThrow();
				check(said.startsWith("You killed my ") && said.contains(name) && said.contains("I was 17 years old. Now I sit where they sat"), "The heir says: " + said);
				ask(player, HEIR, "");
				leave(helper, player);
			});
	}
}
