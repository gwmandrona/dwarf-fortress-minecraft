package io.github.gwmandrona.dfworlds.trade;

import io.github.gwmandrona.dfworlds.alchemy.Samples;
import io.github.gwmandrona.dfworlds.blight.Growths;
import io.github.gwmandrona.dfworlds.blight.Neighbors;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.hunt.HuntersPage;
import io.github.gwmandrona.dfworlds.husbandry.Animals;
import io.github.gwmandrona.dfworlds.husbandry.Species;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.kitchen.Larder;
import io.github.gwmandrona.dfworlds.loot.Finder;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.rune.RubbingItem;
import io.github.gwmandrona.dfworlds.scar.ScarPlan;
import io.github.gwmandrona.dfworlds.smithing.Arsenal;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.story.Property;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

/** Buying and selling in the trading halls. Every price here comes from {@link Haggle}. */
public final class Deals {
	private static final int DAY = 24_000;
	/** Lots that players sold, for each town. Finds are always kept until the next new goods. */
	private static final int MOST_SOLD = 24;
	/** So many periods a town keeps what players sold it. */
	private static final int KEPT = 2;
	private static final double LEASH = 12;
	private static final int PRACTICE = 5, MOST_PRACTICE = 12;
	private static final int SCARCE = 3;
	/** Waxed hoods in a town near a cursed land. */
	private static final int HOODS = 3;

	/** One in so many of the things that a good smith made is of an alloy. */
	private static final int ALLOYED = 4;

	private Deals() {
	}

	// --- What there is ---------------------------------------------------------------------------------------------------

	/** Puts new goods on the shelves if it is time for that. */
	static Wares.Shelf shelf(Place place) {
		Wares wares = Wares.of(place.level());
		long period = Math.floorDiv(place.level().getDefaultClockTime(), (long) DAY * Stock.DAYS);
		Wares.Shelf before = wares.at(place.site());
		if (before != null && before.period() == period && before.hall() == place.hall()) {
			return before;
		}
		List<Wares.Lot> lots = new ArrayList<>();
		int next = before == null ? 0 : before.next();
		if (before != null) {
			for (Wares.Lot lot : before.lots()) {
				// A thing that history knows must not get lost on a shelf.
				if (lot.sold() != Wares.OWN && (Math.abs(period - lot.sold()) < KEPT || StoryModule.isRelic(lot.one()))) {
					lots.add(lot);
				}
			}
		}
		Random random = new Random(place.site() * 31L + period);
		for (Stock.Goods goods : Stock.roll(ScarPlan.cultureOf(place.race()), place.hall(), random)) {
			ItemStack one = make(place, goods, random);
			if (one.isEmpty()) {
				continue;
			}
			Ware ware = Appraisal.wareOf(one);
			int count = ware != null && supply(place, ware) == Haggle.Supply.SHORT ? (goods.count() + SCARCE - 1) / SCARCE : goods.count();
			String animal = goods.what().startsWith(Stock.ANIMAL) ? goods.what().substring(Stock.ANIMAL.length()) : "";
			lots.add(new Wares.Lot(next++, goods.stall(), one, count, animal, Wares.OWN));
		}
		if (place.story().place(place.site()).filter(town -> Neighbors.needsHoods(place.level(), town)).isPresent()) {
			lots.add(new Wares.Lot(next++, Stall.ARMS, new ItemStack(Growths.HOOD), HOODS, "", Wares.OWN));
		}
		Wares.Shelf shelf = new Wares.Shelf(period, place.hall(), next, List.copyOf(lots));
		wares.put(place.site(), shelf);
		return shelf;
	}

