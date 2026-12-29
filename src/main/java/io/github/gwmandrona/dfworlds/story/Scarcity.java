package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * What players notice when a town runs short of something, and what they can do about it: sell it what it lacks, prop up its
 * mine or free its road. What is short, and why, is decided in the history by {@code Markets}.
 */
public final class Scarcity {
	/** Starts the id of every reply about it. */
	private static final String WANT = "want.";
	private static final String ASK = WANT + "ask", GIVE = WANT + "give", GIVE_NOW = WANT + "give_now:", TIMBER = WANT + "timber", PLEDGE = WANT + "pledge";
	/** Asks for old stories, as the reply does that {@link #ASK} takes the place of. */
	static final String PLACE = WANT + "place";
	/** So much of each is worth a silver coin: about what a trader elsewhere asks for it, and half as much again. */
	private static final int FOOD_PER_SILVER = 20, METAL_PER_SILVER = 4, LOGS_PER_SILVER = 6;
	/** For whoever drove the bandits off, on top of what those had with them. */
	private static final int ROAD_PAY = Prices.ROAD;
	/** What a people thinks of whoever ends a shortage. Whoever brings a part of it earns a part. */
	private static final int THANKS = 12;
	/** The smallest delivery, as a share of all that is needed. */
	private static final int SMALLEST = 10;
	/** Part of the price that nobody has to pay at a festival. */
	private static final int HOLIDAY = 5;
	/** Seasons for which a town waits for someone who promised to help. */
	private static final int PATIENCE = 4;
	/** World tiles that word travels, and towns in need that a player hears of before they have seen to one. */
	private static final int HEARSAY = 12, MOST_HEARD = 2;
	/** Things that fill a stomach, but that nobody would thank you for. */
	private static final Set<Item> UNFIT = Set.of(Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.POISONOUS_POTATO, Items.PUFFERFISH, Items.SUSPICIOUS_STEW,
		Items.CHORUS_FRUIT, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE, Items.GOLDEN_CARROT);

	/** What a player would hand over. */
	private record Load(List<ItemStack> items, int amount) {
		String describe() {
			List<String> parts = items.stream().map(s -> Purse.describe(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount())).toList();
			return parts.size() == 1 ? parts.getFirst() : String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
		}
	}

	private final LivingWorld living;
	private final ServerLevel level;
	private final ScarcityData data;

