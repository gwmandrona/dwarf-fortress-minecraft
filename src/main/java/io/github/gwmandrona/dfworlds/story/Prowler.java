package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.living.Wilderness;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Has a great beast leave its lair and come for a player on its hunting ground. It is the beast itself: whoever kills it
 * there frees the land. It keeps away from houses and camps, and goes home once it finds nobody.
 */
final class Prowler {
	/** Marks the body of a beast that is not in its lair. */
	private static final String TAG = "dfworlds.prowling";
	private static final int CHECK_TICKS = 100;
	/** With a check every five seconds, that is once in about seven minutes. */
	private static final double ODDS = 1 / 80.0;
	/** After it went home, it stays there for this long. */
	private static final int REST = 24_000;
	/** Ticks from the first sign until it is there. */
	private static final int WARNING = 200;
	private static final int NEAREST = 28, FARTHEST = 36;
	/** Blocks to the next house or camp, at least. */
	private static final int CAMP = 24;
	/** This close to the lair, players meet it there. */
	private static final int HOME = 96;
	/** It gives up when nobody was this close and outside for a while. */
	private static final double SCENT = 56;
	private static final int PATIENCE = 800;

	/** Bodies that were loaded with a chunk, and may have no business there. */
	private static final Map<ServerLevel, List<Mob>> LOADED = new WeakHashMap<>();

	private final LivingWorld living;
	private final ServerLevel level;
	private final Wilds wilds;
	private int sinceCheck;
	private final Map<Integer, Long> resting = new HashMap<>();
	/** The beast that is coming or here, or null. */
	private Wilderness.Claim now;
	private ServerPlayer prey;
	private int untilHere;
	private Mob body;
	private int lost;

	Prowler(LivingWorld living, ServerLevel level, Wilds wilds) {
		this.living = living;
		this.level = level;
		this.wilds = wilds;
	}

	static void loaded(Entity entity, ServerLevel level) {
		if (entity instanceof Mob mob && (mob.entityTags().contains(TAG) || Inhabitants.homeId(mob) >= 0 && Inhabitants.figureId(mob) >= 0)) {
			LOADED.computeIfAbsent(level, l -> new ArrayList<>()).add(mob);
		}
	}

	/** The beast that is out hunting, or null. */
	Mob body() { return body; }

	void tick(int ticks) {
		StoryData data = StoryData.of(level);
		List<Mob> loaded = LOADED.remove(level);
		// Its body in the lair was asleep in an unloaded chunk while it hunted here, or was killed here.
		if (loaded != null) loaded.stream().filter(mob -> mob != body && !mob.isRemoved()).filter(mob -> mob.entityTags().contains(TAG)
			|| figure(mob) != null && Beasts.isBeast(figure(mob)) && (now != null && body != null && Inhabitants.figureId(mob) == now.beast() || data.isGone(Inhabitants.figureId(mob)))).forEach(Entity::discard);
		if (now != null) {
			hunt(ticks);
		} else if ((sinceCheck += ticks) >= CHECK_TICKS) {
			sinceCheck = 0;
			for (ServerPlayer player : List.copyOf(level.players())) {
				if (now == null && isPrey(player) && level.getRandom().nextDouble() < level.getGameRules().get(WorldSettings.PROWLER_STRENGTH).odds(ODDS)) set(player);
			}
		}
		data.prowling = body == null ? -1 : now.beast();
	}

	private HistoricalFigure figure(Mob mob) {
		return living.story().world().figure(Inhabitants.figureId(mob));
	}

	private Wilderness.Claim claimAt(ServerPlayer player) {
		return wilds.now().claimOf(Landscape.tileAt(level, player.getBlockX(), player.getBlockZ())).orElse(null);
	}

	private boolean isOutside(ServerPlayer player) {
		return player.isAlive() && !player.isCreative() && !player.isSpectator() && level.canSeeSky(player.blockPosition().above());
	}

