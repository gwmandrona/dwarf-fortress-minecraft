package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Warders;
import io.github.gwmandrona.dfworlds.dungeon.Make;
import io.github.gwmandrona.dfworlds.dungeon.Riddle;
import io.github.gwmandrona.dfworlds.dungeon.Room;
import io.github.gwmandrona.dfworlds.dungeon.Spot;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.rune.RuneScenes;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Digs dungeons of the world that comes with the mod, high above the land of the test level, and sends a player into them. */
public class DungeonGameTest {
	private static final int GROUND = 260;

	private record Scene(ServerLevel level, PlacedDungeon placed, ServerPlayer player) {
		LivingWorld living() { return StoryModule.livingOf(level).orElseThrow(); }

		StoryLevel story() { return living().story(); }

		BlockPos at(Spot.Kind kind) { return placed.at(placed.spots(kind).getFirst()); }

		List<Mob> warders() { return Warders.of(level, placed.site(), new AABB(placed.middle()).inflate(150, 120, 150)); }

		Mob master() { return warders().stream().filter(Warders::isMaster).findFirst().orElse(null); }

		void go(BlockPos pos) { player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 0, 0, false); }

		void use(BlockPos pos) { player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), Direction.UP, pos, false)); }

		boolean isSealed() { return Delving.isSealed(level, story(), placed); }

		int hoard() {
			if (!(level.getBlockEntity(at(Spot.Kind.HOARD)) instanceof Container chest)) return -1;
			int all = 0;
			for (int i = 0; i < chest.getContainerSize(); i++) all += chest.getItem(i).getCount();
			return all;
		}

		/** Nothing hurts the player unless a test wants it to. */
		void close() {
			warders().forEach(Mob::discard);
			level.getGameRules().set(WorldSettings.DUNGEONS, true, level.getServer());
			DelvingData.of(level).forget(placed.site());
			Delving.reset(level);
			player.discard();
			level.getServer().getPlayerList().remove(player);
			LivingGameTest.startOverWithoutDeeds(level);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static Scene prepare(GameTestHelper helper, Make make, boolean on) {
		ServerLevel level = LivingGameTest.export(helper);
		List.copyOf(level.players()).forEach(p -> level.getServer().getPlayerList().remove(p));
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		level.getGameRules().set(WorldSettings.DUNGEONS, on, level.getServer());
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load("built-in/realms_of_soul"), (x, z) -> GROUND, (x, z) -> GROUND, (x, z) -> OptionalInt.empty());
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		PlacedDungeon placed = story.places().stream().flatMap(p -> story.dungeonOf(p.site().id()).stream()).filter(d -> d.dungeon().make() == make).findFirst().orElseThrow();
		DelvingData.of(level).forget(placed.site());
		Delving.reset(level);
		BlockPos middle = placed.middle();
		int reach = placed.dungeon().reach() + 40;
		for (int x = middle.getX() - reach >> 4; x <= middle.getX() + reach >> 4; x++) {
			for (int z = middle.getZ() - reach >> 4; z <= middle.getZ() + reach >> 4; z++) level.setChunkForced(x, z, true);
		}
		placed.lay((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		player.setNoGravity(true);
		Scene scene = new Scene(level, placed, player);
		scene.go(middle.above());
		return scene;
	}

	@GameTest(environment = "dfworlds-test:dungeon_tomb", maxTicks = 1200)
	public void aTombIsSealedUntilItsLordFalls(GameTestHelper helper) {
		Scene scene = prepare(helper, Make.TOMB, true);
		ServerLevel level = scene.level();
		PlacedDungeon placed = scene.placed();
		Riddle riddle = placed.dungeon().riddle();
		helper.startSequence().thenIdle(30).thenExecute(() -> {
			check(level.getBlockState(scene.at(Spot.Kind.WARNING).above()).is(Blocks.SPRUCE_SIGN), "Nothing warns whoever comes");
			check(Delving.describe(level, scene.story(), placed.site()).orElseThrow().equals(placed.dungeon().warning()), "Nobody says what is below");
			if (riddle != null) scene.go(placed.at(placed.spots(Spot.Kind.LEVER).getFirst()).offset(0, -1, 0));
		}).thenIdle(45).thenExecute(() -> {
			check(!scene.warders().isEmpty(), "Nobody keeps watch");
			if (riddle == null) return;
			List<BlockPos> levers = new java.util.ArrayList<>();
			for (int i = 0; i < riddle.answers().size(); i++) {
				int number = i;
				levers.add(placed.at(placed.spots(Spot.Kind.LEVER).stream().filter(s -> s.number() == number).findFirst().orElseThrow()));
			}
			int right = riddle.right().getFirst();
			scene.use(levers.get((right + 1) % levers.size()));
			check(!level.getBlockState(scene.at(Spot.Kind.RIDDLE_BAR)).isAir(), "Any lever opens the gate");
			for (int lever : riddle.right()) scene.use(levers.get(lever));
			check(level.getBlockState(scene.at(Spot.Kind.RIDDLE_BAR)).isAir(), "The right levers do not open the gate");
		}).thenExecute(() -> scene.go(scene.at(Spot.Kind.HOARD).above())).thenIdle(45).thenExecute(() -> {
			check(scene.isSealed() && scene.hoard() == 0, "There are things in a hoard that nobody has won: " + scene.hoard());
			check(scene.player().getAttributeValue(Attributes.BLOCK_BREAK_SPEED) < 0.5, "The walls are as weak as any");
			scene.player().gameMode.destroyBlock(scene.at(Spot.Kind.HOARD));
			check(scene.hoard() == 0, "The hoard can be broken open");
			check(scene.master() != null && !scene.level().getBlockState(scene.at(Spot.Kind.MASTER_BAR)).isAir(), "Its lord is not there");
			scene.go(scene.at(Spot.Kind.MASTER).offset(1, 0, 1));
		}).thenIdle(15).thenExecute(() -> {
			Mob lord = scene.master();
			check(!Warders.isAsleep(lord), "The lord sleeps on");
			lord.setNoAi(true);
			int before = scene.warders().size();
			lord.hurtServer(level, level.damageSources().playerAttack(scene.player()), lord.getMaxHealth() * 0.6F);
			check(before > 0, "No warders");
		}).thenIdle(15).thenExecute(() -> {
			check(scene.warders().stream().filter(m -> !Warders.isMaster(m) && !Warders.isAsleep(m)).count() >= 2, "Nobody answers the lord");
			scene.master().hurtServer(level, level.damageSources().playerAttack(scene.player()), 10_000);
			check(!scene.isSealed(), "It is sealed without a lord");
			check(StoryData.of(level).deeds().stream().anyMatch(d -> d.kind() == Deed.Kind.CLEARED && d.subjectId() == placed.site()), "Nobody will remember it");
		}).thenIdle(45).thenExecute(() -> {
			check(scene.hoard() > 10, "The hoard holds " + scene.hoard());
			check(level.getBlockState(scene.at(Spot.Kind.MASTER_BAR)).isAir(), "The last gate is shut");
			check(scene.warders().isEmpty(), "They still keep watch: " + scene.warders());
			check(scene.player().getAttributeValue(Attributes.BLOCK_BREAK_SPEED) > 0.9, "The walls still resist");
			check(Delving.describe(level, scene.story(), placed.site()).orElseThrow().contains("put an end"), "Nobody says who did it");
			scene.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:rune_gate", maxTicks = 1200)
	public void whoeverReadsTheRunesOpensTheGate(GameTestHelper helper) {
		Scene scene = prepare(helper, Make.TOMB, true);
		ServerPlayer player = scene.player();
		BlockPos gate = scene.at(Spot.Kind.RIDDLE_BAR);
		helper.startSequence().thenIdle(30).thenExecute(() -> scene.go(scene.placed().at(scene.placed().spots(Spot.Kind.LEVER).getFirst()).offset(0, -1, 0))).thenIdle(45).thenExecute(() -> {
			scene.go(gate);
			scene.use(gate);
			check(RuneScenes.book(player).clues().size() == 1 && !scene.level().getBlockState(gate).isAir(), "The bars say nothing");
			scene.use(gate);
			check(!scene.level().getBlockState(gate).isAir(), "It opens for whoever cannot read");
			RuneScenes.learn(player, io.github.gwmandrona.dfworlds.rune.Sense.values());
			scene.use(gate);
			check(scene.level().getBlockState(gate).isAir(), "The right words do not open it");
			scene.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:dungeon_lost", maxTicks = 1200)
	public void theGuardianOfALostPlaceIsTheOneFromHistory(GameTestHelper helper) {
		Scene scene = prepare(helper, Make.LOST, true);
		ServerLevel level = scene.level();
		HistoricalFigure[] guardian = new HistoricalFigure[1];
		helper.startSequence().thenIdle(20).thenExecute(() -> scene.go(scene.at(Spot.Kind.HOARD).above()))
			.thenWaitUntil(() -> helper.assertTrue(scene.master() != null, "The guardian is not at home"))
			.thenExecute(() -> {
				Mob master = scene.master();
				guardian[0] = scene.story().world().figure(Inhabitants.figureId(master));
				check(guardian[0] != null && guardian[0].isAlive(), "History does not know " + master.getName().getString());
				check(master.blockPosition().distManhattan(scene.at(Spot.Kind.MASTER)) < 6, "It stands at " + master.blockPosition() + ", not at " + scene.at(Spot.Kind.MASTER));
				check(scene.isSealed(), "The place is open");
			}).thenIdle(30).thenExecute(() -> {
				check(scene.hoard() == 0, "The hoard holds " + scene.hoard());
				scene.master().hurtServer(level, level.damageSources().playerAttack(scene.player()), 100_000);
				check(StoryData.of(level).isGone(guardian[0].id()) && !scene.isSealed(), "Nobody wrote down that it is dead");
			}).thenIdle(45).thenExecute(() -> {
				check(scene.hoard() > 5, "The hoard holds " + scene.hoard());
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:dungeon_traps", maxTicks = 1200)
	public void trapsHurtWhoeverIsNotCareful(GameTestHelper helper) {
		Scene scene = prepare(helper, Make.VAULT, true);
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		Spot trap = scene.placed().spots().stream().filter(s -> s.kind() == Spot.Kind.STONE_TRAP || s.kind() == Spot.Kind.WEAPON_TRAP).findFirst().orElse(null);
		BlockPos dart = scene.placed().spots(Spot.Kind.DART).stream().findFirst().map(s -> scene.placed().at(s)).orElse(null);
		check(trap != null || dart != null, "This one has no traps");
		BlockPos plate = trap == null ? dart : scene.placed().at(trap).above();
		helper.startSequence().thenIdle(20).thenExecute(() -> scene.go(plate.above(20))).thenIdle(45).thenExecute(() -> {
			check(trap == null || !level.getBlockState(plate).isAir(), "There is no trap");
			// Those who live here know where it is.
			for (Mob mob : scene.warders()) check(!Delving.isTrapped(level, plate, mob), "Guards walk into their own traps");
			player.getAbilities().invulnerable = false;
			player.setHealth(player.getMaxHealth());
			player.setNoGravity(false);
			// The client would say so once it has arrived.
			player.hasChangedDimension();
			scene.go(plate);
		}).thenWaitUntil(() -> {
			// Nobody sends the steps of this player over the network.
			player.applyEffectsFromBlocks(player.position().add(0.2, 0, 0), player.position());
			helper.assertTrue(player.getHealth() < player.getMaxHealth(), "The trap does nothing to a player at " + player.blockPosition().subtract(plate) + " with " + level.getBlockState(plate) + " " + Delving.isTrapped(level, plate, player));
		}).thenExecute(() -> {
			check(player.isAlive() && player.getHealth() > 6, "One trap leaves " + player.getHealth());
			scene.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:dungeon_off", maxTicks = 600)
	public void withoutDangersATombIsOnlyATomb(GameTestHelper helper) {
		Scene scene = prepare(helper, Make.TOMB, false);
		helper.startSequence().thenIdle(20).thenExecute(() -> scene.go(scene.at(Spot.Kind.HOARD).above())).thenIdle(65).thenExecute(() -> {
			check(!scene.isSealed() && scene.warders().isEmpty(), "Somebody keeps watch");
			check(scene.hoard() > 5, "The hoard holds " + scene.hoard());
			check(scene.placed().spots(Spot.Kind.STONE_TRAP).stream().allMatch(s -> scene.level().getBlockState(scene.placed().at(s).above()).isAir()), "There are traps");
			check(scene.placed().dungeon().find(Room.Role.MASTER) >= 0, "No last room");
			scene.close();
		}).thenSucceed();
	}
}
