package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Reads, steals and buys the books of the sample world, and learns what should not be learned. */
public class BookGameTest {
	private static final int LIBRARY_TOWN = 6, RUIN = 18, TOWER = 20;

	private record Scene(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, ServerPlayer player) {
		List<StoryLevel.PlacedPlot> plots(TownPlan.Use use) { return story.plotsOf(place.site().id()).stream().filter(p -> p.plot().use() == use).toList(); }

		LecternBlockEntity lectern(TownPlan.Use use) {
			StoryLevel.PlacedPlot plot = plots(use).getFirst();
			int[] at = Builder.lectern(plot.plot()).orElseThrow();
			return (LecternBlockEntity) level.getBlockEntity(plot.at(at[0], at[1], at[2]));
		}

		void close() {
			int r = place.plan().radius() + 30;
			level.getEntitiesOfClass(Mob.class, new AABB(new BlockPos(place.centerX(), 200, place.centerZ())).inflate(r, 60, r)).forEach(Mob::discard);
			LivingGameTest.startOver(level);
			level.getDataStorage().set(StoryData.TYPE, new StoryData());
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** One place of the sample world, high above the land, with its books where they belong and a player next to it. */
	private static Scene prepare(GameTestHelper helper, int site) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		StoryLevel story = LivingGameTest.copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		StoryLevel.PlacedSite place = story.place(site).orElseThrow();
		// Nobody but those this test needs.
		StoryData.of(level).markPopulated(site);
		LivingGameTest.raise(level, story, place);
		Stores.fill(level, story, place);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		Scene scene = new Scene(level, story, place, player);
		stand(scene, new BlockPos(place.centerX(), 202, place.centerZ()));
		return scene;
	}

	private static void stand(Scene scene, BlockPos pos) {
		scene.player().teleportTo(scene.level(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 180, 0, false);
	}

	private static InteractionResult use(ServerPlayer player, BlockPos pos, Direction side, Vec3 at) {
		return UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, new BlockHitResult(at, side, pos, false));
	}

	private static WrittenBookContent text(ItemStack book) {
		return book.getOrDefault(DataComponents.WRITTEN_BOOK_CONTENT, WrittenBookContent.EMPTY);
	}

