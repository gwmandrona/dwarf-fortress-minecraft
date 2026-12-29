package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Form;
import io.github.gwmandrona.dfworlds.living.Madness;
import io.github.gwmandrona.dfworlds.living.StrangeMood;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

/** Follows strange moods in a town that a player is in. */
public class MoodGameTest {
	/** Raids use the air below. */
	private static final int GROUND = 260;

	public record Scene(ServerLevel level, StoryLevel.PlacedSite town, ServerPlayer player, LivingData data) {
		LivingWorld living() { return StoryModule.livingOf(level).orElseThrow(); }
		Struggle struggle() { return data.struggle().orElseThrow(() -> new IllegalStateException("Nobody is in a mood")); }
		HistoricalFigure maker() { return living().story().world().figure(struggle().mood().figureId()); }

		public List<Mob> people() {
			AABB area = new AABB(new BlockPos(town.centerX(), GROUND, town.centerZ())).inflate(town.plan().radius() + 60, 400, town.plan().radius() + 60);
			return level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && Inhabitants.figureId(m) >= 0);
		}

		/** Not one that an earlier test left on the ground below, where another history may have used the same id. */
		public Mob body(int figure) { return people().stream().filter(m -> Inhabitants.figureId(m) == figure && m.getY() >= GROUND - 8).findFirst().orElseThrow(() -> new IllegalStateException("No body")); }

		/** Other tests may have left the same people on the real ground below, and monsters would scare everyone away. */
		public void keepQuiet() {
			people().stream().filter(m -> m.getY() < GROUND - 8).forEach(Mob::discard);
			AABB area = new AABB(player.blockPosition()).inflate(town.plan().radius() + 60);
			level.getEntitiesOfClass(Monster.class, area, m -> Inhabitants.figureId(m) < 0).forEach(Mob::discard);
		}

