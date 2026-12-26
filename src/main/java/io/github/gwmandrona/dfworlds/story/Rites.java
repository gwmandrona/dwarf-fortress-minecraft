package io.github.gwmandrona.dfworlds.story;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.faith.*;
import io.github.gwmandrona.dfworlds.living.Faiths;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What can be seen of the faiths: prophets who speak on the square, banners in temples that changed hands, and what cults do outside their
 * towns at night. The only block that is changed for it is the light of their fire, which nobody can see.
 */
final class Rites {
	/** On whoever stands at a cult's fire, and on banners and fires that belong to a rite. */
	private static final String RITE_TAG = Listening.RITE_TAG, SHOW_TAG = "dfworlds.faith";
	private static final int DAY = 24_000, STEP = 10;
	/** Hours at which prophets speak, when people are out anyway. */
	private static final int MORNING = 2_000, NOON = 4_500, AFTERNOON = 8_500, EVENING = 11_000;
	/** Hours at which cults meet. */
	private static final int DARK = 14_500, DAWN = 21_500;
	/** Ticks between two things that a prophet says, and between two calls to a beast. */
	private static final int LINES = 140, CALLS = 240;
	private static final double EARSHOT = 24, SIGHT = 16, CAUGHT = 5;
	private static final int AWAKE = 48;
	/** How far from the last house a cult meets, and how many of them come. */
	private static final int OUTSIDE = 12, FURTHER = 12, MEMBERS = 5;
	/** How bright a fire is. */
	private static final int GLOW = 11;
	/** Days until a cult picks another place. */
	private static final int PLACES = 4;
	/** Ticks that something goes on which was called for by command. */
	private static final int CALLED = 3_600;

	private static final class Sermon {
		/** Which line comes next, and when. */
		int line;
		long next;
		Entity banner;
	}

	private static final class Rite {
		final Faiths.Cult cult;
		final BlockPos fire;
		/** Where each of them came from. */
		final Map<Villager, Vec3> members = new LinkedHashMap<>();
		Entity flame;
		boolean over;
		long next;

		Rite(Faiths.Cult cult, BlockPos fire) {
			this.cult = cult;
			this.fire = fire;
		}
	}

	private record Flag(int creed, Entity banner) {
	}

	private final LivingWorld living;
	private final Creeds creeds;
	private final ServerLevel level;
	private final Map<Integer, Sermon> sermons = new HashMap<>();
	private final Map<Integer, Rite> rites = new HashMap<>();
	/** The last night that each town's cult met, so that they do not begin again after they were disturbed. */
	private final Map<Integer, Long> met = new HashMap<>();
	private final Map<BlockPos, Flag> flags = new HashMap<>();
	/** By town: until when something goes on that was called for. */
	private final Map<Integer, Long> calledSermons = new HashMap<>(), calledRites = new HashMap<>();

	Rites(LivingWorld living, Creeds creeds, ServerLevel level) {
		this.living = living;
		this.creeds = creeds;
		this.level = level;
	}

	private boolean hasCults() { return level.getGameRules().get(HistoryRules.FAITHS) && level.getGameRules().get(WorldSettings.CULTS); }
	private int hour() { return (int) Math.floorMod(level.getDefaultClockTime(), (long) DAY); }
	/** Changes at noon, so that a night belongs to one of them. */
	private long night() { return Math.floorDiv(level.getDefaultClockTime() + DAY / 2, (long) DAY); }
	private boolean isCalled(Map<Integer, Long> called, int site) { return level.getGameTime() < called.getOrDefault(site, 0L); }

	/** For the command, and for tests. */
	void callSermon(int site) { calledSermons.put(site, level.getGameTime() + CALLED); }

	/** For the command, and for tests. */
	void callRite(int site) {
		met.remove(site);
		calledRites.put(site, level.getGameTime() + CALLED);
	}

