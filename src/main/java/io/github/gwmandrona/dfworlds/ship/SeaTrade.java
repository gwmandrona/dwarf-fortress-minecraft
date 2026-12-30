package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.HistoryRules;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Ports;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Trading ships between the harbors around the players, and the pirates who live off them. */
public final class SeaTrade {
	/** Bodies appear within the first distance of a player and go beyond the second. */
	private static final int NEAR = 118, FAR = 158;
	/** No new ship comes into being this close to a player. */
	private static final int UNSEEN = 190;
	private static final int SECOND = 20, MINUTE = 1200;
	private static final int IN_HARBOR = 7000, AT_HOME = 2400;
	/** Blocks around a player in which ships are under way, and the longest trip. */
	private static final int AROUND = 2600, LONGEST = 7000;
	private static final int MOST = 5;
	/** Chance that something goes wrong on a trip that nobody sees, and that pirates come while a player guards her. */
	private static final double LOST = 0.05, RAIDED = 0.6;
	/** Chance each minute that pirates find a player at sea. */
	private static final double FOUND = 0.1;
	private static final int PAUSE = 7 * MINUTE, SAFE = 260;
	private static final int THANKS = 4, ROBBED = -10;

	private static final Map<ServerLevel, SeaTrade> LEVELS = new WeakHashMap<>();

	private final ServerLevel level;
	private final Map<Integer, Crew> crews = new HashMap<>();
	private final List<Raider> raiders = new ArrayList<>();
	private final Map<Long, CompletableFuture<Optional<Road>>> ways = new HashMap<>();
	private final Map<UUID, Long> lastRaid = new HashMap<>();
	private final Random dice = new Random();
	private @Nullable SeaChart chart;
	private @Nullable CompletableFuture<List<Harbor>> all;
	private boolean seeded;
	private int clock = MINUTE - 60;
	/** For tests: nobody sets out and no pirates come unless told to. */
	boolean quiet;

	private SeaTrade(ServerLevel level) {
		this.level = level;
		seeded = !SeaData.of(level).voyages.isEmpty();
	}

