package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.smithing.Addition;
import io.github.gwmandrona.dfworlds.smithing.Arms;
import io.github.gwmandrona.dfworlds.smithing.Assay;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import io.github.gwmandrona.dfworlds.smithing.Grant;
import io.github.gwmandrona.dfworlds.smithing.Melting;
import io.github.gwmandrona.dfworlds.smithing.Metal;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Ring;
import io.github.gwmandrona.dfworlds.smithing.Smith;
import io.github.gwmandrona.dfworlds.smithing.Traits;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.MerchantOffer;

/** Smiths who make a weapon or armor with a name of its own, and what others who work metal have for sale. */
public final class Smiths {
	/** Starts the id of every reply about it, followed by the kind of thing and the metal once they are chosen. */
	private static final String ORDER = "forge";
	/** Half a day. Sleeping and travelling count. */
	private static final int WORK = 12_000;
	private static final String WEAPONS = "weapons", OTHERS = "others", LESSON = "lesson";
	private static final int LESSON_FEE = 5;
	/** Pairs of metals of which every smith can tell. */
	private static final int PAIRS = 5;
	private static final int MOST_ALLOYS = 2;
	/** What smiths have besides tin. */
	private static final List<String> SOFT = List.of("zinc_ingot", "nickel_ingot", "bismuth_ingot", "silver_ingot", "lead_ingot");

	private Smiths() {}

