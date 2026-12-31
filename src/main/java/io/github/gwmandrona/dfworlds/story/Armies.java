package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.army.Ranks;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Kin;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Soldiers;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.living.Campaign;
import io.github.gwmandrona.dfworlds.living.Raid;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.sound.HornCall;
import io.github.gwmandrona.dfworlds.sound.SoundModule;
import io.github.gwmandrona.dfworlds.story.ArmyData.Army;
import io.github.gwmandrona.dfworlds.story.ArmyData.Kind;
import io.github.gwmandrona.dfworlds.story.ArmyData.Oath;
import io.github.gwmandrona.dfworlds.story.ArmyData.Orders;
import io.github.gwmandrona.dfworlds.story.ArmyData.Stage;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * The armies of history on their way through the land around the players. History decides who marches and against whom, see
 * {@link Campaign}. This decides where they are, and tells history what players saw or did. Where nobody is near, an army is
 * only a number of blocks travelled and chance decides its battles. Near a player it is a {@link Host}.
 */
final class Armies {
	/** Blocks a tick, about as fast as soldiers march when someone sees them. */
	static final double SPEED = 0.14;
	private static final int SECOND = 20, MINUTE = 60 * SECOND;
	/** Bodies appear within the first distance of a player and go beyond the second. */
	private static final int NEAR = 88, FAR = 136;
	/** Players hear of an army, and it takes to the road for them, if it sets out or goes within so many world tiles. */
	private static final int REACH = 24;
	/** Wars are fought rather among the settlements within so many tiles of a player. */
	private static final int STAGE = 12;
	/** Within so many blocks of a player, no season ends a march. */
	private static final int CLOSE = 1000;
	private static final int MUSTER = 2 * MINUTE, CAMP = 5 * MINUTE;
	/** The share of its way after which an army meets its enemy, if one comes. */
	private static final double MEETING = 0.7;
	/** How close two armies come before they charge. */
	private static final int CHARGE = 36;
	/** An army camps this far outside of the last buildings before it attacks. */
	private static final int SIEGE_LINES = 60;
	private static final int LONGEST_BATTLE = 4 * MINUTE;
	/** Players this close to their army are with it, and those this close to an enemy can count them. */
	private static final int WITH_IT = 160, IN_SIGHT = 56, CAMP_SONG = 28;
	private static final int THANKS = 8, WARNED = 5, GRUDGE = -10;

	/** Bodies from before the level was saved. Others stand in for them now. */
	private static final Map<ServerLevel, List<Entity>> STRAYS = new WeakHashMap<>();

	/** Two armies that fight where a player can see it. */
	private static final class Clash {
		private final Army invaders, defenders;
		private final Set<String> withInvaders = new LinkedHashSet<>(), withDefenders = new LinkedHashSet<>();
		private int fought;

		private Clash(Army invaders, Army defenders) {
			this.invaders = invaders;
			this.defenders = defenders;
		}
	}

	private final LivingWorld living;
	private final ServerLevel level;
	private final ArmyData data;
	private final Map<Integer, Host> hosts = new HashMap<>();
	private final List<Clash> clashes = new ArrayList<>();
	/** When each camp may sing again. */
	private final Map<Integer, Long> songs = new HashMap<>();
	/** Those who are done here, and go once nobody looks. */
	private final List<Mob> leftovers = new ArrayList<>();
	/** What history still has to be told, and the campaigns that this is about. They wait for its answer. */
	private final Deque<Runnable> untold = new ArrayDeque<>();
	private final Set<Integer> undecided = new HashSet<>();
	/** Campaigns too far away, or without a way over land. Chance decides those. */
	private final Set<Integer> unseen = new HashSet<>();
	private int clock;