		public void close() {
			people().forEach(Mob::discard);
			LivingGameTest.startOver(level);
			level.getDataStorage().set(StoryData.TYPE, new StoryData());
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** A town high above the land with its people at home, a player in its middle, and someone in a mood. */
	public static Scene prepare(GameTestHelper helper) {
		return prepare(helper, "hillocks");
	}

	public static Scene prepare(GameTestHelper helper, String type) {
		ServerLevel level = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		// A player whom another test left in this level could draw a raid, and then nothing else happens.
		List.copyOf(level.players()).forEach(p -> level.getServer().getPlayerList().remove(p));
		LivingData data = new LivingData();
		level.getDataStorage().set(LivingData.TYPE, data);
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> GROUND, (x, z) -> GROUND, (x, z) -> OptionalInt.empty());
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		StoryLevel.PlacedSite town = living.story().places().stream().filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING
			&& p.site().type().equals(type)).findFirst().orElseThrow();
		int reach = town.plan().radius() + 40;
		for (int cx = town.centerX() - reach >> 4; cx <= town.centerX() + reach >> 4; cx++) {
			for (int cz = town.centerZ() - reach >> 4; cz <= town.centerZ() + reach >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				level.setBlock(new BlockPos(town.centerX() + x, GROUND, town.centerZ() + z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				// Copies of the town from other tests stand a little lower, and their towers come up through this ground.
				for (int y = GROUND + 1; y < GROUND + 16; y++) {
					BlockPos above = new BlockPos(town.centerX() + x, y, town.centerZ() + z);
					if (!level.getBlockState(above).isAir()) level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		player.teleportTo(level, town.centerX() + 0.5, GROUND + 1, town.centerZ() + 0.5, Set.of(), 0, 0, false);
		Scene scene = new Scene(level, town, player, data);
		// Another test may have left someone in this level, even far away, whose id belongs to somebody else in this history.
		level.getEntities(EntityTypeTest.forClass(Mob.class), m -> Inhabitants.figureId(m) >= 0).forEach(Mob::discard);
		int next = 0;
		for (HistoricalFigure figure : Inhabitants.peopleOf(living.story(), StoryData.of(level), town.site().id())) {
			Inhabitants.embody(level, living.story(), town, figure, next++);
			data.embody(figure.id(), town.site().id());
		}
		StoryData.of(level).markPopulated(town.site().id());
		return scene;
	}

	/** For the client test, which cannot see this from its package. */
	public static boolean hasEverything(ServerLevel level) {
		return LivingData.of(level).struggle().filter(Struggle::isWorking).isPresent();
	}

	/** Also for the client test, which would rather not wait. */
	public static void hurry(ServerLevel level) {
		LivingData data = LivingData.of(level);
		data.struggle().ifPresent(now -> data.setStruggle(now.waiting(20)));
	}

	private static String text(Component line) { return line.getString(); }

	@GameTest(environment = "dfworlds-test:moods", maxTicks = 1200)
	public void whoeverBringsTheMaterialsIsGivenTheArtifact(GameTestHelper helper) {
		Scene scene = prepare(helper);
		int[] ids = new int[2];
		BlockPos[] stood = new BlockPos[1];
		helper.onEachTick(scene::keepQuiet);
		// People only count once the chunk around them is running.
		helper.startSequence().thenIdle(20).thenWaitUntil(() -> helper.assertTrue(scene.data().struggle().isPresent() || scene.living().moods().strike(scene.town()), "Nobody to strike"))
			.thenIdle(20)
			.thenWaitUntil(() -> helper.assertTrue(scene.body(scene.maker().id()) != null && scene.body(scene.maker().id()).entityTags().contains(Listening.ABSORBED_TAG), "They go on with their day"))
			.thenExecute(() -> {
				HistoricalFigure maker = scene.maker();
				ids[0] = maker.id();
				Moods moods = scene.living().moods();
				check(!scene.living().story().residents().isLeader(maker), "The mood took a ruler");
				check(!moods.strike(scene.town()), "Two moods at once");
				check(moods.gossip(scene.town().site().id()).isPresent(), "Nobody talks about it");
				stood[0] = scene.body(maker.id()).blockPosition();
				check(scene.body(maker.id()).entityTags().contains(Listening.ABSORBED_TAG), "They go on with their day");
				check(moods.talk(scene.player(), maker).orElseThrow().replies().isEmpty(), "Something to give with empty hands");
				check(!MapMarkers.of(scene.level()).of(scene.player().getUUID()).isEmpty(), "No marker to find the way back");

				var saved = LivingData.CODEC.encodeStart(JsonOps.INSTANCE, scene.data()).getOrThrow();
				check(LivingData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().struggle().equals(scene.data().struggle()), "The mood was not saved");

				int before = Standing.of(scene.player(), scene.town().site().ownerId());
				StrangeMood mood = scene.struggle().mood();
				ItemStack keepsake = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(mood.wants().getFirst().what().items().getFirst())));
				keepsake.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
				scene.player().addItem(keepsake.copy());
				check(moods.talk(scene.player(), maker).orElseThrow().replies().isEmpty(), "They would take something with a name");
				new Conversation(scene.level(), scene.living().story(), scene.player(), scene.body(maker.id())).talk(maker);
				for (int i = 0; i < mood.wants().size(); i++) {
					String item = mood.wants().get(i).what().items().getFirst();
					scene.player().addItem(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item)), mood.wants().get(i).count() + 1));
					new Conversation(scene.level(), scene.living().story(), scene.player(), scene.body(maker.id())).reply(maker, Moods.GIVE + i + ":" + item);
					check(scene.struggle().missing(i) == 0, item + " was not taken");
				}
				check(scene.struggle().isWorking(), "Everything is there, but nothing happens");
				int left = 0;
				for (int slot = 0; slot < scene.player().getInventory().getContainerSize(); slot++) left += scene.player().getInventory().getItem(slot).getCount();
				check(left == mood.wants().size() + 1, "They took too much or too little: " + left + " left");
				check(Standing.of(scene.player(), scene.town().site().ownerId()) > before, "No thanks for the help");
				Regard regard = Society.regardOf(scene.player(), maker.id());
				check(regard.rank().compareTo(Regard.Rank.FRIEND) >= 0 && regard.memories().contains("You brought what I needed when the mood took me."), "Not a friend: " + regard);
				check(AdventurerViews.of(scene.player(), scene.living().story()).people().stream().anyMatch(p -> p.figureId() == maker.id()), "The journal does not list them");
				scene.data().setStruggle(scene.struggle().waiting(20));
			})
			.thenWaitUntil(() -> {
				boolean made = !scene.data().gifts().isEmpty();
				check(made || scene.body(ids[0]).entityTags().contains(Listening.ABSORBED_TAG), "They leave before anything is made");
				helper.assertTrue(made, "Nothing was made");
			})
			.thenExecute(() -> {
				ids[1] = scene.data().gifts().keySet().iterator().next();
				check(scene.data().struggle().isEmpty(), "The mood goes on");
				check(MapMarkers.of(scene.level()).of(scene.player().getUUID()).isEmpty(), "The marker stays");
				Mob body = scene.body(ids[0]);
				check(!body.entityTags().contains(Listening.ABSORBED_TAG), "They still stand there");
				check(body.blockPosition().distManhattan(stood[0]) <= 3, "They walked off in the middle of it, from " + stood[0].toShortString() + " to " + body.blockPosition().toShortString());
				check(scene.living().since().stream().anyMatch(e -> History.id(e, "artifact_id") == ids[1] && History.text(e, "helper").equals("survivor")), "History forgot who helped");
				HistoricalFigure maker = scene.living().story().world().figure(ids[0]);
				new Conversation(scene.level(), scene.living().story(), scene.player(), body).talk(maker);
				ItemStack relic = ItemStack.EMPTY;
				for (int slot = 0; slot < scene.player().getInventory().getContainerSize(); slot++) {
					if (Relics.idOf(scene.player().getInventory().getItem(slot)) == ids[1]) relic = scene.player().getInventory().getItem(slot);
				}
				check(!relic.isEmpty(), "The player did not get it");
				check(Society.thoughtsOf(scene.level(), ids[0]).stream().anyMatch(t -> t.key().equals("mood:made")), "They are not proud of it");
				List<Component> lore = relic.get(DataComponents.LORE).lines();
				check(text(lore.getFirst()).startsWith("This is a") && lore.stream().map(MoodGameTest::text).anyMatch(l -> l.contains("survivor")), "Described wrongly: " + lore);
				check(scene.data().gifts().isEmpty() && StoryData.of(scene.level()).has(Deed.Kind.GIFTED, ids[1]), "It can be claimed twice");
				scene.living().passNow(1);
				Artifact artifact = scene.living().story().world().artifact(ids[1]);
				check(artifact.siteId() < 0 && artifact.holderId() < 0, "History thinks someone else has it");
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:moods_failed", maxTicks = 1200)
	public void whoeverGetsNothingLosesTheirMind(GameTestHelper helper) {
		Scene scene = prepare(helper);
		int[] id = new int[1];
		StrangeMood[] mood = new StrangeMood[1];
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenWaitUntil(() -> helper.assertTrue(scene.data().struggle().isPresent() || scene.living().moods().strike(scene.town()), "Nobody to strike"))
			.thenExecute(() -> {
				id[0] = scene.maker().id();
				mood[0] = scene.struggle().mood();
				scene.data().setStruggle(null);
				scene.living().conclude(mood[0], List.of(), "", Madness.BERSERK);
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.living().madnessOf(id[0]).isPresent(), "History does not know"))
			.thenExecute(() -> {
				Mob body = scene.body(id[0]);
				check(body instanceof Vindicator, "They stay peaceful");
				check(scene.people().stream().filter(m -> Inhabitants.figureId(m) == id[0]).count() == 1, "There are two of them");
				check(scene.people().stream().anyMatch(m -> m instanceof Villager), "Everyone else is gone");
				HistoricalEvent told = scene.living().since().stream().filter(e -> e.isType("went mad")).reduce((a, b) -> b).orElseThrow();
				check(new Teller(scene.living().story().history()).tell(told).orElseThrow().contains("berserk"), "Told wrongly");
				body.hurtServer(scene.level(), scene.level().damageSources().playerAttack(scene.player()), 10_000);
				scene.living().passNow(1);
				check(!scene.living().story().world().figure(id[0]).isAlive(), "They live on in history");
				check(scene.living().madnessOf(id[0]).isEmpty(), "The dead are not mad");
				scene.close();
			}).thenSucceed();
	}

	/** Each form has to be an item that exists, whatever it is made of. */
	@GameTest
	public void everyFormIsSomethingToHold(GameTestHelper helper) {
		for (Form form : Form.values()) {
			for (String material : List.of("iron", "gold", "copper", "netherite", "oak")) {
				ItemStack stack = Masterwork.create(helper.getLevel().registryAccess(), form, material);
				check(!stack.isEmpty(), form + " of " + material + " is nothing");
				check(stack.has(DataComponents.ATTRIBUTE_MODIFIERS) && (!stack.isDamageableItem() || stack.has(DataComponents.UNBREAKABLE)), form + " wears out");
			}
		}
		helper.succeed();
	}
}