	private boolean isPrey(ServerPlayer player) {
		if (!level.getGameRules().get(WorldSettings.PROWLERS) || level.getDifficulty() == Difficulty.PEACEFUL || !isOutside(player)) return false;
		Wilderness.Claim claim = claimAt(player);
		// Whoever feeds it may pass.
		if (claim != null && living.creeds().isFedBy(player, claim.beast())) return false;
		if (claim == null || level.getGameTime() - resting.getOrDefault(claim.beast(), -(long) REST) < REST) return false;
		StoryLevel.PlacedSite lair = living.story().place(claim.lair()).orElse(null);
		return lair != null && lair.distance(player.getBlockX(), player.getBlockZ()) > lair.plan().radius() + HOME
			&& living.story().placeAt(player.getBlockX(), player.getBlockZ()).isEmpty() && !Landscape.isSettled(level, player.blockPosition(), CAMP);
	}

	/** Has the beast of this land come for a player. Tells if there is one. */
	boolean set(ServerPlayer player) {
		Wilderness.Claim claim = claimAt(player);
		if (now != null || claim == null || living.story().world().figure(claim.beast()) == null) return false;
		now = claim;
		prey = player;
		untilHere = WARNING;
		lost = 0;
		Wilds.say(player, "Everything around you falls silent. " + wilds.nameOf(claim.beast()) + " has found your trail. Stand your ground, or get to a house or a camp.");
		level.playSound(null, player.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 3, 0.5F);
		return true;
	}

	private void hunt(int ticks) {
		if (body == null) {
			if (prey.isRemoved() || prey.level() != level || !level.getGameRules().get(WorldSettings.PROWLERS)) {
				rest();
				return;
			}
			if ((untilHere -= ticks) > 0) return;
			if (!isOutside(prey) || Landscape.isSettled(level, prey.blockPosition(), CAMP) || !arrive()) {
				Wilds.say(prey, wilds.nameOf(now.beast()) + " has lost your trail.");
				rest();
			}
			return;
		}
		if (body.isRemoved()) {
			// Its chunk was unloaded, so everyone is far away.
			goHome();
			return;
		}
		boolean near = level.players().stream().anyMatch(p -> isOutside(p) && p.distanceTo(body) < SCENT);
		lost = near ? 0 : lost + ticks;
		if (lost >= PATIENCE || !level.getGameRules().get(WorldSettings.PROWLERS)) goHome();
	}

	/** Between the player and the lair if there is room, or else anywhere around them. */
	private boolean arrive() {
		StoryLevel story = living.story();
		StoryLevel.PlacedSite lair = story.place(now.lair()).orElse(null);
		HistoricalFigure beast = story.world().figure(now.beast());
		if (lair == null || beast == null) return false;
		double toLair = Math.atan2(lair.centerZ() - prey.getZ(), lair.centerX() - prey.getX());
		for (int i = 0; i < 16; i++) {
			double angle = toLair + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * Math.PI / 8;
			int distance = NEAREST + level.getRandom().nextInt(FARTHEST - NEAREST);
			BlockPos at = prey.blockPosition().offset((int) (Math.cos(angle) * distance), 0, (int) (Math.sin(angle) * distance));
			if (!level.isLoaded(at)) continue;
			BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
			if (Math.abs(ground.getY() - prey.getBlockY()) > 12 || !level.getFluidState(ground.below()).isEmpty()) continue;
			body = Inhabitants.embody(level, story, lair, beast, ground);
			if (body == null) return false;
			body.addTag(TAG);
			body.setTarget(prey);
			living.disembodied(now.beast());
			return true;
		}
		return false;
	}

	private void goHome() {
		boolean seen = level.players().stream().anyMatch(p -> p.distanceTo(body) < SCENT * 2);
		if (seen) level.players().stream().filter(p -> p.distanceTo(body) < SCENT * 2).forEach(p -> Wilds.say(p, wilds.nameOf(now.beast()) + " gives up and goes back to its lair."));
		if (!body.isRemoved()) body.discard();
		// The next visitor finds it there.
		living.disembodied(now.beast());
		living.upkeep().refresh(now.lair());
		rest();
	}

	private void rest() {
		resting.put(now.beast(), level.getGameTime());
		now = null;
		body = null;
		prey = null;
	}

	void died(int figure) {
		if (now != null && now.beast() == figure) rest();
	}
}
