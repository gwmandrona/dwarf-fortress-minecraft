package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Foes;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.doom.Defiance;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomData;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.doom.DoomSky;
import io.github.gwmandrona.dfworlds.doom.Truth;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.hunt.HuntersBook;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.ui.HudWatch;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * The great threat of a world, where players can see it. History decides who it is, how strong it has grown and what its host does far away. This plays the rest:
 * signs in the land, footholds to destroy, heralds who come to towns, what each player has found out, and the fight at its seat in {@link ThreatFight}.
 */
public final class Threat {
	private static final AttachmentType<List<String>> TRUTHS = AttachmentRegistry.create(Identifier.fromNamespaceAndPath("dfworlds", "threat_truths"), b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
	/** Seconds between signs and between heralds, on average. */
	private static final double SIGNS = 1200, HERALDS = 1500;
	/** Seconds that a pack stays, and until the next one comes to the same player. */
	private static final int STAYS = 360, RESTS = 900;
	/** Blocks within which guards wake, and within which they keep a heart safe. */
	private static final int WAKES = 40, GUARDS = 26;
	private static final int CROWD = 14, HAZE = 120;
	private static final int REPEL_PAY = 12, RAZE_PAY = 25, MARCH_PAY = 80;
	private static final Map<ServerLevel, List<Mob>> LOADED = new WeakHashMap<>();
	private static final Map<ServerPlayer, DoomSky> SKIES = new WeakHashMap<>();

	private static final class Pack {
		private final int site;
		private final List<Mob> mobs = new ArrayList<>();
		private Mob herald;
		private int left = STAYS;

		private Pack(int site) { this.site = site; }
	}

	private final LivingWorld living;
	private final ServerLevel level;
	private final DoomData data;
	private final ThreatPlaces places;
	private final ThreatFight fight;
	private final List<Pack> packs = new ArrayList<>();
	private final Map<UUID, Long> rested = new HashMap<>();

	Threat(LivingWorld living, ServerLevel level, DoomData data) {
		this.living = living;
		this.level = level;
		this.data = data;
		places = new ThreatPlaces(level, data);
		fight = new ThreatFight(this, level, data, places);
	}

	/** Called once when the mod starts. */
	public static void init() {
		ThreatCommands.init();
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && mob.entityTags().contains(Foes.FOE)) LOADED.computeIfAbsent(level, l -> new ArrayList<>()).add(mob);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SKIES.remove(handler.player));
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !(player instanceof ServerPlayer breaker) || at(breaker).filter(t -> !t.mayBreak(breaker, pos)).isEmpty());
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, entity) -> {
			if (player instanceof ServerPlayer breaker && state.is(DoomModule.HEART)) at(breaker).ifPresent(t -> t.razed(breaker, pos));
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer user) || hand != InteractionHand.MAIN_HAND || user.isSpectator()) return InteractionResult.PASS;
			return at(user).filter(t -> t.fight.use(user, hit.getBlockPos(), user.getItemInHand(hand))).isPresent() ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		ServerPlayNetworking.registerGlobalReceiver(RealmPayloads.AskDoom.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			if (!ask.action().isEmpty()) at(player).ifPresent(t -> ThreatPage.act(t, player, ask.action()));
			ServerPlayNetworking.send(player, new RealmPayloads.ShowDoom(ThreatPage.view(player)));
		});
	}

	static Optional<Threat> at(ServerPlayer player) { return CreatureModule.isDfLevel(player.level()) ? StoryModule.livingOf(player.level()).map(LivingWorld::threat) : Optional.empty(); }

	/** Called with every blow before it lands. */
	public static float damageTo(LivingEntity victim, DamageSource source, float damage) { return ThreatFight.damageTo(victim, damage); }

	public static void forget(ServerPlayer player) { player.removeAttached(TRUTHS); }

	LivingWorld living() { return living; }
	ServerLevel level() { return level; }
	StoryLevel story() { return living.story(); }
	ThreatFight fight() { return fight; }
	ThreatPlaces places() { return places; }
	DoomData data() { return data; }
	/** Null while there is none, or once it is over. */
	Doom doom() { return living.doom() == null || living.doom().isOver() ? null : living.doom(); }

	private boolean isOn() { return level.getGameRules().get(WorldSettings.GREAT_THREAT); }
	private Strength strength() { return level.getGameRules().get(WorldSettings.GREAT_THREAT_STRENGTH); }

	// --- What a player knows -------------------------------------------------------------------------------------------

	boolean knows(ServerPlayer player, Truth truth) {
		Doom doom = doom();
		return doom != null && (truth == Truth.NAME && doom.isNamed() || truth == Truth.SEAT && doom.isInTheOpen() || player.getAttachedOrElse(TRUTHS, List.of()).contains(doom.id() + " " + truth));
	}

	/** Tells a player something about the threat. False if they knew it. */
	boolean learn(ServerPlayer player, Truth truth) {
		if (doom() == null || knows(player, truth)) return false;
		List<String> all = new ArrayList<>(player.getAttachedOrElse(TRUTHS, List.of()));
		all.add(doom().id() + " " + truth);
		player.setAttached(TRUTHS, List.copyOf(all));
		say(player, truth.title() + ": " + tell(truth), ChatFormatting.GOLD);
		level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 0.8F);
		if (truth == Truth.SEAT) mark(player, DoomData.SEAT);
		if (truth == Truth.BANE) HuntersBook.teachWeakness(player, Foes.speciesOf(story().world(), doom(), foe()));
		Progress.did(player, Milestone.KNOWS_THREAT);
		return true;
	}

	HistoricalFigure foe() { return story().world().figure(doom().figure()); }
	String foeName() { return Names.title(foe().name()); }
	String townName(int site) { return Names.title(story().history().siteName(site)); }

	/** What this truth is, in a sentence or two. */
	String tell(Truth truth) {
		Doom doom = doom();
		return switch (truth) {
			case NAME -> Names.sentences(doom.title()) + " is " + foeName() + ", " + doom.origin().about() + ".";
			case CAUSE -> {
				HistoricalEvent event = story().world().events().stream().filter(e -> e.id() == doom.cause()).findFirst().orElse(null);
				String why = switch (doom.origin()) {
					case BEAST -> "It has never lost a fight, and it has never been full.";
					case DEMON -> "It was called into this world once, and wants all of it.";
					case SORCERER -> "Whoever cannot die has seen everyone die that they ever knew.";
					case KING -> "The dead do not rest while nobody remembers what was done to them.";
					case GOD -> "Nobody says that name in prayer any more, and a god cannot bear silence.";
				};
				yield (event == null ? "" : new Teller(story().history()).tell(event).map(t -> t + " ").orElse("")) + why + (doom.memory() < 0 ? "" : " In " + townName(doom.memory()) + ", people may still know how to lay it to rest.");
			}
			case SEAT -> "Its seat is at " + spot(DoomData.SEAT).x() + ", " + spot(DoomData.SEAT).z() + ". Now it is on your map.";
			case BANE -> "Every being has something that it cannot stand. It is written down on the page about beasts in your journal now.";
		};
	}

	/** Where a place is, or will be. */
	Doom.Spot spot(int hold) {
		BlockPos known = data.place(hold);
		if (known != null) return new Doom.Spot(known.getX(), known.getZ());
		return hold == DoomData.SEAT ? doom().seat() : doom().holds().stream().filter(h -> h.id() == hold).map(Doom.Hold::at).findFirst().orElse(doom().seat());
	}

	/** Puts a place on a player's map. */
	void mark(ServerPlayer player, int hold) {
		Doom.Spot at = spot(hold);
		String name = hold == DoomData.SEAT ? "Seat of " + doom().title() : "Foothold";
		mark(player, name, at, hold == DoomData.SEAT ? MapMarker.Color.PURPLE : MapMarker.Color.RED);
	}

	void mark(ServerPlayer player, String name, Doom.Spot at, MapMarker.Color color) {
		MapMarkers markers = MapMarkers.of(level);
		if (markers.of(player.getUUID()).stream().anyMatch(m -> Math.abs(m.x() - at.x()) < 32 && Math.abs(m.z() - at.z()) < 32)) return;
		markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, name, at.x(), ThreatPlaces.floorAt(story(), at.x(), at.z()).getY(), at.z(), color, false));
	}

	static void say(ServerPlayer player, String line, ChatFormatting color) { player.sendSystemMessage(Component.literal(line).withStyle(color)); }

	/** Something large, in the middle of the screen if the player's game can show that. */
	static void announce(ServerPlayer player, String title, String about) { if (!HudWatch.announce(player, title, about)) say(player, title + ". " + about, ChatFormatting.DARK_RED); }

	// --- What happened ------------------------------------------------------------------------------------------------

	/** Everyone hears of it at once when the threat grows or falls. */
	void concluded(List<HistoricalEvent> events) {
		Teller teller = new Teller(story().history());
		for (HistoricalEvent event : events) {
			String title = event.isType(Events.DOOM_STAGE) ? Names.sentences(History.text(event, "title")) : event.isType(Events.DOOM_WON) ? "The world has fallen" : event.isType(Events.DOOM_OVER) ? "The threat is over" : "";
			boolean small = event.isType(Events.DOOM_MARCH) || event.isType(Events.DOOM_BEATEN) || event.isType(Events.DOOM_PACT) || event.isType(Events.DOOM_READY) || event.isType(Events.DOOM_RAZED);
			if (title.isEmpty() && !small) continue;
			String line = teller.tell(event).orElse("");
			for (ServerPlayer player : level.players()) {
				if (!line.isEmpty()) say(player, line, small ? ChatFormatting.GOLD : ChatFormatting.DARK_RED);
				StoryData.of(level).journal(player.getUUID()).knownEvents().add(event.id());
				if (small) continue;
				int stage = event.fields().getInt("stage");
				announce(player, title, event.isType(Events.DOOM_STAGE) ? living.doom().stageTitle() : event.isType(Events.DOOM_WON) ? "But it can still be undone." : "The world goes on.");
				SoundEvent sound = event.isType(Events.DOOM_OVER) ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value() : SoundEvents.RAID_HORN.value();
				level.playSound(null, player.blockPosition(), sound, SoundSource.HOSTILE, event.isType(Events.DOOM_OVER) ? 1 : 24, 0.6F);
				if (event.isType(Events.DOOM_STAGE) && stage == 1) say(player, "Ask people in towns about it. Your journal has a page for what you find out.", ChatFormatting.GRAY);
				if (event.isType(Events.DOOM_OVER)) Progress.did(player, Milestone.THREAT_OVER);
			}
			StoryData.of(level).setDirty();
		}
		// Whoever brought the allies together has a part in it, wherever they were.
		events.stream().filter(e -> e.isType(Events.DOOM_OVER) && History.text(e, "how").equals("BROKEN")).forEach(e -> level.players().stream().filter(p -> Legends.nameOf(p).equals(History.text(e, Events.PLAYER))).forEach(p -> pay(p, MARCH_PAY)));
		if (events.stream().anyMatch(e -> e.isType(Events.DOOM_OVER))) {
			fight.close();
			packs.forEach(this::leave);
			packs.clear();
			level.players().forEach(this::sky);
		}
	}

	/** Writes down what a player did, and gives whether that changed anything. */
	boolean defy(ServerPlayer player, Defiance act) { return !living.defy(player == null ? "" : Legends.nameOf(player), act).isEmpty(); }

	// --- While time passes --------------------------------------------------------------------------------------------

	void everyTick() {
		Doom doom = living.doom();
		if (doom == null) return;
		places.tick(story());
		if (doom() != null) fight.tick();
	}

	/** Called about once a second, while nothing is being written into history. */
	void tick(int ticks) {
		List<Mob> loaded = LOADED.remove(level);
		// Nothing of a fight is left after a restart.
		if (loaded != null) loaded.stream().filter(m -> !fight.isFoe(m)).forEach(Entity::discard);
		Doom doom = living.doom();
		if (doom == null) return;
		data.about(doom.id());
		for (ServerPlayer player : List.copyOf(level.players())) {
			sky(player);
			if (player.isSpectator() || !player.isAlive()) continue;
			build(player, doom);
			if (doom.isOver() || !isOn() || level.getDifficulty() == Difficulty.PEACEFUL) continue;
			guard(player, doom);
			double luck = level.getRandom().nextDouble();
			if (doom.stage() <= 2 && luck < strength().odds(1 / SIGNS)) {
				List<String> signs = doom.origin().omens();
				say(player, signs.get(level.getRandom().nextInt(signs.size())), ChatFormatting.GRAY);
				level.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1, 0.7F);
			} else if (doom.stage() >= 3 && luck < strength().odds(1 / HERALDS) && level.getGameTime() >= rested.getOrDefault(player.getUUID(), 0L) && !living.raids().isUnderWay() && !fight.isOn()) {
				story().placeAt(player.getBlockX(), player.getBlockZ()).filter(p -> living.holders().containsKey(p.site().id())).ifPresent(p -> send(player, p));
			}
		}
		for (Pack pack : List.copyOf(packs)) {
			if ((pack.left -= ticks / 20) > 0 && !pack.mobs.stream().allMatch(Entity::isRemoved)) continue;
			leave(pack);
			packs.remove(pack);
		}
	}

	private void build(ServerPlayer player, Doom doom) {
		for (Doom.Hold hold : doom.holds()) {
			if (near(player, hold.at()) > ThreatPlaces.NEAR + 80 || !hold.stands() && !data.isBuilt(hold.id())) continue;
			if (hold.stands() && !doom.isOver()) {
				if (near(player, hold.at()) <= ThreatPlaces.NEAR) places.want(story(), doom.origin(), hold.id(), places.middleOf(story(), hold.id(), hold.at()));
			} else {
				places.crumble(doom.origin(), hold.id(), data.place(hold.id()));
			}
		}
		if (doom.stage() >= 2 && !doom.isOver() && near(player, doom.seat()) <= ThreatPlaces.NEAR) places.want(story(), doom.origin(), DoomData.SEAT, places.middleOf(story(), DoomData.SEAT, doom.seat()));
	}

	private static int near(ServerPlayer player, Doom.Spot spot) { return spot.distance(player.getBlockX(), player.getBlockZ()); }

	/** For the command, and for tests. Has a place stand now, and gives the middle of its floor. All of the land there has to be loaded. */
	BlockPos raise(int hold) {
		data.about(doom().id());
		BlockPos middle = places.middleOf(story(), hold, spot(hold));
		places.want(story(), doom().origin(), hold, middle);
		places.finish(story());
		return middle;
	}

	private void guard(ServerPlayer player, Doom doom) {
		for (Doom.Hold hold : doom.standing()) {
			BlockPos middle = data.place(hold.id());
			if (!data.isBuilt(hold.id()) || data.isGuarded(hold.id()) || middle.distManhattan(player.blockPosition()) > 2 * WAKES || !middle.closerThan(player.blockPosition(), WAKES)) continue;
			int came = 0;
			for (int i = 0; i < 4 + doom.stage(); i++) if (spawn(middle, 3, ThreatPlaces.HOLD - 2, null) != null) came++;
			if (came == 0) continue;
			data.guard(hold.id());
			say(player, "You are at a foothold of " + doom.title() + ". Its heart gives it strength, and " + doom.origin().host() + " guards it.", ChatFormatting.RED);
		}
	}

	/** One of the host, somewhere around here. Null if there is no room. */
	Mob spawn(BlockPos around, int nearest, int farthest, LivingEntity target) {
		BlockPos pos = footing(around, nearest, farthest);
		Mob mob = pos == null ? null : Foes.spawnHost(level, pos, doom().origin());
		if (mob != null && target != null) mob.setTarget(target);
		return mob;
	}

	BlockPos footing(BlockPos around, int nearest, int farthest) {
		RandomSource random = level.getRandom();
		for (int attempt = 0; attempt < 24; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2, away = nearest + random.nextDouble() * (farthest - nearest);
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(around.getX() + (int) (Math.cos(angle) * away), 0, around.getZ() + (int) (Math.sin(angle) * away));
			if (!level.isPositionEntityTicking(pos)) continue;
			pos.setY(Math.min(around.getY() + 8, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ())));
			for (int down = 0; down < 16; down++, pos.move(0, -1, 0)) {
				if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) && level.getFluidState(pos).isEmpty() && level.noCollision(new AABB(pos).inflate(0.4, 0, 0.4).expandTowards(0, 1.5, 0))) return pos.immutable();
			}
		}
		return null;
	}

	private void sky(ServerPlayer player) {
		if (player.connection == null || !ServerPlayNetworking.canSend(player, DoomSky.TYPE)) return;
		Doom doom = doom();
		DoomSky now = DoomSky.CLEAR;
		if (doom != null) {
			int thick = doom.isInTheOpen() ? 20 : 0;
			if (doom.stage() >= 2) thick = Math.max(thick, haze(near(player, spot(DoomData.SEAT)), 75));
			for (Doom.Hold hold : doom.standing()) thick = Math.max(thick, haze(near(player, spot(hold.id())), 55));
			int color = switch (doom.origin()) {
				case BEAST -> 0x8A5A34;
				case DEMON -> 0xC03414;
				case SORCERER -> 0x3E8A7A;
				case KING -> 0x6E7C9C;
				case GOD -> 0xE2C26A;
			};
			now = new DoomSky(Names.sentences(doom.title()), color, thick);
		}
		if (now.equals(SKIES.put(player, now))) return;
		ServerPlayNetworking.send(player, now);
	}

	private static int haze(int away, int most) { return away >= HAZE ? 0 : Math.min(most, (HAZE - away) * most / (HAZE - 40) / 5 * 5); }

	// --- Hearts ------------------------------------------------------------------------------------------------------

	private int holdAt(BlockPos heart) {
		Doom doom = living.doom();
		return doom == null ? -1 : doom.holds().stream().mapToInt(Doom.Hold::id).filter(id -> data.place(id) != null && ThreatPlaces.heart(data.place(id), id).equals(heart)).findFirst().orElse(-1);
	}

	private boolean mayBreak(ServerPlayer player, BlockPos pos) {
		if (doom() != null && data.isBuilt(DoomData.SEAT) && fight.isPartOfSeat(pos)) {
			player.sendOverlayMessage(Component.literal("You cannot even scratch it."));
			return false;
		}
		if (!level.getBlockState(pos).is(DoomModule.HEART) || doom() == null || player.isCreative()) return true;
		long guards = level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(GUARDS), m -> m.isAlive() && m.entityTags().contains(Foes.HOST)).size();
		if (guards == 0) return true;
		player.sendOverlayMessage(Component.literal(guards == 1 ? "One of them still guards it." : guards + " of them still guard it."));
		return false;
	}

	private void razed(ServerPlayer player, BlockPos pos) {
		int hold = holdAt(pos);
		Doom doom = doom();
		if (doom == null || hold < 0) return;
		BlockPos middle = data.place(hold);
		if (!defy(player, new Defiance(Defiance.Kind.RAZE, hold))) return;
		places.crumble(doom.origin(), hold, middle);
		player.spawnAtLocation(level, new ItemStack(DoomModule.SHARD));
		pay(player, RAZE_PAY);
		Progress.did(player, Milestone.RAZED_FOOTHOLD);
		say(player, "A shard of the heart is left. It can shake " + doom.title() + ", or bind it.", ChatFormatting.GRAY);
	}

	static void pay(ServerPlayer player, int silver) { Money.give(player, Coins.silver(silver)); }

	// --- Heralds -----------------------------------------------------------------------------------------------------

	/** A pack comes to a town that a player is in. False if there is no way to it. */
	boolean send(ServerPlayer player, StoryLevel.PlacedSite town) {
		Doom doom = doom();
		int site = town.site().id();
		if (doom == null || level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48), m -> m.entityTags().contains(Foes.HOST)).size() > CROWD) return false;
		BlockPos from = footing(player.blockPosition(), 24, 40);
		if (from == null) return false;
		Pack pack = new Pack(site);
		for (int i = 0; i < 3 + doom.stage() - (doom.ready().contains(site) ? 2 : 0); i++) {
			Mob mob = spawn(from, 0, 5, player);
			if (mob == null) continue;
			pack.mobs.add(mob);
			if (pack.herald != null) continue;
			pack.herald = mob;
			Foes.promote(mob, doom);
		}
		if (pack.herald == null) return false;
		packs.add(pack);
		rested.put(player.getUUID(), level.getGameTime() + RESTS * 20L);
		level.playSound(null, from, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 48, 0.8F);
		say(player, "A herald of " + doom.title() + " comes to " + townName(site) + (doom.ready().contains(site) ? ". The town is ready, and few dared to come along." : " with a pack from " + doom.origin().host() + "."), ChatFormatting.RED);
		return true;
	}

	private void leave(Pack pack) { pack.mobs.stream().filter(Entity::isAlive).forEach(Entity::discard); }

	void died(LivingEntity entity, ServerPlayer slayer) {
		if (!(entity instanceof Mob mob)) return;
		if (fight.isFoe(mob)) {
			fight.slain(slayer);
			return;
		}
		Pack pack = packs.stream().filter(p -> p.herald == mob).findFirst().orElse(null);
		if (pack == null || slayer == null || doom() == null) return;
		pack.herald = null;
		mob.spawnAtLocation(level, new ItemStack(DoomModule.PAGE));
		defy(slayer, new Defiance(Defiance.Kind.REPEL, pack.site));
		pay(slayer, REPEL_PAY);
		Integer civ = living.holders().get(pack.site);
		if (civ != null) Standing.earn(slayer, civ, 3);
		say(slayer, "The herald is dead, and " + townName(pack.site) + " has seen who did it.", ChatFormatting.GREEN);
	}

	// --- Things to use -----------------------------------------------------------------------------------------------

	/** A player uses a shard or a page in their hand. */
	public static void use(ServerPlayer player, ItemStack held) {
		Threat threat = at(player).filter(t -> t.doom() != null).orElse(null);
		if (threat == null) {
			player.sendOverlayMessage(Component.literal(held.is(DoomModule.SHARD) ? "It is cold and silent." : "It speaks of a threat that is no more."));
			return;
		}
		if (held.is(DoomModule.SHARD)) {
			if (threat.fight.shake(player)) held.consume(1, player);
			else player.sendOverlayMessage(Component.literal("It hums, but its master is not near."));
			return;
		}
		for (Truth truth : Truth.values()) {
			if (!threat.learn(player, truth)) continue;
			held.consume(1, player);
			return;
		}
		player.sendOverlayMessage(Component.literal("It says nothing that you do not know."));
	}

	/** What it does now, and what comes next. */
	static String outlook(Doom doom) {
		return doom.fate() == Doom.Fate.TRIUMPHANT ? "It has won, and its host goes where it likes. It can still be brought down."
			: switch (doom.stage()) {
				case 1 -> "There are only signs so far. There is time to find out more.";
				case 2 -> "It raises footholds in the wild, and the land around them turns evil.";
				case 3 -> "Its host attacks towns, and heralds come to where you are.";
				case 4 -> "It is at war with everyone. Towns that are not ready can fall.";
				default -> "It has come out into the open. Within about two years it will have what it wants.";
			};
	}
}
