package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.alchemy.Samples;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.fighting.ManualItem;
import io.github.gwmandrona.dfworlds.kitchen.CooksPage;
import io.github.gwmandrona.dfworlds.lore.Book;
import io.github.gwmandrona.dfworlds.lore.Library;
import io.github.gwmandrona.dfworlds.lore.Scribe;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.rune.RubbingItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Books where people keep them: in libraries, on lecterns in halls, in ruins, and in the towers of necromancers. */
final class Shelves {
	private static final int PER_SHELF = 6;
	private static final int COPIES = 3;

	private Shelves() {}

	static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer reader) || player.isSpectator() || player.isShiftKeyDown()) return InteractionResult.PASS;
			return read(reader, hit) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer visitor && hand == InteractionHand.MAIN_HAND && entity instanceof Villager villager) stock(visitor, villager);
			return InteractionResult.PASS;
		});
	}

	/** Opens a book of a town where it stands. A player's own shelves and lecterns work as always. */
	private static boolean read(ServerPlayer player, BlockHitResult hit) {
		BlockEntity block = player.level().getBlockEntity(hit.getBlockPos());
		if (block instanceof LecternBlockEntity lectern && lectern.hasBook()) {
			if (Crime.isOwned(block)) ReadingMenu.open(player, block, 0);
			else Books.opened(player, lectern.getBook());
			return Crime.isOwned(block);
		}
		if (!(block instanceof ChiseledBookShelfBlockEntity shelf) || !Crime.isOwned(block)) return false;
		BlockState state = shelf.getBlockState();
		if (!(state.getBlock() instanceof ChiseledBookShelfBlock kind)) return false;
		OptionalInt slot = kind.getHitSlot(hit, state.getValue(ChiseledBookShelfBlock.FACING));
		if (slot.isEmpty() || shelf.getItem(slot.getAsInt()).isEmpty()) return false;
		ReadingMenu.open(player, block, slot.getAsInt());
		return true;
	}

	/** Call once, when a player first comes to a place. */
	static void fill(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		Site site = place.site();
		Library library = story.history().library();
		int owner = Goods.civilizationOf(story.history(), site);
		if (place.plan().fate().kind() != SiteFate.Kind.STANDING) {
			Container hoard = null;
			for (Book book : library.remains(site)) {
				if (hoard == null) hoard = Stores.chest(level, Stores.hoardAt(story, place));
				if (hoard != null) Stores.put(hoard, Books.create(book));
			}
			// Whoever kept books often kept a recipe too.
			if (hoard != null) Stores.put(hoard, Samples.of(level, Samples.PAGE, new Random(site.id() * 613L)));
			if (hoard != null) for (ItemStack manual : ManualItem.perhaps(level, new Random(site.id() * 877L), 3)) Stores.put(hoard, manual);
			if (hoard != null) Stores.put(hoard, RubbingItem.create(level, new Random(site.id() * 617L)));
			if (hoard != null) Stores.put(hoard, CooksPage.create(level, new Random(site.id() * 619L)));
			return;
		}
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(site.id());
		List<LecternBlockEntity> lecterns = new ArrayList<>();
		for (TownPlan.Use use : List.of(TownPlan.Use.TOWER, TownPlan.Use.HALL)) {
			// Towers first, because that is where a necromancer reads.
			plots.stream().filter(p -> p.plot().use() == use).forEach(p -> lecternOf(level, p).ifPresent(lecterns::add));
		}
		Optional<ItemStack> secrets = site.type().contains("tower") ? secrets(level, story, site) : Optional.empty();
		if (secrets.isPresent()) {
			// Whoever finds it can have it. Its owner calls no guards.
			if (lecterns.isEmpty()) Stores.put(Stores.chest(level, Stores.hoardAt(story, place)), secrets.get());
			else open(level, lecterns.removeFirst(), secrets.get(), -1);
		}
		List<Book> records = lecterns.isEmpty() ? List.of() : library.records(site);
		for (int i = 0; i < lecterns.size() && !records.isEmpty(); i++) open(level, lecterns.get(i), Books.create(records.get(i % records.size())), owner);
		for (StoryLevel.PlacedPlot placed : plots) {
			if (placed.plot().use() == TownPlan.Use.LIBRARY) furnish(level, story, placed, owner, library.shelves(site));
		}
	}

	private static Optional<LecternBlockEntity> lecternOf(ServerLevel level, StoryLevel.PlacedPlot placed) {
		return Builder.lectern(placed.plot()).map(at -> level.getBlockEntity(placed.at(at[0], at[1], at[2])))
			.filter(LecternBlockEntity.class::isInstance).map(LecternBlockEntity.class::cast);
	}

	private static void open(ServerLevel level, LecternBlockEntity lectern, ItemStack book, int owner) {
		lectern.setBook(book);
		LecternBlock.resetBookState(null, level, lectern.getBlockPos(), lectern.getBlockState(), true);
		if (owner >= 0) Crime.markOwned(lectern, owner);
	}

	/** What lies open in a necromancer's tower: a slab or book that was left there, or else their own writings. */
	private static Optional<ItemStack> secrets(ServerLevel level, StoryLevel story, Site tower) {
		Scribe scribe = story.history().library().scribe();
		Optional<Artifact> left = story.world().artifacts().stream().filter(a -> a.siteId() == tower.id() && a.holderId() < 0 && scribe.teaches(a)).findFirst();
		left.ifPresent(a -> StoryModule.livingOf(level).ifPresent(living -> living.upkeep().placed(a.id())));
		return left.map(a -> Relics.create(level, a, story.history())).or(() -> scribe.notes(tower).map(Books::create));
	}

	private static void furnish(ServerLevel level, StoryLevel story, StoryLevel.PlacedPlot placed, int owner, List<Book> books) {
		List<ChiseledBookShelfBlockEntity> cases = new ArrayList<>();
		for (int[] at : Builder.bookcases(placed.plot())) {
			if (level.getBlockEntity(placed.at(at[0], at[1], at[2])) instanceof ChiseledBookShelfBlockEntity shelf) cases.add(shelf);
		}
		if (cases.isEmpty()) return;
		// Spread over all of them, with gaps, like shelves that are in use.
		Random random = new Random(placed.place().site().id() * 31L);
		List<int[]> free = new ArrayList<>();
		for (int i = 0; i < cases.size(); i++) for (int slot = 0; slot < PER_SHELF; slot++) free.add(new int[] {i, slot});
		Collections.shuffle(free, random);
		for (int i = 0; i < Math.min(books.size(), free.size()); i++) cases.get(free.get(i)[0]).setItem(free.get(i)[1], Books.create(books.get(i)));
		cases.forEach(shelf -> Crime.markOwned(shelf, owner));
		if (Goods.peopleOf(story.history(), placed.place().site()).equals("GOBLIN")) return;
		Stores.staff(level, story, placed, VillagerProfession.LIBRARIAN);
	}

	/** The books belong to whoever holds the town, like the goods in its shops. */
	static void handOver(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, int owner) {
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			lecternOf(level, placed).filter(Crime::isOwned).ifPresent(lectern -> Crime.markOwned(lectern, owner));
			for (int[] at : Builder.bookcases(placed.plot())) {
				if (level.getBlockEntity(placed.at(at[0], at[1], at[2])) instanceof ChiseledBookShelfBlockEntity shelf) Crime.markOwned(shelf, owner);
			}
		}
	}

	/** The keeper of a library sells copies, the town's records up to this very year among them. */
	private static void stock(ServerPlayer player, Villager keeper) {
		if (keeper.isBaby() || !keeper.entityTags().contains(Stores.STAFF_TAG) || !keeper.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)) return;
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		StoryLevel.PlacedSite place = story == null ? null : story.placeAt(keeper.getBlockX(), keeper.getBlockZ()).orElse(null);
		if (place == null || place.plan().fate().kind() != SiteFate.Kind.STANDING) return;
		List<ItemStack> now = story.history().library().onSale(place.site()).stream().map(Books::create).toList();
		keeper.getOffers().removeIf(o -> Books.isOurs(o.getResult()) && now.stream().noneMatch(book -> ItemStack.isSameItemSameComponents(book, o.getResult())));
		for (ItemStack book : now) {
			if (keeper.getOffers().stream().anyMatch(o -> ItemStack.isSameItemSameComponents(book, o.getResult()))) continue;
			keeper.getOffers().add(new MerchantOffer(Market.cost(Coins.silver(Prices.BOOK)), Optional.of(new ItemCost(Items.BOOK)), book, COPIES, 2, 0));
		}
	}
}
