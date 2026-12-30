package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.embark.EmbarkModule;
import io.github.gwmandrona.dfworlds.embark.Loadout;
import io.github.gwmandrona.dfworlds.guide.Guide;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import io.github.gwmandrona.dfworlds.guide.Mark;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.guide.Walkthrough;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The guide book as an item, on a real server whose players do not have the mod. */
public class GuideGameTest {
	private static int guides(ServerPlayer player) {
		return player.getInventory().countItem(Items.WRITTEN_BOOK);
	}

	private static int pages(ItemStack guide) {
		return guide.get(DataComponents.WRITTEN_BOOK_CONTENT).pages().size();
	}

	@GameTest
	public void anyLogAndPlankMakeAGuide(GameTestHelper helper) {
		for (List<ItemStack> grid : List.of(List.of(new ItemStack(Items.OAK_LOG), new ItemStack(Items.OAK_PLANKS)),
				List.of(new ItemStack(Items.BIRCH_PLANKS), new ItemStack(Items.SPRUCE_LOG)))) {
			CraftingInput input = CraftingInput.of(2, 1, grid);
			ItemStack made = helper.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
				.orElseThrow(() -> helper.assertionException("Nothing can be made of " + grid)).value().assemble(input);
			helper.assertTrue(GuideBook.isGuide(made), "This makes " + made);
			helper.assertTrue(ItemStack.matches(made, GuideBook.create()), "Crafted and given guides differ: " + made.getComponentsPatch());
		}
		helper.succeed();
	}

	/** The core tests see to it that everything of the mod is in the guide. This looks at it from the other side. */
	@GameTest
	public void everythingInTheGuideExists(GameTestHelper helper) {
		Stream.concat(Guide.book().chapters().stream().map(Guide.Chapter::icon), Stream.concat(Guide.book().pages().map(Guide.Page::icon),
			Walkthrough.way().stages().stream().map(Walkthrough.Stage::icon))).forEach(icon ->
				helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.parse(icon)), "There is no item " + icon));
		Guide.book().byThing().keySet().stream().filter(thing -> thing.contains(":")).map(Identifier::parse).forEach(thing ->
			helper.assertTrue(BuiltInRegistries.ITEM.containsKey(thing) || BuiltInRegistries.BLOCK.containsKey(thing) || BuiltInRegistries.ENTITY_TYPE.containsKey(thing),
				"There is no " + thing));
		for (Mark mark : Walkthrough.watched()) {
			boolean exists = switch (mark.kind()) {
				case ITEM -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(mark.what()));
				case BLOCK -> BuiltInRegistries.BLOCK.containsKey(Identifier.parse(mark.what()));
				case ENTITY -> BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(mark.what()));
				default -> true;
			};
			helper.assertTrue(exists, "Nobody can ever see " + mark);
		}
		helper.succeed();
	}

	/** What a player comes across opens pages for good. The walkthrough begins again with each character. */
	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void whatAPlayerMeetsIsNoticed(GameTestHelper helper) {
		ServerLevel export = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		String item = Walkthrough.watched().stream().filter(mark -> mark.kind() == Mark.Kind.ITEM && mark.what().startsWith("dfworlds:")).findFirst().orElseThrow().what();
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		// Not the level of the tests, because some of them make that a world of Dwarf Fortress.
		player.teleportTo(helper.getLevel().getServer().getLevel(Level.NETHER), 0.5, 200, 0.5, Set.of(), 0, 0, true);
		player.addItem(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item))));
		player.addItem(new ItemStack(Items.DIRT));
		Progress.check(player);
		helper.assertValueEqual(Set.of(), Progress.known(player), "what is noticed in other worlds");
		player.teleportTo(export, 0.5, 200, 0.5, Set.of(), 0, 0, true);
		Progress.check(player);
		helper.assertTrue(Progress.known(player).contains("item " + item), "The player holds " + item + " but knows only " + Progress.known(player));
		helper.assertFalse(Progress.known(player).contains("item minecraft:dirt"), "Things without any meaning are remembered");
		Progress.did(player, Milestone.TALKED);
		helper.assertTrue(Progress.done(player).contains("did talked"), "Talking was not ticked off");
		GuideBook.forget(player);
		helper.assertValueEqual(Set.of(), Progress.done(player), "what a new character has done");
		helper.assertTrue(Progress.known(player).contains("did talked"), "The player forgot what they knew");
		Progress.did(player, Milestone.TALKED);
		helper.assertTrue(Progress.done(player).contains("did talked"), "The second character cannot tick anything off");
		player.level().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void everyCharacterGetsOneGuide(GameTestHelper helper) {
		ServerLevel export = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		ServerPlayer newcomer = survivor(helper, 2.5, 2.5);
		newcomer.removeAttached(GuideBook.WAS_GIVEN);
		newcomer.teleportTo(export, 0.5, 200, 0.5, Set.of(), 0, 0, true);
		EmbarkModule.startChoosing(newcomer);
		helper.assertTrue(EmbarkModule.setOut(newcomer, -1, Loadout.EMPTY), "The choice was refused");
		helper.assertValueEqual(1, guides(newcomer), "guides of a new character");
		GuideBook.catchUp(newcomer);
		helper.assertValueEqual(1, guides(newcomer), "guides after joining again");
		newcomer.level().getServer().getPlayerList().remove(newcomer);

		ServerPlayer old = survivor(helper, 2.5, 2.5);
		old.teleportTo(export, 0.5, 200, 0.5, Set.of(), 0, 0, true);
		old.removeAttached(GuideBook.WAS_GIVEN);
		for (int i = 0; i < 2; i++) {
			GuideBook.catchUp(old);
			helper.assertValueEqual(1, guides(old), "guides of an old character");
		}
		old.level().getServer().getPlayerList().remove(old);
		helper.succeed();
	}

	@GameTest
	public void readableWithoutTheModAndOnLecterns(GameTestHelper helper) {
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		int all = Guide.book().shortBook().leaves().size();
		player.setItemInHand(InteractionHand.MAIN_HAND, GuideBook.create());
		helper.assertValueEqual(0, pages(player.getMainHandItem()), "pages of a new guide");
		player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertValueEqual(all, pages(player.getMainHandItem()), "pages after opening it");

		player.setItemInHand(InteractionHand.MAIN_HAND, GuideBook.create());
		BlockPos lectern = new BlockPos(3, 1, 3);
		helper.setBlock(lectern, Blocks.LECTERN);
		BlockPos at = helper.absolutePos(lectern);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
		helper.assertValueEqual(all, pages(helper.getBlockEntity(lectern, LecternBlockEntity.class).getBook()), "pages on the lectern");
		player.level().getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