	static void init() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LEVELS.clear());
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % SECOND == 0 && !level.players().isEmpty() && Ports.of(level).isPresent()) of(level).tick();
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity.level() instanceof ServerLevel level) || !LEVELS.containsKey(level)) return;
			ServerPlayer killer = source.getEntity() instanceof ServerPlayer player ? player : null;
			SeaTrade trade = of(level);
			for (Raider raider : List.copyOf(trade.raiders)) if (raider.has(entity)) raider.died(level, entity, killer);
			for (Crew crew : List.copyOf(trade.crews.values())) {
				if (!crew.has(entity)) continue;
				if (killer != null) crew.attackedBy(killer);
				if (entity == crew.trader()) trade.lose(crew, killer, crew.raider);
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, before, taken, blocked) -> {
			if (entity.level() instanceof ServerLevel level && LEVELS.containsKey(level) && source.getEntity() instanceof ServerPlayer player) {
				of(level).crews.values().stream().filter(crew -> crew.has(entity)).toList().forEach(crew -> crew.attackedBy(player));
			}
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer visitor) || player.isSpectator() || !(level instanceof ServerLevel here) || !LEVELS.containsKey(here)) return InteractionResult.PASS;
			Crew crew = of(here).crews.values().stream().filter(c -> c.trader() == entity).findFirst().orElse(null);
			if (crew == null) return InteractionResult.PASS;
			if (hand == InteractionHand.MAIN_HAND) new SeaTalk(of(here), crew, visitor).talk();
			return InteractionResult.SUCCESS;
		});
	}

	static SeaTrade of(ServerLevel level) { return LEVELS.computeIfAbsent(level, SeaTrade::new); }

	Optional<Ports> ports() { return Ports.of(level); }

	Optional<Crew> crewOf(Entity captain) { return crews.values().stream().filter(c -> c.trader() == captain).findFirst(); }

	Optional<Crew> crewOf(Voyage voyage) { return Optional.ofNullable(crews.get(voyage.id)); }

	List<Voyage> voyages() { return List.copyOf(SeaData.of(level).voyages); }

	List<Raider> raiders() { return List.copyOf(raiders); }

	// --- Each second -------------------------------------------------------------------------------------------------

	private void tick() {
		Ports ports = ports().orElseThrow();
		Treasures.tick(level);
		// Nobody waits for pirates who stand still at the edge of what the game runs.
		for (Raider raider : raiders()) if (!raider.ship().isRemoved() && !level.isPositionEntityTicking(raider.ship().blockPosition()) && level.getNearestPlayer(raider.ship(), 64) == null) raider.putAway();
		raiders.removeIf(raider -> raider.crew().isEmpty() || raider.ship().isRemoved() && raider.crew().stream().allMatch(p -> level.getNearestPlayer(p, 64) == null));
		if (!level.getGameRules().get(HistoryRules.CARAVANS)) {
			List.copyOf(crews.values()).forEach(Crew::putAway);
			crews.clear();
			SeaData.of(level).voyages.clear();
			return;
		}
		for (Voyage voyage : voyages()) advance(ports, voyage);
		clock += SECOND;
		if (clock >= MINUTE && !quiet) {
			clock = 0;
			schedule(ports);
			lookForPrey(ports);
		}
		SeaData.of(level).setDirty();
	}

	private void advance(Ports ports, Voyage voyage) {
		Crew crew = crews.get(voyage.id);
		if (crew == null) {
			if (isWithin(voyage.position(), NEAR)) crew = Crew.appear(this, level, ports, voyage);
			if (crew == null) {
				onPaper(ports, voyage);
				return;
			}
			crews.put(voyage.id, crew);
		}
		if (crew.ship.captain() != crew) {
			// Somebody else holds her helm now.
			lose(crew, null, null);
		} else if (crew.ship.isRemoved() || crew.guest().isEmpty() && (!isWithin(voyage.position(), FAR) || !level.isPositionEntityTicking(crew.ship.blockPosition()))) {
			crews.remove(voyage.id);
			crew.putAway();
		}
	}

	private void onPaper(Ports ports, Voyage voyage) {
		if (voyage.isResting()) {
			voyage.rest = Math.max(0, voyage.rest - SECOND);
			if (voyage.rest == 0) depart(voyage);
			return;
		}
		voyage.travelled = Math.min(voyage.way.length(), voyage.travelled + Crew.PACE * SECOND);
		if (voyage.left() > 0) return;
		if (dice.nextDouble() < LOST && strength().isPresent() && voyage.hired.isEmpty()) {
			Road.Point middle = voyage.way.at(voyage.way.length() / 2);
			ports.gangs(middle.x(), middle.z(), 3000).stream().findFirst().ifPresentOrElse(gang -> {
				ports.lost(voyage.from(), voyage.goal(), gang, "");
				SeaData.of(level).voyages.remove(voyage);
			}, () -> arrive(voyage));
		} else {
			arrive(voyage);
		}
	}

	/** A player who is with her gets closer to being paid. */
	void sailed(Voyage voyage, double blocks) {
		if (voyage.hired.isEmpty()) return;
		Road.Point at = voyage.position();
		voyage.hired.replaceAll((id, c) -> level.getPlayerByUUID(id) instanceof ServerPlayer p && at.distance(p.getX(), p.getZ()) < 72 ? new Voyage.Contract(c.pay(), c.from(), c.sailed() + blocks, c.fought()) : c);
	}

	void arrive(Voyage voyage) {
		Ports ports = ports().orElse(null);
		if (ports == null) return;
		voyage.travelled = voyage.way.length();
		voyage.raid = -1;
		voyage.rest = voyage.homeward ? AT_HOME : IN_HARBOR;
		Road.Point at = voyage.position();
		boolean guarded = false;
		for (Map.Entry<UUID, Voyage.Contract> hired : voyage.hired.entrySet()) {
			if (!(level.getPlayerByUUID(hired.getKey()) instanceof ServerPlayer player)) continue;
			Voyage.Contract contract = hired.getValue();
			double share = contract.sailed() / Math.max(1, voyage.way.length() - contract.from());
			if (share < 0.5 || at.distance(player.getX(), player.getZ()) > NEAR) {
				tell(player, voyage.name() + " has reached " + ports.nameOf(voyage.goal()) + " without you. They pay only those who sail along.", ChatFormatting.GRAY);
				continue;
			}
			int pay = Math.max(1, (int) Math.round(contract.pay() * Math.min(1, share * 1.1)));
			Money.give(player, Coins.silver(pay));
			Standing.earn(player, voyage.civ, contract.fought() ? THANKS + 2 : THANKS);
			EverydaySkills.keptPromise(player);
			player.giveExperiencePoints(10 + pay / 2);
			tell(player, voyage.name() + " has reached " + ports.nameOf(voyage.goal()) + ". The captain thanks you and pays you " + Coins.silverWords(pay) + ".", ChatFormatting.GOLD);
			ports.brought(voyage.from(), voyage.goal(), contract.fought(), Legends.nameOf(player));
			guarded = true;
		}
		voyage.hired.clear();
		if (!guarded) ports.arrived(voyage.goal());
	}

	void depart(Voyage voyage) {
		if (voyage.homeward) {
			// She does not vanish before anyone's eyes.
			if (crews.containsKey(voyage.id)) voyage.rest = 200;
			else SeaData.of(level).voyages.remove(voyage);
			return;
		}
		voyage.homeward = true;
		voyage.way = voyage.way.reversed();
		voyage.travelled = 0;
		voyage.seed++;
		voyage.sold.clear();
		plotRaid(voyage);
		for (UUID id : voyage.hired.keySet()) if (level.getPlayerByUUID(id) instanceof ServerPlayer player) tell(player, voyage.name() + " casts off.", ChatFormatting.GOLD);
	}

	private void plotRaid(Voyage voyage) {
		Strength strength = strength().orElse(null);
		if (voyage.hired.isEmpty() || strength == null || dice.nextDouble() >= strength.odds(RAIDED)) return;
		double from = Math.max(voyage.travelled + 120, voyage.way.length() * 0.2), to = voyage.way.length() * 0.8;
		if (from < to) voyage.raid = from + dice.nextDouble() * (to - from);
	}

	void hire(Voyage voyage, ServerPlayer player) {
		voyage.hired.put(player.getUUID(), new Voyage.Contract(voyage.pay(), voyage.isResting() ? 0 : voyage.travelled, 0, false));
		if (!voyage.isResting() && voyage.raid < 0) plotRaid(voyage);
	}

	/** She will not arrive. @param robber a player, if one did it. @param raider pirates, if they did */
	void lose(Crew crew, @Nullable ServerPlayer robber, @Nullable Raider raider) {
		Voyage voyage = crew.voyage;
		if (!SeaData.of(level).voyages.remove(voyage)) return;
		crews.remove(voyage.id);
		String name = robber == null ? "" : Legends.nameOf(robber);
		ports().ifPresent(ports -> ports.lost(voyage.from(), voyage.goal(), raider == null || robber != null ? null : raider.gang, name));
		if (robber != null) {
			Crime.robbed(robber, voyage.civ);
			Standing.change(robber, voyage.civ, ROBBED);
		}
		for (UUID id : voyage.hired.keySet()) {
			if (level.getPlayerByUUID(id) instanceof ServerPlayer player && player != robber) tell(player, voyage.name() + ", which you promised to guard, is lost.", ChatFormatting.RED);
		}
	}

	/** They give up their cargo, but keep the ship. */
	void rob(Crew crew, ServerPlayer player) {
		crew.robbed = true;
		Money.stacks(Coins.silver(25 + dice.nextInt(35)), "").forEach(coins -> crew.trader().spawnAtLocation(level, coins));
		lose(crew, player, null);
	}

	// --- Pirates -----------------------------------------------------------------------------------------------------

	/** Empty if there are none in this world. */
	private Optional<Strength> strength() {
		return level.getGameRules().get(WorldSettings.PIRATES) && level.getDifficulty() != Difficulty.PEACEFUL ? Optional.of(level.getGameRules().get(WorldSettings.PIRATE_STRENGTH)) : Optional.empty();
	}

	private void lookForPrey(Ports ports) {
		Strength strength = strength().orElse(null);
		if (strength == null) return;
		for (ServerPlayer player : level.players()) {
			if (!(Ship.under(player) instanceof Ship ship) || ship.captain() != null || player.isCreative() || Math.abs(ship.speed()) < 0.08) continue;
			if (level.getGameTime() - lastRaid.getOrDefault(player.getUUID(), -(long) PAUSE) < PAUSE || !raiders.isEmpty() || !isOpenSea(ports, ship.position())) continue;
			boolean laden = SeaData.of(level).freight.stream().anyMatch(f -> f.player().equals(player.getUUID()));
			if (dice.nextDouble() < strength.odds(laden ? FOUND * 1.6 : FOUND)) attack(ship, kindFor(ship), null);
		}
	}

	private ShipKind kindFor(Ship ship) {
		int length = ship.hull().sizeZ;
		return length < 20 ? ShipKind.CUTTER : length < 34 || dice.nextBoolean() ? ShipKind.COG : ShipKind.CARRACK;
	}

	/** Far from harbors, with deep water on all sides. */
	private boolean isOpenSea(Ports ports, Vec3 at) {
		int x = (int) at.x, z = (int) at.z;
		if (!ports.harbors().near(x - SAFE, z - SAFE, x + SAFE, z + SAFE).isEmpty()) return false;
		for (int turn = 0; turn < 8; turn++) if (!isDeep(ports, x + (int) (70 * Math.cos(turn * Math.PI / 4)), z + (int) (70 * Math.sin(turn * Math.PI / 4)))) return false;
		return true;
	}

	private static boolean isDeep(Ports ports, int x, int z) {
		Column column = ports.terrain().column(x, z);
		return column.feature() == Column.Feature.OCEAN && column.groundY() <= Harbor.DEEP;
	}

	/** Pirates come over the horizon. Null if there is no place for them, or nobody who would do such a thing. */
	@Nullable Raider attack(Ship target, ShipKind kind, @Nullable Crew victims) {
		Ports ports = ports().orElse(null);
		if (ports == null) return null;
		List<Ports.Gang> gangs = ports.gangs(target.getBlockX(), target.getBlockZ(), 6000);
		if (gangs.isEmpty()) return null;
		Ports.Gang gang = gangs.get(dice.nextInt(Math.min(3, gangs.size())));
		int size = strength().orElse(Strength.USUAL).crowd(kind.crew + (level.getDifficulty() == Difficulty.HARD ? 1 : 0));
		for (int attempt = 0; attempt < 24; attempt++) {
			// Ahead of her, so that the chase is short.
			double turn = Math.toRadians(target.getYRot() + (dice.nextDouble() - 0.5) * (60 + attempt * 12)), away = 105 - attempt * 2;
			Vec3 at = target.position().add(-Math.sin(turn) * away, 0, Math.cos(turn) * away);
			if (!isDeep(ports, (int) at.x, (int) at.z) || !isAwake(at)) continue;
			Raider raider = Raider.appear(this, level, ports, gang, kind, size, target, victims, at);
			if (raider == null) continue;
			raiders.add(raider);
			level.players().stream().filter(p -> p.distanceTo(target) < 80).forEach(p -> lastRaid.put(p.getUUID(), level.getGameTime()));
			return raider;
		}
		return null;
	}

	/** Whether the game runs all the water around a place. With a short view distance it ends before the horizon. */
	private boolean isAwake(Vec3 at) {
		for (int dx = -24; dx <= 24; dx += 24) for (int dz = -24; dz <= 24; dz += 24) if (!level.isPositionEntityTicking(BlockPos.containing(at.add(dx, 0, dz)))) return false;
		return true;
	}

	/** Pirates let go of a ship. */
	void free(@Nullable Crew victims, boolean beaten) {
		if (victims == null || victims.raider == null) return;
		victims.raider = null;
		if (!beaten) return;
		victims.voyage.hired.replaceAll((id, c) -> new Voyage.Contract(c.pay(), c.from(), c.sailed(), true));
		for (ServerPlayer player : level.players()) if (player.distanceTo(victims.ship) < 80 && victims.trader().isAlive()) player.sendSystemMessage(victims.line("We owe you our lives. Back on course!"));
	}

	/** The nearest harbor hears who made the sea safer. */
	void thank(ServerPlayer player) {
		ports().ifPresent(ports -> ports.harbors().known().stream().filter(h -> ports.isOpen(h.site())).min(java.util.Comparator.comparingDouble(h -> Math.hypot(h.x() - player.getX(), h.z() - player.getZ())))
			.ifPresent(h -> Standing.earn(player, ports.civOf(h.site()), 3)));
		player.giveExperiencePoints(30);
	}

	CompletableFuture<int[]> hideout(Vec3 from) {
		Ports ports = ports().orElseThrow();
		long seed = dice.nextLong();
		return CompletableFuture.supplyAsync(() -> Treasures.hideout(ports, (int) from.x, (int) from.z, seed), Util.backgroundExecutor());
	}

	// --- New ships ---------------------------------------------------------------------------------------------------

	/** Every harbor of the world, once they have been looked for. */
	List<Harbor> harbors() {
		Ports ports = ports().orElseThrow();
		if (all == null) all = CompletableFuture.supplyAsync(ports.harbors()::all, Util.backgroundExecutor());
		return all.isDone() ? all.join() : List.of();
	}

	private void schedule(Ports ports) {
		List<Harbor> harbors = harbors();
		if (harbors.isEmpty()) {
			clock = MINUTE - 100;
			return;
		}
		for (ServerPlayer player : level.players()) {
			List<Harbor> near = harbors.stream().filter(h -> ports.isOpen(h.site()) && Math.hypot(h.x() - player.getX(), h.z() - player.getZ()) < AROUND).toList();
			if (near.isEmpty()) continue;
			int wanted = Math.clamp(1 + near.size() / 2, 1, MOST);
			long there = voyages().stream().filter(v -> near.stream().anyMatch(h -> h.site() == v.home || h.site() == v.market)).count();
			for (long i = there; i < (seeded ? Math.min(wanted, there + 1) : wanted); i++) setOut(ports, harbors, near);
		}
		if (!voyages().isEmpty()) seeded = true;
	}

	private void setOut(Ports ports, List<Harbor> harbors, List<Harbor> near) {
		Harbor one = near.get(dice.nextInt(near.size()));
		List<Harbor> partners = new ArrayList<>(partners(ports, harbors, one));
		if (partners.isEmpty()) return;
		Harbor other = partners.get(Math.min(dice.nextInt(partners.size()), dice.nextInt(partners.size())));
		boolean out = dice.nextBoolean();
		Harbor home = out ? one : other, market = out ? other : one;
		if (voyages().stream().anyMatch(v -> v.home == home.site() && v.market == market.site() || v.market == home.site() && v.home == market.site())) return;
		Road way = way(ports, home, market).getNow(Optional.empty()).orElse(null);
		if (way == null || way.length() > LONGEST) return;
		double travelled = seeded ? 0 : dice.nextDouble() * 0.9 * way.length();
		if (isWithin(way.at(travelled), UNSEEN)) return;
		send(ports, home, market, way, travelled);
	}

	/** Harbors that trade with this one, the nearest first. */
	List<Harbor> partners(Ports ports, List<Harbor> harbors, Harbor from) {
		return harbors.stream().filter(h -> h != from && ports.mayTrade(from.site(), h.site()) && Math.hypot(h.x() - from.x(), h.z() - from.z()) < LONGEST * 0.75)
			.sorted(java.util.Comparator.comparingDouble(h -> Math.hypot(h.x() - from.x(), h.z() - from.z()))).toList();
	}

	Voyage send(Ports ports, Harbor home, Harbor market, Road way, double travelled) {
		SeaData data = SeaData.of(level);
		ShipKind kind = home.large() && market.large() ? dice.nextInt(5) < 2 ? ShipKind.CARRACK : ShipKind.COG : dice.nextInt(3) == 0 ? ShipKind.CUTTER : ShipKind.COG;
		Voyage voyage = new Voyage(data.nextId(), home.site(), market.site(), ports.civOf(home.site()), kind, way, dice.nextLong() >>> 1);
		voyage.travelled = travelled;
		data.voyages.add(voyage);
		data.setDirty();
		return voyage;
	}

	/** From pier to pier. Worked out on another thread, and empty if land lies between. */
	CompletableFuture<Optional<Road>> way(Ports ports, Harbor from, Harbor to) {
		if (chart == null) {
			DfTerrain land = ports.terrain();
			int[] bounds = ports.bounds();
			chart = new SeaChart(land::column, bounds[0], bounds[1], bounds[2], bounds[3]);
		}
		SeaChart sea = chart;
		return ways.computeIfAbsent((long) from.site() << 32 | to.site(), k -> CompletableFuture.supplyAsync(() -> {
			Road.Point a = at(from, 0, from.offing()[1]), b = at(to, 0, to.offing()[1]);
			return sea.find(a.x(), a.z(), b.x(), b.z()).map(road -> {
				List<Road.Point> points = new ArrayList<>(List.of(pier(from), at(from, 0, from.basinEnd())));
				points.addAll(road.points());
				points.addAll(List.of(at(to, 0, to.basinEnd()), pier(to)));
				List<Road.Point> clean = new ArrayList<>();
				for (Road.Point point : points) if (clean.isEmpty() || !clean.getLast().equals(point)) clean.add(point);
				return new Road(clean);
			});
		}, Util.backgroundExecutor()));
	}

	private static Road.Point at(Harbor harbor, int x, int z) { return new Road.Point(harbor.worldX(x, z), harbor.worldZ(x, z)); }

	/** Room for the widest ship. */
	private static Road.Point pier(Harbor harbor) { return at(harbor, 0, (int) Math.ceil(harbor.roads(harbor.large() ? ShipKind.CARRACK : ShipKind.COG)[1])); }

	boolean isWithin(Road.Point at, int blocks) { return level.players().stream().anyMatch(p -> at.distance(p.getX(), p.getZ()) < blocks); }

	static void tell(ServerPlayer player, String words, ChatFormatting color) { player.sendSystemMessage(Component.literal(words).withStyle(color)); }

	/** Friends of a player who are near enough to count. */
	static long friends(ServerPlayer player) {
		return Companions.partyOf(player).stream().filter(m -> m.body() != null && m.body().isAlive() && m.body().distanceTo(player) < 24).count();
	}
}
