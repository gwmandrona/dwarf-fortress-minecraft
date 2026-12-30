package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.building.Waterfront;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Ports;
import io.github.gwmandrona.dfworlds.travel.Journeys;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Runs a harbor: sells and repairs ships, hands out freight, and finds a passage for travelers. */
public final class Harbormaster {
	private static final String TAG = "dfworlds.harbormaster", SITE = "dfworlds.harbor.";
	private static final String SHIPS = "port.ships", BUY = "port.buy.", FREIGHT = "port.freight", TAKE = "port.take.", BRING = "port.bring", PASSAGE = "port.passage", GO = "port.go.", NEWS = "port.news",
		REPAIR = "port.repair", BACK = "port.back";
	private static final TalkView.Reply FAREWELL = new TalkView.Reply(TalkView.FAREWELL, "Farewell.");
	private static final int NEAR = 80, SEARCH = 24, IN_PORT = 90;
	private static final int DAY = 24_000, MOST_FREIGHT = 3, OFFERS = 3, PASSAGES = 5;
	private static final int BLOCKS_PER_SILVER = 160, STRENGTH_PER_SILVER = 2;

	private final ServerPlayer player;
	private final ServerLevel level;
	private final Villager master;
	private final Ports ports;
	private final Harbor harbor;
	private final boolean hasScreen;

