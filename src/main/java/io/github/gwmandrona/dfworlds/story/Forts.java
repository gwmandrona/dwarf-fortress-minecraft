package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Guards;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.fortress.Growth;
import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.Room;
import io.github.gwmandrona.dfworlds.fortress.RoomUse;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import io.github.gwmandrona.dfworlds.fortress.Work;
import io.github.gwmandrona.dfworlds.husbandry.Keepers;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Raid;
import io.github.gwmandrona.dfworlds.machine.Tinkers;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Mood;
import io.github.gwmandrona.dfworlds.society.Need;
import io.github.gwmandrona.dfworlds.society.Needs;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.FortressView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Runs the places that players founded or brought back: who comes, what they do, and what they eat. Time there passes only
 * while a player is near. Use it only from the server's own thread.
 */
final class Forts {
	private static final int SECOND = 20;
	private static final int SHIFT = 2400;
	static final int DAY = 24_000;
	/** Settlers work from sunrise until this time of day. */
	private static final int DUSK = 12_000;
	private static final int SURVEY = 30 * SECOND;
	/** A player this far outside still counts as being there. */
	private static final int NEAR = 48;
	/** Settlers who have not found the way in this time are simply there. */
	private static final int LONGEST_WALK = 60 * SECOND;
	/** The same for those who come back from digging or building. */
	private static final int LONGEST_WAY_BACK = 20 * SECOND;
	private static final double IN_SIGHT = 24;
	/** Orders that a fortress can have at once. */
	private static final int MOST_ORDERS = 12;
	/** Crops that a farmer brings in during one shift. */
	private static final int HARVEST = 6;
	/** Farmers throw away more seeds than this. */
	private static final int SEEDS = 64;
	private static final float SPEED = 0.6F;
	/** Shifts of practice that make someone one level better. */
	private static final int LESSONS = 5;
	private static final int THOUGHT_DAYS = 2;
	private static final int STANDING = 10;
	/** How far a guard hears an alarm. */
	private static final double ALARM = 56;

	private final LivingWorld living;
	private final ServerLevel level;
	private final FortData data;
	private final Map<Integer, Surveyor.Layout> layouts = new HashMap<>();
	private final Map<Integer, Long> surveyed = new HashMap<>();
	/** Settlers on their way in, by figure, and the game time by which they have to be there. */
	private final Map<Integer, Long> arriving = new HashMap<>();
	/** Who asked to found the place that history is just writing down. */
	private UUID founder;
	private final Labors labors;
	private final Bargains bargains;
	private final Court court;

	/** Something for everyone in a fortress to hear. */
	record News(String line, ChatFormatting color) {
	}

	Forts(LivingWorld living, ServerLevel level, FortData data) {
		this.living = living;
		this.level = level;
		this.data = data;
		labors = new Labors(level);
		bargains = new Bargains(living, level, data, (fort, news) -> tell(fort, news.line(), news.color()));
		court = new Court(living, level, data, (fort, news) -> tell(fort, news.line(), news.color()));
	}

	Optional<FortData.Fort> at(int site) { return data.at(site); }
	Bargains bargains() { return bargains; }
	Court court() { return court; }

	// --- Founding ----------------------------------------------------------------------------------------------------

	/** Call before history writes down that this player founds a place. */
	void expect(UUID founder) { this.founder = founder; }

	/** False if history does not know whose ruin this was, or stands still. Then nobody with a name can come. */
	static boolean canReclaim(LivingWorld living, StoryLevel.PlacedSite ruin) {
		return living.canGoOn() && living.story().history().entity(ruin.site().civId()).isPresent();
	}

	/** A ruin has its people back. From now on it is run like a place that a player founded. */
	void reclaimed(ServerPlayer player, int site, BlockPos bell, int settlers) {
		data.add(new FortData.Fort(site, player.getUUID(), bell));
		living.settle(site, settlers);
	}

	/** History has gone on without time passing. */
	void concluded(List<HistoricalEvent> events) {
		StoryLevel story = living.story();
		for (HistoricalEvent event : events) {
			if (!event.isType(Events.FOUNDED) || founder == null) continue;
			int site = History.id(event, History.SITE);
			BlockPos bell = new BlockPos(event.fields().getInt("x"), event.fields().getInt("y"), event.fields().getInt("z"));
			String player = History.text(event, Events.PLAYER);
			data.add(new FortData.Fort(site, founder, bell));
			Deed deed = new Deed(Deed.Kind.FOUNDED, site, site, story.year(), player);
			StoryData.of(level).add(deed);
			provide(bell, Goods.peopleOf(story.history(), story.world().site(site)));
			Reclaiming.announce(level, story, deed);
			if (level.getPlayerByUUID(founder) instanceof ServerPlayer someone) Standing.earn(someone, History.id(event, "civ_id"), STANDING);
			founder = null;
		}
		for (FortData.Fort fort : data.all()) {
			List<HistoricalFigure> newcomers = story.residents().of(fort.site).stream().filter(f -> !fort.settlers.containsKey(f.id())).toList();
			boolean settled = events.stream().anyMatch(e -> History.id(e, History.SITE) == fort.site && (e.isType(Events.FIGURE) || e.isType(Events.MOVED)));
			if (!settled || newcomers.isEmpty()) continue;
			if (fort.awaitsNoble) {
				court.concluded(fort, events);
				continue;
			}
			tell(fort, newcomers.size() == 1 ? Names.sentences(newcomers.getFirst().name()) + " is coming to live in " + title(fort) + "."
				: newcomers.size() + " settlers are on their way to " + title(fort) + ".", ChatFormatting.GOLD);
		}
	}