	static void init() {
		// Before anything else answers, because most of those who are used open their trades or begin to talk.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer visitor && entity instanceof Villager villager && villager.isAlive()) stock(visitor.level(), villager);
			return InteractionResult.PASS;
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % 20 == 0 && !level.players().isEmpty()) StoryModule.storyOf(level).ifPresent(story -> announce(level, story));
		});
	}

	// --- Made to order -----------------------------------------------------------------------------------------------

	/** Whoever works metal in this town now. */
	public static Optional<HistoricalFigure> smithOf(ServerLevel level, StoryLevel story, int site) {
		StoryData data = StoryData.of(level);
		List<HistoricalFigure> here = story.residents().of(site).stream().limit(Inhabitants.MAX_PEOPLE)
			.filter(f -> !data.isGone(f.id()) && !data.away.contains(f.id()) && !Companions.isCompanion(level, f.id()) && !Curses.isMask(f)).toList();
		return Smith.among(here, story.residents(), story.year());
	}

	private static int levelOf(ServerLevel level, HistoricalFigure smith) {
		return StoryModule.livingOf(level).filter(l -> l.isLegendary(smith.id())).isPresent() ? SkillLevels.LEGENDARY : Smith.level(smith);
	}

	/** What a player can say to this person about it. */
	static Optional<TalkView.Reply> reply(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home) {
		if (smithOf(player.level(), story, home).filter(speaker::equals).isEmpty()) return Optional.empty();
		return Optional.of(OrderData.of(player.level()).find(player.getUUID(), home).map(order -> new TalkView.Reply(ORDER, "How is my " + order.arms().title() + " coming along?"))
			.orElseGet(() -> new TalkView.Reply(ORDER, "I want something made to order.")));
	}

	/** Null if the reply is about something else. The id comes from the client, so nothing about it is certain. */
	static Answer answer(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home, String id) {
		if (!id.equals(ORDER) && !id.startsWith(ORDER + ":")) return null;
		ServerLevel level = player.level();
		if (smithOf(level, story, home).filter(speaker::equals).isEmpty()) return new Answer("I am no smith.", null);
		OrderData.Order known = OrderData.of(level).find(player.getUUID(), home).orElse(null);
		if (known != null) return new Answer("It is on the anvil. Good work takes its time. Come back " + when(level, known) + ".", null);
		int skill = levelOf(level, speaker);
		String[] parts = id.split(":");
		if (parts.length == 2 && parts[1].equals(LESSON)) return lesson(player, speaker);
		Arms arms = parts.length < 2 ? null : find(Arms.values(), parts[1]);
		if (arms == null) {
			if (parts.length == 2 && (parts[1].equals(WEAPONS) || parts[1].equals(OTHERS))) return new Answer("What shall it be?", choices(parts[1].equals(WEAPONS)));
			return new Answer(boast(skill) + " Whatever I make is " + Smith.hand(speaker.id()).title().toLowerCase(Locale.ROOT) + ". Bring me the metal, and I will make you something that deserves a name.", List.of(
				new TalkView.Reply(ORDER + ":" + WEAPONS, "I need a weapon."), new TalkView.Reply(ORDER + ":" + OTHERS, "I need armor, or a pick."),
				new TalkView.Reply(ORDER + ":" + LESSON, "Tell me about the metals of this world. (" + Coins.silverWords(LESSON_FEE) + ")")));
		}
		List<Metal> metals = Metal.knownTo(Goods.peopleOf(story.history(), story.history().site(home).orElseThrow()));
		boolean respected = Standing.rank(player, civilizationOf(story, home)).compareTo(Reputation.Rank.RESPECTED) >= 0;
		Metal metal = parts.length < 3 ? null : find(Metal.values(), parts[2]);
		if (metal == null || !metals.contains(metal)) {
			return new Answer("A " + arms.title() + ". And what shall I make it of?" + (respected ? " For a friend of my people, I work at half the price." : ""), offers(player, arms, metals, skill, respected));
		}
		int fee = Smith.fee(skill, metal, arms, respected);
		Item bar = item(metal.bar());
		Cast alloy = parts.length < 4 ? null : alloysOf(player, metal, arms.bars()).stream().filter(a -> a.name().equals(parts[3])).findFirst().orElse(null);
		boolean hasBars = parts.length < 4 ? Purse.count(player, bar) >= arms.bars() : alloy != null;
		if (!hasBars || !Money.has(player, Coins.silver(fee))) {
			return new Answer("I need " + price(metal, arms, fee) + " before I light the forge.", choices(arms.isWeapon()));
		}
		if (alloy == null) Purse.take(player, bar, arms.bars());
		else player.getInventory().clearOrCountMatchingItems(stack -> stack.is(bar) && alloy.equals(Cast.of(stack)), false, arms.bars(), player.inventoryMenu.getCraftSlots());
		Money.take(player, Coins.silver(fee));
		Random random = new Random(level.getRandom().nextLong());
		OrderData.Order order = new OrderData.Order(player.getUUID(), speaker.id(), home, arms, metal, Smith.name(arms, random), Smith.toOrder(skill, random), story.year(),
			level.getDefaultClockTime() + WORK, false, Optional.ofNullable(alloy));
		OrderData.of(level).add(order);
		Progress.did(player, Milestone.ORDERED_GEAR);
		return new Answer("Then I will begin at once. Come back " + when(level, order) + ".", null);
	}

	/** The metals that this smith can work, and the alloys that the customer brought. */
	private static List<TalkView.Reply> offers(ServerPlayer player, Arms arms, List<Metal> metals, int skill, boolean respected) {
		List<TalkView.Reply> replies = new ArrayList<>();
		for (Metal metal : metals) {
			String price = ". (" + price(metal, arms, Smith.fee(skill, metal, arms, respected)) + ")";
			replies.add(new TalkView.Reply(ORDER + ":" + arms + ":" + metal, Names.sentences(metal.title()) + price));
			alloysOf(player, metal, arms.bars()).stream().limit(MOST_ALLOYS).forEach(alloy -> replies.add(new TalkView.Reply(ORDER + ":" + arms + ":" + metal + ":" + alloy.name(), "This " + alloy.name() + price)));
		}
		return replies;
	}

	/** Alloys of this metal of which the player has as many bars as it takes. */
	private static List<Cast> alloysOf(ServerPlayer player, Metal metal, int bars) {
		Item bar = item(metal.bar());
		Map<Cast, Integer> all = new LinkedHashMap<>();
		for (ItemStack stack : player.getInventory()) {
			if (stack.is(bar) && Cast.of(stack) != null) all.merge(Cast.of(stack), stack.getCount(), Integer::sum);
		}
		return all.entrySet().stream().filter(e -> e.getValue() >= bars).map(Map.Entry::getKey).toList();
	}

	/** Every smith knows half of the soft metals, and how some of them get on. For the rest, ask another one. */
	private static Answer lesson(ServerPlayer player, HistoricalFigure smith) {
		Assay notes = Melting.notes(player);
		Ring ring = Melting.ring(player.level());
		List<Addition> all = new ArrayList<>(List.of(Addition.values()));
		Collections.shuffle(all, new Random(smith.id() * 31L + 7));
		Addition metal = all.subList(0, Ring.SIZE / 2).stream().filter(a -> !notes.knowsTrait(a)).findFirst().orElse(null);
		int at = 0;
		while (metal == null && at < PAIRS && notes.distance(all.get(at), all.get(at + 1)) > 0) at++;
		if (metal == null && at == PAIRS) return new Answer("You know everything that I know about them. Ask a smith in another town.", null);
		if (!Money.take(player, Coins.silver(LESSON_FEE))) return new Answer("That took me years to learn. " + Coins.silverWords(LESSON_FEE) + ", and I will tell you.", null);
		String words;
		if (metal != null) {
			notes.learnTrait(metal);
			words = "Melt a little " + metal.title() + " into a hard metal. One bar is enough for four. What you make of it will be " + ring.trait(metal).title().toLowerCase(Locale.ROOT) + ".";
		} else {
			Addition a = all.get(at), b = all.get(at + 1);
			notes.measure(a, b, ring.distance(a, b));
			words = Names.sentences(a.title()) + " and " + b.title() + (switch (ring.distance(a, b)) {
				case 1 -> " belong together. There is nothing better than the two of them in one pot.";
				case 2 -> " get on well enough. Each does its part.";
				case 3 -> " do not like each other. It works, but what you make of it wears out sooner.";
				default -> "? Never! They drive each other out, and the pot spits at you.";
			});
		}
		Melting.keep(player, notes);
		return new Answer(words, List.of(new TalkView.Reply(ORDER + ":" + LESSON, "Tell me more. (" + Coins.silverWords(LESSON_FEE) + ")")));
	}

	private static List<TalkView.Reply> choices(boolean weapons) {
		List<TalkView.Reply> replies = new ArrayList<>();
		for (Arms arms : Arms.values()) if (arms.isWeapon() == weapons) replies.add(new TalkView.Reply(ORDER + ":" + arms, "A " + arms.title() + "."));
		return replies;
	}

	private static <T extends Enum<T>> T find(T[] values, String name) {
		for (T value : values) {
			if (value.name().equals(name)) return value;
		}
		return null;
	}

	private static String boast(int skill) {
		return skill >= SkillLevels.LEGENDARY ? "There is no better smith alive." : skill >= 10 ? "You will not find many better smiths." : skill >= 6 ? "I know my craft."
			: "I am no master, but I can swing a hammer.";
	}

	private static String price(Metal metal, Arms arms, int fee) {
		String bars = new ItemStack(item(metal.bar())).getHoverName().getString().toLowerCase(Locale.ROOT);
		return arms.bars() + " " + bars + (arms.bars() == 1 ? "" : "s") + " and " + Coins.silverWords(fee);
	}

	private static String when(ServerLevel level, OrderData.Order order) {
		long left = order.ready() - level.getDefaultClockTime();
		return left <= 2000 ? "very soon" : left <= WORK / 2 ? "in a few hours" : "in half a day";
	}

	/** Hands over what is ready, whoever in the town keeps it by now. Gives what to say with it. */
	static Optional<String> claim(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home) {
		ServerLevel level = player.level();
		OrderData.Order order = OrderData.of(level).find(player.getUUID(), home).filter(o -> o.isReady(level)).orElse(null);
		if (order == null) return Optional.empty();
		boolean self = speaker.id() == order.smith();
		// Someone else only has it if the smith is gone.
		if (!self && smithOf(level, story, home).filter(s -> s.id() == order.smith()).isPresent()) return Optional.empty();
		OrderData.of(level).remove(order);
		Purse.give(player, make(level, story, order, Legends.nameOf(player)));
		String name = Names.title(order.name());
		String praise = order.quality() == Quality.MASTERWORK ? " It is the best thing I ever made." : "";
		return Optional.of(self ? "Here it is. I named it " + name + "." + praise + " Carry it well."
			: Names.title(story.history().figureName(order.smith())) + " is not here any more, but left this for you. It is called " + name + ".");
	}

	static ItemStack make(ServerLevel level, StoryLevel story, OrderData.Order order, String owner) {
		String smith = Names.title(story.history().figureName(order.smith()));
		ItemStack stack = Workmanship.mark(new ItemStack(item(order.metal().itemOf(order.arms()))), order.quality(), smith);
		order.alloy().ifPresent(alloy -> alloy.stamp(stack));
		Traits.grant(stack, Grant.MAKER, Smith.hand(order.smith()), 1);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(order.name()).withStyle(style -> style.withColor(ChatFormatting.AQUA).withItalic(false)));
		StringBuilder past = new StringBuilder("Made for ").append(owner).append(" in ").append(story.history().siteName(order.site())).append(" in the year ").append(order.year()).append(".");
		StoryData.of(level).deeds().stream().filter(d -> d.kind() == Deed.Kind.SLEW && d.player().equals(owner) && story.history().figure(d.subjectId()).isPresent())
			.reduce((a, b) -> b).map(d -> Names.title(story.history().figureName(d.subjectId())))
			.ifPresent(foe -> past.append(" On it is an image of ").append(owner).append(" and ").append(foe).append(". ").append(owner).append(" is striking down ").append(foe).append("."));
		stack.set(DataComponents.LORE, new ItemLore(Masterwork.lines(past.toString()).stream().<Component>map(Component::literal).toList()));
		return stack;
	}

	private static void announce(ServerLevel level, StoryLevel story) {
		for (OrderData.Order order : OrderData.of(level).all()) {
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(order.player());
			if (order.told() || player == null || !order.isReady(level)) continue;
			player.sendSystemMessage(Component.literal("Your " + order.arms().title() + " is ready. " + Names.title(story.history().figureName(order.smith())) + " waits for you in "
				+ story.history().siteName(order.site()) + ".").withStyle(ChatFormatting.GREEN));
			OrderData.of(level).change(order, OrderData.Order::announced);
		}
	}

	/** For the journal: who to go to in a town that the player has been to. */
	public static List<String> describe(ServerPlayer player, StoryLevel story, int site) {
		return smithOf(player.level(), story, site).map(s -> List.of(Names.title(s.name()) + " makes weapons and armor to order here.")).orElse(List.of());
	}

	/** For the journal: what is being made for the player. */
	public static List<AdventurerView.Promise> promises(ServerPlayer player, StoryLevel story) {
		return OrderData.of(player.level()).all().stream().filter(o -> o.player().equals(player.getUUID())).map(order -> {
			boolean ready = order.isReady(player.level());
			String direction = story.place(order.site()).map(p -> Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse("");
			return new AdventurerView.Promise("Pick up your " + order.arms().title(), story.history().figureName(order.smith()), story.history().siteName(order.site()),
				ready ? "It is ready for you." : "It is on the anvil. Come back " + when(player.level(), order) + ".",
				ready ? AdventurerView.State.RETURN : AdventurerView.State.OPEN, order.site(), direction);
		}).toList();
	}

	/** Nothing should happen to a town by chance while something is being made there for a player. */
	static void shield(ServerLevel level, Set<Integer> sites, Set<Integer> figures) {
		for (OrderData.Order order : OrderData.of(level).all()) {
			sites.add(order.site());
			figures.add(order.smith());
		}
	}

	private static int civilizationOf(StoryLevel story, int site) {
		return story.history().site(site).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElse(-1);
	}

	private static Item item(String id) { return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)); }

	// --- For sale ----------------------------------------------------------------------------------------------------

	private record Ware(String item, int count, int silver) {}

	/** Each weaponsmith has one of these. */
	private static final List<String> OF_SMITHS = List.of("dagger", "greatsword", "war_hammer", "halberd", "flail");

	/** Adds the metals and the arms of this town's people to what a smith sells. */
	static void stock(ServerLevel level, Villager keeper) {
		StoryLevel story = keeper.isBaby() ? null : StoryModule.storyOf(level).orElse(null);
		StoryLevel.PlacedSite town = story == null ? null : story.placeAt(keeper.getBlockX(), keeper.getBlockZ()).orElse(null);
		if (town == null) return;
		List<Metal> metals = Metal.knownTo(Goods.peopleOf(story.history(), town.site()));
		for (Ware ware : wares(keeper, metals.contains(Metal.STEEL))) {
			Item item = Metals.item(ware.item());
			MerchantOffer known = keeper.getOffers().stream().filter(o -> o.getResult().is(item)).findFirst().orElse(null);
			if (known != null) {
				if (ware.count() > 1) known.resetUses();
				continue;
			}
			ItemStack goods = new ItemStack(item, ware.count());
			if (ware.count() == 1) {
				// Nobody puts their worst work on display, or sells their best to a stranger.
				Quality quality = Quality.roll(keeper.getVillagerData().level() * 3, new Random(keeper.getUUID().getLeastSignificantBits() * 31 + ware.item().hashCode()));
				Workmanship.mark(goods, quality.atLeast(Quality.WELL_CRAFTED).atMost(Quality.EXCEPTIONAL), "");
			}
			keeper.getOffers().add(new MerchantOffer(Market.cost(Coins.silver(ware.silver())), goods, ware.count() == 1 ? 1 : 8, 2, 0));
		}
	}

	private static List<Ware> wares(Villager keeper, boolean steel) {
		String metal = steel ? "steel" : "bronze";
		int more = steel ? 2 : 1;
		List<Ware> wares = new ArrayList<>();
		if (works(keeper, VillagerProfession.WEAPONSMITH)) wares.addAll(List.of(new Ware(metal + "_sword", 1, 6 * more), new Ware(metal + "_spear", 1, 5 * more), new Ware(metal + "_axe", 1, 7 * more),
			new Ware(metal + "_" + OF_SMITHS.get(Math.floorMod(keeper.getUUID().hashCode(), OF_SMITHS.size())), 1, 9 * more)));
		else if (works(keeper, VillagerProfession.ARMORER)) wares.addAll(List.of(new Ware(metal + "_helmet", 1, 7 * more), new Ware(metal + "_chestplate", 1, 11 * more)));
		else if (works(keeper, VillagerProfession.TOOLSMITH)) wares.addAll(List.of(new Ware(metal + "_pickaxe", 1, 7 * more), new Ware(metal + "_axe", 1, 7 * more)));
		else return List.of();
		wares.addFirst(new Ware("bronze_ingot", 4, 3));
		wares.addFirst(new Ware("tin_ingot", 4, 2));
		wares.addFirst(new Ware(SOFT.get(Math.floorMod(keeper.getUUID().hashCode() >> 4, SOFT.size())), 4, 4));
		if (steel) wares.add(new Ware("steel_ingot", 2, 4));
		return wares;
	}

	private static boolean works(Villager keeper, ResourceKey<VillagerProfession> trade) { return keeper.getVillagerData().profession().is(trade); }
}
