package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.living.Present;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.property.Valuation;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Choice;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Verb;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** Land and houses that players buy in towns: what is for sale, what it means to own it, and what becomes of it as history goes on. */
public final class Property {
	private static final String ASK = "civic.land";
	/** What one player can own in one town, so that it stays a town. */
	static final int MOST = 3;
	private static final int MOST_HOUSES = 4, MOST_PLOTS = 4, MOST_ESTATES = 2;
	/** How much the ground may rise or fall on a plot. */
	private static final int STEEP = 4, STEEP_ESTATE = 10;
	private static final int CELLAR = 8, DEEP = 16, HIGH = 48;
	private static final double TALKING = 12;
	private static final int CHECK = 100, NEAR = 64;
	private static final int WELCOME = 5;
	private static final int ATTACKED_LATELY = 3;
	/** Of a day, as long as the good night lasts, and what it adds to all that is practiced. */
	private static final int RESTED = 24000;
	private static final double LEARNS_MORE = 0.25;
	private static final double NEIGHBORS_PAY = 0.95;
	private static final Set<String> ATTACKS = Set.of("attacked site", "plundered site", "site taken over", "hf attacked site");

	/** Something that a town would sell. The area is that of the holding it becomes. */
	record Offer(String id, Holding area, StoryLevel.PlacedPlot house, boolean empty, Valuation value) {}

	private Property() {}