	/** One of these, or nothing if this version of Minecraft has no such thing. */
	private static ItemStack make(Place place, Stock.Goods goods, Random random) {
		ServerLevel level = place.level();
		String what = goods.what(), rest = what.substring(what.indexOf(':') + 1);
		if (what.startsWith(Stock.ANIMAL)) {
			return typeOf(rest).flatMap(SpawnEggItem::byId).map(ItemStack::new).orElse(ItemStack.EMPTY);
		}
		if (what.startsWith(Stock.FIND)) {
			BlockPos near = place.story().place(place.site()).map(town -> new BlockPos(town.centerX(), 0, town.centerZ())).orElse(BlockPos.ZERO);
			return Loot.stack(level, near, Finder.of(Tier.valueOf(rest), random), random).copyWithCount(1);
		}
		if (what.startsWith(Stock.BOOK)) {
			var spells = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(EnchantmentTags.TRADEABLE).stream().toList();
			var spell = spells.get(random.nextInt(spells.size()));
			return spell.is(EnchantmentTags.CURSE) ? ItemStack.EMPTY
				: EnchantmentHelper.createBook(new EnchantmentInstance(spell, 1 + random.nextInt(spell.value().getMaxLevel())));
		}
		if (what.startsWith(Stock.POTION)) {
			return BuiltInRegistries.POTION.get(Identifier.withDefaultNamespace(rest)).map(potion -> PotionContents.createItemStack(Items.POTION, potion)).orElse(ItemStack.EMPTY);
		}
		if (what.startsWith(Stock.HUNT)) {
			return HuntersPage.create(level, random);
		}
		if (what.startsWith(Stock.RUNE)) {
			return RubbingItem.create(level, random);
		}
		if (what.startsWith(Stock.MEAL)) {
			return Larder.of(level, place.race(), rest, random);
		}
		if (what.startsWith(Stock.BREW)) {
			return Samples.of(level, rest, random);
		}
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(what));
		ItemStack one = new ItemStack(item);
		if (goods.quality() != Quality.ORDINARY && one.isDamageableItem()) {
			Workmanship.mark(one, goods.quality(), "");
			// Large halls get alloys from far away, too.
			return random.nextInt(ALLOYED) == 0 ? Arsenal.ofSomeAlloy(level, one, random) : one;
		}
		return one;
	}

	private static Optional<EntityType<?>> typeOf(String animal) {
		return BuiltInRegistries.ENTITY_TYPE.get(Identifier.withDefaultNamespace(animal)).map(Holder::value);
	}

	private static Haggle.Supply supply(Place place, Ware ware) {
		return ware == null ? Haggle.Supply.USUAL : StoryModule.isShort(place.level(), place.site(), ware) ? Haggle.Supply.SHORT
			: StoryModule.hasPlenty(place.level(), place.site(), ware) ? Haggle.Supply.PLENTY : Haggle.Supply.USUAL;
	}

	private static double skill(ServerPlayer player) {
		return Math.min(1, PlayerSkills.of(player).level(Skill.APPRAISER) / (double) SkillLevels.LEGENDARY);
	}

	private static double ask(Place place, Wares.Lot lot, double skill) {
		double worth = lot.animal().isEmpty() ? Appraisal.of(place.level(), lot.one()).worth() : Worth.ofAnimal(lot.animal());
		return worth <= 0 ? 0 : Haggle.ask(worth, place.hall() ? lot.stall() : lot.stall() == Stall.ARMS ? Stall.ARMS : null, supply(place, Appraisal.wareOf(lot.one())), skill);
	}

	private static double bid(Place place, ItemStack stack, Appraisal.Value value, double skill) {
		return Haggle.bid(value.worth(), supply(place, Appraisal.wareOf(stack)), skill);
	}

	/** What a trader gives for all of this. */
	private static int pay(ServerPlayer player, Place place, double value, boolean isRare) {
		return isRare ? (int) (value + 1e-6) : Haggle.pay(value, Market.soldInHall(player, place.site()), place.hall());
	}

	/**
	 * Everything a player sees over the counter.
	 *
	 * @param trader the entity id of whoever they talk to, or -1 at a notice board
	 */
	public static TradePayloads.Show view(ServerPlayer player, Place place, int trader, Stall stall, String answer) {
		List<Notice> notices = NoticeBoard.at(place.level(), place.story(), place.site(), player);
		if (trader < 0) {
			return new TradePayloads.Show(-1, null, place.name(), "", answer, place.hall(), 0, List.of(), List.of(), List.of(), notices);
		}
		double skill = skill(player), discount = Jobs.discount(player, place.site()) * Property.discount(player, place.site());
		List<TradePayloads.Good> goods = new ArrayList<>();
		for (Wares.Lot lot : shelf(place).lots()) {
			double ask = ask(place, lot, skill) * discount;
			if (ask > 0) {
				goods.add(new TradePayloads.Good(lot.id(), lot.stall(), lot.one(), lot.count(), lot.animal().isEmpty() ? "" : nameOf(lot.animal()), ask));
			}
		}
		List<TradePayloads.Bid> bids = new ArrayList<>();
		Inventory things = player.getInventory();
		for (int slot = 0; slot < things.getContainerSize(); slot++) {
			ItemStack stack = things.getItem(slot);
			if (!stack.isEmpty()) {
				Appraisal.Value value = Appraisal.of(place.level(), stack);
				bids.add(new TradePayloads.Bid(slot, bid(place, stack, value, skill), value.isRare(), value.isDear(), value.refusal()));
			}
		}
		List<TradePayloads.Beast> beasts = new ArrayList<>();
		for (Mob beast : beastsOf(player)) {
			beasts.add(new TradePayloads.Beast(beast.getId(), nameOf(kindOf(beast)), beast.hasCustomName() ? beast.getCustomName().getString() : "", payFor(player, place, beast)));
		}
		return new TradePayloads.Show(trader, stall, place.name(), note(place), answer, place.hall(), Market.soldInHall(player, place.site()), goods, bids, beasts, notices);
	}

	private static String note(Place place) {
		for (Ware ware : Ware.values()) {
			switch (supply(place, ware)) {
				case SHORT -> {
					return "The town is short of " + ware.word() + " and pays well for it.";
				}
				case PLENTY -> {
					return "There is more than enough " + ware.word() + " here, so it is cheap.";
				}
				default -> {
				}
			}
		}
		return "";
	}

	// --- Trading ---------------------------------------------------------------------------------------------------------

	/** Does what the player asked for. Nothing in it is certain, because it comes from the client. @return what the trader says */
	public static String act(ServerPlayer player, Place place, TradePayloads.Act act) {
		return switch (act.deal()) {
			case BUY -> buy(player, place, act.id(), act.count(), act.price());
			case SELL -> sell(player, place, act.id(), act.count(), act.price());
			case SELL_BEAST -> sellBeast(player, place, act.id(), act.price());
			case PROMISE -> {
				String told = NoticeBoard.accept(player, place.story(), place.site(), act.notice());
				yield told == null ? "That is no longer needed." : told;
			}
		};
	}

	static String buy(ServerPlayer player, Place place, int id, int count, int price) {
		Wares.Lot lot = shelf(place).lots().stream().filter(l -> l.id() == id).findFirst().orElse(null);
		if (lot == null || count < 1 || count > lot.count()) {
			return "Somebody was faster than you.";
		}
		double ask = ask(place, lot, skill(player)) * Jobs.discount(player, place.site()) * Property.discount(player, place.site());
		int cost = Haggle.cost(ask, count);
		if (ask <= 0 || cost != price) {
			return "The price has just changed.";
		}
		if (!Money.has(player, cost)) {
			return "You cannot pay for that.";
		}
		if (!lot.animal().isEmpty()) {
			for (int i = 0; i < count; i++) {
				if (!deliver(player, lot.animal())) {
					// Minecraft does not want this animal here.
					return "It will not come out of its pen today.";
				}
				Money.take(player, Haggle.cost(ask, i + 1) - Haggle.cost(ask, i));
				Wares.of(place.level()).take(place.site(), lot, 1);
			}
		} else {
			Money.take(player, cost);
			Wares.of(place.level()).take(place.site(), lot, count);
			for (int left = count; left > 0; left -= lot.one().getMaxStackSize()) {
				ItemStack stack = lot.one().copyWithCount(Math.min(left, lot.one().getMaxStackSize()));
				if (!player.addItem(stack)) {
					player.spawnAtLocation(player.level(), stack);
				}
			}
		}
		finish(player, cost);
		return "Sold, for " + Coins.words(cost) + ".";
	}

	/** Brings an animal on a lead. False if there is no such animal. */
	private static boolean deliver(ServerPlayer player, String animal) {
		ServerLevel level = player.level();
		BlockPos pos = player.blockPosition();
		Entity made = typeOf(animal).map(type -> (Entity) type.create(level, null, pos, EntitySpawnReason.EVENT, false, false)).orElse(null);
		if (!(made instanceof Mob mob)) {
			return false;
		}
		mob.setBaby(false);
		mob.setPersistenceRequired();
		if (mob instanceof TamableAnimal pet) {
			pet.tame(player);
		} else if (mob instanceof AbstractHorse horse) {
			horse.setOwner(player);
			horse.setTamed(true);
		}
		if (!level.addFreshEntity(mob)) {
			return false;
		}
		mob.setLeashedTo(player, true);
		return true;
	}

	static String sell(ServerPlayer player, Place place, int slot, int count, int price) {
		Inventory things = player.getInventory();
		ItemStack stack = slot < 0 || slot >= things.getContainerSize() ? ItemStack.EMPTY : things.getItem(slot);
		if (stack.isEmpty() || count < 1 || count > stack.getCount()) {
			return "You do not have that any more.";
		}
		Appraisal.Value value = Appraisal.of(place.level(), stack);
		if (value.worth() <= 0) {
			return value.refusal();
		}
		int pay = pay(player, place, bid(place, stack, value, skill(player)) * count, value.isRare());
		if (pay != price) {
			return "The price has just changed.";
		}
		if (pay == 0) {
			return "That is not worth a single copper to me.";
		}
		ItemStack sold = things.removeItem(slot, count);
		Money.give(player, pay);
		Progress.did(player, Milestone.SOLD_SOMETHING);
		if (!value.isRare()) {
			Market.earnedInHall(player, place.site(), pay);
		}
		put(place, sold, value);
		finish(player, pay);
		return "Here are " + Coins.words(pay) + ".";
	}

	/** Whatever a player sold can be bought back for a while. */
	private static void put(Place place, ItemStack sold, Appraisal.Value value) {
		Wares.Shelf shelf = shelf(place);
		List<Wares.Lot> lots = new ArrayList<>(shelf.lots());
		ItemStack one = sold.copyWithCount(1);
		int next = shelf.next();
		int same = -1;
		for (int i = 0; i < lots.size() && same < 0; i++) {
			if (lots.get(i).animal().isEmpty() && ItemStack.isSameItemSameComponents(lots.get(i).one(), one)) {
				same = i;
			}
		}
		if (same >= 0) {
			Wares.Lot lot = lots.get(same);
			lots.set(same, new Wares.Lot(lot.id(), lot.stall(), lot.one(), Math.min(9999, lot.count() + sold.getCount()), "", lot.sold()));
		} else {
			lots.add(new Wares.Lot(next++, Appraisal.stallOf(one, value), one, sold.getCount(), "", shelf.period()));
		}
		List<Wares.Lot> bought = lots.stream().filter(l -> l.sold() != Wares.OWN && !Appraisal.of(place.level(), l.one()).isRare()).toList();
		lots.removeAll(bought.subList(0, Math.max(0, bought.size() - MOST_SOLD)));
		Wares.of(place.level()).put(place.site(), new Wares.Shelf(shelf.period(), shelf.hall(), next, List.copyOf(lots)));
	}

	// --- Animals ---------------------------------------------------------------------------------------------------------

	/** Those that the player leads, or that were trained to follow. */
	private static List<Mob> beastsOf(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(LEASH), mob -> mob.isAlive() && !mob.isPassenger() && !mob.isVehicle()
			&& (mob instanceof Leashable led && led.getLeashHolder() == player || Animals.follows(mob, player))
			&& !(mob instanceof TamableAnimal pet && pet.isTame() && !pet.isOwnedBy(player)) && Worth.ofAnimal(kindOf(mob)) > 0);
	}

	private static String kindOf(Mob mob) {
		Species species = Animals.speciesOf(mob);
		return species != null ? species.name().toLowerCase(Locale.ROOT) : BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
	}

	private static String nameOf(String kind) {
		String words = kind.replace('_', ' ');
		return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
	}

	private static int payFor(ServerPlayer player, Place place, Mob beast) {
		double worth = Worth.ofAnimal(kindOf(beast)) * (beast.isBaby() ? 0.5 : 1);
		return pay(player, place, Haggle.bid(worth, Haggle.Supply.USUAL, skill(player)), false);
	}

	static String sellBeast(ServerPlayer player, Place place, int id, int price) {
		Mob beast = beastsOf(player).stream().filter(b -> b.getId() == id).findFirst().orElse(null);
		if (beast == null) {
			return "Bring it closer, on a lead.";
		}
		int pay = payFor(player, place, beast);
		if (pay != price) {
			return "The price has just changed.";
		}
		if (pay == 0) {
			return "I have enough of those for today.";
		}
		if (beast instanceof AbstractChestedHorse carrier && carrier.hasChest()) {
			return "Unload it first.";
		}
		if (beast instanceof Leashable led && led.isLeashed()) {
			led.dropLeash();
		}
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			beast.spawnAtLocation(player.level(), beast.getItemBySlot(slot));
		}
		beast.discard();
		Money.give(player, pay);
		Progress.did(player, Milestone.SOLD_SOMETHING);
		Market.earnedInHall(player, place.site(), pay);
		finish(player, pay);
		return "I will look after it. Here are " + Coins.words(pay) + ".";
	}

	private static void finish(ServerPlayer player, int copper) {
		PlayerSkills.practice(player, Skill.APPRAISER, 1 + Math.min(MOST_PRACTICE, copper / PRACTICE));
		player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.5F, 1);
	}
}