	Armies(LivingWorld living, ServerLevel level, ArmyData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	/** Call for everything that is loaded with its chunk. */
	static void loaded(Entity entity, ServerLevel level) {
		if (entity.entityTags().contains(Host.TAG)) STRAYS.computeIfAbsent(level, l -> new ArrayList<>()).add(entity);
	}

	List<Army> all() { return List.copyOf(data.armies); }
	Optional<Host> hostOf(Army army) { return Optional.ofNullable(hosts.get(army.id)); }

	private boolean isAllowed() {
		return level.getGameRules().get(HistoryRules.ARMIES) && level.getGameRules().get(HistoryRules.RAIDS) && level.getDifficulty() != Difficulty.PEACEFUL;
	}

	// --- Time --------------------------------------------------------------------------------------------------------

	void tick(int ticks) {
		List<Entity> strays = STRAYS.remove(level);
		if (strays != null) strays.stream().filter(e -> !e.isRemoved() && hosts.values().stream().noneMatch(h -> h.has(e)) && !leftovers.contains(e)).forEach(Entity::discard);
		if (!isAllowed()) {
			all().forEach(this::remove);
			Soldiers.pledge(Map.of());
			return;
		}
		if (level.players().isEmpty()) return;
		data.armies.stream().map(a -> a.orders.general()).filter(id -> id >= 0).forEach(StoryData.of(level).away::add);
		leftovers.removeIf(mob -> {
			if (!mob.isRemoved() && level.getNearestPlayer(mob, 48) != null) return false;
			mob.discard();
			return true;
		});
		for (Army army : all()) {
			if (data.armies.contains(army)) advance(army, ticks);
		}
		for (Clash clash : List.copyOf(clashes)) fight(clash, ticks);
		watch();
		clock += ticks;
		if (clock % (5 * SECOND) < ticks) all().forEach(this::mark);
		if (clock >= MINUTE) {
			clock = 0;
			unseen.clear();
			sync(living.campaigns());
			Camps.clear(level, data);
		}
		if (!data.armies.isEmpty()) data.setDirty();
	}

	/** Has history written down one thing, if anything waits for that. Call only while nothing is being written. */
	void write() {
		Runnable next = untold.poll();
		if (next != null) next.run();
	}

	/** Time that went by all at once. */
	void skip(int ticks) {
		if (!isAllowed()) return;
		clashes.clear();
		List.copyOf(hosts.keySet()).forEach(this::putAway);
		all().forEach(army -> goOnPaper(army, ticks));
	}

	/** What history should leave alone for now: marches that a player sees or cares about, and who leads them. */
	void shield(Set<Integer> figures, Set<Integer> campaigns) {
		for (Army army : data.armies) {
			if (army.orders.general() >= 0) figures.add(army.orders.general());
			if (army.orders.campaign() >= 0 && matters(army)) campaigns.add(army.orders.campaign());
		}
		campaigns.addAll(undecided);
	}

	private boolean matters(Army army) {
		return hosts.containsKey(army.id) || !army.sworn.isEmpty() || !army.known.isEmpty() || isWithin(army.position(), CLOSE)
			|| isWithin(army.way.points().getLast(), CLOSE);
	}

	/** How the armies fare, for history to go on from there. */
	List<Campaign.Report> reports() {
		return data.armies.stream().filter(a -> a.is(Kind.INVADERS)).map(this::reportOf).toList();
	}

	private Campaign.Report reportOf(Army invaders) {
		return new Campaign.Report(invaders.orders.campaign(), invaders.size, opponentOf(invaders).map(d -> d.size).orElse(0), invaders.edge);
	}

	/** Settlements near enough to the players that they could meet the armies that come from there. Empty if they would not. */
	Set<Integer> stage() {
		return isAllowed() ? sitesWithin(STAGE) : Set.of();
	}

	private Set<Integer> sitesWithin(int tiles) {
		return living.story().world().sites().stream().filter(s -> isWithinTiles(s, tiles)).map(Site::id).collect(Collectors.toSet());
	}

	private boolean isWithinTiles(Site site, int tiles) {
		WorldScale scale = WorldScale.of(living.story().world());
		return level.players().stream().anyMatch(p -> {
			Coord here = scale.tileAt(p.getBlockX(), p.getBlockZ());
			return Math.max(Math.abs(site.coord().x() - here.x()), Math.abs(site.coord().y() - here.y())) <= tiles;
		});
	}

	/** Call whenever history has changed, and now and then because players move. */
	void sync(Collection<Campaign> campaigns) {
		Map<Integer, Campaign> now = campaigns.stream().collect(Collectors.toMap(Campaign::id, c -> c));
		for (Army army : all()) {
			if (army.is(Kind.RAIDERS)) continue;
			Campaign campaign = now.get(army.orders.campaign());
			if (campaign == null || army.is(Kind.DEFENDERS) && campaign.fieldSize() == 0) {
				disband(army, "The march on " + nameOf(army.orders.target()) + " is over, and you are free of your promise.");
			} else if (undecided.contains(campaign.id()) && untold.isEmpty() && living.isIdle() && army.is(Kind.INVADERS)) {
				// They won, and gather themselves for the rest of the way.
				army.size = campaign.size();
				army.mustered = campaign.size();
				army.meeting = -1;
				if (army.stage == Stage.WAITS) army.stage = Stage.MARCHES;
			}
		}
		if (untold.isEmpty() && living.isIdle()) undecided.clear();
		unseen.retainAll(now.keySet());
		if (!isAllowed() || level.players().isEmpty()) return;
		for (Campaign campaign : campaigns) {
			if (unseen.contains(campaign.id()) || data.armies.stream().anyMatch(a -> a.orders.campaign() == campaign.id())) continue;
			if (track(campaign)) announce(campaign);
			else unseen.add(campaign.id());
		}
	}

	// --- Setting out -------------------------------------------------------------------------------------------------

	private boolean track(Campaign campaign) {
		StoryLevel.PlacedSite from = living.story().place(campaign.originId()).orElse(null), to = living.story().place(campaign.targetId()).orElse(null);
		if (from == null || to == null || !isWithinTiles(from.site(), REACH) && !isWithinTiles(to.site(), REACH)) return false;
		Road way = living.caravans().wayBetween(campaign.originId(), campaign.targetId()).orElse(null);
		if (way == null) return false;
		setOut(campaign, way, campaign.fieldSize() > 0 ? way.length() * MEETING : -1, 0, 0)
			.forEach(army -> army.rest = MUSTER + level.getRandom().nextInt(Math.max(MUSTER, level.getGameRules().get(HistoryRules.SEASON_MINUTES) * MINUTE / 4)));
		// Both hear the call on the same day.
		data.armies.stream().filter(a -> a.orders.campaign() == campaign.id()).mapToInt(a -> a.rest).min()
			.ifPresent(rest -> data.armies.stream().filter(a -> a.orders.campaign() == campaign.id()).forEach(a -> a.rest = rest));
		return true;
	}

	/** Puts the armies of a campaign on the map. */
	List<Army> setOut(Campaign campaign, Road way, double meeting, double travelled, double defendersTravelled) {
		List<Army> armies = new ArrayList<>();
		armies.add(add(new Orders(Kind.INVADERS, campaign.id(), campaign.attackerId(), campaign.defenderId(), leaderFor(campaign.generalId()), campaign.originId(), campaign.targetId()),
			way, meeting, campaign.size(), travelled));
		if (meeting >= 0) {
			armies.add(add(new Orders(Kind.DEFENDERS, campaign.id(), campaign.defenderId(), campaign.attackerId(), leaderFor(campaign.fieldGeneralId()), campaign.targetId(), campaign.targetId()),
				way.reversed(), way.length() - meeting, campaign.fieldSize(), defendersTravelled));
		}
		armies.getFirst().edge = campaign.edge();
		return armies;
	}

	private Army add(Orders orders, Road way, double meeting, int size, double travelled) {
		Army army = new Army(data.nextId(), orders, way, meeting, size);
		army.travelled = travelled;
		data.armies.add(army);
		data.setDirty();
		if (orders.general() >= 0) {
			StoryData.of(level).away.add(orders.general());
			// Their body at home goes, as if they had moved.
			living.embodied(orders.general(), orders.target());
		}
		return army;
	}

	/** The general, unless something else keeps them. Or -1. */
	private int leaderFor(int general) {
		HistoricalFigure figure = living.story().world().figure(general);
		StoryData told = StoryData.of(level);
		int home = figure == null ? -1 : living.story().history().homeOf(figure).map(Site::id).orElse(-1), body = living.embodiedAt(general);
		return figure == null || !figure.isAlive() || told.isGone(general) || told.away.contains(general) || Companions.isCompanion(level, general)
			|| data.armies.stream().anyMatch(a -> a.orders.general() == general) || body >= 0 && body != home ? -1 : general;
	}

	private void announce(Campaign campaign) {
		for (ServerPlayer player : level.players()) {
			Set<Integer> visited = StoryData.of(level).journal(player.getUUID()).visitedSites();
			if (!visited.contains(campaign.targetId()) && !visited.contains(campaign.originId())) continue;
			Caravans.tell(player, "Word reaches you. " + peopleName(campaign.attackerId()) + " gather an army against " + nameOf(campaign.targetId()) + ".", ChatFormatting.GOLD);
		}
	}

	/** Lets raiders be met on the last stretch of their way. They arrive when the raid begins. */
	void escort(Raid raid, int wait) {
		if (!isAllowed() || raid.isBeast() || wait < MINUTE || data.armies.stream().anyMatch(a -> a.is(Kind.RAIDERS))) return;
		StoryLevel story = living.story();
		Site target = story.world().site(raid.siteId());
		Site home = story.world().sites().stream().filter(s -> story.history().site(s.id()).filter(now -> holderOf(now) == raid.attackerId()).isPresent() && story.place(s.id()).isPresent())
			.min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, target)).thenComparingInt(Site::id)).orElse(null);
		Road way = home == null ? null : living.caravans().wayBetween(home.id(), raid.siteId()).orElse(null);
		if (way == null) return;
		Army army = add(new Orders(Kind.RAIDERS, -1, raid.attackerId(), raid.defenderId(), leaderFor(raid.leaderId()), home.id(), raid.siteId()), way, -1, raid.size(), 0);
		army.rested = true;
		double stretch = wait * SPEED, end = linesOf(army);
		army.travelled = Math.max(0, end - stretch);
		army.rest = Math.max(0, (int) (wait - end / SPEED));
		if (army.rest == 0) army.stage = Stage.MARCHES;
	}

	private int holderOf(Site site) {
		return site.ownerId() < 0 ? -1 : Standing.peopleOf(level, site.ownerId());
	}

	/** For the command: an army that soon comes by, or a battle here. False if there are no two towns for it. */
	boolean summon(ServerPlayer player, boolean battle) {
		if (!isAllowed()) return false;
		Campaign campaign = living.muster(sitesWithin(REACH), battle).orElse(null);
		if (campaign == null) return false;
		all().stream().filter(a -> a.orders.campaign() == campaign.id()).forEach(this::remove);
		Road.Point here = new Road.Point(player.getBlockX(), player.getBlockZ());
		Road before = living.caravans().wayBetween(campaign.originId(), here).orElse(null), after = living.caravans().wayBetween(campaign.targetId(), here).orElse(null);
		if (before == null || after == null) return false;
		List<Road.Point> points = new ArrayList<>(before.points());
		points.addAll(after.reversed().points().subList(1, after.points().size()));
		Road way = new Road(points);
		boolean met = battle && campaign.fieldSize() > 0;
		for (Army army : setOut(campaign, way, met ? before.length() + 12 : -1, Math.max(0, before.length() - 75), Math.max(0, after.length() - 60))) {
			army.stage = Stage.MARCHES;
			army.rested = true;
		}
		return true;
	}

	// --- On the way --------------------------------------------------------------------------------------------------

	private void advance(Army army, int ticks) {
		if (undecided.contains(army.orders.campaign())) return;
		Host host = hosts.get(army.id);
		if (host == null) {
			if (isWithin(army.position(), NEAR)) host = appear(army);
			if (host == null) {
				goOnPaper(army, ticks);
				return;
			}
		} else {
			if (!host.tick(ticks)) {
				if (clashOf(army).isEmpty()) scatter(army);
				return;
			}
			if (clashOf(army).isPresent()) return;
			if (!isWithin(army.position(), FAR) || host.isOutOfReach()) {
				putAway(army.id);
				return;
			}
		}
		if (army.is(Kind.RAIDERS)) living.raids().thin(army.size);
		if (Ranks.isBroken(army.size, army.mustered) || host.left() <= Ranks.BROKEN) {
			scatter(army);
			return;
		}
		greet(army, host);
		if (host.isFighting() && !isMeeting(army)) return;
		if (host.isBusy()) return;
		decide(army, ticks);
	}

	/** Lets this much time pass for an army that nobody sees. */
	private void goOnPaper(Army army, int ticks) {
		int left = ticks;
		while (left > 0 && data.armies.contains(army) && !undecided.contains(army.orders.campaign())) {
			int used = left;
			if (army.rest > 0) {
				used = Math.min(left, army.rest);
			} else if (army.isMarching()) {
				used = Math.clamp((long) Math.ceil((nextStop(army) - army.travelled) / SPEED), 1, left);
				army.travelled = Math.min(nextStop(army), army.travelled + used * SPEED);
			}
			left -= used;
			Stage before = army.stage;
			decide(army, used);
			if (army.stage == before && army.rest == 0 && !army.isMarching()) return;
		}
	}

	/** How far it goes before something happens. */
	private double nextStop(Army army) {
		double stop = linesOf(army);
		if (army.meeting >= 0) stop = Math.min(stop, army.meeting);
		if (!army.rested) stop = Math.min(stop, stop / 2);
		return stop;
	}

	/** Where it lays siege to the town. */
	double linesOf(Army army) {
		// The town that defenders are for is behind them.
		if (army.is(Kind.DEFENDERS)) return army.way.length();
		int radius = living.story().place(army.orders.target()).map(p -> p.plan().radius()).orElse(40);
		return army.way.length() - Math.min(radius + (army.is(Kind.RAIDERS) ? SIEGE_LINES / 2 : SIEGE_LINES), army.way.length() / 2);
	}

	/** What comes next once it has rested or marched for a while. */
	private void decide(Army army, int ticks) {
		if (isMeeting(army)) {
			Army enemy = opponentOf(army).orElseThrow();
			meet(army.is(Kind.INVADERS) ? army : enemy, army.is(Kind.INVADERS) ? enemy : army);
			return;
		}
		if (army.rest > 0) {
			army.rest = Math.max(0, army.rest - ticks);
			if (army.rest > 0) {
				if (army.stage == Stage.CAMPS) hostOf(army).ifPresent(h -> singAtCamp(army, h));
				return;
			}
			if (songs.remove(army.id) != null) hostOf(army).ifPresent(h -> SoundModule.hush(h.leader()));
			if (army.stage == Stage.BESIEGES) storm(army);
			else army.stage = Stage.MARCHES;
			hostOf(army).ifPresent(h -> {
				h.campAt(null);
				if (army.stage == Stage.MARCHES) horn(h, army, HornCall.MARCH);
			});
			return;
		}
		if (army.stage == Stage.ATTACKS) {
			// Either its raid is under way, or that was called off.
			if (!living.isIdle()) return;
			if (army.is(Kind.INVADERS) && !living.raids().isUnderWay()) turnBack(army, "");
			else if (army.is(Kind.RAIDERS) && !living.raids().isUnderWay()) disband(army, "The raid is over, and you are free of your promise.");
			return;
		}
		if (!army.isMarching() || army.travelled < nextStop(army) - 1) return;
		if (army.meeting >= 0 && army.travelled >= army.meeting - 1) {
			rest(army, Stage.WAITS, 0);
		} else if (army.travelled >= linesOf(army) - 1) {
			if (army.is(Kind.RAIDERS)) army.stage = Stage.ATTACKS;
			else {
				rest(army, Stage.BESIEGES, level.getRandom().nextIntBetweenInclusive(3 * MINUTE, CAMP));
				witnesses(army.orders.target()).forEach(p -> Caravans.tell(p, "An army of " + peopleName(army.orders.civ()) + " stands before " + nameOf(army.orders.target()) + ".", ChatFormatting.RED));
			}
		} else {
			army.rested = true;
			rest(army, Stage.CAMPS, CAMP);
		}
	}

	private void rest(Army army, Stage stage, int ticks) {
		army.stage = stage;
		army.rest = ticks;
		hostOf(army).ifPresent(host -> camp(army, host));
	}

	private void camp(Army army, Host host) {
		if (army.isMarching() || army.stage == Stage.ATTACKS) return;
		BlockPos middle = host.leader().blockPosition();
		// Those who gather in their own town need no tents.
		boolean inTown = living.story().placeAt(middle.getX(), middle.getZ()).isPresent();
		BlockPos known = data.tents.stream().filter(t -> t.army() == army.id && t.pos().closerThan(middle, 32)).map(ArmyData.Tent::pos).findFirst().orElse(null);
		host.campAt(inTown ? middle : known != null ? known : Camps.pitch(level, living.story(), data, army, middle));
	}

	private Host appear(Army army) {
		HistoricalFigure general = generalOf(army).orElse(null);
		Host host = Host.appear(level, living.story(), army, general, raceOf(army));
		if (host == null) return null;
		hosts.put(army.id, host);
		camp(army, host);
		return host;
	}

	private String raceOf(Army army) {
		return living.story().history().entity(army.orders.civ()).map(e -> e.race()).filter(r -> !r.isBlank()).orElse("HUMAN");
	}

	/** The first time a player sees an army, they learn whose it is. */
	private void greet(Army army, Host host) {
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(host.leader()) > 48 || !host.meets(player) || army.sworn.containsKey(player.getUUID())) continue;
			boolean hostile = Kin.isHostile(player, army.orders.civ());
			String who = "An army of " + peopleName(army.orders.civ()), town = nameOf(army.orders.target());
			Caravans.tell(player, who + switch (army.stage) {
				case MUSTERS -> " gathers here to march on " + town + ".";
				case MARCHES, CAMPS -> army.is(Kind.DEFENDERS) ? " is on its way to defend " + town + "." : " is on its way to " + town + ", which " + peopleName(army.orders.foe()) + " hold.";
				case WAITS -> " waits here for the enemies of " + town + ".";
				case BESIEGES, ATTACKS -> " stands before " + town + ".";
			}, hostile ? ChatFormatting.RED : ChatFormatting.GRAY);
			learn(army, player);
		}
	}

	/** They know of it from now on, even without a mark on their map. */
	void learn(Army army, ServerPlayer player) {
		if (army.known.putIfAbsent(player.getUUID(), MapMarker.NEW) == null) data.setDirty();
	}

	// --- Battles -----------------------------------------------------------------------------------------------------

	/** The army that this one will meet on the way, if there is one. */
	Optional<Army> opponentOf(Army army) {
		return army.is(Kind.RAIDERS) ? Optional.empty()
			: data.armies.stream().filter(a -> a != army && a.orders.campaign() == army.orders.campaign()).findFirst();
	}

	private boolean isMeeting(Army army) {
		Army enemy = opponentOf(army).orElse(null);
		return enemy != null && army.rest == 0 && army.travelled + enemy.travelled >= army.way.length() - CHARGE;
	}

	private Optional<Clash> clashOf(Army army) { return clashes.stream().filter(c -> c.invaders == army || c.defenders == army).findFirst(); }

	private void meet(Army invaders, Army defenders) {
		if (clashOf(invaders).isPresent()) return;
		boolean seen = isWithin(invaders.position(), NEAR) || isWithin(defenders.position(), NEAR);
		Host first = !seen ? null : hostOf(invaders).orElseGet(() -> appear(invaders)), second = first == null ? null : hostOf(defenders).orElseGet(() -> appear(defenders));
		if (second == null) {
			Campaign.Report report = reportOf(invaders);
			tell(invaders, () -> living.meet(report));
			return;
		}
		first.inBattle = true;
		second.inBattle = true;
		if (invaders.edge >= 110) first.hearten(LONGEST_BATTLE);
		if (invaders.edge <= 90) second.hearten(LONGEST_BATTLE);
		clashes.add(new Clash(invaders, defenders));
		horn(first, invaders, HornCall.ATTACK);
		around(first.leader().blockPosition(), WITH_IT).forEach(p -> Caravans.tell(p, "The armies of " + peopleName(invaders.orders.civ()) + " and "
			+ peopleName(defenders.orders.civ()) + " meet in battle!", ChatFormatting.RED));
	}

	/** By the fire, someone always knows a song. */
	private void singAtCamp(Army army, Host host) {
		long now = level.getGameTime();
		if (now < songs.getOrDefault(army.id, 0L) || level.getNearestPlayer(host.leader(), CAMP_SONG) == null) return;
		int song = SoundModule.sing(host.leader(), SoundModule.band(level, living.story(), army.orders.civ()), now / MINUTE);
		songs.put(army.id, now + song + MINUTE);
	}

	private void horn(Host host, Army army, HornCall call) { SoundModule.horn(level, host.leader().blockPosition(), SoundModule.band(level, living.story(), army.orders.civ()), call); }

	/** Those who fight another army near this player. */
	Optional<Integer> attackersNear(ServerPlayer player) {
		return clashes.stream().filter(c -> hosts.containsKey(c.invaders.id) && c.invaders.position().distance(player.getX(), player.getZ()) < WITH_IT).map(c -> c.invaders.orders.civ()).findFirst();
	}

	private void fight(Clash clash, int ticks) {
		Host first = hosts.get(clash.invaders.id), second = hosts.get(clash.defenders.id);
		if (first == null || second == null || !isWithin(clash.invaders.position(), FAR) && !isWithin(clash.defenders.position(), FAR)) {
			// Nobody is left to see how it ends.
			clashes.remove(clash);
			putAway(clash.invaders.id);
			putAway(clash.defenders.id);
			Campaign.Report report = reportOf(clash.invaders);
			tell(clash.invaders, () -> living.meet(report));
			return;
		}
		clash.fought += ticks;
		first.charge(second);
		second.charge(first);
		note(first, clash.withDefenders);
		note(second, clash.withInvaders);
		boolean lost = first.left() <= Ranks.BROKEN, won = second.left() <= Ranks.BROKEN;
		if (!lost && !won && clash.fought < LONGEST_BATTLE) return;
		if (lost == won) won = first.left() >= second.left();
		end(clash, won);
	}

	/** Notes down which players hurt someone here. */
	private static void note(Host host, Set<String> names) {
		for (Mob soldier : host.soldiers()) {
			if (soldier.getLastHurtByPlayer() instanceof ServerPlayer player) names.add(Legends.nameOf(player));
		}
	}

	private void end(Clash clash, boolean won) {
		clashes.remove(clash);
		clash.withInvaders.addAll(clash.defenders.enemies);
		clash.withDefenders.addAll(clash.invaders.enemies);
		Army winner = won ? clash.invaders : clash.defenders, loser = won ? clash.defenders : clash.invaders;
		Set<String> withWinner = won ? clash.withInvaders : clash.withDefenders;
		BlockPos where = hosts.get(winner.id).leader().blockPosition();
		around(where, WITH_IT).forEach(p -> Caravans.tell(p, peopleName(winner.orders.civ()) + " have won the battle on the way to " + nameOf(winner.orders.target()) + ".", ChatFormatting.GOLD));
		for (ServerPlayer player : around(where, WITH_IT)) {
			if (winner.sworn.containsKey(player.getUUID())) pay(winner, player);
			else if (withWinner.contains(Legends.nameOf(player))) Standing.earn(player, winner.orders.civ(), THANKS);
		}
		hosts.get(winner.id).inBattle = false;
		horn(hosts.get(winner.id), winner, HornCall.VICTORY);
		hosts.get(loser.id).rout(where);
		Campaign.Report report = reportOf(clash.invaders);
		String withInvaders = names(clash.withInvaders), withDefenders = names(clash.withDefenders);
		disband(loser, "The battle is lost, and you are free of your promise.");
		tell(clash.invaders, () -> living.fought(report, won, withInvaders, withDefenders, where));
	}

	/** Too few are left to go on, because of a player or something else that they met. */
	private void scatter(Army army) {
		String enemies = names(army.enemies);
		BlockPos where = hosts.get(army.id).leader().blockPosition();
		for (ServerPlayer player : around(where, WITH_IT)) {
			Caravans.tell(player, "The army of " + peopleName(army.orders.civ()) + " scatters.", ChatFormatting.GOLD);
			if (army.enemies.contains(Legends.nameOf(player))) Standing.earn(player, army.orders.foe(), THANKS);
		}
		hosts.get(army.id).rout(where);
		if (army.is(Kind.RAIDERS)) {
			disband(army, "The army is beaten, and you are free of your promise.");
			living.raids().scattered(enemies);
		} else if (army.is(Kind.DEFENDERS)) {
			Army invaders = opponentOf(army).orElse(null);
			disband(army, "The army is beaten, and you are free of your promise.");
			if (invaders == null) return;
			Campaign.Report report = new Campaign.Report(invaders.orders.campaign(), invaders.size, 1, invaders.edge);
			tell(invaders, () -> living.fought(report, true, enemies, "", where));
		} else {
			turnBack(army, enemies);
		}
	}

	private void turnBack(Army army, String helper) {
		int campaign = army.orders.campaign();
		tell(army, () -> living.turnBack(campaign, helper));
	}

	/** An army falls upon the town. If a player is there, they fight it out. */
	private void storm(Army army) {
		if (witnesses(army.orders.target()).isEmpty() || living.forts().at(army.orders.target()).isPresent()) {
			Campaign.Report report = reportOf(army);
			tell(army, () -> living.storm(report));
		} else if (living.raids().isUnderWay()) {
			// One after the other.
			army.rest = MINUTE;
		} else {
			army.stage = Stage.ATTACKS;
			int count = hostOf(army).map(h -> h.standing().size()).orElseGet(() -> Ranks.bodies(army.size));
			Orders orders = army.orders;
			living.raids().storm(new Raid(orders.target(), orders.civ(), orders.foe(), orders.general(), count, orders.campaign()));
		}
	}

	/** The army that this raid is the end of, if it is on the road. */
	private Optional<Army> behind(Raid raid) {
		return data.armies.stream().filter(a -> a.orders.target() == raid.siteId() && a.orders.civ() == raid.attackerId()
			&& (raid.campaign() >= 0 ? a.is(Kind.INVADERS) && a.orders.campaign() == raid.campaign() : a.is(Kind.RAIDERS))).findFirst();
	}

	/** True while the raiders are still too far from the town to attack it. */
	boolean isLate(Raid raid) {
		return behind(raid).filter(a -> hosts.containsKey(a.id) && a.travelled < linesOf(a) - 30).isPresent();
	}

	/** Where the raiders come from, if someone can see them there. Others take their place now. */
	Optional<BlockPos> vanguard(Raid raid) {
		Army army = behind(raid).orElse(null);
		if (army == null) return Optional.empty();
		army.stage = Stage.ATTACKS;
		Optional<BlockPos> at = hostOf(army).map(h -> h.leader().blockPosition());
		putAway(army.id);
		return at;
	}

	/** True while a player is on the stretch of road that these raiders still have before them. */
	boolean canBeMet(Raid raid) {
		return behind(raid).filter(a -> isWithin(a.way.points().getLast(), (int) (a.way.length() - a.travelled) + FAR)).isPresent();
	}

	/** How many soldiers stand in their way where there would usually be this many: more if the town was warned, fewer if they know where to strike. */
	int defenders(Raid raid, int usual) {
		int edge = behind(raid).map(a -> a.edge).orElse(Campaign.USUAL_EDGE);
		// Behind a wall, more people dare to fight.
		if (living.walled().contains(raid.siteId())) usual += (usual + 1) / 2;
		return edge < Campaign.USUAL_EDGE ? usual * 2 : edge > Campaign.USUAL_EDGE ? (usual + 1) / 2 : usual;
	}

	/** The players who fight on the side of the raiders. */
	List<ServerPlayer> comrades(Raid raid) {
		return behind(raid).map(a -> a.sworn.keySet().stream().map(level::getPlayerByUUID).filter(ServerPlayer.class::isInstance).map(ServerPlayer.class::cast)
			.filter(p -> isWith(p, a)).toList()).orElse(List.of());
	}

	/** The fight for a town is over. */
	void concluded(Raid raid, boolean held) {
		List<ServerPlayer> comrades = comrades(raid);
		behind(raid).ifPresent(army -> {
			if (!held) comrades.forEach(p -> pay(army, p));
			comrades.forEach(p -> army.sworn.remove(p.getUUID()));
			String town = nameOf(army.orders.target());
			if (held) comrades.forEach(p -> Caravans.tell(p, town + " has held, and there is nobody left to pay you.", ChatFormatting.GRAY));
			if (army.is(Kind.RAIDERS)) remove(army);
		});
	}

	// --- Players -----------------------------------------------------------------------------------------------------

	private boolean isWith(ServerPlayer player, Army army) { return army.position().distance(player.getX(), player.getZ()) <= WITH_IT; }

	/** Keeps an eye on those who gave their word to an army. */
	private void watch() {
		Map<UUID, List<Soldiers.Pledge>> pledges = new HashMap<>();
		for (Army army : data.armies) {
			army.sworn.replaceAll((id, oath) -> {
				if (!(level.getPlayerByUUID(id) instanceof ServerPlayer player)) return oath;
				if (isWith(player, army)) {
					pledges.computeIfAbsent(id, i -> new ArrayList<>()).add(new Soldiers.Pledge(Standing.peopleOf(level, army.orders.civ()), Standing.peopleOf(level, army.orders.foe())));
				}
				if (oath.seen() || !seesEnemy(player, army)) return oath;
				Caravans.tell(player, "You have seen enough. The captain will want to hear of this.", ChatFormatting.GOLD);
				return new Oath(oath.kills(), true, false);
			});
		}
		Soldiers.pledge(pledges);
	}

	private boolean seesEnemy(ServerPlayer player, Army army) {
		Army enemy = opponentOf(army).orElse(null);
		if (enemy != null) return enemy.position().distance(player.getX(), player.getZ()) < IN_SIGHT;
		return !army.is(Kind.DEFENDERS) && living.story().place(army.orders.target())
			.filter(p -> p.distance(player.getBlockX(), player.getBlockZ()) <= p.plan().radius() + 24).isPresent();
	}

	boolean isSwornToEnemyOf(Army army, ServerPlayer player) {
		return data.armies.stream().anyMatch(a -> a.sworn.containsKey(player.getUUID()) && a.orders.civ() == army.orders.foe());
	}

	void swear(Army army, ServerPlayer player) {
		army.sworn.put(player.getUUID(), new Oath(0, false, false));
		learn(army, player);
		Standing.change(player, army.orders.foe(), GRUDGE);
		mark(army);
		watch();
		data.setDirty();
	}

	/** A player who sent out an army marches with it, if it can be met at all. */
	void lead(int campaign, ServerPlayer player) {
		data.armies.stream().filter(a -> a.is(Kind.INVADERS) && a.orders.campaign() == campaign && !isSwornToEnemyOf(a, player)).findFirst().ifPresent(a -> swear(a, player));
	}

	void release(Army army, ServerPlayer player) {
		army.sworn.remove(player.getUUID());
		watch();
		data.setDirty();
	}

	/** Whoever fought is gone, and nobody marks an army on their map any more. */
	void forget(ServerPlayer player) {
		for (Army army : data.armies) {
			army.sworn.remove(player.getUUID());
			Integer marker = army.known.remove(player.getUUID());
			if (marker != null) MapMarkers.of(level).remove(player.getUUID(), marker);
		}
		watch();
		data.setDirty();
	}

	/** The captain knows more about the enemy now. */
	void scouted(Army army, ServerPlayer player) {
		army.sworn.computeIfPresent(player.getUUID(), (id, oath) -> new Oath(oath.kills(), true, true));
		Army invaders = army.is(Kind.DEFENDERS) ? opponentOf(army).orElse(null) : army;
		if (invaders != null) invaders.edge = army.is(Kind.DEFENDERS) ? Ranks.foreseen(invaders.edge) : Ranks.scouted(invaders.edge);
		Standing.earn(player, army.orders.civ(), WARNED);
		data.setDirty();
	}

	/** For a fight that was won. The next one is paid again. */
	private void pay(Army army, ServerPlayer player) {
		Oath oath = army.sworn.get(player.getUUID());
		int pay = Ranks.pay(oath.kills(), oath.scouted());
		Money.give(player, Coins.silver(pay));
		player.giveExperiencePoints(10 + pay);
		Standing.earn(player, army.orders.civ(), THANKS);
		EverydaySkills.keptPromise(player);
		Caravans.tell(player, peopleName(army.orders.civ()) + " thank you and pay you " + Coins.silverWords(pay) + ".", ChatFormatting.GOLD);
		army.sworn.put(player.getUUID(), new Oath(0, oath.seen(), false));
	}

	/** True if this player can warn the people of this town of an army that they do not know about. */
	boolean canWarn(ServerPlayer player, int town) { return threatTo(town, a -> a.known.containsKey(player.getUUID()) && !a.sworn.containsKey(player.getUUID())).isPresent(); }

	private Optional<Army> threatTo(int town, Predicate<Army> test) {
		return data.armies.stream().filter(a -> a.is(Kind.INVADERS) && a.orders.target() == town && a.edge >= Campaign.USUAL_EDGE && a.stage != Stage.ATTACKS).filter(test).findFirst();
	}

	/** What someone says who hears that an army comes for their town. */
	String warn(ServerPlayer player, int town) {
		Army army = threatTo(town, a -> a.known.containsKey(player.getUUID())).orElse(null);
		if (army == null) return "We know, and we are ready.";
		army.edge = Ranks.foreseen(army.edge);
		Standing.earn(player, army.orders.foe(), WARNED);
		EverydaySkills.keptPromise(player);
		data.setDirty();
		return "Then there is no time to lose. We will double the watch, and " + peopleName(army.orders.civ()) + " will not find us asleep. Thank you.";
	}

	/** What someone in this town says about an army that the player has not heard of. It goes on their map. */
	Optional<String> hearsay(ServerPlayer player, int town) {
		Army army = data.armies.stream().filter(a -> !a.is(Kind.RAIDERS) && !a.known.containsKey(player.getUUID()) && a.stage != Stage.ATTACKS)
			.filter(a -> a.orders.home() == town || a.orders.target() == town || a.position().distance(player.getX(), player.getZ()) < CLOSE)
			// First of all, who comes for them.
			.min(Comparator.comparing((Army a) -> a.orders.kind()).thenComparingDouble(a -> a.position().distance(player.getX(), player.getZ()))).orElse(null);
		if (army == null) return Optional.empty();
		Road.Point at = army.position();
		boolean marked = markFor(army, player);
		String what = army.is(Kind.DEFENDERS) ? peopleName(army.orders.civ()) + " have sent an army to stop the one that marches on " + nameOf(army.orders.target()) + "."
			: army.orders.target() == town ? "Have you not heard? An army of " + peopleName(army.orders.civ()) + " is coming for us!"
			: "An army of " + peopleName(army.orders.civ()) + " marches on " + nameOf(army.orders.target()) + ".";
		return Optional.of(what + " It is " + Compass.describe(at.x() - player.getBlockX(), at.z() - player.getBlockZ()) + " now." + (marked ? " I will mark it on your map." : ""));
	}

	/** Puts it on the player's map. False if there is no room. */
	private boolean markFor(Army army, ServerPlayer player) {
		MapMarkers markers = MapMarkers.of(level);
		Road.Point at = army.position();
		MapMarker.Color color = Kin.isHostile(player, army.orders.civ()) ? MapMarker.Color.RED : MapMarker.Color.PURPLE;
		String name = MapMarker.clean("Army of " + peopleName(army.orders.civ()));
		boolean saved = markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, name, at.x(), heightAt(at), at.z(), color, true));
		army.known.put(player.getUUID(), saved ? markers.of(player.getUUID()).getLast().id() : MapMarker.NEW);
		data.setDirty();
		return saved;
	}

	/** Moves its markers along. Those who fight for it always know where it is. */
	private void mark(Army army) {
		MapMarkers markers = MapMarkers.of(level);
		Road.Point at = army.position();
		for (UUID id : army.sworn.keySet()) {
			if (army.known.getOrDefault(id, MapMarker.NEW) == MapMarker.NEW && level.getPlayerByUUID(id) instanceof ServerPlayer player) markFor(army, player);
		}
		army.known.replaceAll((player, id) -> {
			if (id == MapMarker.NEW) return id;
			// Players can take a marker away.
			MapMarker marker = markers.of(player).stream().filter(m -> m.id() == id).findFirst().orElse(null);
			if (marker == null) return MapMarker.NEW;
			if (marker.x() != at.x() || marker.z() != at.z()) markers.save(player, marker.at(at.x(), heightAt(at), at.z()));
			return id;
		});
	}

	/** For the journal. */
	List<AdventurerView.Promise> promises(ServerPlayer player) {
		List<AdventurerView.Promise> promises = new ArrayList<>();
		for (Army army : data.armies) {
			Oath oath = army.sworn.get(player.getUUID());
			if (oath == null) continue;
			Road.Point at = army.position();
			String plea = oath.seen() && !oath.scouted() ? "You have seen the enemy. Tell the captain about it."
				: army.is(Kind.DEFENDERS) ? "Stop the army that marches on " + nameOf(army.orders.target()) + "." : "March with us on " + nameOf(army.orders.target()) + ", and take part in the battle.";
			promises.add(new AdventurerView.Promise("Fight for " + peopleName(army.orders.civ()), generalOf(army).map(f -> Names.title(f.name())).orElse("The captain"),
				nameOf(army.orders.home()), plea, AdventurerView.State.OPEN, army.orders.target(),
				"The army is " + Compass.describe(at.x() - player.getBlockX(), at.z() - player.getBlockZ())));
		}
		return promises;
	}

	/** Someone used a body that belongs to an army. Null if there is nothing to say. */
	InteractionResult use(ServerPlayer player, Entity entity, InteractionHand hand) {
		Host host = hosts.values().stream().filter(h -> h.has(entity)).findFirst().orElse(null);
		if (host == null || !host.standing().contains(entity) || Kin.isHostile(player, host.army.orders.civ())) return null;
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.SUCCESS;
		if (entity != host.leader()) {
			player.sendOverlayMessage(Component.literal("Talk to our captain, " + host.leader().getName().getString() + "."));
			return InteractionResult.SUCCESS;
		}
		new ArmyTalk(this, level, living.story(), player, host).talk();
		return InteractionResult.SUCCESS;
	}

	/** Returns false if the speaker does not lead an army. */
	boolean replied(ServerPlayer player, Entity speaker, String reply) {
		Host host = hosts.values().stream().filter(h -> h.leader() == speaker).findFirst().orElse(null);
		if (host == null) return false;
		new ArmyTalk(this, level, living.story(), player, host).reply(reply);
		return true;
	}

	/** Call when anything dies. */
	void died(LivingEntity entity, DamageSource source) {
		if (!(source.getEntity() instanceof ServerPlayer killer)) return;
		Host host = hosts.values().stream().filter(h -> h.has(entity)).findFirst().orElse(null);
		if (host != null) {
			host.army.enemies.add(Legends.nameOf(killer));
			if (host.army.sworn.containsKey(killer.getUUID())) {
				release(host.army, killer);
				Caravans.tell(killer, "You killed one of your own. The army wants nothing more to do with you.", ChatFormatting.RED);
				host.fightBack(killer);
			}
		}
		Role role = MobRoles.of(entity);
		if (role == null || role == Role.CITIZEN) return;
		int civ = Standing.peopleOf(level, MobRoles.civilizationOf(entity));
		for (Army army : data.armies) {
			if (Standing.peopleOf(level, army.orders.foe()) != civ || !isWith(killer, army)) continue;
			army.sworn.computeIfPresent(killer.getUUID(), (id, oath) -> new Oath(oath.kills() + 1, oath.seen(), oath.scouted()));
		}
	}

	// --- Small things ------------------------------------------------------------------------------------------------

	/** Its campaign waits until history has written this down. */
	private void tell(Army army, Runnable chapter) {
		if (!undecided.add(army.orders.campaign())) return;
		untold.add(chapter);
	}

	/** Its people go home. Whoever a player sees leaves on foot. */
	private void disband(Army army, String words) {
		for (UUID id : army.sworn.keySet()) {
			if (level.getPlayerByUUID(id) instanceof ServerPlayer player) Caravans.tell(player, words, ChatFormatting.GOLD);
		}
		Host host = hosts.remove(army.id);
		if (host != null) leftovers.addAll(host.letGo());
		remove(army);
	}

	void remove(Army army) {
		clashOf(army).ifPresent(clash -> {
			clashes.remove(clash);
			hostOf(clash.invaders).ifPresent(h -> h.inBattle = false);
			hostOf(clash.defenders).ifPresent(h -> h.inBattle = false);
		});
		putAway(army.id);
		army.known.forEach((player, marker) -> MapMarkers.of(level).remove(player, marker));
		data.armies.remove(army);
		data.setDirty();
		int general = army.orders.general();
		if (general < 0) return;
		StoryData.of(level).away.remove(general);
		int home = living.story().history().figure(general).flatMap(living.story().history()::homeOf).map(Site::id).orElse(-1);
		if (living.embodiedAt(general) != home) living.disembodied(general);
		if (home >= 0) living.upkeep().refresh(home);
	}

	private void putAway(int id) {
		Host host = hosts.remove(id);
		if (host != null) host.putAway();
	}

	Optional<HistoricalFigure> generalOf(Army army) {
		return Optional.ofNullable(living.story().world().figure(army.orders.general())).filter(f -> f.isAlive() && !StoryData.of(level).isGone(f.id()));
	}

	String nameOf(int site) { return Names.title(living.story().history().siteName(site)); }
	String peopleName(int civ) { return Names.title(living.story().history().entityName(civ)); }

	private static String names(Set<String> players) { return String.join(" and ", players); }

	private List<ServerPlayer> witnesses(int site) {
		StoryLevel.PlacedSite place = living.story().place(site).orElse(null);
		return place == null ? List.of() : living.raids().witnesses(place);
	}

	private List<ServerPlayer> around(BlockPos pos, int blocks) {
		return level.players().stream().filter(p -> p.blockPosition().closerThan(pos, blocks)).toList();
	}

	private int heightAt(Road.Point at) { return living.story().dry().at(at.x(), at.z()) + 1; }

	private boolean isWithin(Road.Point at, int blocks) {
		return level.players().stream().anyMatch(p -> at.distance(p.getX(), p.getZ()) < blocks);
	}
}