	@GameTest(environment = "dfworlds-test:books", maxTicks = 400)
	public void librariesCanBeReadRobbedAndBoughtFrom(GameTestHelper helper) {
		Scene scene = prepare(helper, LIBRARY_TOWN);
		StoryLevel.PlacedPlot library = scene.plots(TownPlan.Use.LIBRARY).getFirst();
		ServerPlayer player = scene.player();
		helper.runAfterDelay(5, () -> {
			List<ChiseledBookShelfBlockEntity> shelves = new ArrayList<>();
			for (int[] at : Builder.bookcases(library.plot())) shelves.add((ChiseledBookShelfBlockEntity) scene.level().getBlockEntity(library.at(at[0], at[1], at[2])));
			List<ItemStack> books = shelves.stream().flatMap(s -> java.util.stream.IntStream.range(0, 6).mapToObj(s::getItem)).filter(b -> !b.isEmpty()).toList();
			check(books.size() >= 12, "Only " + books.size() + " books");
			check(books.stream().allMatch(b -> b.is(Items.WRITTEN_BOOK) && text(b).pages().size() > 1), "Empty books");

			ChiseledBookShelfBlockEntity shelf = shelves.stream().filter(s -> !s.isEmpty()).findFirst().orElseThrow();
			int slot = java.util.stream.IntStream.range(0, 6).filter(i -> !shelf.getItem(i).isEmpty()).findFirst().orElseThrow();
			BlockPos pos = shelf.getBlockPos();
			// Seen from in front of it, the first slot is on the upper left.
			Direction front = shelf.getBlockState().getValue(ChiseledBookShelfBlock.FACING), left = front.getClockWise();
			double aside = 0.5 - (slot % 3 + 0.5) / 3;
			Vec3 spot = Vec3.atCenterOf(pos).add(front.getStepX() * 0.5 + left.getStepX() * aside, slot < 3 ? 0.25 : -0.25, front.getStepZ() * 0.5 + left.getStepZ() * aside);
			stand(scene, pos.relative(front, 2).below());
			check(use(player, pos, front, spot) == InteractionResult.SUCCESS, "The book did not open");
			check(player.containerMenu instanceof LecternMenu menu && ItemStack.matches(menu.getBook(), shelf.getItem(slot)), "Another book opened");
			Set<Integer> known = StoryData.of(scene.level()).journal(player.getUUID()).knownEvents();
			check(!known.isEmpty() || text(shelf.getItem(slot)).title().raw().startsWith("Places"), "Nothing learned");
			check(!shelf.getItem(slot).isEmpty(), "Reading took the book");

			int owner = scene.place().site().civId(), before = Standing.of(player, owner);
			Villager keeper = scene.level().getEntitiesOfClass(Villager.class, new AABB(library.at(0, 1, 0)).inflate(6),
				v -> v.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)).stream().findFirst().orElseThrow(() -> new IllegalStateException("No keeper"));
			check(MobRoles.civilizationOf(keeper) == owner, "The keeper is from elsewhere");
			keeper.setNoAi(true);
			keeper.teleportTo(player.getX() + 1.5, player.getY(), player.getZ());
			((LecternMenu) player.containerMenu).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);
			check(shelf.getItem(slot).isEmpty() && player.getInventory().contains(b -> b.is(Items.WRITTEN_BOOK)), "The book was not taken");
			check(Standing.of(player, owner) < before, "Nobody minded the theft");

			UseEntityCallback.EVENT.invoker().interact(player, scene.level(), InteractionHand.MAIN_HAND, keeper, null);
			List<MerchantOffer> copies = keeper.getOffers().stream().filter(o -> Books.isOurs(o.getResult())).toList();
			check(copies.size() == 5, copies.size() + " copies for sale");
			check(text(copies.getFirst().getResult()).title().raw().equals("Annals of Goldenwood"), "The annals are not for sale");
			UseEntityCallback.EVENT.invoker().interact(player, scene.level(), InteractionHand.MAIN_HAND, keeper, null);
			check(keeper.getOffers().stream().filter(o -> Books.isOurs(o.getResult())).count() == 5, "Offers pile up");

			LecternBlockEntity hall = scene.lectern(TownPlan.Use.HALL);
			check(hall.hasBook() && Crime.isOwned(hall) && text(hall.getBook()).title().raw().equals("Annals of Goldenwood"), "No annals in the hall");
			// What burns down does not take the books with it.
			Aftermath.show(scene.level(), scene.story(), scene.place(), SiteFate.Kind.STANDING, SiteFate.Kind.RAVAGED);
			check(scene.level().getBlockState(library.at(0, 1, library.plot().depth() / 2)).isAir(), "The library was not harmed");
			check(scene.level().getBlockState(pos).is(Blocks.CHISELED_BOOKSHELF) && hall.hasBook() && scene.level().getBlockState(hall.getBlockPos()).is(Blocks.LECTERN), "The books are gone");
			scene.close();
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:books_ruin", maxTicks = 400)
	public void ruinsKeepTheirLastRecords(GameTestHelper helper) {
		Scene scene = prepare(helper, RUIN);
		ChestBlockEntity chest = (ChestBlockEntity) scene.level().getBlockEntity(Stores.hoardAt(scene.story(), scene.place()));
		check(java.util.stream.IntStream.range(0, chest.getContainerSize()).mapToObj(chest::getItem)
			.anyMatch(b -> Books.isOurs(b) && b.getHoverName().getString().equals("The Last Days of Silentdagger")), "No book in the ruin");
		scene.close();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:books_tower", maxTicks = 400)
	public void slabsTeachWhoeverSaysTheWords(GameTestHelper helper) {
		Scene scene = prepare(helper, TOWER);
		ServerPlayer player = scene.player();
		helper.runAfterDelay(5, () -> {
			LecternBlockEntity lectern = scene.lectern(TownPlan.Use.TOWER);
			check(lectern.hasBook() && text(lectern.getBook()).title().raw().startsWith("Notes of") && !Crime.isOwned(lectern), "No notes in the tower");
			check(!Books.teaches(lectern.getBook()), "The notes give away what the slab is for");
			Books.learn(scene.story(), player);
			check(!Necromancers.isNecromancer(player), "Learned from nothing");

			Artifact slab = scene.story().world().artifacts().stream().filter(a -> a.itemType().equals("slab")).findFirst().orElseThrow();
			ItemStack stack = Relics.create(scene.level(), slab, scene.story().history());
			check(Relics.idOf(stack) == slab.id() && Books.teaches(stack), "The slab is only a stone");
			Component last = text(stack).pages().getLast().raw();
			check(last.getSiblings().stream().anyMatch(c -> c.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run && run.command().equals("/df learn")), "No words to say");
			player.setItemInHand(InteractionHand.MAIN_HAND, stack);
			scene.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "df learn");
			check(Necromancers.isNecromancer(player), "Nothing learned");
			check(StoryData.of(scene.level()).deeds().stream().anyMatch(d -> d.kind() == Deed.Kind.LEARNED_SECRETS), "Not in the journal");
			scene.close();
			helper.succeed();
		});
	}
}
