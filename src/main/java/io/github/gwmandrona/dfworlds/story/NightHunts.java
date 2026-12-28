package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NightSpawner;
import io.github.gwmandrona.dfworlds.creature.SnatchGoal;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.night.Experiment;
import io.github.gwmandrona.dfworlds.night.Experiments;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.scar.Mourning;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Night trolls and experiments where a player can see them. A troll comes to a town at night, picks somebody up and carries them
 * off to its lair, where they wait for whoever comes to get them out. Experiments roam around the towers they were made in.
 */
final class NightHunts {
	/** Marks the body of a troll that is out to get someone. */
	private static final String SNATCHER = "dfworlds.snatcher";
	private static final int CHECK_TICKS = 100;
	/** With a check every five seconds, that is on about every other night in a town with a troll near it. */
	private static final double TROLL_ODDS = 1 / 120.0, EXPERIMENT_ODDS = 1 / 70.0;
	/** Ticks until one comes to the same town again, or experiments find the same player again. */
	private static final int TOWN_RESTS = 60_000, PLAYER_RESTS = 9_000;
	/** Ticks from the first sign until something is there. */
	private static final int WARNING = 160;
	/** World tiles from its lair that a troll goes. */
	private static final int REACH = 9;
	/** Blocks from a player to whoever it takes, and to where it has got away. */
	private static final int IN_SIGHT = 56, LOST = 28;
	/** Ticks until it calls its victim, until it hides from nobody, that it looks for them, that it carries them at least, and until it gives up with players at its heels. */
	private static final int CALLS = 200, BOLD = 400, SEARCH = 1200, CARRY = 200, CHASE = 2400;
	/** Ticks that it stays to fight when nobody is near any more. */
	private static final int PATIENCE = 400;
	/** Blocks that it reaches into a house. */
	private static final double ARMS = 10;
	/** Blocks to the next house or camp that keep experiments away. */
	private static final int CAMP = 24;
	/** Ticks until someone who was freed is out of sight. */
	private static final int LEAVES = 300;
	/** A troll that is awake in its lair hears it when someone frees its captive. */
	private static final double HEARS = 32;
	private static final String REPLY = "taken.", SEEK = REPLY + "seek.";

	/** Bodies that were loaded with a chunk, and may have no business there. */
	private static final Map<ServerLevel, List<Mob>> LOADED = new WeakHashMap<>();

	private final LivingWorld living;
	private final ServerLevel level;
	private final NightData data;
	private int sinceCheck;
	private Scene now;
	/** Players whom experiments come for, and when. */
	private final Map<UUID, Long> stalked = new HashMap<>();
	private final Map<UUID, Long> rested = new HashMap<>();
	/** Those who were freed and are on their way home, and for how long. */
	private final Map<Mob, Integer> leaving = new HashMap<>();
	private StoryLevel known;
	private Experiments experiments;

	/** One night on which a troll comes. */
	private static final class Scene {
		private final HistoricalFigure troll, victim;
		private final StoryLevel.PlacedSite town;
		private final Mob prey;
		private int untilHere = WARNING, looked, carried, alone;
		/** How far it was from them when that was last checked. */
		private double before = Double.MAX_VALUE;
		private Mob body;
		/** Where it takes them. */
		private BlockPos edge;
		private SnatchGoal hunt;
		/** True once someone was thanked for stopping it. */
		private boolean thanked;

		private Scene(HistoricalFigure troll, HistoricalFigure victim, StoryLevel.PlacedSite town, Mob prey) {
			this.troll = troll;
			this.victim = victim;
			this.town = town;
			this.prey = prey;
		}
	}

	NightHunts(LivingWorld living, ServerLevel level) {
		this.living = living;
		this.level = level;
		data = NightData.of(level);
	}

	static void loaded(Entity entity, ServerLevel level) {
		if (entity instanceof Mob mob && (mob.entityTags().contains(SNATCHER) || mob.entityTags().contains(MobRoles.HELD_TAG))) LOADED.computeIfAbsent(level, l -> new ArrayList<>()).add(mob);
	}

	private StoryLevel story() { return living.story(); }
	private boolean isOn() { return level.getGameRules().get(WorldSettings.NIGHT_CREATURES) && level.getDifficulty() != Difficulty.PEACEFUL; }

	/** The troll that is out to get someone, or null. */
	Mob body() { return now == null ? null : now.body; }