	static void init() {
		PropertyPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(PropertyPayloads.Act.TYPE, (act, context) -> act(context.player(), act));
		ServerPlayNetworking.registerGlobalReceiver(RealmPayloads.AskHomes.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			StoryModule.storyOf(player.level()).ifPresent(story -> {
				if (!ask.action().isEmpty()) HomePage.act(player, ask.action());
				ServerPlayNetworking.send(player, new RealmPayloads.ShowHomes(HomePage.view(player, story)));
			});
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % CHECK == 0 && !level.players().isEmpty()) StoryModule.storyOf(level).ifPresent(story -> List.copyOf(level.players()).forEach(player -> check(player, story)));
		});
		EntitySleepEvents.STOP_SLEEPING.register((sleeper, bed) -> {
			if (sleeper instanceof ServerPlayer player && player.isSleepingLongEnough()) rest(player, bed);
		});
		NoticeBoard.add("land", new NoticeBoard.Source() {
			@Override
			public List<Notice> notices(ServerLevel level, StoryLevel story, int site, ServerPlayer reader) {
				Town town = Town.of(level, story, site).filter(t -> !t.race().equals("GOBLIN")).orElse(null);
				HistoricalFigure seller = town == null ? null : town.judge().orElse(null);
				return seller == null ? List.of() : List.of(new Notice("sale", "Land and houses",
					"Whoever wants to live in " + town.name() + " can buy land or a house from " + town.nameOf(seller) + "." + (reader == null ? "" : " " + town.whereIs(reader, seller)), "", Notice.State.NEWS));
			}

			@Override
			public String accept(ServerPlayer player, StoryLevel story, int site, String id) { return null; }
		});
	}

	// --- Whose it is -------------------------------------------------------------------------------------------------

	private static Optional<PropertyData.Owned> at(ServerLevel level, BlockPos pos) {
		return CreatureModule.isDfLevel(level) ? PropertyData.of(level).at(pos.getX(), pos.getY(), pos.getZ()).filter(o -> o.holding().state() != Holding.State.TAKEN) : Optional.empty();
	}

	/** True on land and in houses that a player owns. */
	public static boolean isOwned(ServerLevel level, BlockPos pos) { return at(level, pos).isPresent(); }

	/** What this player owns right here. */
	static Optional<Holding> under(ServerPlayer player) {
		return at(player.level(), player.blockPosition()).filter(o -> o.owner().equals(player.getUUID())).map(PropertyData.Owned::holding);
	}

	/** Such as "Your house", for the screen, or an empty string. */
	public static String here(ServerPlayer player) {
		return under(player).map(h -> h.house() >= 0 ? "Your house" : "Your land").orElse("");
	}

	/** The people who hold it against this player if they take something here, because it is another player's, or -1. */
	public static int guardedAgainst(ServerPlayer player, BlockPos pos) {
		return at(player.level(), pos).filter(o -> !o.owner().equals(player.getUUID()) && o.holding().state() == Holding.State.HELD
			&& !PropertyData.of(player.level()).owner(o.owner()).shared.contains(o.holding().id())).map(o -> o.holding().civ()).orElse(-1);
	}

	/** Tells whoever lives there that something is gone. */
	public static void robbed(ServerPlayer thief, BlockPos pos) {
		at(thief.level(), pos).ifPresent(owned -> {
			if (thief.level().getServer().getPlayerList().getPlayer(owned.owner()) instanceof ServerPlayer owner) {
				tell(owner, thief.level(), "Somebody took something from your place in " + nameOf(thief.level(), owned.holding().site()) + ".", ChatFormatting.RED);
			}
		});
	}

	/** True for someone who owns a place in this town that everyone respects. */
	public static boolean livesIn(ServerPlayer player, int site) {
		return CreatureModule.isDfLevel(player.level()) && PropertyData.of(player.level()).holdings(player.getUUID()).stream().anyMatch(h -> h.site() == site && h.state() == Holding.State.HELD);
	}

	/** What a neighbor pays in the hall, as part of what others pay. */
	public static double discount(ServerPlayer player, int site) { return livesIn(player, site) ? NEIGHBORS_PAY : 1; }

	private static String nameOf(ServerLevel level, int site) {
		return StoryModule.storyOf(level).map(story -> Names.title(story.history().siteName(site))).orElse("");
	}

	private static void tell(ServerPlayer player, ServerLevel level, String words, ChatFormatting color) {
		if (player.level() == level) player.sendSystemMessage(Component.literal(words).withStyle(color));
	}

	// --- A night at home ---------------------------------------------------------------------------------------------

	static void rest(ServerPlayer player, BlockPos bed) {
		ServerLevel level = player.level();
		if (at(level, bed).filter(o -> o.owner().equals(player.getUUID())).isEmpty()) return;
		PropertyData data = PropertyData.of(level);
		data.owner(player.getUUID()).rested = level.getGameTime() + RESTED;
		data.setDirty();
		player.heal(player.getMaxHealth());
		player.sendSystemMessage(Component.literal("You slept well in your own bed. Today you learn faster.").withStyle(ChatFormatting.GREEN));
	}

	public static boolean isRested(ServerPlayer player) {
		return CreatureModule.isDfLevel(player.level()) && PropertyData.of(player.level()).restedUntil(player.getUUID()) > player.level().getGameTime();
	}

	/** What someone learns from this much practice. */
	public static int practice(ServerPlayer player, int amount) {
		if (amount <= 0 || !isRested(player)) return amount;
		double more = amount * LEARNS_MORE;
		// Most of what people do teaches them only a little.
		return amount + (int) more + (player.getRandom().nextDouble() < more - (int) more ? 1 : 0);
	}

	// --- What is for sale --------------------------------------------------------------------------------------------

	private static int sizeOf(Town town) {
		return switch (town.place().site().type().toLowerCase(java.util.Locale.ROOT)) {
			case "town", "city", "dark fortress", "castle", "fortress", "mountain halls" -> 2;
			case "hamlet", "camp" -> 0;
			default -> 1;
		};
	}

	private static Valuation.Town describe(Town town, LivingWorld living) {
		StoryLevel story = town.story();
		int site = town.id(), usual = Present.capacity(town.place().site()) * 3 / 4, people = living.population().getOrDefault(site, usual);
		boolean attacked = story.history().eventsAt(site).stream().anyMatch(e -> e.year() >= story.year() - ATTACKED_LATELY && ATTACKS.stream().anyMatch(e::isType));
		boolean isShort = java.util.Arrays.stream(Ware.values()).anyMatch(ware -> StoryModule.isShort(town.level(), site, ware));
		return new Valuation.Town(sizeOf(town), attacked, people >= usual * 1.15, people <= usual * 0.8, living.growing().wallOf(site) > 0, isShort);
	}

	private static int ring(int x, int z) { return (Math.max(Math.abs(x), Math.abs(z)) + TownPlan.CELL / 2) / TownPlan.CELL; }

	/** Everything that this town would sell now, houses first. The same for everyone. */
	static List<Offer> offers(Town town) {
		LivingWorld living = StoryModule.livingOf(town.level()).orElse(null);
		if (living == null) return List.of();
		StoryLevel story = town.story();
		StoryLevel.PlacedSite place = town.place();
		Valuation.Town about = describe(town, living);
		List<Holding> sold = PropertyData.of(town.level()).at(town.id());
		List<Offer> all = new ArrayList<>(houses(town, about, sold));
		int wall = living.growing().wallOf(town.id());
		List<TownPlan.Plot> there = new ArrayList<>(living.growing().accepted(story, place));
		story.plotsOf(town.id()).stream().filter(p -> !StoryLevel.isCarved(p)).map(StoryLevel.PlacedPlot::plot).forEach(there::add);
		TownPlan built = story.built().place(town.id()).orElse(place).plan();
		List<Parcels.Parcel> chosen = new ArrayList<>();
		int[] room = {MOST_PLOTS, MOST_ESTATES};
		for (Parcels.Parcel parcel : Parcels.of(built, story.isVillage(place.site()), wall)) {
			int kind = parcel.kind() == Holding.Kind.PLOT ? 0 : 1, reach = parcel.kind().reach(), x = place.centerX() + parcel.x(), z = place.centerZ() + parcel.z();
			if (room[kind] == 0 || there.stream().anyMatch(parcel::overlaps) || chosen.stream().anyMatch(parcel::overlaps) || sold.stream().anyMatch(h -> h.touches(x, z, reach, reach))
				|| !isGoodLand(story, place, x, z, reach)) continue;
			room[kind]--;
			chosen.add(parcel);
			int ground = story.dry().at(x, z);
			Holding area = new Holding(-1, town.id(), parcel.kind(), x, z, reach, reach, ground - DEEP, ground + HIGH, -1, 0, town.civ(), Holding.State.HELD, story.year());
			all.add(new Offer(parcel.kind() + " " + parcel.x() + " " + parcel.z(), area, null, false, Valuation.of(parcel.kind(), 0, parcel.ring(), false, about)));
		}
		return all;
	}

	/** Houses that nobody with a name lives in. Those that stand empty come first, and most of a town is never for sale. */
	private static List<Offer> houses(Town town, Valuation.Town about, List<Holding> sold) {
		StoryLevel story = town.story();
		Set<Integer> residents = story.residents().of(town.id()).stream().map(HistoricalFigure::id).collect(Collectors.toSet());
		List<StoryLevel.PlacedPlot> homes = story.plotsOf(town.id()).stream().filter(p -> p.plot().use() == TownPlan.Use.HOME).toList();
		int left = Math.min(MOST_HOUSES, (homes.size() + 2) / 3 - (int) sold.stream().filter(h -> !h.kind().isLand()).count());
		return homes.stream().filter(p -> !residents.contains(p.plot().ownerId()) && !story.isOwned(p) && sold.stream().noneMatch(h -> h.contains(p.x(), p.floorY() + 1, p.z())))
			.sorted(Comparator.comparing((StoryLevel.PlacedPlot p) -> !story.isDeserted(p)).thenComparingInt(p -> StoryLevel.key(p) * 0x9E3779B9 >>> 8)).limit(Math.max(0, left))
			.map(p -> {
				boolean carved = StoryLevel.isCarved(p), empty = story.isDeserted(p);
				Holding.Kind kind = carved ? Holding.Kind.ROOM : Holding.Kind.HOUSE;
				int reachX = Math.max(p.plot().reachX(), kind.reach()), reachZ = Math.max(p.plot().reachZ(), kind.reach());
				Holding area = new Holding(-1, town.id(), kind, p.x(), p.z(), reachX, reachZ, p.floorY() - (carved ? 1 : CELLAR), p.floorY() + (carved ? p.plot().height() + 1 : HIGH),
					StoryLevel.key(p), 0, town.civ(), Holding.State.HELD, story.year());
				return new Offer("HOUSE " + StoryLevel.key(p), area, p, empty, Valuation.of(kind, Parcels.floorOf(p.plot()), ring(p.plot().x(), p.plot().z()), empty, about));
			}).toList();
	}

	/** Dry land that is not too steep, with nothing on it that belongs to somebody else. */
	private static boolean isGoodLand(StoryLevel story, StoryLevel.PlacedSite place, int x, int z, int reach) {
		int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
		boolean large = reach > Holding.Kind.PLOT.reach();
		for (int dx = -reach; dx <= reach; dx += 2) {
			for (int dz = -reach; dz <= reach; dz += 2) {
				int atX = x + dx, atZ = z + dz, height = story.dry().at(atX, atZ);
				if (height > story.ground().at(atX, atZ)) return false;
				lowest = Math.min(lowest, height);
				highest = Math.max(highest, height);
				BlockPos pos = new BlockPos(atX, height, atZ);
				if (story.isByScar(pos) || large && story.isStreet(pos, 0)) return false;
			}
		}
		if (highest - lowest > (large ? STEEP_ESTATE : STEEP)) return false;
		return story.places().stream().noneMatch(p -> p.site().id() != place.site().id() && (p.contains(x - reach, z - reach) || p.contains(x + reach, z + reach)));
	}

	private static Valuation.Buyer buyer(ServerPlayer player, Town town) {
		if (!StoryModule.holds(player, town.id()).isEmpty()) return Valuation.Buyer.LORD;
		return switch (Standing.rank(player, town.civ())) {
			case HONORED -> Valuation.Buyer.HONORED;
			case RESPECTED -> Valuation.Buyer.RESPECTED;
			default -> Valuation.Buyer.STRANGER;
		};
	}

	/** Why this player cannot buy it, or an empty string. */
	private static String problem(ServerPlayer player, Town town, Offer offer) {
		if (Standing.rank(player, town.civ()).compareTo(Reputation.Rank.STRANGER) < 0) return "The people here do not trust you.";
		if (mine(player, town).size() >= MOST) return "You own enough in this town.";
		if (offer.area().kind() == Holding.Kind.ESTATE && buyer(player, town) == Valuation.Buyer.STRANGER) return "Only for those who are respected here.";
		return Money.has(player, offer.value().to(buyer(player, town)).price()) ? "" : "You cannot pay for that.";
	}

	private static List<Holding> mine(ServerPlayer player, Town town) {
		return PropertyData.of(town.level()).holdings(player.getUUID()).stream().filter(h -> h.site() == town.id()).toList();
	}

	/** What it would cost somebody else today. */
	private static Valuation worth(Town town, LivingWorld living, Holding holding) {
		int floor = house(town.story(), holding).map(p -> Parcels.floorOf(p.plot())).orElse(0);
		return Valuation.of(holding.kind(), floor, ring(holding.x() - town.place().centerX(), holding.z() - town.place().centerZ()), false, describe(town, living));
	}

	/** The building that the town knows there. */
	private static Optional<StoryLevel.PlacedPlot> house(StoryLevel story, Holding holding) {
		return holding.house() < 0 ? Optional.empty() : story.plotsOf(holding.site()).stream().filter(p -> StoryLevel.key(p) == holding.house()).findFirst();
	}

	// --- Talking about it --------------------------------------------------------------------------------------------

	private static boolean sells(ServerPlayer player, Town town, HistoricalFigure speaker) {
		return town.judge().filter(judge -> judge.id() == speaker.id()).isPresent() && (!town.race().equals("GOBLIN") || StoryModule.serves(player, town.civ()));
	}

	/** What a player can say to whoever decides about the land of a town. */
	public static List<TalkView.Reply> replies(ServerPlayer player, Town town, HistoricalFigure speaker) {
		return sells(player, town, speaker) ? List.of(new TalkView.Reply(ASK, mine(player, town).isEmpty() ? "Is there land or a house for sale?" : "Let us talk about land and houses.")) : List.of();
	}

	/** Null if it is about something else. */
	public static Answer answer(ServerPlayer player, Town town, HistoricalFigure speaker, String id) {
		if (!id.equals(ASK) || !sells(player, town, speaker)) return null;
		Villager body = town.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(TALKING), v -> Inhabitants.figureId(v) == speaker.id()).stream().findFirst().orElse(null);
		if (body == null) return null;
		show(player, town, body, speaker, "");
		return new Answer("This is what " + town.name() + " has.", null);
	}

	private static void show(ServerPlayer player, Town town, Entity seller, HistoricalFigure speaker, String answer) {
		if (ServerPlayNetworking.canSend(player, PropertyPayloads.Show.TYPE)) ServerPlayNetworking.send(player, view(player, town, seller.getId(), speaker, answer));
	}

	static PropertyPayloads.Show view(ServerPlayer player, Town town, int seller, HistoricalFigure speaker, String answer) {
		StoryLevel.PlacedSite place = town.place();
		StoryLevel story = town.story();
		LivingWorld living = StoryModule.livingOf(town.level()).orElseThrow();
		List<PropertyPayloads.Lot> lots = new ArrayList<>();
		for (Holding holding : mine(player, town)) {
			Valuation worth = worth(town, living, holding);
			lots.add(new PropertyPayloads.Lot("OWN " + holding.id(), true, holding.kind(), about(story, place, holding) + (holding.state() == Holding.State.TAKEN ? " The new rulers do not accept that it is yours." : ""),
				holding.x() - place.centerX(), holding.z() - place.centerZ(), holding.reachX(), holding.reachZ(), worth.base(), worth.reasons(), choices(player, town, living, holding, worth)));
		}
		for (Offer offer : offers(town)) {
			Holding area = offer.area();
			Valuation value = offer.value().to(buyer(player, town));
			lots.add(new PropertyPayloads.Lot(offer.id(), false, area.kind(), about(story, place, area), area.x() - place.centerX(), area.z() - place.centerZ(), area.reachX(), area.reachZ(),
				value.base(), value.reasons(), List.of(new Choice(Verb.BUY, value.price(), problem(player, town, offer)))));
		}
		boolean deep = place.plan().underground();
		List<PropertyPayloads.Building> buildings = story.plotsOf(town.id()).stream()
			.map(p -> new PropertyPayloads.Building(p.plot().x(), p.plot().z(), p.plot().reachX(), p.plot().reachZ(), p.plot().use() == TownPlan.Use.HOME)).toList();
		int wall = deep ? 0 : living.growing().wallOf(town.id());
		return new PropertyPayloads.Show(seller, town.name(), town.nameOf(speaker) + " speaks for the town.", answer, wall == 0 ? 0 : wall * TownPlan.CELL + TownPlan.CELL / 2,
			player.getBlockX() - place.centerX(), player.getBlockZ() - place.centerZ(), buildings, lots);
	}

	private static List<Choice> choices(ServerPlayer player, Town town, LivingWorld living, Holding holding, Valuation worth) {
		List<Choice> choices = new ArrayList<>();
		if (holding.state() == Holding.State.TAKEN) {
			choices.add(new Choice(Verb.RANSOM, worth.ransom(), Money.has(player, worth.ransom()) ? "" : "You cannot pay for that."));
			return choices;
		}
		boolean busy = isBeingBuilt(town.level(), living, holding);
		if (holding.kind().isLand() && holding.house() < 0) {
			int cost = buildingCost(town, holding);
			String refusal = busy ? "They are at work on it." : living.growing().refusal(town.place(), planned(town, holding));
			choices.add(new Choice(Verb.BUILD, cost, !refusal.isEmpty() ? refusal : Money.has(player, cost) ? "" : "You cannot pay for that."));
		}
		choices.add(new Choice(Verb.SELL, worth.refund(holding.paid()), busy ? "Wait until the builders are done." : ""));
		return choices;
	}

	/** The house that the townspeople would build there. */
	private static TownPlan.Plot planned(Town town, Holding holding) {
		TownPlan built = town.story().built().place(town.id()).orElse(town.place()).plan();
		return Parcels.house(built, holding.x() - town.place().centerX(), holding.z() - town.place().centerZ());
	}

	private static int buildingCost(Town town, Holding holding) { return Valuation.building(Parcels.floorOf(planned(town, holding)), sizeOf(town)); }

	static boolean isBeingBuilt(ServerLevel level, LivingWorld living, Holding holding) {
		StoryLevel.PlacedSite place = living.story().place(holding.site()).orElse(null);
		return place != null && PropertyData.of(level).commissions().stream()
			.anyMatch(c -> c.site() == holding.site() && holding.contains(place.centerX() + c.x(), place.centerZ() + c.z()) && living.growing().isOpen(c));
	}

	/** Its size, and where in town it is. */
	static String about(StoryLevel story, StoryLevel.PlacedSite place, Holding holding) {
		int dx = holding.x() - place.centerX(), dz = holding.z() - place.centerZ();
		String size = house(story, holding).filter(p -> !holding.kind().isLand()).map(p -> {
			int floors = Math.max(1, p.plot().storeys());
			return p.plot().width() + " by " + p.plot().depth() + " blocks, " + (floors == 1 ? "one floor" : floors + " floors");
		}).orElse(2 * holding.reachX() + 1 + " by " + (2 * holding.reachZ() + 1) + " blocks" + (holding.house() >= 0 ? ", with a house" : ""));
		return size + ". " + (dx == 0 && dz == 0 ? "In the middle of town." : Names.sentences(Compass.nearby(dx, dz)) + " of the square.");
	}

	// --- Deals -------------------------------------------------------------------------------------------------------

	/** Nothing in it is certain, because it comes from the client. */
	private static void act(ServerPlayer player, PropertyPayloads.Act act) {
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (story == null || !player.isAlive() || player.isSpectator() || !(level.getEntity(act.seller()) instanceof Villager seller) || !seller.isAlive() || seller.distanceTo(player) > TALKING) return;
		HistoricalFigure speaker = story.world().figure(Inhabitants.figureId(seller));
		Town town = speaker == null ? null : story.history().homeOf(speaker).flatMap(home -> Town.of(level, story, home.id())).orElse(null);
		if (town == null || Standing.isEnemy(player, town.civ()) || !sells(player, town, speaker)) return;
		if (act.verb() == Verb.SHOW) {
			offers(town).stream().filter(o -> o.id().equals(act.lot())).findFirst().map(Offer::area)
				.or(() -> mine(player, town).stream().filter(h -> ("OWN " + h.id()).equals(act.lot())).findFirst()).ifPresent(area -> outline(player, area, act.lot().startsWith("OWN ")));
			return;
		}
		String said = deal(player, town, act.lot(), act.verb(), act.copper());
		// The town may look different now.
		StoryModule.storyOf(level).flatMap(now -> Town.of(level, now, town.id())).ifPresent(now -> show(player, now, seller, speaker, said));
	}

	/** @return what the seller says */
	static String deal(ServerPlayer player, Town town, String lot, Verb verb, int copper) {
		if (verb == Verb.BUY) {
			Offer offer = offers(town).stream().filter(o -> o.id().equals(lot)).findFirst().orElse(null);
			return offer == null ? "That is no longer for sale." : buy(player, town, offer, copper);
		}
		Holding holding = mine(player, town).stream().filter(h -> ("OWN " + h.id()).equals(lot)).findFirst().orElse(null);
		LivingWorld living = StoryModule.livingOf(town.level()).orElseThrow();
		if (holding == null) return "That is not yours.";
		Choice choice = choices(player, town, living, holding, worth(town, living, holding)).stream().filter(c -> c.verb() == verb).findFirst().orElse(null);
		if (choice == null || choice.copper() != copper) return "The price has just changed.";
		if (!choice.problem().isEmpty()) return choice.problem();
		PropertyData data = PropertyData.of(town.level());
		switch (verb) {
			case SELL -> {
				data.remove(player.getUUID(), holding.id());
				Money.give(player, copper);
				own(town.level(), holding, town.civ());
				living.townsChanged();
				return "Then it belongs to the town again. Here are your " + Coins.words(copper) + ".";
			}
			case BUILD -> {
				if (!Money.take(player, copper)) return "You cannot pay for that.";
				PropertyData.Commission commission = new PropertyData.Commission(data.nextId(), town.id(), holding.x() - town.place().centerX(), holding.z() - town.place().centerZ());
				data.add(commission);
				data.change(player.getUUID(), holding.costing(copper));
				living.growing().order(commission);
				return "Our builders begin right away. They only rest at night.";
			}
			case RANSOM -> {
				if (!Money.take(player, copper)) return "You cannot pay for that.";
				data.change(player.getUUID(), holding.recognizedBy(town.civ()));
				return "Good. From now on it is yours in our eyes too.";
			}
			default -> { return ""; }
		}
	}

	private static String buy(ServerPlayer player, Town town, Offer offer, int copper) {
		if (offer.value().to(buyer(player, town)).price() != copper) return "The price has just changed.";
		String problem = problem(player, town, offer);
		if (!problem.isEmpty()) return problem;
		if (!Money.take(player, copper)) return "You cannot pay for that.";
		ServerLevel level = town.level();
		PropertyData data = PropertyData.of(level);
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		Holding area = offer.area();
		Holding holding = new Holding(data.nextId(), area.site(), area.kind(), area.x(), area.z(), area.reachX(), area.reachZ(), area.bottom(), area.top(), area.house(), copper, area.civ(), Holding.State.HELD, area.year());
		data.add(player.getUUID(), holding);
		Progress.did(player, Milestone.OWNS_PROPERTY);
		if (offer.empty()) living.growing().open(offer.house());
		living.townsChanged();
		own(level, holding, -1);
		keepBeds(level, holding);
		outline(player, holding, true);
		String words = holding.kind().isLand() ? "It is yours. Build there whatever you like." : "It is yours, with everything in it. Change it as you like.";
		if (!data.owner(player.getUUID()).settled.contains(town.id())) {
			data.owner(player.getUUID()).settled.add(town.id());
			data.setDirty();
			Standing.earn(player, town.civ(), WELCOME);
			StoryData.of(level).add(new Deed(Deed.Kind.SETTLED, town.id(), town.id(), town.story().year(), Legends.nameOf(player)));
			words += " Welcome to " + town.name() + ", neighbor.";
		}
		return words;
	}

	/** Says to whom the things in all chests there belong. @param civ -1 for the player */
	private static void own(ServerLevel level, Holding holding, int civ) {
		for (int cx = holding.x() - holding.reachX() >> 4; cx <= holding.x() + holding.reachX() >> 4; cx++) {
			for (int cz = holding.z() - holding.reachZ() >> 4; cz <= holding.z() + holding.reachZ() >> 4; cz++) {
				if (!level.hasChunk(cx, cz)) continue;
				for (BlockEntity block : List.copyOf(level.getChunk(cx, cz).getBlockEntities().values())) {
					BlockPos pos = block.getBlockPos();
					if (!holding.contains(pos.getX(), pos.getY(), pos.getZ())) continue;
					if (civ < 0) Crime.release(block);
					else if (block instanceof net.minecraft.world.Container) Crime.markOwned(block, civ);
				}
			}
		}
	}

	/** A house that a player ordered stands. */
	static void finished(ServerLevel level, StoryLevel story, StoryLevel.PlacedPlot house) {
		PropertyData data = PropertyData.of(level);
		data.at(house.x(), house.floorY() + 1, house.z()).ifPresent(owned -> {
			data.change(owned.owner(), owned.holding().built(StoryLevel.key(house)));
			own(level, owned.holding(), -1);
			keepBeds(level, owned.holding());
			if (level.getServer().getPlayerList().getPlayer(owned.owner()) instanceof ServerPlayer owner) {
				tell(owner, level, "Your house in " + Names.title(house.place().site().name()) + " is finished.", ChatFormatting.GOLD);
			}
		});
	}

	/** Shows where it ends, for a while. */
	static void outline(ServerPlayer player, Holding area, boolean own) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null || !ServerPlayNetworking.canSend(player, PropertyPayloads.Outline.TYPE)) return;
		int low = area.kind() == Holding.Kind.ROOM ? area.bottom() + 1 : Integer.MAX_VALUE, high = area.kind() == Holding.Kind.ROOM ? area.top() - 1 : Integer.MIN_VALUE;
		if (area.kind() != Holding.Kind.ROOM) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					int ground = story.dry().at(area.x() + dx * area.reachX(), area.z() + dz * area.reachZ());
					low = Math.min(low, ground + 1);
					high = Math.max(high, ground + (area.house() < 0 ? 3 : 8));
				}
			}
		}
		ServerPlayNetworking.send(player, new PropertyPayloads.Outline(own, area.x() - area.reachX(), low, area.z() - area.reachZ(), area.x() + area.reachX(), high, area.z() + area.reachZ()));
	}

	// --- As the world goes on ----------------------------------------------------------------------------------------

	/** Looks at everything that a player owns: who rules there now, and who sleeps in their beds. */
	static void check(ServerPlayer player, StoryLevel story) {
		ServerLevel level = player.level();
		PropertyData data = PropertyData.of(level);
		for (Holding holding : data.holdings(player.getUUID())) {
			if (Math.abs(holding.x() - player.getBlockX()) < NEAR && Math.abs(holding.z() - player.getBlockZ()) < NEAR) keepBeds(level, holding);
			// Where a player gives the orders, nobody else has a say.
			if (StoryData.of(level).founding(holding.site()).isPresent()) continue;
			Town town = Town.of(level, story, holding.site()).orElse(null);
			String name = Names.title(story.history().siteName(holding.site())), what = holding.house() >= 0 ? "Your house in " + name : "Your land in " + name;
			if (town == null) {
				if (holding.state() == Holding.State.ALONE) continue;
				data.change(player.getUUID(), holding.with(Holding.State.ALONE));
				tell(player, level, name + " has fallen, and nobody lives there any more. " + what + " is still yours, for whatever it is worth.", ChatFormatting.RED);
				continue;
			}
			int civ = town.civ();
			if (civ == holding.civ()) {
				if (holding.state() == Holding.State.HELD) continue;
				data.change(player.getUUID(), holding.recognizedBy(civ));
				tell(player, level, "The people you bought it from hold " + name + " again. " + what + " is yours as before.", ChatFormatting.GOLD);
				continue;
			}
			boolean friendly = StoryModule.serves(player, civ) || !town.race().equals("GOBLIN") && Standing.of(player, civ) >= 0;
			String rulers = Names.sentences(Names.title(story.history().entityName(civ)));
			if (friendly) {
				data.change(player.getUUID(), holding.recognizedBy(civ));
				tell(player, level, rulers + " rule " + name + " now. They respect what you bought: " + what.substring(0, 1).toLowerCase(java.util.Locale.ROOT) + what.substring(1) + " stays yours.", ChatFormatting.GOLD);
			} else if (holding.state() != Holding.State.TAKEN) {
				data.change(player.getUUID(), holding.with(Holding.State.TAKEN));
				tell(player, level, rulers + " took " + name + ", and do not care what others signed. " + what + " is not safe any more until you pay them or win their respect, or they are driven out.", ChatFormatting.RED);
			}
		}
	}

	/** Nobody else sleeps in the owner's beds: they are taken, as far as villagers can tell. */
	private static void keepBeds(ServerLevel level, Holding holding) {
		BlockPos middle = new BlockPos(holding.x(), (holding.bottom() + holding.top()) / 2, holding.z());
		if (holding.state() == Holding.State.TAKEN || !level.isLoaded(middle)) return;
		for (Villager guest : level.getEntitiesOfClass(Villager.class, new AABB(middle).inflate(NEAR), v -> isIn(holding, level, v.getBrain().getMemory(MemoryModuleType.HOME).orElse(null)))) {
			if (guest.isSleeping()) guest.stopSleeping();
			guest.releasePoi(MemoryModuleType.HOME);
			guest.getBrain().eraseMemory(MemoryModuleType.HOME);
		}
		PoiManager beds = level.getPoiManager();
		int reach = Math.max(holding.reachX(), holding.reachZ());
		List<BlockPos> free = beds.getInSquare(type -> type.is(PoiTypes.HOME), middle, reach, PoiManager.Occupancy.HAS_SPACE).map(poi -> poi.getPos()).filter(p -> holding.contains(p.getX(), p.getY(), p.getZ())).toList();
		for (BlockPos bed : free) beds.take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(bed), bed, 1);
	}

	private static boolean isIn(Holding holding, ServerLevel level, GlobalPos bed) {
		return bed != null && bed.dimension() == level.dimension() && holding.contains(bed.pos().getX(), bed.pos().getY(), bed.pos().getZ());
	}

	/** The next character owns the same, but nobody has welcomed them yet. */
	static void forget(ServerLevel level, UUID player) {
		PropertyData data = PropertyData.of(level);
		data.owner(player).settled.clear();
		data.owner(player).rested = 0;
		data.setDirty();
	}

	/** Tells a new character what they inherit. */
	static void inherit(ServerPlayer player, StoryLevel story) {
		List<Holding> all = PropertyData.of(player.level()).holdings(player.getUUID());
		if (all.isEmpty()) return;
		List<String> places = all.stream().map(h -> (h.house() >= 0 ? "a house in " : "land in ") + Names.title(story.history().siteName(h.site()))).distinct().toList();
		String list = places.size() == 1 ? places.getFirst() : String.join(", ", places.subList(0, places.size() - 1)) + " and " + places.getLast();
		player.sendSystemMessage(Component.literal("The one who came before you left you " + list + ". Your journal shows the way.").withStyle(ChatFormatting.GOLD));
	}
}