	private Harbormaster(ServerPlayer player, Villager master, Ports ports, Harbor harbor) {
		this.player = player;
		this.master = master;
		this.ports = ports;
		this.harbor = harbor;
		level = player.level();
		hasScreen = ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE);
	}

	static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % 20 == 10 && !level.players().isEmpty()) Ports.of(level).ifPresent(ports -> level.players().forEach(player -> visit(level, ports, player)));
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer visitor) || player.isSpectator() || !entity.entityTags().contains(TAG)) return InteractionResult.PASS;
			if (hand == InteractionHand.MAIN_HAND) with(visitor, entity, Harbormaster::talk);
			return InteractionResult.SUCCESS;
		});
	}

	private static boolean with(ServerPlayer player, Entity speaker, java.util.function.Consumer<Harbormaster> then) {
		if (!(speaker instanceof Villager master) || !speaker.entityTags().contains(TAG)) return false;
		int site = speaker.entityTags().stream().filter(t -> t.startsWith(SITE)).map(t -> Integer.parseInt(t.substring(SITE.length()))).findFirst().orElse(-1);
		Ports.of(player.level()).ifPresent(ports -> ports.harbors().of(site).ifPresent(harbor -> then.accept(new Harbormaster(player, master, ports, harbor))));
		return true;
	}

	/** Returns false if the speaker runs no harbor. */
	public static boolean replied(ServerPlayer player, Entity speaker, String reply) { return with(player, speaker, master -> master.reply(reply)); }

	/** Has somebody stand on the quay where a player comes. */
	private static void visit(ServerLevel level, Ports ports, ServerPlayer player) {
		int x = player.getBlockX(), z = player.getBlockZ();
		for (Harbor harbor : ports.harbors().near(x - NEAR, z - NEAR, x + NEAR, z + NEAR)) {
			int[] spot = harbor.large() ? Waterfront.MASTER : Waterfront.SMALL_MASTER;
			BlockPos post = new BlockPos(harbor.worldX(spot[0], spot[1]), Harbor.LEVEL + 1, harbor.worldZ(spot[0], spot[1]));
			if (!level.isPositionEntityTicking(post)) continue;
			List<Villager> there = level.getEntitiesOfClass(Villager.class, new AABB(post).inflate(SEARCH), v -> v.isAlive() && v.entityTags().contains(SITE + harbor.site()));
			if (!ports.isOpen(harbor.site())) {
				there.forEach(Entity::discard);
				continue;
			}
			if (there.size() > 1) there.subList(1, there.size()).forEach(Entity::discard);
			if (there.isEmpty()) employ(level, ports, harbor, post);
			else stay(level, there.getFirst(), post);
		}
	}

	private static void employ(ServerLevel level, Ports ports, Harbor harbor, BlockPos post) {
		// The quay may not be there, if somebody else built here first.
		if (level.getBlockState(post.below()).getCollisionShape(level, post.below()).isEmpty() || !level.getBlockState(post).getCollisionShape(level, post).isEmpty()) return;
		Villager master = EntityTypes.VILLAGER.create(level, null, post, EntitySpawnReason.EVENT, false, false);
		if (master == null) return;
		MobRoles.joinCivilization(master, ports.civOf(harbor.site()), ports.peopleOf(harbor.site()));
		master.setVillagerData(master.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.NITWIT));
		master.setCustomName(Component.literal("Harbormaster"));
		master.setPersistenceRequired();
		master.addTag(TAG);
		master.addTag(SITE + harbor.site());
		level.addFreshEntity(master);
	}

	private static void stay(ServerLevel level, Villager master, BlockPos post) {
		if (master.blockPosition().closerThan(post, 2)) return;
		if (level.getNearestPlayer(master, 40) == null) master.teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
		else BehaviorUtils.setWalkAndLookTargetMemories(master, post, 0.6F, 1);
	}

	// --- Talking -----------------------------------------------------------------------------------------------------

	private String name() { return ports.nameOf(harbor.site()); }

	private void talk() {
		if (Standing.isEnemy(player, ports.civOf(harbor.site()))) {
			say("This harbor is closed to you.", List.of(FAREWELL));
			return;
		}
		if (!hasScreen) {
			say("Come back when you can hear me better.", List.of());
			return;
		}
		say("Welcome to the harbor of " + name() + ". Ships, freight, a passage: it all goes through me.", usual());
	}

	private List<TalkView.Reply> usual() {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (!arriving().isEmpty()) replies.add(new TalkView.Reply(BRING, "I bring freight for " + name() + "."));
		replies.add(new TalkView.Reply(SHIPS, "I would like to buy a ship."));
		if (hurt() != null) replies.add(new TalkView.Reply(REPAIR, "Can you repair my ship?"));
		replies.add(new TalkView.Reply(FREIGHT, "Do you have freight for me?"));
		replies.add(new TalkView.Reply(PASSAGE, "Can I book a passage?"));
		replies.add(new TalkView.Reply(NEWS, "Which ships do you expect?"));
		replies.add(FAREWELL);
		return replies;
	}

	private void reply(String id) {
		if (Standing.isEnemy(player, ports.civOf(harbor.site()))) {
			Listening.end(player);
			return;
		}
		if (id.equals(SHIPS)) ships();
		else if (id.startsWith(BUY)) buy(id.substring(BUY.length()));
		else if (id.equals(FREIGHT)) freight();
		else if (id.startsWith(TAKE)) take(id.substring(TAKE.length()));
		else if (id.equals(BRING)) bring();
		else if (id.equals(PASSAGE)) passages();
		else if (id.startsWith(GO)) go(id.substring(GO.length()));
		else if (id.equals(REPAIR)) repair();
		else if (id.equals(NEWS)) say(news(), usual());
		else say("Anything else?", usual());
	}

	// --- Ships -------------------------------------------------------------------------------------------------------

	private List<ShipKind> sold() { return harbor.large() ? List.of(ShipKind.values()) : List.of(ShipKind.CUTTER, ShipKind.COG); }

	private void ships() {
		List<TalkView.Reply> replies = new ArrayList<>();
		StringBuilder words = new StringBuilder("We build them ourselves.");
		for (ShipKind kind : sold()) {
			words.append(' ').append(kind.title).append(": ").append(kind.about);
			replies.add(new TalkView.Reply(BUY + kind.name(), "The " + kind.title.toLowerCase() + ", for " + Coins.silverWords(kind.silver) + "."));
		}
		replies.add(new TalkView.Reply(BACK, "Not today."));
		say(words.toString(), replies);
	}

	private void buy(String which) {
		ShipKind kind = sold().stream().filter(k -> k.name().equals(which)).findFirst().orElse(null);
		if (kind == null) return;
		if (!Money.has(player, Coins.silver(kind.silver))) {
			say("That costs " + Coins.silverWords(kind.silver) + ", and I do not see it in your purse. Carry some freight for me, or fetch your savings.", usual());
			return;
		}
		Ship ship = launch(kind);
		if (ship == null) {
			say("There is no room at the piers right now. Come back when a ship has left.", usual());
			return;
		}
		if (!Money.take(player, Coins.silver(kind.silver))) {
			ship.discard();
			return;
		}
		Fleet.of(level).note(ship);
		say("She is yours. " + ship.title() + " lies at the pier, " + Compass.describe(ship.getBlockX() - player.getBlockX(), ship.getBlockZ() - player.getBlockZ())
			+ ". Climb aboard and use the helm. A name tag gives her another name. Mind the shallows, and sleep ashore.", usual());
	}

	/** Lays a new ship at a free pier. Null if there is none. */
	private Ship launch(ShipKind kind) {
		for (int side : harbor.large() ? new int[] {-1, 1} : new int[] {-1}) {
			double[] at = harbor.berth(kind, side);
			// The middle of the ship lies between blocks as those of the harbor do.
			Vec3 zero = new Vec3(harbor.worldX(0, 0) + 0.5, 0, harbor.worldZ(0, 0) + 0.5);
			double dx = at[0] - 0.5, dz = at[1];
			Vec3 spot = zero.add(switch (harbor.quarter()) {
				case 1 -> new Vec3(-dz, 0, dx);
				case 2 -> new Vec3(-dx, 0, -dz);
				case 3 -> new Vec3(dz, 0, -dx);
				default -> new Vec3(dx, 0, dz);
			});
			if (!level.isPositionEntityTicking(BlockPos.containing(spot))) continue;
			Ship ship = Shipwright.make(level, kind, ports.lookOf(harbor.site()), spot.x, spot.z, harbor.yaw());
			ship.setTitle(ShipNames.of(level.getRandom().nextLong(), false));
			ship.setOwner(player.getUUID());
			if (ship.isFree(level) && level.addFreshEntity(ship)) return ship;
		}
		return null;
	}

	/** A ship of this player that lies here and is damaged, or null. */
	private Ship hurt() { return mine().stream().filter(s -> s.strength() < s.soundness() - 0.5F).findFirst().orElse(null); }

	private List<Ship> mine() {
		return level.getEntities(Ship.TYPE, new AABB(BlockPos.containing(harbor.x(), 62, harbor.z())).inflate(IN_PORT, 40, IN_PORT), s -> player.getUUID().equals(s.owner()) && !s.isSinking());
	}

	private void repair() {
		Ship ship = hurt();
		if (ship == null) return;
		int price = Math.max(1, Math.round((ship.soundness() - ship.strength()) / STRENGTH_PER_SILVER));
		if (!Money.take(player, Coins.silver(price))) {
			say("Fixing " + ship.title() + " costs " + Coins.silverWords(price) + ". You can also do it yourself, with planks.", usual());
			return;
		}
		while (ship.mend()) { }
		say("Done. " + ship.title() + " is as good as new. That was " + Coins.silverWords(price) + ".", usual());
	}

	// --- Freight -----------------------------------------------------------------------------------------------------

	private record Offer(Harbor to, int crates, int pay) {}

	/** The same all day. */
	private List<Offer> offers() {
		Random dice = new Random((harbor.site() * 7919L + level.getGameTime() / DAY) * 0x9E3779B97F4A7C15L);
		SeaTrade trade = SeaTrade.of(level);
		List<Harbor> partners = new ArrayList<>(trade.partners(ports, trade.harbors(), harbor).stream().limit(8).toList());
		java.util.Collections.shuffle(partners, dice);
		List<Offer> offers = new ArrayList<>();
		for (Harbor to : partners.subList(0, Math.min(OFFERS, partners.size()))) {
			int crates = 8 * (1 + dice.nextInt(6));
			double way = Math.hypot(to.x() - harbor.x(), to.z() - harbor.z());
			offers.add(new Offer(to, crates, (int) Math.clamp(5 + crates * 0.35 + way * (0.008 + crates * 0.0003), 8, 180)));
		}
		return offers;
	}

	private List<SeaData.Freight> carried() { return SeaData.of(level).freight.stream().filter(f -> f.player().equals(player.getUUID())).toList(); }

	private List<SeaData.Freight> arriving() { return carried().stream().filter(f -> f.to() == harbor.site()).toList(); }

	private void freight() {
		if (carried().size() >= MOST_FREIGHT) {
			say("You have enough to carry already. Bring that where it belongs first.", usual());
			return;
		}
		List<Offer> offers = offers().stream().filter(o -> carried().stream().noneMatch(f -> f.from() == harbor.site() && f.to() == o.to.site())).toList();
		if (offers.isEmpty()) {
			say("Nothing that has to go anywhere today. Ask me again tomorrow.", usual());
			return;
		}
		List<TalkView.Reply> replies = new ArrayList<>();
		for (Offer offer : offers) {
			replies.add(new TalkView.Reply(TAKE + offer.to.site(), offer.crates + " crates to " + ports.nameOf(offer.to.site()) + ", " + Compass.describe(offer.to.x() - harbor.x(), offer.to.z() - harbor.z()) + ", for "
				+ Coins.silverWords(offer.pay) + "."));
		}
		replies.add(new TalkView.Reply(BACK, "None of these."));
		say("These have to go across the water. The harbormaster over there pays you. Lose a crate, and you lose its share.", replies);
	}

	private void take(String to) {
		Offer offer = offers().stream().filter(o -> String.valueOf(o.to.site()).equals(to)).findFirst().orElse(null);
		if (offer == null || carried().size() >= MOST_FREIGHT || carried().stream().anyMatch(f -> f.from() == harbor.site() && f.to() == offer.to.site())) return;
		SeaData data = SeaData.of(level);
		data.freight.add(new SeaData.Freight(player.getUUID(), harbor.site(), offer.to.site(), offer.crates, offer.pay));
		data.setDirty();
		String goal = ports.nameOf(offer.to.site());
		for (int left = offer.crates; left > 0; left -= 16) {
			ItemStack crates = new ItemStack(ShipBlocks.FREIGHT, Math.min(16, left));
			crates.set(DataComponents.CUSTOM_NAME, Component.literal(label(offer.to.site())).withStyle(s -> s.withItalic(false)));
			if (!player.addItem(crates)) player.spawnAtLocation(level, crates);
		}
		say("Then stow them well. " + goal + " lies " + Compass.describe(offer.to.x() - player.getBlockX(), offer.to.z() - player.getBlockZ()) + ". I will mark its harbor on your map.", usual());
		mark(offer.to, "Harbor of " + goal);
	}

	/** Whoever carries crates for a harbor is no quick traveler. */
	public static boolean hasFreight(ServerPlayer player) { return player.getInventory().contains(stack -> stack.is(ShipBlocks.FREIGHT)); }

	private String label(int site) { return "Freight for " + ports.nameOf(site); }

	private void mark(Harbor to, String name) {
		var markers = io.github.gwmandrona.dfworlds.ui.MapMarkers.of(level);
		if (markers.of(player.getUUID()).stream().anyMatch(m -> m.name().equals(shorten(name)))) return;
		markers.save(player.getUUID(), new io.github.gwmandrona.dfworlds.ui.MapMarker(io.github.gwmandrona.dfworlds.ui.MapMarker.NEW, shorten(name), to.x(), Harbor.LEVEL + 1, to.z(), io.github.gwmandrona.dfworlds.ui.MapMarker.Color.LIGHT_BLUE, true));
	}

	private static String shorten(String name) { return name.length() <= io.github.gwmandrona.dfworlds.ui.MapMarker.LONGEST_NAME ? name : name.substring(0, io.github.gwmandrona.dfworlds.ui.MapMarker.LONGEST_NAME); }

	private void bring() {
		SeaData data = SeaData.of(level);
		int paid = 0, missing = 0, brought = 0;
		Predicate<ItemStack> mine = stack -> stack.is(ShipBlocks.FREIGHT) && stack.getHoverName().getString().equals(label(harbor.site()));
		for (SeaData.Freight freight : arriving()) {
			int found = player.getInventory().clearOrCountMatchingItems(mine, false, freight.crates(), player.inventoryMenu.getCraftSlots());
			for (Ship ship : mine()) for (SimpleContainer hold : ship.hull().holds()) found += collect(hold, mine, freight.crates() - found);
			if (found == 0) continue;
			data.freight.remove(freight);
			data.setDirty();
			paid += Math.max(1, freight.pay() * found / freight.crates());
			missing += freight.crates() - found;
			brought += found;
			ports.brought(freight.from(), freight.to(), false, Legends.nameOf(player));
		}
		if (brought == 0) {
			say("I see no crates, neither on you nor on a ship of yours at my piers.", usual());
			return;
		}
		Money.give(player, Coins.silver(paid));
		Standing.earn(player, ports.civOf(harbor.site()), 3);
		EverydaySkills.keptPromise(player);
		player.giveExperiencePoints(8 + paid / 3);
		say((missing == 0 ? "All " + brought + " crates, and dry. " : "Only " + brought + " crates? " + missing + " are missing. ") + "Here are " + Coins.silverWords(paid) + ".", usual());
	}

	private static int collect(SimpleContainer hold, Predicate<ItemStack> which, int most) {
		int got = 0;
		for (int i = 0; i < hold.getContainerSize() && got < most; i++) {
			if (!which.test(hold.getItem(i))) continue;
			got += hold.removeItem(i, most - got).getCount();
		}
		return got;
	}

	// --- Passage -----------------------------------------------------------------------------------------------------

	private static int fare(double blocks) { return (int) Math.max(3, Math.round(blocks / BLOCKS_PER_SILVER)); }

	private double wayTo(Harbor to) { return Math.hypot(to.x() - harbor.x(), to.z() - harbor.z()); }

	private List<Harbor> goals() {
		SeaTrade trade = SeaTrade.of(level);
		List<Harbor> partners = trade.partners(ports, trade.harbors(), harbor);
		// Towns first, because more ships go there.
		List<Harbor> goals = new ArrayList<>(partners.stream().filter(Harbor::large).limit(PASSAGES - 1).toList());
		partners.stream().filter(h -> !goals.contains(h)).limit(PASSAGES - goals.size()).forEach(goals::add);
		return goals;
	}

	private void passages() {
		List<TalkView.Reply> replies = new ArrayList<>();
		for (Harbor to : goals()) {
			replies.add(new TalkView.Reply(GO + to.site(), "To " + ports.nameOf(to.site()) + ", " + Compass.describe(to.x() - harbor.x(), to.z() - harbor.z()) + ", for " + Coins.silverWords(fare(wayTo(to))) + "."));
		}
		if (replies.isEmpty()) {
			say("No ship leaves here for anywhere you could go.", usual());
			return;
		}
		replies.add(new TalkView.Reply(BACK, "I will stay."));
		say("You sleep below deck, and wake up when they shout for land. Your friends come along. Where to?", replies);
	}

	private void go(String where) {
		Harbor to = goals().stream().filter(h -> String.valueOf(h.site()).equals(where)).findFirst().orElse(null);
		if (to == null) return;
		if (level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(16), m -> m.getTarget() == player).size() > 0) {
			say("Not while somebody is after you.", usual());
			return;
		}
		if (hasFreight(player)) {
			say("With all those crates? You need a ship of your own for that.", usual());
			return;
		}
		if (!Money.take(player, Coins.silver(fare(wayTo(to))))) {
			say("That is more than you have with you.", usual());
			return;
		}
		Listening.end(player);
		List<Mob> party = Party.of(player, player.getBoundingBox().inflate(24));
		int[] spot = to.large() ? Waterfront.MASTER : Waterfront.SMALL_MASTER;
		Vec3 quay = Vec3.atBottomCenterOf(new BlockPos(to.worldX(spot[0] + 2, spot[1] + 3), Harbor.LEVEL + 1, to.worldZ(spot[0] + 2, spot[1] + 3)));
		level.getChunk(BlockPos.containing(quay));
		if (player.isPassenger()) player.stopRiding();
		player.teleportTo(quay.x, quay.y, quay.z);
		party.forEach(mob -> mob.teleportTo(quay.x, quay.y, quay.z));
		int ticks = (int) (wayTo(to) / 0.4);
		if (level.getServer().getPlayerCount() == 1) Journeys.passTime(level, ticks);
		player.sendSystemMessage(Component.literal("You reach the harbor of " + ports.nameOf(to.site()) + " by ship.").withStyle(ChatFormatting.GRAY));
	}

	// --- News --------------------------------------------------------------------------------------------------------

	private String news() {
		StringBuilder words = new StringBuilder();
		for (Voyage voyage : SeaTrade.of(level).voyages()) {
			if (voyage.home != harbor.site() && voyage.market != harbor.site() || words.length() > 260) continue;
			boolean here = voyage.isResting() && voyage.goal() == harbor.site();
			if (here) {
				words.append(voyage.name()).append(" lies at the pier").append(voyage.homeward ? ". " : " and sails for " + ports.nameOf(voyage.home) + " in " + SeaTalk.minutes(voyage.rest) + ". ");
			} else if (voyage.goal() == harbor.site()) {
				words.append(voyage.name()).append(" from ").append(ports.nameOf(voyage.from())).append(" should be here in ").append(SeaTalk.minutes((int) (voyage.left() / Crew.PACE))).append(". ");
			}
		}
		return words.isEmpty() ? "Nothing that I know of. The sea is quiet these days." : words.toString().trim();
	}

	private void say(String words, List<TalkView.Reply> replies) {
		Listening.begin(player, master, hasScreen);
		if (!hasScreen) {
			player.sendSystemMessage(Component.literal("Harbormaster: ").withStyle(ChatFormatting.YELLOW).append(Component.literal(words).withStyle(ChatFormatting.WHITE)));
			return;
		}
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(master.getId(), "Harbormaster", "harbor of " + name(), words, replies)));
	}
}