	/** For tests that fail. */
	String state() {
		return now == null ? "no troll" : now.body == null ? "not here yet" : "troll at " + now.body.blockPosition().toShortString() + ", victim at " + now.prey.blockPosition().toShortString()
			+ (now.prey.isSleeping() ? " asleep" : "") + ", looked for " + now.looked + ", carried for " + now.carried;
	}

	void tick(int ticks) {
		tidy();
		leave(ticks);
		if (now != null) play(now, ticks);
		StoryData.of(level).snatching = now == null || now.body == null ? -1 : now.troll.id();
		stalk();
		if ((sinceCheck += ticks) < CHECK_TICKS) return;
		sinceCheck = 0;
		if (!isOn() || !level.isDarkOutside()) return;
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isSpectator() || player.isCreative() || !player.isAlive()) continue;
			StoryLevel.PlacedSite town = story().placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
			double luck = level.getRandom().nextDouble();
			if (town != null) {
				if (now == null && !living.raids().isUnderWay() && living.canGoOn() && data.since(town.site().id(), level.getGameTime()) > TOWN_RESTS
					&& luck < level.getGameRules().get(WorldSettings.NIGHT_CREATURE_STRENGTH).odds(TROLL_ODDS)) send(town);
			} else if (luck < level.getGameRules().get(WorldSettings.NIGHT_CREATURE_STRENGTH).odds(EXPERIMENT_ODDS)) {
				if (isAlone(player) && level.getGameTime() - rested.getOrDefault(player.getUUID(), -(long) PLAYER_RESTS) >= PLAYER_RESTS) stir(player);
			}
		}
	}

	/** After a restart, a troll that was on its way is gone, and whoever it carried is free. */
	private void tidy() {
		List<Mob> loaded = LOADED.remove(level);
		if (loaded == null) return;
		for (Mob mob : loaded) {
			if (mob.isRemoved()) continue;
			if (mob.entityTags().contains(SNATCHER)) {
				if (now != null && now.body == mob) continue;
				mob.ejectPassengers();
				living.disembodied(Inhabitants.figureId(mob));
				mob.discard();
			} else if (!isHeld(mob) && (now == null || now.prey != mob)) {
				release(mob);
			}
		}
	}

	/** True for the body of someone who is held in the lair where this body is. */
	private boolean isHeld(Mob mob) {
		HistoricalFigure figure = story().world().figure(Inhabitants.figureId(mob));
		return figure != null && Nightfolk.captorOf(figure) >= 0;
	}

	private static void release(Mob captive) {
		captive.removeTag(MobRoles.HELD_TAG);
		captive.setNoAi(false);
	}

	// --- A troll in town -----------------------------------------------------------------------------------------------

	/** Has a troll come to this town. False if none can, or if there is nobody for it to take. */
	boolean send(StoryLevel.PlacedSite town) {
		if (now != null || town.plan().fate().kind() != SiteFate.Kind.STANDING || Outlaws.isCamp(town.site())) return false;
		for (HistoricalFigure troll : trollsNear(town.site())) {
			Mob prey = preyOf(troll, town);
			if (prey == null) continue;
			now = new Scene(troll, story().world().figure(Inhabitants.figureId(prey)), town, prey);
			data.strike(town.site().id(), level.getGameTime());
			for (ServerPlayer player : witnesses(town)) {
				say(player, "The dogs of " + story().history().siteName(town.site().id()) + " stop barking, all at once. Something tall stands at the edge of the light.", ChatFormatting.RED);
			}
			level.playSound(null, prey.blockPosition(), SoundEvents.WOLF_SHAKE, SoundSource.NEUTRAL, 2, 0.8F);
			return true;
		}
		return false;
	}

	private List<ServerPlayer> witnesses(StoryLevel.PlacedSite town) { return level.players().stream().filter(p -> LivingWorld.isIn(p, town)).toList(); }

	private static void say(ServerPlayer player, String line, ChatFormatting color) { player.sendSystemMessage(Component.literal(line).withStyle(color)); }

	private List<HistoricalFigure> trollsNear(Site town) {
		StoryData told = StoryData.of(level);
		return story().world().figures().stream().filter(f -> f.isAlive() && !told.isGone(f.id()) && Nightfolk.isTroll(story().world(), f) && Nightfolk.isLonely(story().world(), f))
			.filter(f -> lairOf(f).filter(s -> distance(s.coord(), town.coord()) <= REACH && s.id() != town.id()).isPresent())
			.sorted(Comparator.comparingInt((HistoricalFigure f) -> distance(lairOf(f).orElseThrow().coord(), town.coord())).thenComparingInt(HistoricalFigure::id)).toList();
	}

	private Optional<Site> lairOf(HistoricalFigure troll) { return story().history().homeOf(troll); }

	private static int distance(Coord a, Coord b) { return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y())); }

	/** Whoever is outside and near a player, so that somebody can do something about it. */
	private Mob preyOf(HistoricalFigure troll, StoryLevel.PlacedSite town) {
		StoryData told = StoryData.of(level);
		int r = town.plan().radius() + 16;
		AABB area = new AABB(town.centerX() - r, level.getMinY(), town.centerZ() - r, town.centerX() + r, level.getMaxY(), town.centerZ() + r);
		return level.getEntitiesOfClass(Villager.class, area, v -> v.isAlive() && !v.isBaby() && !v.isPassenger() && !Companions.isTravelling(v) && !v.isTrading()
				&& level.players().stream().anyMatch(p -> p.distanceTo(v) < IN_SIGHT)).stream()
			.filter(v -> {
				HistoricalFigure figure = story().world().figure(Inhabitants.figureId(v));
				return figure != null && !told.isGone(figure.id()) && Nightfolk.wants(troll, figure, story().year()) && !story().residents().isOfficial(figure) && figure.id() != told.wanted;
			}).min(Comparator.comparing((Villager v) -> !level.canSeeSky(v.blockPosition().above())).thenComparingDouble(v -> level.players().stream().mapToDouble(p -> p.distanceTo(v)).min().orElse(0)))
			.orElse(null);
	}

	private void play(Scene scene, int ticks) {
		if (scene.body == null) {
			if ((scene.untilHere -= ticks) > 0) return;
			if (!isOn() || !scene.prey.isAlive() || !arrive(scene)) now = null;
			return;
		}
		if (!scene.body.isAlive()) {
			now = null;
		} else if (scene.body.isRemoved()) {
			// Its chunk was unloaded, so everyone is far away.
			if (scene.hunt.carries()) getAway(scene);
			now = null;
		} else if (!scene.hunt.isOver()) {
			hunt(scene, ticks);
		} else {
			fight(scene, ticks);
		}
	}

	private boolean arrive(Scene scene) {
		BlockPos edge = Raids.edgeOf(level, scene.town);
		if (edge == null) return false;
		// From just outside the houses, so that it does not take all night.
		double angle = Math.atan2(edge.getZ() - scene.prey.getZ(), edge.getX() - scene.prey.getX());
		BlockPos prey = scene.prey.blockPosition(), start = edge;
		for (int i = 0; i < 12 && start == edge; i++) {
			// Not from a roof.
			start = NightSpawner.ground(level, prey, angle + (i % 2 == 0 ? i : -i) * Math.PI / 12, 28 - i % 3 * 4).filter(p -> level.canSeeSky(p.above()) && Math.abs(p.getY() - prey.getY()) <= 2).orElse(edge);
		}
		if (!level.isPositionEntityTicking(start)) return false;
		StoryLevel.PlacedSite lair = lairOf(scene.troll).flatMap(s -> story().place(s.id())).orElse(null);
		if (lair == null) return false;
		Mob body = Inhabitants.embody(level, story(), lair, scene.troll, start);
		if (!(body instanceof PathfinderMob troll)) return false;
		troll.addTag(SNATCHER);
		scene.body = troll;
		scene.edge = edge;
		scene.hunt = SnatchGoal.send(troll, scene.prey, edge);
		living.disembodied(scene.troll.id());
		return true;
	}

	private void hunt(Scene scene, int ticks) {
		if (!scene.hunt.carries()) {
			scene.looked += ticks;
			if (scene.looked >= CALLS) call(scene);
			if (scene.looked % 100 == 0) {
				if (scene.looked >= BOLD && scene.body.distanceTo(scene.prey) < ARMS) {
					level.playSound(null, scene.prey.blockPosition(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 2, 0.8F);
					for (ServerPlayer player : witnesses(scene.town)) say(player, "Wood splinters. Long arms reach into a house.", ChatFormatting.RED);
					scene.hunt.grab();
				} else {
					catchUp(scene, scene.prey.blockPosition(), 3);
				}
			}
			if (scene.looked >= SEARCH) {
				scene.hunt.letGo();
				vanish(scene.body);
				now = null;
			}
			return;
		}
		if (scene.carried == 0) {
			scene.before = Double.MAX_VALUE;
			String who = story().history().figureName(scene.victim.id());
			for (ServerPlayer player : witnesses(scene.town)) say(player, story().history().figureName(scene.troll.id()) + " has " + who + "! Hurt it until it lets go!", ChatFormatting.RED);
			scene.prey.addEffect(new MobEffectInstance(MobEffects.GLOWING, CHASE, 0, false, false));
		}
		scene.carried += ticks;
		if (scene.carried % 100 == 0) catchUp(scene, scene.edge, 8);
		double nearest = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive()).mapToDouble(p -> p.distanceTo(scene.body)).min().orElse(Double.MAX_VALUE);
		if (scene.carried >= CARRY && nearest > LOST) {
			getAway(scene);
			now = null;
		} else if (scene.carried >= CHASE) {
			drop(scene);
			vanish(scene.body);
			now = null;
		}
	}

	/** It cannot get into a house, but it knows how to sound like someone they trust. They come out to it. */
	private void call(Scene scene) {
		if (scene.looked - CALLS < 20) {
			for (ServerPlayer player : witnesses(scene.town)) {
				say(player, "Somebody calls " + story().history().figureName(scene.victim.id()) + " from outside, in a voice that sounds like someone they know.", ChatFormatting.RED);
			}
		}
		if (scene.prey.isSleeping()) scene.prey.stopSleeping();
		scene.prey.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(scene.body, 0.6F, 1));
	}

	/** Towns are full of walls. One that gets no closer is somewhere else as soon as nobody looks, or in a puff of smoke. */
	private void catchUp(Scene scene, BlockPos goal, int near) {
		double distance = Math.sqrt(goal.distToCenterSqr(scene.body.position()));
		boolean stuck = distance > near && distance > scene.before - 4;
		scene.before = distance;
		// After a while it does not care who sees it.
		boolean hides = scene.hunt.carries() || scene.looked < BOLD;
		if (!stuck || hides && isSeen(scene.body.position())) return;
		// Halfway there, or close to it.
		double steps = Math.max(near, distance / 2), from = Math.atan2(scene.body.getZ() - goal.getZ(), scene.body.getX() - goal.getX());
		for (int i = 0; i < 16; i++) {
			// First from the side it comes from, then farther and farther around.
			double angle = from + (i % 2 == 0 ? i : -i) * Math.PI / 16;
			BlockPos pos = NightSpawner.ground(level, goal, angle, steps + i % 4).orElse(null);
			if (pos == null || Math.abs(pos.getY() - goal.getY()) > 4 || hides && isSeen(Vec3.atBottomCenterOf(pos))) continue;
			if (!hides) smoke(scene.body);
			scene.body.getNavigation().stop();
			scene.body.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			scene.before = Double.MAX_VALUE;
			return;
		}
	}

	private boolean isSeen(Vec3 feet) {
		return level.players().stream().filter(p -> !p.isSpectator() && p.distanceToSqr(feet) < IN_SIGHT * IN_SIGHT)
			.anyMatch(p -> level.clip(new ClipContext(p.getEyePosition(), feet.add(0, 1.5, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS);
	}

	private void drop(Scene scene) {
		scene.hunt.letGo();
		scene.prey.removeEffect(MobEffects.GLOWING);
	}

	private void getAway(Scene scene) {
		int town = scene.town.site().id();
		Site lair = lairOf(scene.troll).orElse(null);
		drop(scene);
		scene.prey.discard();
		scene.body.discard();
		living.disembodied(scene.victim.id());
		living.disembodied(scene.troll.id());
		living.carryOff(scene.troll.id(), scene.victim.id(), town);
		if (lair == null) return;
		living.upkeep().refresh(lair.id());
		StoryLevel.PlacedSite place = story().place(lair.id()).orElse(null);
		for (ServerPlayer player : witnesses(scene.town)) {
			say(player, story().history().figureName(scene.troll.id()) + " is gone, and " + story().history().figureName(scene.victim.id()) + " with it. It does not kill those it takes, not at once. Its lair is "
				+ Names.within(story().history().siteName(lair.id())) + (place == null ? "" : ", " + Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ())) + ".", ChatFormatting.GOLD);
		}
	}

	/** It dropped them, and is angry. */
	private void fight(Scene scene, int ticks) {
		ServerPlayer savior = scene.body.getLastHurtByPlayer() instanceof ServerPlayer player ? player : null;
		if (!scene.thanked && scene.carried > 0 && scene.prey.isAlive()) thank(scene, savior);
		boolean near = level.players().stream().anyMatch(p -> !p.isSpectator() && !p.isCreative() && p.isAlive() && p.distanceTo(scene.body) < LOST);
		scene.alone = near ? 0 : scene.alone + ticks;
		if (scene.alone < PATIENCE) return;
		vanish(scene.body);
		now = null;
	}

	private void thank(Scene scene, ServerPlayer savior) {
		scene.thanked = true;
		scene.prey.removeEffect(MobEffects.GLOWING);
		String troll = story().history().figureName(scene.troll.id());
		Society.feel(level, scene.victim.id(), "snatched:" + scene.troll.id(), troll + " had its arms around me. I still smell it.", -20, 6);
		if (savior == null) return;
		say(savior, story().history().figureName(scene.victim.id()) + " gasps for air. \"It had me. It really had me. Take this, please.\"", ChatFormatting.GOLD);
		Rescue.SAVED.pay(savior, scene.victim, civilizationOf(scene.town.site()), "You tore me out of the arms of " + troll + ".");
	}

	private int civilizationOf(Site town) { return Standing.peopleOf(level, town.ownerId() >= 0 ? town.ownerId() : town.civId()); }

	private void smoke(Mob body) { level.sendParticles(ParticleTypes.LARGE_SMOKE, body.getX(), body.getY(0.5), body.getZ(), 20, 0.3, 0.6, 0.3, 0.02); }

	private void vanish(Mob body) {
		if (body.isRemoved()) return;
		smoke(body);
		level.players().stream().filter(p -> p.distanceTo(body) < IN_SIGHT).forEach(p -> say(p, body.getName().getString() + " slips away into the night.", ChatFormatting.GRAY));
		living.disembodied(Inhabitants.figureId(body));
		lairOf(story().world().figure(Inhabitants.figureId(body))).ifPresent(s -> living.upkeep().refresh(s.id()));
		body.discard();
	}

	// --- In the lair ---------------------------------------------------------------------------------------------------

	/** Someone who is held in a lair sits still until they are freed. Call it once their body is there. */
	static void bind(Mob captive) {
		captive.addTag(MobRoles.HELD_TAG);
		captive.setNoAi(true);
	}

	/** A player unties someone. False if there is nothing to untie. */
	boolean free(ServerPlayer player, Entity entity, HistoricalFigure captive) {
		HistoricalFigure troll = Nightfolk.trollHolding(story().world(), captive).orElse(null);
		if (troll == null || !(entity instanceof Mob body) || !living.canGoOn()) return false;
		Mob captor = StoryData.of(level).isGone(troll.id()) ? null : level.getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(HEARS), m -> m.isAlive() && Inhabitants.figureId(m) == troll.id()).stream().findFirst().orElse(null);
		living.rescue(captive.id(), Legends.nameOf(player));
		freed(player, captive, body);
		if (captor == null) {
			say(player, story().history().figureName(captive.id()) + ": \"Is it over? I will find my way. Tell them I am coming home.\"", ChatFormatting.GOLD);
		} else {
			say(player, story().history().figureName(captive.id()) + ": \"Quick, before it... it is awake! Hold it off, I will run!\"", ChatFormatting.GOLD);
			captor.setTarget(player);
			level.playSound(null, captor.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2, 1.2F);
		}
		return true;
	}

	private void freed(ServerPlayer player, HistoricalFigure captive, Mob body) {
		NightData.Search search = data.of(player.getUUID());
		search.rescued().put(captive.id(), search.sought().containsKey(captive.id()));
		follow(player, search, captive.id(), living.story().history().homeOf(living.story().world().figure(captive.id())).orElse(null));
		data.setDirty();
		if (body == null) return;
		release(body);
		leaving.put(body, 0);
	}

	/** They run home, and are there once nobody looks. */
	private void leave(int ticks) {
		leaving.entrySet().removeIf(entry -> {
			Mob body = entry.getKey();
			entry.setValue(entry.getValue() + ticks);
			if (body.isRemoved()) return true;
			if (entry.getValue() < LEAVES) return false;
			level.sendParticles(ParticleTypes.POOF, body.getX(), body.getY(0.5), body.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
			living.disembodied(Inhabitants.figureId(body));
			body.discard();
			return true;
		});
	}

	/** Called for everyone who dies, after history has been told about it. */
	void died(LivingEntity entity, ServerPlayer slayer) {
		if (now != null && now.body == entity) {
			drop(now);
			if (!now.thanked && now.carried > 0 && now.prey.isAlive()) thank(now, slayer);
			if (slayer == null) {
				for (ServerPlayer player : witnesses(now.town)) say(player, "The people of " + story().history().siteName(now.town.site().id()) + " have killed " + story().history().figureName(now.troll.id()) + ".", ChatFormatting.GOLD);
			}
			now = null;
		}
		int id = Inhabitants.figureId(entity);
		HistoricalFigure troll = id < 0 ? null : story().world().figure(id);
		if (troll == null || !Nightfolk.isTroll(story().world(), troll)) return;
		List<HistoricalFigure> captives = Nightfolk.captivesOf(story().world(), id);
		if (captives.isEmpty() || !living.canGoOn()) return;
		living.catchUp();
		for (HistoricalFigure captive : captives) {
			Mob body = level.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(96), m -> m.isAlive() && Inhabitants.figureId(m) == captive.id()).stream().findFirst().orElse(null);
			if (slayer != null) {
				say(slayer, story().history().figureName(captive.id()) + " is free. They will find their way home.", ChatFormatting.GOLD);
				freed(slayer, captive, body);
			} else if (body != null) {
				release(body);
				leaving.put(body, 0);
			}
		}
	}

	// --- Talk and promises -----------------------------------------------------------------------------------------------

	private List<HistoricalFigure> taken(HistoricalFigure speaker) {
		return Mourning.closeTo(story().world(), speaker).stream().filter(f -> f.isAlive() && Nightfolk.trollHolding(story().world(), f).flatMap(this::lairOf).isPresent()).toList();
	}

	/** What someone says at once whose own a troll has taken. */
	Optional<String> plea(ServerPlayer player, HistoricalFigure speaker) {
		return taken(speaker).stream().filter(f -> !data.of(player.getUUID()).sought().containsKey(f.id())).findFirst().map(f -> {
			HistoricalFigure troll = Nightfolk.trollHolding(story().world(), f).orElseThrow();
			return Names.sentences(story().history().figureName(troll.id()) + ", " + Names.withArticle(Names.race(troll)) + ", took my " + Mourning.relation(story().world(), speaker, f) + ", " + Names.within(f.name())
				+ ". They say it keeps people. For a while. I have " + Coins.silverWords(Prices.CAPTIVE_ASKED) + " for whoever brings them back.");
		});
	}

	List<TalkView.Reply> replies(ServerPlayer player, HistoricalFigure speaker) {
		return taken(speaker).stream().filter(f -> !data.of(player.getUUID()).sought().containsKey(f.id())).limit(1)
			.map(f -> new TalkView.Reply(SEEK + f.id(), "I will bring your " + Mourning.relation(story().world(), speaker, f) + " back.")).toList();
	}

	/** Null if it is about something else. */
	String answer(ServerPlayer player, HistoricalFigure speaker, String reply) {
		if (!reply.startsWith(REPLY)) return null;
		HistoricalFigure captive = taken(speaker).stream().filter(f -> reply.equals(SEEK + f.id())).findFirst().orElse(null);
		if (captive == null) return "It is too late for that.";
		HistoricalFigure troll = Nightfolk.trollHolding(story().world(), captive).orElseThrow();
		Site lair = lairOf(troll).orElseThrow();
		NightData.Search search = data.of(player.getUUID());
		search.sought().put(captive.id(), speaker.id());
		follow(player, search, captive.id(), lair);
		data.setDirty();
		String where = story().place(lair.id()).map(p -> ", " + Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse("");
		return "You would go there? Its lair is " + Names.within(story().history().siteName(lair.id())) + where + ". Kill it, or cut them loose behind its back and run. Go soon. Those it keeps for a year or more do not come back as themselves.";
	}

	/** Thanks from whoever was freed, or from someone close to them. */
	Optional<String> claim(ServerPlayer player, HistoricalFigure speaker, int site) {
		NightData.Search search = data.of(player.getUUID());
		for (Map.Entry<Integer, Boolean> entry : search.rescued().entrySet()) {
			HistoricalFigure captive = story().world().figure(entry.getKey());
			boolean self = entry.getKey() == speaker.id();
			if (captive == null || !self && !Mourning.closeTo(story().world(), speaker).contains(captive)) continue;
			boolean promised = entry.getValue();
			forget(player, search, captive.id());
			int civ = story().history().site(site).map(this::civilizationOf).orElse(-1);
			String word = self ? "" : Mourning.relation(story().world(), speaker, captive);
			(promised ? Rescue.PROMISED : Rescue.RESCUED).pay(player, speaker, civ, self ? "You got me out of that lair." : "You brought my " + word + " home.");
			return Optional.of(self ? "It is you. I counted the drips from the ceiling, and then there was a light, and it was you. Take this. I have no words for it."
				: "My " + word + " is home!" + (promised ? " You said you would do it, and you did." : " They told me it was you.") + " Whatever I have is yours. Take this, at least.");
		}
		return Optional.empty();
	}

	/** Moves the marker for this search, which the compass points to. */
	private void follow(ServerPlayer player, NightData.Search search, int captive, Site to) {
		MapMarkers markers = MapMarkers.of(level);
		Integer old = search.marks().remove(captive);
		if (old != null) markers.remove(player.getUUID(), old);
		StoryLevel.PlacedSite place = to == null ? null : story().place(to.id()).orElse(null);
		if (place == null) return;
		String name = Names.title(story().world().figure(captive).name());
		if (markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, "For " + name, place.centerX(), story().dry().at(place.centerX(), place.centerZ()) + 1, place.centerZ(), MapMarker.Color.LIGHT_BLUE, true))) {
			search.marks().put(captive, markers.of(player.getUUID()).getLast().id());
		}
	}

	private void forget(ServerPlayer player, NightData.Search search, int captive) {
		search.sought().remove(captive);
		search.rescued().remove(captive);
		Integer mark = search.marks().remove(captive);
		if (mark != null) MapMarkers.of(level).remove(player.getUUID(), mark);
		data.setDirty();
	}

	void forget(ServerPlayer player) {
		NightData.Search search = data.of(player.getUUID());
		Set.copyOf(search.sought().keySet()).forEach(id -> forget(player, search, id));
		data.forget(player.getUUID());
	}

	/** Those someone set out for do not change while they are on the way. */
	void shield(Set<Integer> figures) {
		for (int id : data.sought()) {
			figures.add(id);
			HistoricalFigure captive = story().world().figure(id);
			if (captive != null && Nightfolk.captorOf(captive) >= 0) figures.add(Nightfolk.captorOf(captive));
		}
		if (now != null) figures.addAll(Set.of(now.troll.id(), now.victim.id()));
	}

	/** For the journal. */
	List<AdventurerView.Promise> promises(ServerPlayer player) {
		List<AdventurerView.Promise> promises = new ArrayList<>();
		NightData.Search search = data.of(player.getUUID());
		for (Map.Entry<Integer, Integer> entry : List.copyOf(search.sought().entrySet())) {
			HistoricalFigure captive = story().world().figure(entry.getKey()), giver = story().world().figure(entry.getValue());
			boolean freed = search.rescued().containsKey(entry.getKey());
			HistoricalFigure troll = captive == null ? null : Nightfolk.trollHolding(story().world(), captive).orElse(null);
			// They died or were turned, or somebody else was faster.
			if (captive == null || !freed && troll == null || giver == null) {
				forget(player, search, entry.getKey());
				continue;
			}
			Site home = story().history().homeOf(giver.isAlive() ? giver : captive).orElse(null), goal = freed ? home : lairOf(troll).orElse(null);
			StoryLevel.PlacedSite place = goal == null ? null : story().place(goal.id()).orElse(null);
			promises.add(new AdventurerView.Promise("Free " + Names.title(captive.name()), Names.title(giver.name()), home == null ? "" : story().history().siteName(home.id()),
				freed ? "They are on their way home. Someone there will want to thank you." : Names.sentences(story().history().figureName(troll.id()) + ", " + Names.withArticle(Names.race(troll))
					+ ", holds them in its lair. Kill it, or cut them loose and run."),
				freed ? AdventurerView.State.RETURN : AdventurerView.State.OPEN, goal == null ? -1 : goal.id(),
				place == null ? "" : Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ())));
		}
		return promises;
	}

	// --- Experiments -----------------------------------------------------------------------------------------------------

	Experiments experiments() {
		if (known != story()) {
			known = story();
			experiments = new Experiments(known.history());
		}
		return experiments;
	}

	private boolean isAlone(ServerPlayer player) { return level.canSeeSky(player.blockPosition().above()) && !Landscape.isSettled(level, player.blockPosition(), CAMP); }

	/** Has the experiments of a necromancer come for a player. False if none roam here. */
	boolean stir(ServerPlayer player) {
		Experiments.Haunt haunt = experiments().near(Landscape.tileAt(level, player.getBlockX(), player.getBlockZ())).orElse(null);
		if (haunt == null) return false;
		stalked.put(player.getUUID(), level.getGameTime() + WARNING);
		say(player, "Something drags itself through the dark. It breathes like more than one animal.", ChatFormatting.RED);
		level.playSound(null, player.blockPosition(), SoundEvents.SNIFFER_SEARCHING, SoundSource.HOSTILE, 2, 0.5F);
		return true;
	}

	private void stalk() {
		if (stalked.isEmpty()) return;
		for (ServerPlayer player : List.copyOf(level.players())) {
			Long at = stalked.get(player.getUUID());
			if (at == null || at > level.getGameTime()) continue;
			stalked.remove(player.getUUID());
			rested.put(player.getUUID(), level.getGameTime());
			Experiments.Haunt haunt = experiments().near(Landscape.tileAt(level, player.getBlockX(), player.getBlockZ())).orElse(null);
			if (haunt == null || !player.isAlive() || !isAlone(player) || surround(player, haunt).isEmpty()) say(player, "Whatever it was, it has crept away.", ChatFormatting.GRAY);
		}
		stalked.values().removeIf(at -> level.getGameTime() - at > CHASE);
	}

	private List<Mob> surround(ServerPlayer player, Experiments.Haunt haunt) {
		Experiment kind = haunt.kinds().get(level.getRandom().nextInt(haunt.kinds().size()));
		int count = switch (kind.sort()) {
			case SMALL_FAILURE -> 4;
			case BEAST -> 3;
			default -> 1;
		};
		List<Mob> pack = new ArrayList<>();
		if (count > 1) count = level.getGameRules().get(WorldSettings.NIGHT_CREATURE_STRENGTH).crowd(count);
		double from = level.getRandom().nextDouble() * Math.PI * 2;
		for (int i = 0; i < 12 && pack.size() < count; i++) {
			BlockPos pos = NightSpawner.ground(level, player.blockPosition(), from + i * Math.PI / 6, 18 + level.getRandom().nextInt(6)).orElse(null);
			if (pos == null) continue;
			Mob one = spawn(level, story(), kind, pos, player);
			if (one != null) pack.add(one);
		}
		String maker = haunt.maker() < 0 ? "" : ", the work of " + story().history().figureName(haunt.maker());
		if (!pack.isEmpty()) say(player, Names.sentences((pack.size() > 1 ? kind.many() : kind.name().contains("'s ") ? kind.name() : Names.withArticle(kind.name())) + maker + ". It should not be alive.").replace("It should", pack.size() == 1 ? "It should" : "They should"), ChatFormatting.RED);
		return pack;
	}

	/** @param prey whom it goes for, or null for one that guards a tower and leaves the necromancer alone */
	static Mob spawn(ServerLevel level, StoryLevel story, Experiment kind, BlockPos pos, ServerPlayer prey, String... tags) {
		var form = Forms.of(story.world(), kind.race(), 0, List.of());
		return prey == null ? NightSpawner.spawnServant(level, pos, form, kind.name(), tags) : NightSpawner.spawn(level, pos, form, kind.name(), prey, tags);
	}

	/** What a necromancer keeps in their tower. Called when it is first brought to life. */
	static void guard(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite tower, List<StoryLevel.PlacedPlot> plots) {
		if (!level.getGameRules().get(WorldSettings.NIGHT_CREATURES) || plots.isEmpty()) return;
		HistoricalFigure maker = Experiments.makersIn(story.history()).get(tower.site().id());
		if (maker == null) return;
		List<Experiment> small = Experiments.kindsOf(story.world(), maker.id()).stream().filter(k -> !k.sort().isLarge()).toList();
		for (int i = 0; i < 3 && !small.isEmpty(); i++) {
			BlockPos door = plots.get(i % plots.size()).at(i - 1, 0, plots.get(i % plots.size()).plot().depth() / 2 + 4);
			BlockPos pos = new BlockPos(door.getX(), Math.max(door.getY(), story.ground().at(door.getX(), door.getZ())) + 1, door.getZ());
			spawn(level, story, small.get(i % small.size()), pos, null, Inhabitants.HOME_TAG + tower.site().id());
		}
	}

	/** For the command. Tells what came of it. */
	String tryOut(ServerPlayer player, String what) {
		if (what.equals("experiment")) return stir(player) ? "Something comes." : "No necromancer ever worked near here. Go within a few hundred blocks of a tower.";
		StoryLevel.PlacedSite town = story().placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		if (town == null || !living.canGoOn()) return "Stand in a town.";
		if (now != null) return "A troll is here already.";
		if (trollsNear(town.site()).isEmpty()) living.lureTroll(town.site().id());
		return send(town) ? "A troll comes." : "No troll can come here, or there is nobody near you that it would take.";
	}
}
