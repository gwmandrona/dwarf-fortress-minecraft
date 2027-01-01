package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.caravan.Wares;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Challenge;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.story.Ports;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The people on a trading ship while a player is near. They keep to the course of their {@link Voyage}. */
final class Crew implements Ship.Captain {
	/** Blocks a tick. */
	static final double PACE = 0.27;
	private static final double GATHER = 0.003;
	/** Whoever waits this long for others to get out of the way does not wait longer. */
	private static final int PATIENCE = 500;
	private static final int TRADER_XP = 3;

	final Voyage voyage;
	final Ship ship;
	private final SeaTrade trade;
	private final WanderingTrader trader;
	private final List<Mob> sailors = new ArrayList<>();
	/** Players who attacked her. */
	private final Set<UUID> foes = new HashSet<>();
	private final Set<UUID> greeted = new HashSet<>();
	private Course course;
	private double pace;
	private int waited;
	/** Gave up her goods. */
	boolean robbed;
	/** Pirates are after her. */
	@Nullable Raider raider;

	private Crew(SeaTrade trade, Voyage voyage, Ship ship, WanderingTrader trader) {
		this.trade = trade;
		this.voyage = voyage;
		this.ship = ship;
		this.trader = trader;
	}

	static Course course(Ports ports, Voyage voyage) {
		float from = ports.harbors().of(voyage.from()).map(Harbor::yaw).orElse(0F), to = ports.harbors().of(voyage.goal()).map(Harbor::yaw).orElse(0F);
		return new Course(voyage.way, from + 90, to + 90);
	}

	/** Null if there is no room for her where she is. */
	static @Nullable Crew appear(SeaTrade trade, ServerLevel level, Ports ports, Voyage voyage) {
		Course course = course(ports, voyage);
		double[] at = course.at(voyage.travelled);
		if (!level.isPositionEntityTicking(BlockPos.containing(at[0], 0, at[1]))) return null;
		Ship ship = Shipwright.make(level, voyage.kind, ports.lookOf(voyage.home), at[0], at[1], course.yaw(voyage.travelled));
		ship.setTitle(voyage.name());
		ship.setPilot();
		if (!ship.isFree(level) || !level.addFreshEntity(ship)) return null;
		String people = ports.peopleOf(voyage.home);
		WanderingTrader trader = NamedCreatures.spawnTrader(level, ship.blockPosition().above(ship.hull().waterline + 3), null, voyage.civ, people);
		if (trader == null) {
			ship.discard();
			return null;
		}
		Crew crew = new Crew(trade, voyage, ship, trader);
		crew.course = course;
		crew.pace = voyage.isResting() ? 0 : PACE;
		trader.setCustomName(Component.literal("Captain of " + voyage.name()));
		List<Vec3> posts = posts(ship);
		Vec3 helm = ship.hull().nearestStand(ship.helmSpot());
		ship.board(trader, helm);
		ship.rider(trader).post = helm;
		for (int i = 0; i < voyage.sailors; i++) {
			Mob sailor = NamedCreatures.spawnSoldier(level, trader.blockPosition(), null, voyage.civ, people);
			if (sailor == null) continue;
			sailor.setCustomName(Component.literal("Sailor"));
			Vec3 post = posts.get(i * posts.size() / Math.max(1, voyage.sailors));
			ship.board(sailor, post);
			ship.rider(sailor).post = post;
			crew.sailors.add(sailor);
		}
		ship.setCaptain(crew, false);
		crew.stock(ports, level);
		crew.load(ports, level);
		return crew;
	}

	/** Places on deck, from the bow to the stern. */
	static List<Vec3> posts(Ship ship) {
		Hull hull = ship.hull();
		List<Vec3> deck = hull.stands().stream().filter(s -> s.y >= hull.waterline + 1 && s.y <= hull.waterline + 6)
			.sorted(java.util.Comparator.comparingDouble((Vec3 s) -> s.z).thenComparingDouble(s -> Math.abs(s.x - hull.sizeX / 2.0))).toList();
		return deck.isEmpty() ? hull.stands() : deck;
	}