	/** Call in every tick. */
	void tick() {
		if (level.getGameTime() % STEP != 0) return;
		if (level.getGameTime() % 200 == 0) sweep();
		if (level.players().isEmpty()) return;
		Set<Integer> preaching = new HashSet<>();
		for (StoryLevel.PlacedSite place : living.story().places()) {
			int site = place.site().id();
			if (rites.containsKey(site) || level.players().stream().noneMatch(p -> place.distance(p.getBlockX(), p.getBlockZ()) <= place.plan().radius() + AWAKE)) continue;
			preacher(site).ifPresent(prophet -> {
				preaching.add(site);
				preach(place, prophet, sermons.computeIfAbsent(site, k -> new Sermon()));
			});
			creeds.faiths().cultIn(site).filter(cult -> hasCults() && isNight(site) && met.getOrDefault(site, -1L) != night()).ifPresent(cult -> gather(place, cult));
			fly(place);
		}
		sermons.entrySet().removeIf(e -> {
			if (preaching.contains(e.getKey())) return false;
			discard(e.getValue().banner);
			return true;
		});
		rites.values().removeIf(this::goOn);
	}

	/** Takes away whatever is left of a rite from before the game was closed. */
	private void sweep() {
		Set<Entity> ours = new HashSet<>();
		sermons.values().forEach(s -> ours.add(s.banner));
		rites.values().forEach(r -> { ours.add(r.flame); ours.addAll(r.members.keySet()); });
		flags.values().forEach(f -> ours.add(f.banner));
		level.getEntities(EntityTypeTest.forClass(Display.class), d -> d.entityTags().contains(SHOW_TAG) && !ours.contains(d)).forEach(this::putOut);
		level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.entityTags().contains(RITE_TAG) && !ours.contains(v)).forEach(this::release);
	}

	/** Takes something away that was shown, and the light around it. */
	private void putOut(Entity shown) {
		if (shown == null) return;
		if (level.isLoaded(shown.blockPosition()) && level.getBlockState(shown.blockPosition()).is(Blocks.LIGHT)) level.setBlockAndUpdate(shown.blockPosition(), Blocks.AIR.defaultBlockState());
		shown.discard();
	}

	private static void discard(Entity entity) { if (entity != null) entity.discard(); }

	private void release(Villager villager) {
		villager.removeTag(RITE_TAG);
		villager.removeTag(Routines.BUSY_TAG);
	}

	// --- Sermons -----------------------------------------------------------------------------------------------------

	/** Whoever speaks on this town's square right now. */
	Optional<Faiths.Prophet> preacher(int site) {
		int hour = hour();
		boolean time = hour >= MORNING && hour < NOON || hour >= AFTERNOON && hour < EVENING || isCalled(calledSermons, site);
		return time && level.getGameRules().get(HistoryRules.FAITHS) && !living.raids().isUnderWay() && living.festivities().at(site).isEmpty() ? creeds.faiths().prophetIn(site) : Optional.empty();
	}

	/** Where someone in this town goes to hear the prophet, or to speak. */
	Optional<Festivities.Spot> spotFor(int site, int figure) {
		Faiths.Prophet prophet = preacher(site).orElse(null);
		StoryLevel.PlacedSite place = living.story().place(site).orElse(null);
		if (prophet == null || place == null) return Optional.empty();
		Vec3 pulpit = Vec3.atBottomCenterOf(pulpit(place));
		if (figure == prophet.figure()) return living.festivities().spot(place, 0, -3, pulpit.add(0, 1.6, 5), 400);
		HistoricalFigure someone = living.story().world().figure(figure);
		boolean believes = someone != null && living.story().history().gods().faithOf(someone) == prophet.creed();
		// Some have work to do, not always the same ones.
		if (!believes && Math.floorMod(figure * 31L + Faith.day(level), 5L) == 0) return Optional.empty();
		var random = level.getRandom();
		int edge = place.plan().underground() ? 4 : 6;
		return living.festivities().spot(place, random.nextInt(2 * edge - 1) - edge + 1, random.nextInt(edge + 1), pulpit.add(0, 1.6, 0), 600);
	}

	private BlockPos pulpit(StoryLevel.PlacedSite place) { return Spoils.ground(living.story(), place, 0, -3); }

	private Villager bodyOf(StoryLevel.PlacedSite place, int figure) {
		int reach = place.plan().radius() + AWAKE;
		return level.getEntitiesOfClass(Villager.class, new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach),
			v -> v.isAlive() && Inhabitants.figureId(v) == figure).stream().findFirst().orElse(null);
	}

	private void preach(StoryLevel.PlacedSite place, Faiths.Prophet prophet, Sermon sermon) {
		BlockPos pulpit = pulpit(place);
		Creed creed = creeds.faiths().creeds().get(prophet.creed());
		if (creed == null || !level.isPositionEntityTicking(pulpit)) return;
		Villager body = bodyOf(place, prophet.figure());
		if (body == null || body.distanceToSqr(Vec3.atBottomCenterOf(pulpit)) > 9 || Listening.isInDanger(body)) return;
		if (sermon.banner == null || sermon.banner.isRemoved()) sermon.banner = banner(creed, free(pulpit.west(), pulpit.east(), pulpit.north()), 0);
		if (level.getRandom().nextInt(4) == 0) particles(ParticleTypes.END_ROD, body.position().add(0, 2.3, 0), 1, 0.3);
		if (level.getGameTime() < sermon.next || Listening.isListening(body)) return;
		sermon.next = level.getGameTime() + LINES;
		List<String> lines = creeds.sermon(prophet);
		String line = lines.get(sermon.line++ % lines.size());
		level.playSound(null, body.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1, 0.8F);
		for (Villager listener : level.getEntitiesOfClass(Villager.class, new AABB(pulpit).inflate(10, 4, 10), v -> v != body && Routines.isStill(v))) {
			if (level.getRandom().nextInt(3) == 0) particles(ParticleTypes.HAPPY_VILLAGER, listener.position().add(0, 2.1, 0), 2, 0.25);
		}
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || player.distanceTo(body) > EARSHOT) continue;
			creeds.heard(player, prophet.figure());
			if (level.getGameRules().get(Routines.OVERHEAR) && !Listening.hasListener(player)) say(player, body, line);
		}
	}

	private void say(ServerPlayer player, Villager speaker, String line) {
		player.sendSystemMessage(Component.literal(Names.title(living.story().history().figureName(Inhabitants.figureId(speaker))) + ": \"" + line + "\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	private void particles(ParticleOptions kind, Vec3 at, int count, double spread) { level.sendParticles(kind, at.x, at.y, at.z, count, spread, spread / 2, spread, 0.01); }

	// --- Temples -----------------------------------------------------------------------------------------------------

	/** A temple whose people changed their faith flies its colors. */
	private void fly(StoryLevel.PlacedSite place) {
		int creed = creeds.faiths().known(place.site().id()).temple();
		Creed now = creeds.faiths().creeds().get(creed);
		for (BlockPos altar : Temples.altarsOf(living.story(), place)) {
			Flag flag = flags.get(altar);
			boolean wanted = now != null && !now.isOld() && Temples.hasChanged(living.story(), place.site().id()) && level.isPositionEntityTicking(altar);
			if (flag != null && (!wanted || flag.creed != creed || flag.banner.isRemoved())) {
				discard(flag.banner);
				flags.remove(altar);
				flag = null;
			}
			if (wanted && flag == null) {
				Entity banner = banner(now, free(altar.west(), altar.east(), altar.above()), 0);
				if (banner != null) flags.put(altar, new Flag(creed, banner));
			}
		}
	}

	private BlockPos free(BlockPos... spots) {
		for (BlockPos spot : spots) if (level.getBlockState(spot).getCollisionShape(level, spot).isEmpty() && level.getBlockState(spot.above()).isAir()) return spot;
		return spots[spots.length - 1];
	}

	// --- Cults -------------------------------------------------------------------------------------------------------

	private boolean isNight(int site) { return hour() >= DARK && hour() < DAWN || isCalled(calledRites, site); }

	/** Radians at which a cult looks for a place first. It stays the same for some nights. */
	private double angle(int site) { return new Random((site * 7_919L + night() / PLACES) * 0x9E3779B97F4A7C15L).nextDouble() * 2 * Math.PI; }

	/** Where they went lately, such as "north-east". Empty for a place that is not on the map. */
	Optional<String> direction(int site) {
		return living.story().place(site).map(place -> {
			Rite rite = rites.get(site);
			if (rite != null) return Compass.toward(rite.fire.getX() - place.centerX(), rite.fire.getZ() - place.centerZ());
			return Compass.toward((int) (Math.cos(angle(site)) * 100), (int) (Math.sin(angle(site)) * 100));
		});
	}

	/** Somewhere dry and open outside the town, where nobody lives. Null if there is no such place. */
	private BlockPos spot(StoryLevel.PlacedSite place) {
		double first = angle(place.site().id());
		for (int i = 0; i < 24; i++) {
			// First to one side, then to the other, ever further around the town.
			double angle = first + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 12;
			int away = place.plan().radius() + OUTSIDE + (i * 5) % FURTHER;
			int x = place.centerX() + (int) Math.round(Math.cos(angle) * away), z = place.centerZ() + (int) Math.round(Math.sin(angle) * away);
			if (!level.isPositionEntityTicking(new BlockPos(x, 0, z))) continue;
			BlockPos at = top(x, z);
			boolean flat = Direction.Plane.HORIZONTAL.stream().allMatch(side -> {
				BlockPos next = top(x + side.getStepX() * 3, z + side.getStepZ() * 3);
				return Math.abs(next.getY() - at.getY()) <= 2 && level.getFluidState(next.below()).isEmpty();
			});
			if (flat && level.getFluidState(at.below()).isEmpty() && living.story().places().stream().noneMatch(p -> p.contains(x, z) && p.distance(x, z) <= p.plan().radius())
				&& !Landscape.isSettled(level, at, 6)) return at;
		}
		return null;
	}

	private BlockPos top(int x, int z) { return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)); }

	private boolean isSeen(Vec3 at) {
		return level.players().stream().anyMatch(p -> !p.isSpectator() && p.position().distanceTo(at) < 48 && p.level().clip(new ClipContext(p.getEyePosition(), at.add(0, 1.2, 0),
			ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS);
	}

	/** They slip out of town while nobody looks. */
	private void gather(StoryLevel.PlacedSite place, Faiths.Cult cult) {
		BlockPos fire = spot(place);
		if (fire == null || isSeen(Vec3.atBottomCenterOf(fire))) return;
		int reach = place.plan().radius() + 16;
		List<Villager> members = level.getEntitiesOfClass(Villager.class, new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach), v -> {
			HistoricalFigure figure = living.story().world().figure(Inhabitants.figureId(v));
			return v.isAlive() && !v.isBaby() && figure != null && creeds.isMember(figure, cult) && !Companions.isTravelling(v) && !Listening.isListening(v) && !Listening.isInDanger(v)
				&& !v.entityTags().contains(Routines.BUSY_TAG) && !v.entityTags().contains(Routines.MOOD_TAG) && !isSeen(v.position());
		}).stream().sorted(Comparator.comparing((Villager v) -> Inhabitants.figureId(v) != cult.leader()).thenComparingInt(Inhabitants::figureId)).limit(MEMBERS).toList();
		if (members.isEmpty()) return;
		Rite rite = new Rite(cult, fire);
		rites.put(cult.site(), rite);
		met.put(cult.site(), night());
		for (int i = 0; i < members.size(); i++) {
			Villager member = members.get(i);
			double angle = 2 * Math.PI * i / members.size();
			BlockPos at = top(fire.getX() + (int) Math.round(Math.cos(angle) * 2.6), fire.getZ() + (int) Math.round(Math.sin(angle) * 2.6));
			rite.members.put(member, member.position());
			if (member.isSleeping()) member.stopSleeping();
			member.getNavigation().stop();
			member.addTag(Routines.BUSY_TAG);
			member.addTag(RITE_TAG);
			member.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		}
		rite.flame = show("{id:\"minecraft:block_display\",block_state:{id:\"minecraft:soul_campfire\",properties:{lit:\"true\"}},brightness:{sky:15,block:15},view_range:2f}", Vec3.atLowerCornerOf(fire));
		if (rite.flame != null && level.getBlockState(fire).isAir()) level.setBlockAndUpdate(fire, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, GLOW));
	}

	/** Tells if it is over and everybody is home again. */
	private boolean goOn(Rite rite) {
		rite.members.keySet().removeIf(m -> {
			boolean gone = m.isRemoved() || !m.isAlive();
			if (gone) release(m);
			return gone;
		});
		if (!rite.over) {
			boolean stays = isNight(rite.cult.site()) && creeds.faiths().cultIn(rite.cult.site()).filter(c -> c.creed() == rite.cult.creed()).isPresent()
				&& !rite.members.isEmpty() && rite.members.keySet().stream().noneMatch(Listening::isInDanger) && level.isPositionEntityTicking(rite.fire);
			if (stays) {
				worship(rite);
				return false;
			}
			end(rite);
		}
		// They walk home, or are there as soon as nobody looks.
		rite.members.entrySet().removeIf(e -> {
			if (isSeen(e.getKey().position()) || isSeen(e.getValue())) return e.getKey().position().distanceTo(e.getValue()) < 12;
			e.getKey().teleportTo(e.getValue().x, e.getValue().y, e.getValue().z);
			return true;
		});
		return rite.members.isEmpty();
	}

	private void end(Rite rite) {
		rite.over = true;
		calledRites.remove(rite.cult.site());
		rite.members.keySet().forEach(this::release);
		putOut(rite.flame);
		particles(ParticleTypes.LARGE_SMOKE, Vec3.atBottomCenterOf(rite.fire).add(0, 0.5, 0), 20, 0.4);
	}

	private void worship(Rite rite) {
		Vec3 fire = Vec3.atBottomCenterOf(rite.fire);
		particles(ParticleTypes.SOUL_FIRE_FLAME, fire.add(0, 0.6, 0), 3, 0.25);
		if (level.getRandom().nextInt(6) == 0) particles(ParticleTypes.SOUL, fire.add(0, 1, 0), 1, 0.4);
		rite.members.keySet().forEach(m -> m.getLookControl().setLookAt(fire.x, fire.y + 0.5, fire.z, 30, 30));
		boolean calls = level.getGameTime() >= rite.next;
		if (calls) {
			rite.next = level.getGameTime() + CALLS;
			level.playSound(null, rite.fire, SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL, 2, 0.7F);
		}
		Villager speaker = rite.members.keySet().iterator().next();
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isSpectator() || player.position().distanceTo(fire) > SIGHT || !player.hasLineOfSight(speaker)) continue;
			boolean one = creeds.isOneOf(player, rite.cult.creed());
			creeds.witness(player, rite.cult, speaker, rite.members.size());
			if (calls && level.getGameRules().get(Routines.OVERHEAR) && !Listening.hasListener(player)) say(player, speaker, creeds.chant(rite.cult));
			if (player.position().distanceTo(fire) > CAUGHT) continue;
			if (one) {
				creeds.standWith(player, rite.cult);
			} else {
				say(player, speaker, "Someone is here! Go, go!");
				level.playSound(null, rite.fire, SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 1, 1);
				end(rite);
				return;
			}
		}
	}

	// --- Banners and fires -------------------------------------------------------------------------------------------

	private Entity banner(Creed creed, BlockPos at, float turn) {
		String item = BuiltInRegistries.ITEM.getKey(Blocks.BANNER.pick(Creeds.colorOf(creed)).asItem()).toString();
		return show("{id:\"minecraft:item_display\",item:{id:\"" + item + "\",count:1},item_display:\"none\",Rotation:[" + turn + "f,0f],transformation:{translation:[0f,0.5f,0f],"
			+ "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[1f,1f,1f]}}", Vec3.atBottomCenterOf(at));
	}

	/** Something to look at that nobody can touch. Null if it cannot be shown. */
	private Entity show(String data, Vec3 at) {
		try {
			CompoundTag tag = TagParser.parseCompoundFully(data);
			Entity entity = EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.EVENT, true), EntityProcessor.NOP);
			if (entity == null) return null;
			entity.snapTo(at.x, at.y, at.z, entity.getYRot(), 0);
			entity.addTag(SHOW_TAG);
			return level.addFreshEntity(entity) ? entity : null;
		} catch (CommandSyntaxException e) {
			DfWorldsMod.LOGGER.warn("Cannot show {}", data, e);
			return null;
		}
	}
}
