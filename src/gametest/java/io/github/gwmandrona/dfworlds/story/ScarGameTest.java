package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.scar.Mourning;
import io.github.gwmandrona.dfworlds.scar.Scar;
import io.github.gwmandrona.dfworlds.scar.ScarPlan;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Walks over old battlefields in a real level, reads the graves and brings the dead home. */
public class ScarGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void load(ServerLevel level, Scar scar, boolean on) {
		for (int x = scar.x() - Scar.LENGTH - 16 >> 4; x <= scar.x() + Scar.LENGTH + 16 >> 4; x++) {
			for (int z = scar.z() - Scar.LENGTH - 16 >> 4; z <= scar.z() + Scar.LENGTH + 16 >> 4; z++) {
				level.setChunkForced(x, z, on);
				if (on) level.getChunk(x, z);
			}
		}
	}

	/** A block that shows what this is. */
	private static BlockPos sign(ServerLevel level, Battleground.Placed placed) {
		return placed.blocks().entrySet().stream().filter(b -> !b.getValue().isAir() && level.getBlockState(b.getKey()).is(b.getValue().getBlock()))
			.map(java.util.Map.Entry::getKey).max(java.util.Comparator.comparingInt(BlockPos::getY)).orElse(null);
	}

	/** The land itself is made with them, among trees and on slopes. */
	@GameTest(environment = "dfworlds-test:scars", maxTicks = 2000)
	public void newLandShowsWhatHappenedThere(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		List<Scar> scars = living.story().scars();
		check(!scars.isEmpty(), "The sample world has no scars");
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		for (Scar scar : scars) {
			load(level, scar, true);
			Battleground ground = living.story().ground(scar);
			List<String> gone = new ArrayList<>();
			for (Battleground.Placed placed : ground.pieces()) {
				BlockPos sign = sign(level, placed);
				if (sign == null || !living.bygones().read(player, sign)) gone.add(placed.piece().sort() + " at " + placed.at().toShortString());
			}
			System.out.println("Scar " + living.story().remembrance().title(scar) + " at " + scar.x() + " " + scar.z() + ": " + ground.pieces().size() + " things, missing " + gone);
			check(ground.pieces().size() >= 5 && gone.size() * 10 <= ground.pieces().size(), "Not there: " + gone);
			check(living.bygones().settle(scar, true) && ScarData.of(level).isThere(scar.id()), "It is not taken for what it is");
			load(level, scar, false);
		}
		helper.succeed();
	}

	/** In land from before the mod knew of it, and with someone who still waits. */
	@GameTest(environment = "dfworlds-test:scars_home", maxTicks = 2000)
	public void theFallenAreBroughtHome(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		StoryLevel exported = LivingGameTest.copy(DfWorldsMod.library().load("built-in/realms_of_soul"));
		LivingWorld living = new LivingWorld(level, exported);
		StoryModule.setSource(l -> l == level ? Optional.of(exported) : StoryModule.EXPORTS.apply(l));
		Battleground.Placed[] remains = {null};
		Scar scar = null;
		HistoricalFigure mourner = null;
		for (Scar one : exported.scars()) {
			for (Battleground.Placed placed : one.isBattle() ? exported.ground(one).pieces() : List.<Battleground.Placed>of()) {
				if (placed.piece().sort() != ScarPlan.Sort.REMAINS) continue;
				HistoricalFigure kin = Mourning.of(exported.world(), placed.piece().who()).stream().filter(f -> exported.history().homeOf(f).isPresent()).findFirst().orElse(null);
				if (kin == null) continue;
				remains[0] = placed;
				scar = one;
				mourner = kin;
				break;
			}
			if (scar != null) break;
		}
		check(scar != null, "Nobody waits for anyone");
		load(level, scar, true);
		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		for (int x = -Scar.LENGTH - 2; x <= Scar.LENGTH + 2; x++) for (int z = -Scar.LENGTH - 2; z <= Scar.LENGTH + 2; z++) for (int y = 197; y <= 200; y++) {
			level.setBlock(new BlockPos(scar.x() + x, y, scar.z() + z), (y < 200 ? Blocks.DIRT : Blocks.GRASS_BLOCK).defaultBlockState(), flags);
		}
		// Somebody lives where the monument would stand.
		Battleground ground = exported.ground(scar);
		Battleground.Placed monument = ground.pieces().stream().filter(p -> p.piece().sort() == ScarPlan.Sort.MONUMENT).findFirst().orElseThrow();
		level.setBlock(monument.at().above(), Blocks.CRAFTING_TABLE.defaultBlockState(), flags);
		check(living.bygones().settle(scar, true), "It waits for land that is there");
		check(level.getBlockState(monument.at().above()).is(Blocks.CRAFTING_TABLE) && level.getBlockState(monument.at().above(3)).isAir(), "Someone's home was built over");
		long there = ground.pieces().stream().filter(p -> sign(level, p) != null).count();
		check(there >= ground.pieces().size() * 9L / 10, "Only " + there + " of " + ground.pieces().size() + " were laid");

		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		player.teleportTo(level, scar.x() + 0.5, 202, scar.z() + 10.5, Set.of(), 0, 0, true);
		living.bygones().check(player);
		check(MapMarkers.of(level).of(player.getUUID()).size() == 1, "The place is not on the map");

		// They tell of it, the player promises, and the journal knows.
		int dead = remains[0].piece().who();
		String seek = "bygone.seek." + dead;
		check(living.bygones().replies(player, mourner).stream().noneMatch(r -> r.id().equals(seek)), "They ask before they told");
		check(living.bygones().answer(player, mourner, "bygone.tell").length() > 20, "They say nothing");
		for (int i = 0; i < 12 && living.bygones().replies(player, mourner).stream().noneMatch(r -> r.id().equals(seek)); i++) {
			HistoricalFigure speaker = mourner;
			living.bygones().replies(player, mourner).stream().filter(r -> r.id().startsWith("bygone.seek.")).findFirst().ifPresent(r -> living.bygones().answer(player, speaker, r.id()));
		}
		check(living.bygones().answer(player, mourner, seek).startsWith("Would you?"), "They do not want them back");
		AdventurerView.Promise promise = living.bygones().promises(player).getLast();
		check(promise.state() == AdventurerView.State.OPEN, "Done already");
		int promised = living.bygones().promises(player).size();

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
		check(living.bygones().read(player, remains[0].at().above()), "Nothing to dig up");
		BlockState cairn = level.getBlockState(remains[0].at());
		check(cairn.is(Blocks.MOSSY_COBBLESTONE), "No cairn but " + cairn);
		check(living.bygones().promises(player).stream().anyMatch(p -> p.state() == AdventurerView.State.RETURN), "The journal does not know that they were found");
		check(bones(player) == 1, "No bones");
		check(living.bygones().read(player, remains[0].at().above()) && bones(player) == 1, "More than one of them");

		int home = exported.history().homeOf(mourner).orElseThrow().id();
		String thanks = living.bygones().claim(player, mourner, home).orElse("");
		System.out.println("Thanks: " + thanks);
		check(thanks.startsWith("You found") && bones(player) == 0, "No thanks: " + thanks);
		check(Money.of(player) / 10 == Prices.BONES_ASKED, "No reward");
		check(living.bygones().promises(player).size() == promised - 1, "The promise is still open");
		check(StoryData.of(level).has(Deed.Kind.BROUGHT_HOME, dead), "Nobody writes it down");
		living.passNow(1);
		check(living.since().stream().anyMatch(e -> e.isType("bones brought home")), "History does not tell of it");

		load(level, scar, false);
		LivingGameTest.startOverWithoutDeeds(level);
		helper.succeed();
	}

	private static int bones(ServerPlayer player) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) if (Bygones.bonesOf(player.getInventory().getItem(slot)) >= 0) count++;
		return count;
	}
}