	private void stock(Ports ports, ServerLevel level) {
		MerchantOffers offers = trader.getOffers();
		offers.clear();
		String people = ports.peopleOf(voyage.from());
		for (Wares.Lot lot : Wares.sold(people, voyage.seed)) offers.add(new MerchantOffer(Market.cost(Coins.silver(lot.silver())), Ports.stack(level, lot), lot.stock(), TRADER_XP, 0));
		for (Wares.Lot lot : Wares.wanted(people, voyage.seed)) {
			offers.add(new MerchantOffer(new ItemCost(BuiltInRegistries.ITEM.getValue(Identifier.parse(lot.item())), lot.count()), Market.pay(lot.silver() * Prices.CARAVAN_LOAD_COPPER), lot.stock(), TRADER_XP, 0));
		}
		for (int i = 0; i < offers.size(); i++) for (int use = voyage.sold.getOrDefault(i, 0); use > 0; use--) offers.get(i).increaseUses();
	}

	/** Puts what she sells into her hold, for whoever takes it. */
	private void load(Ports ports, ServerLevel level) {
		List<SimpleContainer> holds = ship.hull().holds();
		if (holds.isEmpty()) return;
		int next = 0;
		for (Wares.Lot lot : Wares.sold(ports.peopleOf(voyage.from()), voyage.seed)) {
			for (int i = voyage.sold.getOrDefault(next, 0); i < Math.min(lot.stock(), voyage.kind == ShipKind.CARRACK ? 4 : 2); i++) {
				holds.get(level.getRandom().nextInt(holds.size())).addItem(Ports.stack(level, lot));
			}
			next++;
		}
	}

	WanderingTrader trader() { return trader; }

	List<Mob> sailors() { return sailors.stream().filter(Mob::isAlive).toList(); }

	boolean has(Entity entity) { return entity == trader || sailors.contains(entity); }

	boolean isAtWar() { return !foes.isEmpty() && !sailors().isEmpty() || raider != null; }

	/** People who defend the ship. */
	List<LivingEntity> souls() {
		List<LivingEntity> all = new ArrayList<>(sailors());
		if (trader.isAlive()) all.add(trader);
		return all;
	}

	@Override
	public void tick(Ship ship, ServerLevel level) {
		remember();
		voyage.sailors = sailors().size();
		if (!trader.isAlive() && sailors().isEmpty() || isTaken()) {
			ship.order(Ship.STOP, 0);
			return;
		}
		if (level.getGameTime() % 20 == 0) {
			greet(level);
			fight(level);
		}
		foes.removeIf(id -> !(level.getPlayerByUUID(id) instanceof ServerPlayer p) || !p.isAlive() || p.distanceTo(ship) > 100);
		for (UUID id : foes) if (level.getPlayerByUUID(id) instanceof ServerPlayer p && Ship.under(p) instanceof Ship other && other != ship) Gunnery.shoot(level, ship, other, sailors());
		if (voyage.isResting()) {
			ship.order(Ship.STOP, 0);
			if (!trader.isTrading()) voyage.rest = Math.max(0, voyage.rest - 1);
			if (voyage.rest == 0) {
				trade.depart(voyage);
				if (voyage.rest == 0) {
					trade.ports().ifPresent(ports -> {
						course = course(ports, voyage);
						stock(ports, level);
						load(ports, level);
					});
				}
			}
			return;
		}
		// Slowly past the piers, and with pirates alongside.
		double most = raider != null ? PACE * 0.55 : Math.min(PACE, 0.05 + Math.min(voyage.travelled, voyage.left()) * 0.006);
		pace = Math.min(most, pace + GATHER);
		double next = Math.min(voyage.way.length(), voyage.travelled + pace), at[] = course.at(next);
		ship.setSails(pace > 0.15 ? Ship.FULL : pace > 0.09 ? Ship.HALF : Ship.OARS);
		if (ship.follow(level, new Vec3(at[0], ship.getY(), at[1]), course.yaw(next), waited > PATIENCE)) {
			trade.sailed(voyage, next - voyage.travelled);
			voyage.travelled = next;
			// Once they push through, they go on until they are out of it.
			if (waited <= PATIENCE || ship.isFree(level)) waited = 0;
			if (voyage.left() <= 0.01) trade.arrive(voyage);
		} else {
			pace = 0;
			if (++waited % 200 == 100) {
				for (ServerPlayer player : level.players()) if (player.distanceTo(ship) < 40) player.sendSystemMessage(line("Something is in our way. If that is your ship, move her!"));
			}
		}
		if (voyage.raid >= 0 && voyage.travelled >= voyage.raid) {
			voyage.raid = -1;
			if (!voyage.hired.isEmpty() && level.players().stream().anyMatch(p -> voyage.hired.containsKey(p.getUUID()) && p.distanceTo(ship) < 64)) raider = trade.attack(ship, voyage.kind, this);
		}
	}