	/** What the first settlers bring: enough for a few days. */
	private void provide(BlockPos bell, String race) {
		for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(bell, 2, 1, 2)) {
			if (!level.getBlockState(pos).canBeReplaced() || !level.getFluidState(pos).isEmpty() || !level.getBlockState(pos.below()).isSolid()) continue;
			// Not in the way of whoever rings the bell.
			if (pos.getX() == bell.getX() && pos.getZ() == bell.getZ()) continue;
			level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
			Storeroom barrel = Storeroom.of(level, new Surveyor.Layout(List.of(), List.of(), 0), pos.immutable(), race);
			barrel.put("bread", 40);
			barrel.put("wheat_seeds", 24);
			barrel.put(Work.ALE, 16);
			return;
		}
	}

	/** Beds near a bell, wherever they stand. */
	static int beds(ServerLevel level, BlockPos bell, int reach) {
		return (int) level.getPoiManager().getInRange(type -> type.is(PoiTypes.HOME), bell, reach, PoiManager.Occupancy.ANY).count();
	}

	// --- Every second ------------------------------------------------------------------------------------------------

	/** Only while nothing else is being written into history. */
	void tick(int ticks) {
		adopt();
		StoryLevel story = living.story();
		for (FortData.Fort fort : List.copyOf(data.all())) {
			StoryLevel.PlacedSite place = story.place(fort.site).orElse(null);
			// Reclaimed only a moment ago, and history has yet to take note.
			if (place == null || place.plan().fate().kind() != SiteFate.Kind.STANDING || visitors(place).isEmpty() || !living.isIdle()) continue;
			run(fort, story, place, ticks);
		}
	}

	private void run(FortData.Fort fort, StoryLevel story, StoryLevel.PlacedSite place, int ticks) {
		long before = fort.clock;
		fort.clock += ticks;
		data.setDirty();
		Map<Integer, Villager> bodies = bodies(place);
		welcome(fort, story, place, bodies);
		sendAway(fort, story, place);
		court.check(fort);
		boolean raided = living.raids().isAttacked(fort.site);
		if (raided) {
			labors.stop(bodies);
			alarm(fort, bodies);
			return;
		}
		if (level.getGameTime() - surveyed.getOrDefault(fort.site, -(long) SURVEY) >= SURVEY) survey(fort, place);
		Surveyor.Layout layout = layouts.get(fort.site);
		if (layout == null) return;
		String race = Goods.peopleOf(story.history(), place.site());
		Storeroom stores = Storeroom.of(level, layout, fort.bell, race);
		bargains.tick(fort, stores);
		boolean light = Math.floorMod(level.getDefaultClockTime(), (long) DAY) < DUSK;
		labors.tick(fort, stores, bodies, light, ticks, id -> levelOf(story.world().figure(id), fort.settlers.get(id)), (plan, kept) -> tell(fort,
			"Done: " + plan.title() + "." + (kept == 0 ? "" : " " + (kept == 1 ? "1 block" : kept + " blocks") + " had to stay, because of what is built there, or water or lava beside it."), ChatFormatting.GOLD));
		List.copyOf(fort.settlers.entrySet()).forEach(entry -> {
			// Each has their own hours, so that not everything happens at once.
			int offset = Math.floorMod(entry.getKey() * 379, SHIFT);
			if (light && fort.clock >= entry.getValue().restsUntil && (before + offset) / SHIFT != (fort.clock + offset) / SHIFT) {
				shift(fort, story, layout, stores, bodies, entry.getKey(), entry.getValue());
			}
		});
		if (before / DAY != fort.clock / DAY) endDay(fort, story, place, layout, stores);
	}

	private void survey(FortData.Fort fort, StoryLevel.PlacedSite place) {
		surveyed.put(fort.site, level.getGameTime());
		Surveyor.survey(level, fort.bell, reach(place)).ifPresent(layout -> layouts.put(fort.site, layout));
	}

	private static int reach(StoryLevel.PlacedSite place) { return Math.clamp(place.plan().radius(), 32, 48); }

	/** Places reclaimed before settlers had names. */
	private void adopt() {
		for (Deed deed : StoryData.of(level).deeds()) {
			if (deed.kind() != Deed.Kind.RECLAIMED || data.at(deed.subjectId()).isPresent()) continue;
			ServerPlayer player = level.players().stream().filter(p -> Legends.nameOf(p).equals(deed.player())).findFirst().orElse(null);
			StoryLevel.PlacedSite place = living.story().place(deed.subjectId()).orElse(null);
			// The bell is only known once somebody is there.
			if (player == null || place == null || !canReclaim(living, place) || !place.contains(player.getBlockX(), player.getBlockZ())) continue;
			BlockPos middle = new BlockPos(place.centerX(), player.getBlockY(), place.centerZ());
			BlockPos bell = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), middle, 48, PoiManager.Occupancy.ANY).orElse(player.blockPosition());
			data.add(new FortData.Fort(deed.subjectId(), player.getUUID(), bell));
		}
	}

	private List<ServerPlayer> visitors(StoryLevel.PlacedSite place) {
		return level.players().stream().filter(p -> place.distance(p.getBlockX(), p.getBlockZ()) <= place.plan().radius() + NEAR).toList();
	}

	private Map<Integer, Villager> bodies(StoryLevel.PlacedSite place) {
		return level.getEntitiesOfClass(Villager.class, areaOf(place), v -> v.isAlive() && Inhabitants.homeId(v) == place.site().id())
			.stream().collect(Collectors.toMap(Inhabitants::figureId, v -> v, (a, b) -> a));
	}

	private AABB areaOf(StoryLevel.PlacedSite place) {
		int r = place.plan().radius() + NEAR;
		return new AABB(place.centerX() - r, level.getMinY(), place.centerZ() - r, place.centerX() + r, level.getMaxY(), place.centerZ() + r);
	}

	// --- Coming and going --------------------------------------------------------------------------------------------

	private void welcome(FortData.Fort fort, StoryLevel story, StoryLevel.PlacedSite place, Map<Integer, Villager> bodies) {
		StoryData told = StoryData.of(level);
		List<HistoricalFigure> residents = story.residents().of(fort.site).stream().filter(f -> !told.isGone(f.id())).toList();
		fort.settlers.keySet().retainAll(residents.stream().map(HistoricalFigure::id).collect(Collectors.toSet()));
		for (HistoricalFigure figure : residents) {
			fort.settlers.computeIfAbsent(figure.id(), id -> new FortData.Settler(firstJob(fort, figure)));
			if (living.embodiedAt(figure.id()) == fort.site || Companions.isCompanion(level, figure.id())) continue;
			BlockPos edge = Raids.edgeOf(level, place);
			BlockPos pos = edge == null ? besideBell(fort) : edge;
			Mob parent = Inhabitants.parentAmong(story, figure, bodies.values());
			if (parent != null) pos = parent.blockPosition();
			if (Inhabitants.embody(level, story, place, figure, pos) instanceof Villager settler) {
				bodies.put(figure.id(), settler);
				if (parent != null) {
					living.embodied(figure.id(), fort.site);
					continue;
				}
				settler.addTag(Routines.BUSY_TAG);
				arriving.put(figure.id(), level.getGameTime() + LONGEST_WALK);
			}
			living.embodied(figure.id(), fort.site);
		}
		bodies.forEach((id, body) -> {
			// Their job is up to whoever is in charge here, but children grow up everywhere.
			if (body.isBaby() && !Needs.isChild(story.world().figure(id), story.year())) body.setAge(0);
			FortData.Settler settler = fort.settlers.get(id);
			if (settler == null || Companions.isTravelling(body)) return;
			if (settler.job == Job.GUARD) Guards.enlist(body, story.world().figure(id));
			// Rest heals.
			if (body.getTarget() == null && level.getGameTime() % 200 == 0) body.heal(1);
			lead(fort, id, body);
		});
	}

	/** Shows a newcomer the way to the bell. */
	private void lead(FortData.Fort fort, int id, Villager body) {
		if (labors.isAtWork(id) || !arriving.containsKey(id) && !body.entityTags().contains(Routines.BUSY_TAG)) return;
		// Whoever has finished their work out there may need help to get back up.
		if (!arriving.containsKey(id)) arriving.put(id, level.getGameTime() + LONGEST_WAY_BACK);
		boolean there = body.blockPosition().closerThan(fort.bell, 6);
		if (!there && level.getGameTime() >= arriving.getOrDefault(id, 0L)) {
			Vec3 pos = Vec3.atBottomCenterOf(besideBell(fort));
			body.teleportTo(pos.x, pos.y, pos.z);
			there = true;
		}
		if (there) {
			arriving.remove(id);
			body.removeTag(Routines.BUSY_TAG);
			Labors.putAway(body);
		} else {
			body.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(fort.bell, SPEED, 3));
		}
	}

	private BlockPos besideBell(FortData.Fort fort) {
		for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(fort.bell, 3, 2, 3)) {
			if (pos.equals(fort.bell) || !level.getBlockState(pos.below()).isSolid()) continue;
			if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) return pos.immutable();
		}
		return fort.bell.above();
	}

	/** Those who live somewhere else now walk off, and are gone once nobody sees them. */
	private void sendAway(FortData.Fort fort, StoryLevel story, StoryLevel.PlacedSite place) {
		for (Mob mob : level.getEntitiesOfClass(Mob.class, areaOf(place), m -> m.isAlive() && Inhabitants.homeId(m) == fort.site)) {
			int figure = Inhabitants.figureId(mob);
			if (figure < 0 || fort.settlers.containsKey(figure) || Companions.isTravelling(mob) || living.raids().isFighting(mob)) continue;
			// Vampires and others who are here for a reason of their own.
			HistoricalFigure person = story.world().figure(figure);
			if (person != null && person.isAlive() && story.history().homeOf(person).filter(s -> s.id() == fort.site).isPresent()) continue;
			if (living.embodiedAt(figure) == fort.site) living.disembodied(figure);
			if (level.getNearestPlayer(mob, IN_SIGHT) == null) {
				mob.discard();
			} else if (mob instanceof Villager villager) {
				Guards.dismiss(villager).forEach(item -> villager.spawnAtLocation(level, item));
				BlockPos edge = Raids.edgeOf(level, place);
				if (edge != null && !villager.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
					villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(edge, SPEED, 2));
				}
			}
		}
	}

	private Job firstJob(FortData.Fort fort, HistoricalFigure figure) {
		if (Needs.isChild(figure, living.story().year()) || Court.isNoble(fort, figure.id())) return Job.NONE;
		Set<Job> taken = fort.settlers.values().stream().map(s -> s.job).collect(Collectors.toSet());
		// Food comes first, whatever they did before.
		for (Job vital : List.of(Job.FARMER, Job.COOK)) {
			if (!taken.contains(vital) && fort.settlers.size() >= 3) return vital;
		}
		Job before = Job.of(figure.associatedType());
		return before == Job.NONE ? Job.neededAmong(taken) : before;
	}

	// --- Work --------------------------------------------------------------------------------------------------------

	private void shift(FortData.Fort fort, StoryLevel story, Surveyor.Layout layout, Storeroom stores, Map<Integer, Villager> bodies, int id, FortData.Settler settler) {
		Villager body = bodies.get(id);
		HistoricalFigure figure = story.world().figure(id);
		if (settler.job == Job.NONE || figure == null) return;
		if (Needs.isChild(figure, story.year())) {
			settler.job = Job.NONE;
			return;
		}
		if (body == null || Companions.isTravelling(body)) {
			settler.fails(body == null ? "Not here" : "Travels with you");
			return;
		}
		if (settler.job == Job.GUARD) {
			Guards.equip(body, stores::takeBest);
			settler.did(Guards.lacks(body).isEmpty() ? "Well armed" : "On guard");
			return;
		}
		if (body.entityTags().contains(Routines.BUSY_TAG)) return;
		if (Society.moodOf(level, id).compareTo(Mood.UNHAPPY) <= 0 && level.getRandom().nextBoolean()) {
			settler.fails("Too unhappy to work");
			return;
		}
		if (stores.isEmpty()) {
			settler.fails("No storeroom");
			return;
		}
		if (settler.job == Job.FARMER) {
			harvest(layout, stores, id, settler);
			return;
		}
		if (settler.job == Job.TRAINER) {
			teach(fort, story, stores, figure, settler);
			return;
		}
		if (settler.job == Job.MECHANIC) {
			story.place(fort.site).ifPresent(place -> {
				Tinkers.Shift shift = Tinkers.work(level, areaOf(place), stores, stores::takeBest);
				report(settler, shift.done(), shift.words());
			});
			return;
		}
		if (placeOf(fort, layout, id, settler.job) == null && settler.job.room() != null) {
			boolean any = !layout.places(settler.job.room()).isEmpty();
			settler.fails(any ? "The workshop is taken" : "Needs " + settler.job.room().needs());
			return;
		}
		List<String> wanted = settler.job != Job.SMITH ? List.of() : fort.settlers.entrySet().stream().filter(e -> e.getValue().job == Job.GUARD && bodies.containsKey(e.getKey()))
			.flatMap(e -> Guards.lacks(bodies.get(e.getKey())).stream()).toList();
		Work.Result result = Work.shift(settler.job, stores, levelOf(figure, settler), woodAt(fort.bell), wanted, new Random(level.getRandom().nextLong()));
		if (result.made() == 0) {
			settler.fails(result.problem());
		} else {
			finished(settler, result.made(), result.item());
		}
	}

	private void teach(FortData.Fort fort, StoryLevel story, Storeroom stores, HistoricalFigure figure, FortData.Settler settler) {
		StoryLevel.PlacedSite place = story.place(fort.site).orElse(null);
		if (place == null || fort.overseer == null) return;
		Keepers.Shift shift = Keepers.work(level, areaOf(place), fort.overseer, Skill.ANIMAL_TRAINER.bonus(levelOf(figure, settler)), stores::takeBest);
		report(settler, shift.done(), shift.words());
	}

	private static void report(FortData.Settler settler, boolean done, String words) {
		if (done) {
			settler.practice.merge(settler.job, 1, Integer::sum);
			settler.did(words);
		} else {
			settler.fails(words);
		}
	}

	private static void finished(FortData.Settler settler, int count, String item) {
		settler.practice.merge(settler.job, 1, Integer::sum);
		settler.did(count + " " + item.substring(item.indexOf(':') + 1).replace('_', ' '));
	}

	/** Brings in what is ripe, and plants it again. */
	private void harvest(Surveyor.Layout layout, Storeroom stores, int id, FortData.Settler settler) {
		if (layout.crops().isEmpty()) {
			settler.fails("No fields");
			return;
		}
		int reaped = 0, kept = 0;
		for (BlockPos pos : layout.crops()) {
			BlockState state = level.getBlockState(pos);
			if (reaped == HARVEST || !(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) continue;
			List<ItemStack> drops = Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY);
			ItemStack seed = drops.stream().filter(s -> s.is(state.getBlock().asItem())).findFirst().orElse(ItemStack.EMPTY);
			// One goes back into the ground.
			seed.shrink(1);
			level.setBlockAndUpdate(pos, crop.getStateForAge(0));
			reaped++;
			for (ItemStack drop : drops) {
				String item = BuiltInRegistries.ITEM.getKey(drop.getItem()).getPath();
				if (drop.isEmpty() || drop.is(Items.POISONOUS_POTATO) || item.endsWith("_seeds") && stores.count(item) >= SEEDS) continue;
				kept += drop.getCount() - stores.put(drop).getCount();
			}
		}
		if (reaped == 0) {
			settler.did("Waits for the crops to grow");
		} else if (kept == 0) {
			settler.fails("The stores are full");
		} else {
			settler.practice.merge(settler.job, 1, Integer::sum);
			settler.did("Harvested " + reaped + (reaped == 1 ? " plant" : " plants"));
		}
	}

	private static int levelOf(HistoricalFigure figure, FortData.Settler settler) {
		int before = settler.job.skill() == null ? 0 : SkillSheet.of(figure).level(settler.job.skill());
		return Math.min(SkillLevels.LEGENDARY, before + settler.practice.getOrDefault(settler.job, 0) / LESSONS);
	}

	/** The piece of furniture this settler works at, or null. Whoever has done the job for longer comes first. */
	private static Room.Furnishing placeOf(FortData.Fort fort, Surveyor.Layout layout, int id, Job job) {
		RoomUse use = job == Job.GUARD ? RoomUse.BARRACKS : job.room();
		if (use == null) return null;
		int turn = fort.settlers.entrySet().stream().filter(e -> e.getValue().job == job).map(Map.Entry::getKey).toList().indexOf(id);
		List<Room.Furnishing> places = layout.places(use);
		return turn < 0 || turn >= places.size() ? null : places.get(turn);
	}

	private String woodAt(BlockPos pos) {
		String biome = level.getBiome(pos).unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		if (biome.contains("dark_forest")) return "dark_oak";
		if (biome.contains("birch")) return "birch";
		if (biome.contains("jungle")) return "jungle";
		if (biome.contains("savanna")) return "acacia";
		if (biome.contains("cherry")) return "cherry";
		if (biome.contains("mangrove")) return "mangrove";
		return biome.contains("taiga") || biome.contains("snowy") || biome.contains("grove") || biome.contains("peak") || biome.contains("slope")
			|| biome.contains("windswept") ? "spruce" : "oak";
	}

	/**
	 * Where a settler goes when they need this, and what they look at there. Empty if there is no such place.
	 *
	 * @param need null for their daily work, whether they miss it or not
	 */
	Optional<Vec3[]> spotFor(int site, int id, Need need) {
		FortData.Fort fort = data.at(site).orElse(null);
		Surveyor.Layout layout = layouts.get(site);
		FortData.Settler settler = fort == null ? null : fort.settlers.get(id);
		if (settler == null || layout == null) return Optional.empty();
		if (need == Need.DRINK) {
			List<Room.Furnishing> seats = layout.places(RoomUse.HALL);
			return seats.isEmpty() ? Optional.empty() : Optional.of(before(seats.get(level.getRandom().nextInt(seats.size()))));
		}
		if (need != null) return Optional.empty();
		if (settler.job == Job.FARMER && !layout.crops().isEmpty()) {
			Vec3 crop = Vec3.atBottomCenterOf(layout.crops().get(level.getRandom().nextInt(layout.crops().size())));
			return Optional.of(new Vec3[] {crop, crop.add(0.3, 0.9, 0)});
		}
		return Optional.ofNullable(placeOf(fort, layout, id, settler.job)).map(Forts::before);
	}

	private static Vec3[] before(Room.Furnishing place) {
		Spot at = place.at(), beside = place.beside();
		Vec3 spot = new Vec3(beside.x() + 0.5, beside.y(), beside.z() + 0.5);
		// Just in front of it, because it would be in its own way.
		return new Vec3[] {spot, spot.add((at.x() - beside.x()) * 0.45, 0.9, (at.z() - beside.z()) * 0.45)};
	}

	// --- The end of a day --------------------------------------------------------------------------------------------

	private void endDay(FortData.Fort fort, StoryLevel story, StoryLevel.PlacedSite place, Surveyor.Layout layout, Storeroom stores) {
		List<Integer> people = fort.settlers.keySet().stream().filter(id -> !Companions.isCompanion(level, id))
			// The best bed is for the noble.
			.sorted(Comparator.comparing((Integer id) -> !Court.isNoble(fort, id)).thenComparing(Comparator.naturalOrder())).toList();
		int bedrooms = layout.places(RoomUse.BEDROOM).size(), dormitories = layout.places(RoomUse.DORMITORY).size();
		boolean hall = !layout.all(RoomUse.HALL).isEmpty(), hungry = false;
		for (int i = 0; i < people.size(); i++) {
			int id = people.get(i);
			HistoricalFigure figure = story.world().figure(id);
			switch (Work.eat(stores)) {
				case FEAST -> feel(id, "food", "The food here is good.", 6);
				case FED -> feel(id, "food", "It was raw vegetables and berries again.", -3);
				case HUNGRY -> {
					hungry = true;
					feel(id, "food", "There is not enough to eat here.", -25);
				}
			}
			if (figure != null && Society.needsOf(level, id).contains(Need.DRINK)) {
				boolean drank = Work.drink(stores);
				if (drank) Society.satisfy(level, id, Need.DRINK);
				feel(id, "ale", drank ? "There is a drink for everyone at the end of the day." : "There is nothing to drink but water.", drank ? 5 : -7);
			}
			if (i < bedrooms) feel(id, "bed", "I have a room of my own.", 8);
			else if (Court.isNoble(fort, id)) feel(id, "bed", "They have no room for someone of my rank.", -20);
			else if (i < bedrooms + dormitories) feel(id, "bed", "I share a room with people who snore.", -2);
			else feel(id, "bed", "I have no bed under a roof.", -14);
			if (hall) feel(id, "hall", "We have a hall to be proud of.", 5);
		}
		fort.hungryDays = hungry ? fort.hungryDays + 1 : 0;
		if (hungry) tell(fort, "There is not enough to eat in " + title(fort) + ".", ChatFormatting.RED);
		if (fort.hungryDays >= Growth.HUNGER) {
			people.stream().max(Comparator.naturalOrder()).ifPresent(id -> {
				tell(fort, Names.sentences(story.history().figureName(id)) + " has had enough, and leaves " + title(fort) + ".", ChatFormatting.RED);
				living.leave(id);
			});
			return;
		}
		int beds = beds(level, fort.bell, reach(place));
		if (court.invite(fort, people.size(), beds, bedrooms)) beds--;
		else court.endDay(fort, people.size(), stores);
		int arrivals = Growth.arrivals(people.size(), beds, Work.food(stores), fort.hungryDays);
		// Nobody moves in while an army is on its way.
		if (arrivals > 0 && !living.raids().isUnderWay()) living.settle(fort.site, arrivals);
		Reclaiming.promote(level, story, fort.site, people.size() + arrivals);
	}

	private void feel(int id, String key, String words, int strength) {
		Society.feel(level, id, "fort." + key, words, strength, THOUGHT_DAYS);
	}

	// --- Sieges ------------------------------------------------------------------------------------------------------

	int guards(int site) {
		return data.at(site).map(fort -> (int) fort.settlers.values().stream().filter(s -> s.job == Job.GUARD).count()).orElse(0);
	}

	private void alarm(FortData.Fort fort, Map<Integer, Villager> bodies) {
		List<Mob> enemies = living.raids().raiders();
		bodies.forEach((id, body) -> {
			if (!Guards.isGuard(body)) return;
			enemies.stream().filter(e -> e.distanceTo(body) < ALARM).min(Comparator.comparingDouble(body::distanceToSqr)).ifPresent(e -> Guards.alarm(body, e));
		});
	}

	/** Where to stand to get at the nearest chest in a storeroom. */
	Optional<BlockPos> storeNear(FortData.Fort fort, BlockPos from) {
		Surveyor.Layout layout = layouts.get(fort.site);
		return layout == null ? Optional.empty() : layout.places(RoomUse.STORE).stream().map(c -> new BlockPos(c.beside().x(), c.beside().y(), c.beside().z()))
			.min(Comparator.comparingDouble(from::distSqr));
	}

	/** Raiders have won. They take what they can carry. */
	void plundered(Raid raid) {
		FortData.Fort fort = data.at(raid.siteId()).orElse(null);
		StoryLevel.PlacedSite place = living.story().place(raid.siteId()).orElse(null);
		if (fort == null || place == null) return;
		Surveyor.Layout layout = Optional.ofNullable(layouts.get(fort.site)).or(() -> Surveyor.survey(level, fort.bell, reach(place)))
			.orElse(new Surveyor.Layout(List.of(), List.of(), 0));
		int gone = Storeroom.of(level, layout, fort.bell, Goods.peopleOf(living.story().history(), place.site())).plunder();
		if (gone > 0) tell(fort, "The raiders carried off " + gone + " things from the stores of " + title(fort) + ".", ChatFormatting.RED);
	}

	// --- What the player sees and decides ----------------------------------------------------------------------------

	private boolean commands(ServerPlayer player, FortData.Fort fort) { return player.getUUID().equals(fort.overseer); }

	/** The places this player runs. */
	List<Integer> ownedBy(ServerPlayer player) { return data.all().stream().filter(f -> commands(player, f)).map(f -> f.site).toList(); }

	/** Everything there goes on as it was, but nobody gives orders until {@link #takeOver}. */
	void forget(ServerPlayer player) {
		data.all().stream().filter(f -> commands(player, f)).forEach(f -> f.overseer = null);
		data.setDirty();
	}

	/** Makes a player the overseer of a place that has none. False if there is no such place here. */
	boolean takeOver(ServerPlayer player, int site) {
		FortData.Fort fort = data.at(site).filter(f -> f.overseer == null).orElse(null);
		if (fort == null) return false;
		fort.overseer = player.getUUID();
		data.setDirty();
		tell(fort, title(fort) + " has a new overseer: " + Legends.nameOf(player) + ".", ChatFormatting.GOLD);
		return true;
	}

	/** Gives a settler another job. Only the overseer can, and only while they are there. */
	void assign(ServerPlayer player, int figure, Job job) {
		for (FortData.Fort fort : data.all()) {
			FortData.Settler settler = fort.settlers.get(figure);
			StoryLevel.PlacedSite place = living.story().place(fort.site).orElse(null);
			HistoricalFigure person = living.story().world().figure(figure);
			if (settler == null || place == null || person == null || settler.job == job || Court.isNoble(fort, figure) || !commands(player, fort) || !visitors(place).contains(player)
				|| Needs.isChild(person, living.story().year())) continue;
			settler.job = job;
			settler.did("");
			data.setDirty();
			Villager body = bodies(place).get(figure);
			if (body == null) continue;
			if (job == Job.GUARD) {
				Guards.enlist(body, person);
				continue;
			}
			Surveyor.Layout layout = layouts.getOrDefault(fort.site, new Surveyor.Layout(List.of(), List.of(), 0));
			Storeroom stores = Storeroom.of(level, layout, fort.bell, person.race());
			for (ItemStack lent : Guards.dismiss(body)) {
				ItemStack left = stores.put(lent);
				if (!left.isEmpty()) body.spawnAtLocation(level, left);
			}
		}
	}

	/** The fortress around this player, if it is theirs to run. */
	Optional<FortData.Fort> commandedAt(ServerPlayer player) {
		return living.story().placeAt(player.getBlockX(), player.getBlockZ()).flatMap(p -> data.at(p.site().id())).filter(f -> commands(player, f));
	}

	/** What the stores there have to build with, by item id without the namespace. */
	Map<String, Integer> materials(FortData.Fort fort) {
		Map<String, Integer> found = storesOf(fort).blocks();
		// What the masons and carpenters there would make.
		for (String usual : List.of("cobblestone", "stone_bricks", woodAt(fort.bell) + "_planks")) found.putIfAbsent(usual, 0);
		return found;
	}

	private Storeroom storesOf(FortData.Fort fort) {
		return Storeroom.of(level, layouts.getOrDefault(fort.site, new Surveyor.Layout(List.of(), List.of(), 0)), fort.bell,
			Goods.peopleOf(living.story().history(), living.story().world().site(fort.site)));
	}

	/** Has the settlers dig or build something. Gives what is wrong with it, or nothing if they will. */
	Optional<String> order(ServerPlayer player, Plan plan) {
		FortData.Fort fort = commandedAt(player).orElse(null);
		if (fort == null) return Optional.of("Only the overseer of a fortress can give orders, and only in it.");
		StoryLevel.PlacedSite place = living.story().place(fort.site).orElseThrow();
		int reach = reach(place);
		if (plan.low().x() < fort.bell.getX() - reach || plan.low().z() < fort.bell.getZ() - reach || plan.high().x() > fort.bell.getX() + reach || plan.high().z() > fort.bell.getZ() + reach) {
			return Optional.of("Settlers work only within " + reach + " blocks of the bell.");
		}
		if (plan.low().y() <= level.getMinY() || plan.high().y() >= level.getMaxY()) return Optional.of("Nobody can work there.");
		if (fort.orders.size() >= MOST_ORDERS) return Optional.of("Your settlers have " + MOST_ORDERS + " orders already. Let them finish some first.");
		if (plan.kind().isBuilt() && !materials(fort).containsKey(plan.material())) return Optional.of("There is nothing of that in the stores.");
		Optional<String> problem = plan.problem();
		if (problem.isPresent()) return problem;
		fort.orders.add(new FortData.Order(fort.orders.stream().mapToInt(FortData.Order::id).max().orElse(0) + 1, plan));
		data.setDirty();
		return Optional.empty();
	}

	/** Takes back an order, or moves it before all others. What is done stays. */
	void reorder(ServerPlayer player, int id, boolean cancel) {
		commandedAt(player).ifPresent(fort -> fort.orders.stream().filter(o -> o.id() == id).findFirst().ifPresent(order -> {
			fort.orders.remove(order);
			if (!cancel) fort.orders.addFirst(order);
			data.setDirty();
		}));
	}

	/** The fortress this player is in, or else the last one they founded. */
	FortressView view(ServerPlayer player) {
		StoryLevel story = living.story();
		FortData.Fort fort = story.placeAt(player.getBlockX(), player.getBlockZ()).flatMap(p -> data.at(p.site().id()))
			.or(() -> data.all().stream().filter(f -> commands(player, f)).reduce((a, b) -> b)).orElse(null);
		StoryLevel.PlacedSite place = fort == null ? null : story.place(fort.site).orElse(null);
		if (place == null) return FortressView.NONE;
		boolean near = visitors(place).contains(player);
		if (near) survey(fort, place);
		Surveyor.Layout layout = near ? layouts.get(fort.site) : null;
		List<FortressView.Settler> settlers = new ArrayList<>();
		fort.settlers.forEach((id, settler) -> {
			HistoricalFigure figure = story.world().figure(id);
			if (figure == null) return;
			boolean child = Needs.isChild(figure, story.year());
			if (Court.isNoble(fort, id)) {
				settlers.addFirst(new FortressView.Settler(id, Names.title(figure.name()), settler.job.ordinal(), Names.title(court.titleOf(fort)), "", Society.moodOf(level, id).title(), court.note(fort), court.open(fort) != null));
				return;
			}
			int skill = levelOf(figure, settler);
			settlers.add(new FortressView.Settler(id, Names.title(story.history().figureName(id)), child ? -1 : settler.job.ordinal(), "",
				child || settler.job == Job.NONE || settler.job == Job.GUARD || skill == 0 ? "" : SkillLevels.nameOf(skill),
				Society.moodOf(level, id).title(), settler.note, settler.stuck));
		});
		String standing = Discovery.standing(level, story, place);
		if (layout == null) {
			return new FortressView(title(fort), standing, false, false, settlers.size(), 0, guards(fort.site), 0, List.of(), List.of(), "", settlers, List.of(), List.of(), 0);
		}
		Storeroom stores = Storeroom.of(level, layout, fort.bell, Goods.peopleOf(story.history(), place.site()));
		int beds = beds(level, fort.bell, reach(place)), food = Work.food(stores);
		return new FortressView(title(fort), standing, true, commands(player, fort), settlers.size(), beds, guards(fort.site), Work.days(stores, settlers.size()),
			stores.describe(12), rooms(layout), advice(fort, layout, stores, settlers.size(), beds, food), settlers, fort.orders.stream().map(order -> {
				String problem = labors.problem(fort, order, stores);
				int left = labors.left(order);
				return new FortressView.Order(order.id(), order.plan().title(), problem.isEmpty() ? left + (left == 1 ? " block left" : " blocks left") : problem, !problem.isEmpty());
			}).toList(), fort.deals.stream().map(d -> new FortressView.Order(d.id(), Bargains.describe(d.deal()), bargains.note(d, stores), Bargains.isShort(d, stores))).toList(), Bargains.most(fort));
	}

	private static List<String> rooms(Surveyor.Layout layout) {
		Map<RoomUse, Integer> counts = new EnumMap<>(RoomUse.class);
		layout.rooms().forEach(room -> room.uses().forEach(use -> counts.merge(use, 1, Integer::sum)));
		return counts.entrySet().stream().map(e -> e.getValue() == 1 ? e.getKey().title() : e.getKey().title() + " x" + e.getValue()).toList();
	}

	/** The one thing that would help most now. */
	private String advice(FortData.Fort fort, Surveyor.Layout layout, Storeroom stores, int people, int beds, int food) {
		Set<Job> jobs = new HashSet<>();
		fort.settlers.values().forEach(s -> jobs.add(s.job));
		if (layout.all(RoomUse.STORE).isEmpty()) return "Build " + RoomUse.STORE.needs() + ". Everyone works from its stores.";
		if (layout.crops().isEmpty()) return "Plant wheat, carrots or potatoes, so that there is something to eat later.";
		if (!jobs.contains(Job.FARMER)) return "Nobody works in the fields. Make someone a farmer.";
		if (layout.all(RoomUse.KITCHEN).isEmpty()) return "Build a kitchen: " + RoomUse.KITCHEN.needs() + ". A cook makes more of the harvest.";
		int indoors = layout.places(RoomUse.BEDROOM).size() + layout.places(RoomUse.DORMITORY).size();
		if (fort.noble != null && layout.places(RoomUse.BEDROOM).isEmpty()) return "Your " + court.titleOf(fort) + " wants a bedroom of their own: " + RoomUse.BEDROOM.needs() + ".";
		if (indoors < people) return "Only " + indoors + " beds stand in closed rooms with walls, a roof and a door. Build more for " + people + " people.";
		if (jobs.contains(Job.GUARD) ? guards(fort.site) * 6 < people : Growth.danger(people) > 0) return "Make someone a guard. Enemies will come.";
		if (layout.all(RoomUse.BREWERY).isEmpty()) return "Build a brewery: " + RoomUse.BREWERY.needs() + ". People want ale.";
		if (food < people * 6) return "Food is short. More fields and a cook would help.";
		if (beds <= people && people < Growth.MOST_PEOPLE) return "Put up more beds. For each free one, someone new may come.";
		if (layout.all(RoomUse.HALL).isEmpty()) return "Build a great hall: " + RoomUse.HALL.needs() + ".";
		if (layout.all(RoomUse.SMITHY).isEmpty()) return "Build a smithy: " + RoomUse.SMITHY.needs() + ". A smith makes iron and arms the guards.";
		return people >= Growth.MOST_PEOPLE ? "Your people lack for nothing, and there is no room for more." : "All is well. New settlers come at the end of the day.";
	}

	private String title(FortData.Fort fort) { return Names.title(living.story().history().siteName(fort.site)); }

	private void tell(FortData.Fort fort, String line, ChatFormatting color) {
		Component news = Component.literal(line).withStyle(color);
		living.story().place(fort.site).ifPresent(place -> visitors(place).forEach(p -> p.sendSystemMessage(news)));
	}
}