	Scarcity(LivingWorld living, ServerLevel level, ScarcityData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	// --- While time passes -------------------------------------------------------------------------------------------------

	/** Call only while nothing is being written into history. */
	void tick() {
		if (level.getGameTime() % 100 != 0) return;
		for (ScarcityData.Pledge pledge : data.pledges()) {
			if (pledge.owed() > 0 || pledge.season() + PATIENCE > living.seasons()) continue;
			data.remove(pledge);
			tell(pledge, living.story().history().siteName(pledge.site()) + " does not count on your help any more.");
		}
		StoryData told = StoryData.of(level);
		for (Shortage shortage : living.shortages().values()) {
			if (!shortage.hasCamp() || !told.isGone(shortage.chief())) continue;
			String killer = told.deeds().stream().filter(d -> d.kind() == Deed.Kind.SLEW && d.subjectId() == shortage.chief()).map(Deed::player).findFirst().orElse("");
			living.clearRoad(shortage.chief(), killer);
			return;
		}
	}

	/** Tells players about the towns they gave their word to. */
	void concluded(List<HistoricalEvent> events) {
		for (HistoricalEvent event : events) {
			if (!event.isType(Events.RELIEVED)) continue;
			int site = History.id(event, History.SITE);
			String town = living.story().history().siteName(site), hero = History.text(event, Events.PLAYER), how = History.text(event, "how");
			ServerPlayer player = helper(hero, site);
			if (player != null && how.equals("road")) {
				data.put(new ScarcityData.Pledge(player.getUUID(), site, Ware.valueOf(History.text(event, "ware")), living.seasons(), ROAD_PAY));
				player.sendSystemMessage(Component.literal("The road to " + town + " is free. They will want to thank you.").withStyle(ChatFormatting.GOLD));
			}
			for (ScarcityData.Pledge pledge : data.pledges()) {
				if (pledge.site() != site || pledge.owed() > 0) continue;
				data.remove(pledge);
				if (player == null || !player.getUUID().equals(pledge.player())) tell(pledge, Names.sentences(town + " has enough " + pledge.ware().word() + " again. Your promise is no longer needed."));
			}
		}
	}

	/** Whoever goes by this name, and rather someone who promised to help this town. */
	private ServerPlayer helper(String name, int site) {
		return level.getServer().getPlayerList().getPlayers().stream().filter(p -> Legends.nameOf(p).equals(name))
			.min(Comparator.comparing((ServerPlayer p) -> pledgeOf(p, site).isEmpty())).orElse(null);
	}

	private void tell(ScarcityData.Pledge pledge, String words) {
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(pledge.player());
		if (player != null) player.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.GRAY));
	}

	/** What a player promised to see to should still be there when they get to it. */
	void shield(Set<Integer> sites, Set<Integer> figures) {
		for (ScarcityData.Pledge pledge : data.pledges()) {
			if (pledge.owed() > 0) continue;
			sites.add(pledge.site());
			living.shortageAt(pledge.site()).filter(Shortage::hasCamp).ifPresent(s -> {
				sites.add(s.culprit());
				figures.add(s.chief());
			});
		}
	}

	/** Lets the square and the shops of a town show what it lacks. */
	void update(StoryLevel story, StoryLevel.PlacedSite place) {
		int site = place.site().id();
		boolean stands = place.plan().fate().kind() == SiteFate.Kind.STANDING && StoryData.of(level).founding(site).isEmpty();
		String look = !stands || !level.getGameRules().get(HistoryRules.CHANGE_SEEN_TOWNS) ? ""
			: living.shortageAt(site).map(s -> Stalls.lookOf(s.ware(), false)).or(() -> living.plentyAt(site).map(p -> Stalls.lookOf(p.ware(), true))).orElse("");
		ScarcityData.Street now = data.street(site);
		if (!now.look().equals(look)) data.show(site, Stalls.change(level, story, place, now, look));
	}

	// --- Prices ------------------------------------------------------------------------------------------------------------

	/** What someone who trades here asks and pays, after every discount. */
	public static void price(Entity trader, Iterable<MerchantOffer> offers) {
		if (!(trader.level() instanceof ServerLevel level)) return;
		LivingWorld living = StoryModule.livingOf(level).orElse(null);
		StoryLevel.PlacedSite place = living == null ? null : living.story().placeAt(trader.getBlockX(), trader.getBlockZ()).orElse(null);
		if (place != null) living.scarcity().price(offers, place.site().id(), place.site().id());
	}

	/**
	 * @param here where the goods change hands
	 * @param home where those go that the trader buys
	 */
	void price(Iterable<MerchantOffer> offers, int here, int home) {
		for (MerchantOffer offer : offers) {
			Ware sold = Stalls.wareOf(offer.getResult()), bought = Stalls.wareOf(offer.getBaseCostA());
			int count = offer.getBaseCostA().getCount();
			if (sold != null) {
				if (isShort(here, sold)) offer.addToSpecialPriceDiff(count);
				else if (living.festivities().at(here).isPresent()) offer.addToSpecialPriceDiff(-Math.max(count / HOLIDAY, count > 1 ? 1 : 0));
				else if (hasPlenty(here, sold)) offer.addToSpecialPriceDiff(-count / 3);
			} else if (bought != null && Mint.isCoin(offer.getResult())) {
				if (isShort(home, bought)) offer.addToSpecialPriceDiff(-count / 2);
				else if (hasPlenty(home, bought)) offer.addToSpecialPriceDiff(count / 2);
			}
		}
	}

	boolean isShort(int site, Ware ware) { return living.shortageAt(site).filter(s -> s.ware() == ware).isPresent(); }

	boolean hasPlenty(int site, Ware ware) { return living.plentyAt(site).filter(p -> p.ware() == ware).isPresent(); }

	// --- What people say -----------------------------------------------------------------------------------------------------

	/** For the moment a player arrives. */
	Optional<String> subtitle(int site) {
		return living.shortageAt(site).map(s -> Names.sentences(s.ware().word() + " is dear here. Ask anyone why."))
			.or(() -> living.plentyAt(site).map(p -> Names.sentences(p.ware().word() + " has never been this cheap here.")));
	}

	/** Every other person speaks of it, and tomorrow the others. */
	Optional<String> gossip(int site, HistoricalFigure speaker) {
		if (Math.floorMod(level.getGameTime() / 24_000 + speaker.id(), 2) != 0) return Optional.empty();
		return living.shortageAt(site).map(Want::grumble).or(() -> living.plentyAt(site).map(Want::boast));
	}

	/** The event that tells how the present shortage of a town began. */
	private Optional<HistoricalEvent> beginning(int site) {
		return living.shortageAt(site).flatMap(s -> living.since().reversed().stream().filter(e -> e.isType(Events.SHORTAGE) && History.id(e, History.SITE) == site).findFirst());
	}

	/** Whoever sees or hears that a town is in need can look it up from then on. */
	void learn(ServerPlayer player, int site) {
		StoryData told = StoryData.of(level);
		beginning(site).ifPresent(e -> {
			if (told.journal(player.getUUID()).knownEvents().add(e.id())) told.setDirty();
		});
	}

	private boolean isKnown(ServerPlayer player, int site) {
		return beginning(site).filter(e -> StoryData.of(level).journal(player.getUUID()).knownEvents().contains(e.id())).isPresent();
	}

	/** A town nearby that a player has not heard of and that would pay for help. */
	Optional<String> hearsay(ServerPlayer player, int home) {
		StoryLevel story = living.story();
		Site town = story.history().site(home).orElse(null);
		if (town == null || living.shortages().keySet().stream().filter(id -> isKnown(player, id)).count() >= MOST_HEARD) return Optional.empty();
		return living.shortages().values().stream().filter(s -> s.siteId() != home && story.place(s.siteId()).isPresent() && !isKnown(player, s.siteId()))
			.filter(s -> Ambitions.distance(story.history().site(s.siteId()).orElseThrow(), town) <= HEARSAY)
			.min(Comparator.comparingInt((Shortage s) -> Ambitions.distance(story.history().site(s.siteId()).orElseThrow(), town)).thenComparingInt(Shortage::siteId))
			.map(s -> {
				learn(player, s.siteId());
				EverydaySkills.heardSomethingNew(player);
				return Want.hearsay(story.history(), s) + " It is " + wayTo(player, s.siteId()) + ".";
			});
	}

	private String wayTo(ServerPlayer player, int site) {
		return living.story().place(site).map(p -> Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse("");
	}

	/** Takes the place of the old stories in a town that has more pressing matters. */
	List<TalkView.Reply> with(int site, List<TalkView.Reply> replies, String stories) {
		Shortage shortage = living.shortageAt(site).orElse(null);
		return shortage == null ? replies : replies.stream().map(r -> r.id().equals(stories) ? new TalkView.Reply(ASK, Want.question(shortage)) : r).toList();
	}

	/** Null if the reply is about something else. The id comes from the client, so nothing about it is certain. */
	Answer answer(ServerPlayer player, HistoricalFigure speaker, int home, String id) {
		if (!id.startsWith(WANT)) return null;
		living.catchUp();
		Shortage shortage = living.shortageAt(home).orElse(null);
		if (shortage == null) return new Answer("We have all we need again. Thank you for asking.", null);
		learn(player, home);
		if (id.equals(PLEDGE)) return pledge(player, shortage);
		if (id.equals(TIMBER) && shortage.isOwnMine()) return prop(player, speaker, shortage);
		if (id.equals(GIVE)) return offer(player, shortage);
		if (id.startsWith(GIVE_NOW)) return take(player, speaker, shortage, id.substring(GIVE_NOW.length()));
		return new Answer(Want.why(living.story().history(), shortage) + living.festivities().calledOff(home) + " " + plea(shortage), replies(player, shortage));
	}

	static String plea(Shortage s) {
		if (s.ware() == Ware.FOOD) {
			return "Bring us anything fit to eat, or wheat and hay. " + loaves(s.left()) + " would see us through, and we pay a silver coin for every four.";
		}
		return "Bring us bars of iron, copper, tin, bronze or steel. " + bars(s.left()) + " would do, and we pay a silver coin for every two." + (s.isOwnMine() ? " Or bring " + Shortage.TIMBER + " logs, and we prop up the mine." : "");
	}

	private static String loaves(int points) { return points <= 5 ? "One loaf of bread" : (points + 4) / 5 + " loaves of bread"; }

	private static String bars(int points) { return points <= 2 ? "One iron bar" : (points + 1) / 2 + " iron bars"; }

	private List<TalkView.Reply> replies(ServerPlayer player, Shortage shortage) {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (load(player, shortage).amount() > 0) replies.add(new TalkView.Reply(GIVE, "I have some " + shortage.ware().word() + " with me."));
		if (shortage.isOwnMine() && logs(player) >= Shortage.TIMBER) replies.add(new TalkView.Reply(TIMBER, "Here is the timber. (" + Shortage.TIMBER + " logs)"));
		if (pledgeOf(player, shortage.siteId()).isEmpty()) {
			replies.add(new TalkView.Reply(PLEDGE, shortage.hasCamp() ? "I will see to those bandits." : "I will see what I can do."));
		}
		replies.add(new TalkView.Reply(PLACE, "Tell me about this place."));
		replies.add(new TalkView.Reply(PersonalTalk.BACK, "Let us talk of something else."));
		return replies;
	}

	private Optional<ScarcityData.Pledge> pledgeOf(ServerPlayer player, int site) {
		return data.pledges().stream().filter(p -> p.player().equals(player.getUUID()) && p.site() == site && p.owed() == 0).findFirst();
	}

	private Answer pledge(ServerPlayer player, Shortage shortage) {
		if (pledgeOf(player, shortage.siteId()).isEmpty()) {
			data.put(new ScarcityData.Pledge(player.getUUID(), shortage.siteId(), shortage.ware(), living.seasons(), 0));
		}
		if (!shortage.hasCamp()) return new Answer("Then we will hold out until you come back. " + plea(shortage), null);
		StoryLevel story = living.story();
		StoryLevel.PlacedSite camp = story.place(shortage.culprit()).orElse(null);
		if (camp == null) return new Answer("Then we will wait for you.", null);
		StoryData told = StoryData.of(level);
		StoryData.Journal journal = told.journal(player.getUUID());
		boolean marked = !journal.rumors().containsKey(shortage.culprit()) && new Rumors(story.history(), story.questMaker(), told.deeds()).about(shortage.culprit())
			.filter(r -> RumorMarks.add(player, journal, camp, r)).isPresent();
		told.setDirty();
		return new Answer("You would do that for us? Their camp is " + wayTo(player, shortage.culprit()) + "." + (marked ? " I will mark it on your map." : "")
			+ " They follow " + Names.title(story.history().figureName(shortage.chief())) + ". That is the one who has to go.", null);
	}

	// --- What players bring ----------------------------------------------------------------------------------------------------

	/** What one of these is worth to a town that lacks this. */
	private static int worth(Ware ware, ItemStack stack) {
		// Things with a name of their own are keepsakes.
		if (stack.isEmpty() || stack.has(DataComponents.CUSTOM_NAME) || stack.isEnchanted()) return 0;
		if (ware == Ware.METAL) return Ware.metalIn(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
		if (stack.is(Items.HAY_BLOCK)) return 18;
		if (stack.is(Items.WHEAT)) return 2;
		FoodProperties food = stack.get(DataComponents.FOOD);
		return food == null || UNFIT.contains(stack.getItem()) ? 0 : food.nutrition();
	}

	/** What a player has with them for this town, the plainest things first, and no more than it needs. */
	private static Load load(ServerPlayer player, Shortage shortage) {
		List<ItemStack> kinds = new ArrayList<>();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (worth(shortage.ware(), stack) > 0 && kinds.stream().noneMatch(k -> k.is(stack.getItem()))) kinds.add(stack);
		}
		kinds.sort(Comparator.comparingInt(k -> worth(shortage.ware(), k)));
		List<ItemStack> items = new ArrayList<>();
		int amount = 0;
		for (ItemStack kind : kinds) {
			int each = worth(shortage.ware(), kind), missing = shortage.left() - amount;
			int count = Math.min(Purse.count(player, kind.getItem()), (missing + each - 1) / each);
			if (missing <= 0 || count <= 0) continue;
			items.add(new ItemStack(kind.getItem(), count));
			amount += count * each;
		}
		return new Load(items, amount);
	}

	/** Bought by the town, and shared like anything else. */
	void helped(ServerPlayer player, int site, ItemStack kind, int count) {
		living.shortageAt(site).ifPresent(shortage -> {
			int amount = Math.min(shortage.left(), worth(shortage.ware(), kind) * count);
			if (amount > 0) living.bring(site, amount, Legends.nameOf(player));
		});
	}

	private static int perSilver(Ware ware) { return ware == Ware.FOOD ? FOOD_PER_SILVER : METAL_PER_SILVER; }

	/** Never takes anything before the player has seen what. */
	private Answer offer(ServerPlayer player, Shortage shortage) {
		Load load = load(player, shortage);
		int least = Math.min(shortage.left(), Math.ceilDiv(shortage.need(), SMALLEST));
		if (load.amount() < least) {
			return new Answer("That is kind, but it would not go round. Bring at least " + lower(shortage.ware() == Ware.FOOD ? loaves(least) : bars(least)) + ", or as much of something else.", replies(player, shortage));
		}
		int pay = load.amount() / perSilver(shortage.ware());
		return new Answer("You have " + load.describe() + ". For that we can pay " + Coins.silverWords(pay) + ". Will you leave it with us?",
			List.of(new TalkView.Reply(GIVE_NOW + load.amount(), "It is yours."), new TalkView.Reply(ASK, "I will keep it for now.")));
	}

	private static String lower(String words) { return words.substring(0, 1).toLowerCase(Locale.ROOT) + words.substring(1); }

	private Answer take(ServerPlayer player, HistoricalFigure speaker, Shortage shortage, String shown) {
		Load load = load(player, shortage);
		// Something changed since they looked.
		if (!shown.equals(String.valueOf(load.amount())) || load.amount() < Math.min(shortage.left(), Math.ceilDiv(shortage.need(), SMALLEST))) return offer(player, shortage);
		for (ItemStack stack : load.items()) Purse.take(player, stack.getItem(), stack.getCount());
		int before = shortage.need() - shortage.left(), after = Math.min(shortage.need(), before + load.amount());
		living.bring(shortage.siteId(), load.amount(), Legends.nameOf(player));
		// So that their next question is not about what just ended.
		living.catchUp();
		boolean enough = after == shortage.need();
		reward(player, speaker, shortage, load.amount() / perSilver(shortage.ware()), THANKS * after / shortage.need() - THANKS * before / shortage.need(), enough);
		return new Answer(enough ? shortage.ware() == Ware.FOOD ? "That is enough for everyone. Nobody here goes to bed hungry tonight, and we know whom to thank."
			: "That will do. Listen, and you will hear the hammers again before the day is over. Thank you."
			: "Bless you. That helps, but it is not enough yet. " + (shortage.ware() == Ware.FOOD ? loaves(shortage.need() - after) : bars(shortage.need() - after)) + " more, and we are through.", null);
	}

	private static final Predicate<ItemStack> LOGS = s -> s.is(ItemTags.LOGS) && !s.has(DataComponents.CUSTOM_NAME);

	private static int logs(ServerPlayer player) {
		return player.getInventory().clearOrCountMatchingItems(LOGS, true, 0, player.inventoryMenu.getCraftSlots());
	}

	private Answer prop(ServerPlayer player, HistoricalFigure speaker, Shortage shortage) {
		if (logs(player) < Shortage.TIMBER) return new Answer("We need " + Shortage.TIMBER + " logs. Any wood will do.", replies(player, shortage));
		player.getInventory().clearOrCountMatchingItems(LOGS, false, Shortage.TIMBER, player.inventoryMenu.getCraftSlots());
		living.prop(shortage.siteId(), Legends.nameOf(player));
		living.catchUp();
		reward(player, speaker, shortage, Shortage.TIMBER / LOGS_PER_SILVER, THANKS, true);
		return new Answer("Good, straight timber. Our miners are on their way down already. We will not forget this.", null);
	}

	private void reward(ServerPlayer player, HistoricalFigure speaker, Shortage shortage, int silver, int thanks, boolean ended) {
		Money.give(player, Coins.silver(silver));
		if (thanks > 0) Standing.earn(player, rulersOf(shortage.siteId()), thanks);
		Society.befriend(player, speaker.id(), ended ? 15 : 5, shortage.ware() == Ware.FOOD ? "You brought us food when we had none." : "You helped us when the smithy was cold.");
		if (!ended) return;
		pledgeOf(player, shortage.siteId()).ifPresent(data::remove);
		EverydaySkills.keptPromise(player);
	}

	/** Thanks from the first one they meet in a town whose road they freed. */
	Optional<String> claim(ServerPlayer player, HistoricalFigure speaker, int home) {
		ScarcityData.Pledge owed = data.pledges().stream().filter(p -> p.player().equals(player.getUUID()) && p.site() == home && p.owed() > 0).findFirst().orElse(null);
		if (owed == null) return Optional.empty();
		data.remove(owed);
		Money.give(player, Coins.silver(owed.owed()));
		Standing.earn(player, rulersOf(home), THANKS);
		Society.befriend(player, speaker.id(), 15, "You drove the bandits off our road.");
		EverydaySkills.keptPromise(player);
		return Optional.of("The first cart came through this morning, and the driver told us who cleared the road. We put something together for you. Here, " + Coins.silverWords(owed.owed()) + ".");
	}

	private int rulersOf(int site) { return living.story().history().site(site).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElse(-1); }

	// --- The journal -------------------------------------------------------------------------------------------------------------

	List<AdventurerView.Promise> promises(ServerPlayer player) {
		List<AdventurerView.Promise> promises = new ArrayList<>();
		History history = living.story().history();
		for (ScarcityData.Pledge pledge : data.pledges()) {
			if (!pledge.player().equals(player.getUUID())) continue;
			String town = history.siteName(pledge.site()), people = "The people of " + town;
			Shortage shortage = living.shortageAt(pledge.site()).orElse(null);
			if (pledge.owed() > 0) {
				promises.add(new AdventurerView.Promise("Free the road to " + town, people, town, "The bandits are gone. The town wants to thank you.", AdventurerView.State.RETURN,
					pledge.site(), wayTo(player, pledge.site())));
			} else if (shortage != null) {
				int goal = shortage.hasCamp() ? shortage.culprit() : pledge.site();
				promises.add(new AdventurerView.Promise(shortage.hasCamp() ? "Free the road to " + town : "Bring " + shortage.ware().word() + " to " + town, people, town,
					Want.why(history, shortage) + " " + plea(shortage), AdventurerView.State.OPEN, goal, wayTo(player, goal)));
			}
		}
		return promises;
	}

	/** What a player knows to be short in a town, for as long as it is. */
	List<String> describe(ServerPlayer player, int site) {
		return living.shortageAt(site).filter(s -> isKnown(player, site)).map(s -> List.of(Want.inShort(s) + ".")).orElse(List.of());
	}
}