	/** A player is at her helm now. */
	private boolean isTaken() { return ship.captain() != this; }

	private void remember() {
		MerchantOffers offers = trader.getOffers();
		for (int i = 0; i < offers.size(); i++) if (offers.get(i).getUses() > 0) voyage.sold.put(i, offers.get(i).getUses());
	}

	private void greet(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(ship) > 48 || voyage.hired.containsKey(player.getUUID()) || !greeted.add(player.getUUID())) continue;
			trade.ports().ifPresent(ports -> player.sendSystemMessage(Component.literal(voyage.isResting() ? ship.title() + " from " + ports.nameOf(voyage.homeward ? voyage.home : voyage.from()) + " lies in the harbor."
				: ship.title() + " is on her way from " + ports.nameOf(voyage.from()) + " to " + ports.nameOf(voyage.goal()) + ".").withStyle(ChatFormatting.GRAY)));
		}
	}

	private void fight(ServerLevel level) {
		for (Mob sailor : sailors()) {
			if (sailor.getTarget() != null && sailor.getTarget().isAlive() && sailor.getTarget().getVehicle() == ship) continue;
			LivingEntity foe = raider == null ? null : raider.crew().stream().filter(p -> p.getVehicle() == ship).findFirst().orElse(null);
			if (foe == null) foe = foes.stream().map(level::getPlayerByUUID).filter(p -> p != null && p.distanceTo(sailor) < 24).findFirst().orElse(null);
			if (foe != null) {
				if (foe instanceof ServerPlayer player) Challenge.call(player, voyage.civ);
				sailor.setLastHurtByMob(foe);
				sailor.setTarget(foe);
			}
		}
	}

	void attackedBy(LivingEntity attacker) {
		if (attacker instanceof ServerPlayer player && foes.add(player.getUUID())) {
			voyage.hired.remove(player.getUUID());
			player.sendSystemMessage(line("To arms! We are attacked!"));
		}
	}

	@Override
	public void harmed(Ship ship, @Nullable Entity by) { if (by instanceof ServerPlayer player) attackedBy(player); }

	@Override
	public boolean guards(Ship ship) { return !robbed && !souls().isEmpty(); }

	@Override
	public void lost(Ship ship, @Nullable Entity by) { trade.lose(this, by instanceof ServerPlayer player ? player : null, raider); }

	Component line(String words) {
		return Component.literal(trader.getDisplayName().getString() + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(words).withStyle(ChatFormatting.WHITE));
	}

	/** Takes everyone out of the world. She sails on without them. */
	void putAway() {
		remember();
		souls().forEach(Entity::discard);
		ship.discard();
	}

	Optional<ServerPlayer> guest() { return ship.getPassengers().stream().filter(ServerPlayer.class::isInstance).map(ServerPlayer.class::cast).findFirst(); }
}
