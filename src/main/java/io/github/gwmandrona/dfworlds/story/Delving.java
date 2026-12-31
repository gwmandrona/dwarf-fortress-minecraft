package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.alchemy.Samples;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.creature.Mummies;
import io.github.gwmandrona.dfworlds.creature.Warders;
import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Lore;
import io.github.gwmandrona.dfworlds.dungeon.Make;
import io.github.gwmandrona.dfworlds.dungeon.Riddle;
import io.github.gwmandrona.dfworlds.dungeon.Room;
import io.github.gwmandrona.dfworlds.dungeon.Spot;
import io.github.gwmandrona.dfworlds.fighting.ManualItem;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.hunt.HuntersPage;
import io.github.gwmandrona.dfworlds.kitchen.CooksPage;
import io.github.gwmandrona.dfworlds.kitchen.Larder;
import io.github.gwmandrona.dfworlds.loot.Finder;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.machine.MachineModule;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.rune.RubbingItem;
import io.github.gwmandrona.dfworlds.rune.Runebook;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.ui.HudWatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * What happens in dungeons: who keeps watch, what their traps and riddles do, and what becomes of the hoard. A place is
 * sealed as long as its master lives. After that nobody keeps watch, no trap goes off, and the hoard can be taken.
 */
public final class Delving {
	/** The game puts things in place when somebody comes this near. */
	private static final int NEAR = 56;
	/** Beyond this, those who were woken give up and go back. */
	private static final int LEFT = 64;
	private static final int STEP = 5, SLOW = 20;
	/** Those who sleep hear a footstep, a pick or a shout this far. */
	private static final double FOOTSTEP = 6, PICK = 14;
	/** How near one has to be for the walls to resist. */
	private static final double WALLS = 3;
	private static final double RESISTANCE = -0.75;
	private static final Identifier CUT_TO_LAST = Identifier.fromNamespaceAndPath("dfworlds", "cut_to_last");
	private static final int DART_REST = 50, DART_REACH = 6, FLOOR_BACK = 300;
	/** Silver in the hoard besides what its owner gathered, by danger. */
	private static final int[] SILVER = {0, 10, 20, 35, 55, 90};
	private static final Tier[][] FINDS = {{}, {Tier.FINE}, {Tier.FINE, Tier.FINE}, {Tier.RARE}, {Tier.RARE, Tier.FINE}, {Tier.STORIED, Tier.RARE}};
	private static final int EXPERIENCE = 60;

	/** What is not worth saving. */
	private static final class Passing {
		final Map<Integer, Integer> pulled = new HashMap<>();
		final Map<BlockPos, Long> resting = new HashMap<>();
		/** Floor that has given way, and when it is whole again. */
		final Map<BlockPos, Broken> broken = new HashMap<>();
		final Map<UUID, Integer> inside = new HashMap<>();
		final Set<UUID> warned = new HashSet<>();
	}

	private record Broken(BlockState state, long until) {}

	private static final Map<ServerLevel, Passing> PASSING = new WeakHashMap<>();

	private Delving() {}

	static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % STEP == 0) StoryModule.livingOf(level).ifPresent(living -> tick(level, living));
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer visitor) || hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
			return StoryModule.livingOf(visitor.level()).map(living -> use(visitor, living, hit.getBlockPos())).orElse(InteractionResult.PASS);
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !(player instanceof ServerPlayer digger)
			|| StoryModule.livingOf(digger.level()).filter(living -> !mayBreak(digger, living, pos)).isEmpty());
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (victim instanceof Mob mob && Warders.isAsleep(mob) && mob.level() instanceof ServerLevel level) rouse(level, mob, source.getEntity() instanceof LivingEntity by ? by : null);
		});
	}

	private static Passing passing(ServerLevel level) { return PASSING.computeIfAbsent(level, l -> new Passing()); }

	/** Forgets who is where, for tests. */
	static void reset(ServerLevel level) { PASSING.remove(level); }

	private static boolean isOn(ServerLevel level) { return level.getGameRules().get(WorldSettings.DUNGEONS) && level.getDifficulty() != Difficulty.PEACEFUL; }

	private static Strength strength(ServerLevel level) { return level.getGameRules().get(WorldSettings.DUNGEON_STRENGTH); }

	// --- Who keeps watch ----------------------------------------------------------------------------------------------

	/** The creature from history that this place belongs to right now, if it is one of those that do. */
	private static Optional<HistoricalFigure> occupant(ServerLevel level, StoryLevel story, Dungeon dungeon) {
		if (dungeon.make() == Make.TOMB || dungeon.make() == Make.VAULT || story.world().site(dungeon.site()) == null) return Optional.empty();
		StoryData told = StoryData.of(level);
		return Lore.occupant(story.history(), story.world().site(dungeon.site())).filter(f -> !told.isGone(f.id()));
	}

	/** True as long as its master lives, so that the hoard is locked. */
	public static boolean isSealed(ServerLevel level, StoryLevel story, PlacedDungeon placed) {
		Dungeon dungeon = placed.dungeon();
		return switch (dungeon.make()) {
			case TOMB, VAULT -> isOn(level) && !DelvingData.of(level).of(dungeon.site()).slain;
			default -> occupant(level, story, dungeon).isPresent();
		};
	}

	/** True where traps harm whoever walks into them. */
	public static boolean isTrapped(ServerLevel level, BlockPos pos, LivingEntity entity) {
		if (Warders.siteOf(entity) >= 0 || entity instanceof ServerPlayer player && (player.isCreative() || player.isSpectator()) || !isOn(level)) return false;
		return StoryModule.storyOf(level).filter(story -> story.dungeonAt(pos, 0).filter(d -> d.dungeon().make().isBuilt() && isSealed(level, story, d)).isPresent()).isPresent();
	}

	/** How much of its usual harm a trap in a dungeon does. */
	public static float harshness(ServerLevel level) {
		return switch (strength(level)) {
			case LOW -> 0.25F;
			case HIGH -> 0.75F;
			default -> 0.5F;
		};
	}

	/** Where the creatures of a place live that has something below it. */
	static Optional<BlockPos> home(StoryLevel story, int site, int next) {
		return story.dungeonOf(site).map(d -> {
			BlockPos spot = d.at(d.spots(Spot.Kind.MASTER).getFirst());
			return spot.offset(next % 3 == 0 ? 0 : next % 3 == 1 ? -3 : 3, 0, 0);
		});
	}

	/** Called for whatever history has living in such a place. */
	static void settle(StoryLevel story, Mob body, HistoricalFigure figure, int site) {
		if (story.dungeonOf(site).isPresent() && (Beasts.isBeast(figure) || Beasts.isGuardian(figure))) Warders.settle(body, site, true);
	}

	private static AABB around(PlacedDungeon placed) {
		BlockPos middle = placed.middle();
		int reach = placed.dungeon().reach() + 24;
		return new AABB(middle.getX() - reach, middle.getY() - 100, middle.getZ() - reach, middle.getX() + reach, middle.getY() + 40, middle.getZ() + reach);
	}

	private static boolean isIntruder(ServerPlayer player) { return player.isAlive() && !player.isCreative() && !player.isSpectator(); }

	private static int company(ServerLevel level, PlacedDungeon placed) {
		return (int) Math.max(1, level.players().stream().filter(p -> isIntruder(p) && placed.contains(p.blockPosition(), 8)).count());
	}

	/** Wakes one, and all who keep watch in the same room. */
	private static void rouse(ServerLevel level, Mob mob, LivingEntity because) {
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		PlacedDungeon placed = story == null ? null : story.dungeonOf(Warders.siteOf(mob)).orElse(null);
		if (placed == null) {
			Warders.wake(mob, because, 1);
			return;
		}
		int room = placed.roomAt(mob.getX(), mob.getY(), mob.getZ()), company = company(level, placed);
		for (Mob other : Warders.of(level, placed.site(), mob.getBoundingBox().inflate(32))) {
			if (other == mob || room >= 0 && placed.roomAt(other.getX(), other.getY(), other.getZ()) == room && !Mummies.isAsleep(other)) Warders.wake(other, because, company);
		}
	}

	/** Everyone who sleeps this near hears it. */
	private static void noise(ServerLevel level, PlacedDungeon placed, BlockPos pos, double reach, LivingEntity because) {
		for (Mob mob : Warders.of(level, placed.site(), new AABB(pos).inflate(reach))) if (Warders.isAsleep(mob) && mob.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < reach * reach) rouse(level, mob, because);
	}

	// --- As time goes by ----------------------------------------------------------------------------------------------

	private static void tick(ServerLevel level, LivingWorld living) {
		StoryLevel story = living.story();
		Passing passing = passing(level);
		mend(level, passing);
		Map<PlacedDungeon, List<ServerPlayer>> visitors = new HashMap<>();
		for (ServerPlayer player : level.players()) {
			PlacedDungeon within = null;
			for (PlacedDungeon placed : story.dungeonsIn(player.chunkPosition())) {
				if (Math.abs(player.getY() - placed.middle().getY()) > 100) continue;
				visitors.computeIfAbsent(placed, k -> new ArrayList<>()).add(player);
				if (placed.contains(player.blockPosition(), WALLS)) within = placed;
			}
			boolean sealed = within != null && isSealed(level, story, within);
			resist(player, sealed && within.dungeon().make().isBuilt() && isIntruder(player));
			if (within != null && sealed && !player.isSpectator()) visit(level, story, within, player, passing);
			else passing.inside.remove(player.getUUID());
		}
		visitors.forEach((placed, players) -> look(level, living, placed, players));
	}

	private static void look(ServerLevel level, LivingWorld living, PlacedDungeon placed, List<ServerPlayer> players) {
		StoryLevel story = living.story();
		DelvingData data = DelvingData.of(level);
		DelvingData.State state = data.of(placed.site());
		boolean slow = level.getGameTime() % SLOW == 0, sealed = isSealed(level, story, placed);
		if (slow) {
			for (ServerPlayer player : players) furnish(level, story, placed, state, player, sealed);
			int lord = occupant(level, story, placed.dungeon()).map(HistoricalFigure::id).orElse(-1);
			if (lord >= 0 && lord != state.lord) {
				// Somebody new has moved in, and brought something along.
				if (state.opened) state.again++;
				state.opened = false;
				state.lord = lord;
				data.setDirty();
			}
			if (!sealed && !state.opened) open(level, living, placed, state, players);
		}
		if (!sealed) return;
		if (placed.dungeon().make().isBuilt()) darts(level, placed, players);
		for (Mob mob : Warders.of(level, placed.site(), around(placed))) {
			if (Mummies.isAsleep(mob)) continue;
			if (Warders.isAsleep(mob)) {
				int room = placed.roomAt(mob.getX(), mob.getY(), mob.getZ());
				for (ServerPlayer player : players) {
					if (!isIntruder(player)) continue;
					double near = player.isShiftKeyDown() ? FOOTSTEP / 2 : FOOTSTEP;
					boolean same = room >= 0 && placed.roomAt(player.getX(), player.getY(), player.getZ()) == room && placed.dungeon().rooms().get(room).role() != Room.Role.LABYRINTH;
					if (same && !player.isShiftKeyDown() || player.distanceTo(mob) < near && mob.hasLineOfSight(player)) {
						rouse(level, mob, player);
						break;
					}
				}
			} else if (slow && players.stream().noneMatch(p -> isIntruder(p) && p.distanceTo(mob) < LEFT)) {
				goBack(level, placed, mob);
			} else if (Warders.calls(mob)) {
				Random random = new Random(level.getRandom().nextLong());
				for (int i = -1; i <= 1; i += 2) {
					BlockPos beside = mob.blockPosition().offset(2 * i, 0, 0);
					if (!level.getBlockState(beside).isAir()) beside = mob.blockPosition();
					Mob help = Warders.spawnGuard(level, beside, placed.site(), Make.TOMB, placed.dungeon().danger(), strength(level), null, random);
					if (help != null) Warders.wake(help, mob.getTarget(), 1);
				}
			}
		}
	}

	/** Back to where it kept watch, whole again. */
	private static void goBack(ServerLevel level, PlacedDungeon placed, Mob mob) {
		boolean master = Warders.isMaster(mob);
		placed.spots().stream().filter(s -> master ? s.kind() == Spot.Kind.MASTER : s.kind() == Spot.Kind.GUARD || s.kind() == Spot.Kind.SLEEPER).map(placed::at).filter(level::isLoaded)
			.filter(pos -> master || Warders.of(level, placed.site(), new AABB(pos)).isEmpty())
			.min(java.util.Comparator.comparingDouble(pos -> pos.distToCenterSqr(mob.position())))
			.ifPresent(pos -> {
				mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, mob.getYRot(), 0);
				Warders.sleep(mob);
			});
	}

	/** Stone that was cut to last gives way slowly, for as long as somebody keeps watch. */
	private static void resist(ServerPlayer player, boolean now) {
		AttributeInstance speed = player.getAttribute(Attributes.BLOCK_BREAK_SPEED);
		if (speed == null || speed.hasModifier(CUT_TO_LAST) == now) return;
		if (now) speed.addTransientModifier(new AttributeModifier(CUT_TO_LAST, RESISTANCE, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		else speed.removeModifier(CUT_TO_LAST);
	}

	private static void visit(ServerLevel level, StoryLevel story, PlacedDungeon placed, ServerPlayer player, Passing passing) {
		if (!placed.contains(player.blockPosition(), 0)) return;
		DelvingData data = DelvingData.of(level);
		if (isIntruder(player) && data.of(placed.site()).raiders.add(player.getUUID())) data.setDirty();
		int room = placed.roomAt(player.getX(), player.getY(), player.getZ());
		if (room == 0 && passing.inside.put(player.getUUID(), placed.site()) == null) {
			String below = "Below " + Names.within(story.history().siteName(placed.site()));
			HudWatch.announce(player, below, Dungeon.word(placed.dungeon().danger()) + ".");
		}
		if (isOn(level) && player.onGround() && isIntruder(player)) falter(level, placed, player, passing);
	}

	// --- Traps --------------------------------------------------------------------------------------------------------

	/** Stones without the masons' mark give way. */
	private static void falter(ServerLevel level, PlacedDungeon placed, ServerPlayer player, Passing passing) {
		if (placed.dungeon().find(Room.Role.STEPS) < 0) return;
		BlockPos under = player.getOnPos();
		Spot spot = placed.spotAt(under);
		if (spot == null || spot.kind() != Spot.Kind.FALSE_FLOOR || level.getBlockState(under).isAir()) return;
		for (Spot other : placed.spots(Spot.Kind.FALSE_FLOOR)) {
			BlockPos pos = placed.at(other);
			if (Math.abs(pos.getX() - under.getX()) + Math.abs(pos.getZ() - under.getZ()) > 1 || level.getBlockState(pos).isAir()) continue;
			passing.broken.put(pos, new Broken(level.getBlockState(pos), level.getGameTime() + FLOOR_BACK));
			level.destroyBlock(pos, false);
		}
		noise(level, placed, under, PICK, player);
	}

	private static void mend(ServerLevel level, Passing passing) {
		for (Iterator<Map.Entry<BlockPos, Broken>> all = passing.broken.entrySet().iterator(); all.hasNext(); ) {
			Map.Entry<BlockPos, Broken> one = all.next();
			BlockPos pos = one.getKey();
			if (level.getGameTime() < one.getValue().until || !level.isLoaded(pos)) continue;
			// Not while someone climbs out.
			if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(1, 6, 1)).isEmpty()) continue;
			if (level.getBlockState(pos).isAir()) level.setBlockAndUpdate(pos, one.getValue().state);
			all.remove();
		}
	}

	private static void darts(ServerLevel level, PlacedDungeon placed, List<ServerPlayer> players) {
		Passing passing = passing(level);
		for (Spot spot : placed.spots(Spot.Kind.DART)) {
			BlockPos pos = placed.at(spot);
			if (!level.isLoaded(pos) || level.getGameTime() < passing.resting.getOrDefault(pos, 0L) || !level.getBlockState(pos).is(Blocks.DISPENSER)) continue;
			AABB line = new AABB(pos.relative(direction(spot.side()))).expandTowards(spot.side().dx() * DART_REACH, 1, spot.side().dz() * DART_REACH);
			LivingEntity victim = level.getEntitiesOfClass(LivingEntity.class, line, e -> e.isAlive() && isTrapped(level, e.blockPosition(), e)).stream().findFirst().orElse(null);
			if (victim == null) continue;
			passing.resting.put(pos, level.getGameTime() + DART_REST);
			Arrow dart = new Arrow(level, pos.getX() + 0.5 + spot.side().dx() * 0.8, pos.getY() + 0.7, pos.getZ() + 0.5 + spot.side().dz() * 0.8, new ItemStack(Items.ARROW), null);
			dart.setBaseDamage(4 * harshness(level));
			dart.addEffect(new MobEffectInstance(MobEffects.POISON, 80));
			dart.pickup = Arrow.Pickup.DISALLOWED;
			dart.shoot(victim.getX() - dart.getX(), victim.getY(0.5) - dart.getY(), victim.getZ() - dart.getZ(), 1.5F, 1);
			level.addFreshEntity(dart);
			level.playSound(null, pos, SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1, 1.2F);
		}
	}

	// --- What the game puts there -------------------------------------------------------------------------------------

	private static Direction direction(Side side) {
		return switch (side) {
			case NORTH -> Direction.NORTH;
			case EAST -> Direction.EAST;
			case WEST -> Direction.WEST;
			case UP -> Direction.UP;
			case DOWN -> Direction.DOWN;
			default -> Direction.SOUTH;
		};
	}

	private static void furnish(ServerLevel level, StoryLevel story, PlacedDungeon placed, DelvingData.State state, ServerPlayer player, boolean sealed) {
		boolean watch = sealed && isOn(level) && !state.opened;
		for (Spot spot : placed.spots()) {
			switch (spot.kind()) {
				case TABLET, FALSE_FLOOR, RIDDLE_BAR, MASTER_BAR, CRACK -> { continue; }
				case GUARD, SLEEPER, MASTER, STONE_TRAP, WEAPON_TRAP, DART -> { if (!watch) continue; }
				default -> { }
			}
			BlockPos pos = placed.at(spot);
			if (state.done.contains(pos.asLong()) || pos.distToCenterSqr(player.position()) > NEAR * NEAR || !level.isLoaded(pos)) continue;
			state.done.add(pos.asLong());
			DelvingData.of(level).setDirty();
			put(level, story, placed, spot, pos);
		}
	}

	private static void put(ServerLevel level, StoryLevel story, PlacedDungeon placed, Spot spot, BlockPos pos) {
		Dungeon dungeon = placed.dungeon();
		Random random = new Random(pos.asLong() * 31 + dungeon.seed());
		HistoricalFigure lord = story.world().figure(dungeon.lord());
		switch (spot.kind()) {
			case WARNING -> {
				level.setBlockAndUpdate(pos, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
				BlockPos above = pos.above();
				level.setBlockAndUpdate(above, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, 0));
				write(level, above, "Below here", Dungeon.word(dungeon.danger()));
			}
			case LEVER -> {
				level.setBlockAndUpdate(pos, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL).setValue(BlockStateProperties.HORIZONTAL_FACING, direction(spot.side())));
				level.setBlockAndUpdate(pos.above(), Blocks.PALE_OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction(spot.side())));
				write(level, pos.above(), "", spot.text());
			}
			case GIFTS -> {
				HistoricalFigure dead = story.world().figure(dungeon.rooms().get(spot.number()).figure());
				Container chest = chest(level, pos, spot.side());
				if (dead != null) Goods.gifts(dead, random).forEach(s -> Stores.put(chest, Stores.item(s)));
				if (random.nextInt(3) == 0) Stores.put(chest, Loot.stack(level, pos, Finder.of(Tier.FINE, random), random));
			}
			case CACHE -> {
				Container chest = chest(level, pos, spot.side());
				Goods.cache(random).forEach(s -> Stores.put(chest, Stores.item(s)));
				if (random.nextInt(3) == 0) Stores.put(chest, Samples.any(level, random));
				if (random.nextInt(4) == 0) Stores.put(chest, Larder.forgotten(random));
			}
			case SECRET_CACHE -> {
				Container chest = chest(level, pos, spot.side());
				Stores.put(chest, item("dfworlds:silver_coin", 8 + 3 * dungeon.danger()));
				Stores.put(chest, random.nextInt(3) == 0 ? HuntersPage.create(level, random) : Samples.of(level, Samples.PAGE, random));
				ManualItem.perhaps(level, random, 3).forEach(manual -> Stores.put(chest, manual));
				Stores.put(chest, Loot.stack(level, pos, Finder.of(dungeon.danger() >= 4 ? Tier.RARE : Tier.FINE, random), random));
				if (random.nextBoolean()) Stores.put(chest, RubbingItem.create(level, random));
				if (random.nextInt(3) == 0) Stores.put(chest, CooksPage.create(level, random));
			}
			case HOARD -> chest(level, pos, spot.side());
			case SLEEPER -> {
				Mob mummy = Mummies.spawn(level, pos);
				if (mummy == null) return;
				Warders.settle(mummy, dungeon.site(), false);
				HistoricalFigure dead = story.world().figure(dungeon.rooms().get(spot.number()).figure());
				if (dead != null) mummy.setCustomName(Component.literal(Names.title(dead.name())));
				mummy.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, direction(spot.side()).toYRot(), 0);
			}
			case GUARD -> {
				// The minotaur has no friends.
				if (dungeon.make() == Make.MAZE && dungeon.rooms().get(spot.number()).role() == Room.Role.MASTER) return;
				Mob guard = Warders.spawnGuard(level, pos, dungeon.site(), dungeon.make(), dungeon.danger(), strength(level), lord, random);
				if (guard != null) guard.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, direction(spot.side()).toYRot(), 0);
			}
			case MASTER -> {
				if (dungeon.make() == Make.TOMB) Warders.spawnLord(level, pos, dungeon.site(), lord == null ? "The Nameless Lord" : Names.title(lord.name()), dungeon.danger(), strength(level));
				if (dungeon.make() == Make.VAULT) Warders.spawnServant(level, pos, dungeon.site(), story.world(), lord, lord == null ? "What Was Sealed" : "Shadow of " + Names.title(lord.name()), strength(level));
			}
			case STONE_TRAP, WEAPON_TRAP -> MachineModule.setTrap(level, pos.above(), spot.kind() == Spot.Kind.WEAPON_TRAP);
			case DART -> level.setBlockAndUpdate(pos, Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, direction(spot.side())));
			default -> { }
		}
	}

	private static ItemStack item(String id, int count) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), count); }

	private static Container chest(ServerLevel level, BlockPos pos, Side front) {
		Container chest = Stores.chest(level, pos);
		if (level.getBlockState(pos).is(Blocks.CHEST) && front.dy() == 0) level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(BlockStateProperties.HORIZONTAL_FACING, direction(front)));
		return level.getBlockEntity(pos) instanceof Container same ? same : chest;
	}

	/** Four lines of up to fifteen letters. */
	private static void write(ServerLevel level, BlockPos pos, String first, String words) {
		if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return;
		List<String> lines = new ArrayList<>();
		if (!first.isEmpty()) lines.add(first);
		StringBuilder line = new StringBuilder();
		for (String word : words.split(" ")) {
			if (!line.isEmpty() && line.length() + 1 + word.length() > 15) {
				lines.add(line.toString());
				line.setLength(0);
			}
			line.append(line.isEmpty() ? "" : " ").append(word);
		}
		lines.add(line.toString());
		if (lines.size() < 3) lines.addFirst("");
		while (lines.size() < 4) lines.add("");
		List<Component> text = lines.subList(0, 4).stream().<Component>map(Component::literal).toList();
		sign.setText(new SignText(text, text, DyeColor.BLACK, false), SignTextSlot.FRONT);
		sign.setWaxed(true);
	}

	// --- What players do ----------------------------------------------------------------------------------------------

	private static InteractionResult use(ServerPlayer player, LivingWorld living, BlockPos pos) {
		ServerLevel level = player.level();
		StoryLevel story = living.story();
		// The warning stands above ground.
		PlacedDungeon placed = story.dungeonsIn(net.minecraft.world.level.ChunkPos.containing(pos)).stream().filter(d -> d.contains(pos, 1) || pos.distManhattan(d.middle()) <= 6).findFirst().orElse(null);
		if (placed == null) return InteractionResult.PASS;
		Spot spot = placed.spotAt(pos);
		if (spot == null) {
			Spot below = placed.spotAt(pos.below());
			if (below == null || below.kind() != Spot.Kind.WARNING && below.kind() != Spot.Kind.LEVER) return InteractionResult.PASS;
			spot = below;
		}
		boolean sealed = isSealed(level, story, placed);
		switch (spot.kind()) {
			case TABLET -> {
				if (spot.text().isEmpty() || level.getBlockState(pos).isAir()) return InteractionResult.PASS;
				say(player, spot.text(), ChatFormatting.ITALIC);
			}
			case WARNING -> say(player, sealed ? spot.text() : describe(level, story, placed).orElse(spot.text()), ChatFormatting.ITALIC);
			case CRACK -> {
				if (level.getBlockState(pos).isAir()) return InteractionResult.PASS;
				collapse(level, placed, spot.number());
			}
			case HOARD -> {
				if (!sealed) return InteractionResult.PASS;
				player.sendOverlayMessage(Component.literal("It does not open while " + keeper(level, story, placed) + " keeps watch."));
				level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1, 1);
			}
			case LEVER -> {
				if (!level.getBlockState(placed.at(spot)).is(Blocks.LEVER)) return InteractionResult.PASS;
				pull(player, level, placed, spot);
			}
			case RIDDLE_BAR -> {
				if (level.getBlockState(pos).isAir()) return InteractionResult.PASS;
				readGate(player, level, placed, pos);
			}
			default -> { return InteractionResult.PASS; }
		}
		return InteractionResult.SUCCESS;
	}

	private static void say(ServerPlayer player, String words, ChatFormatting how) { player.sendSystemMessage(Component.literal(words).withStyle(how)); }

	private static String keeper(ServerLevel level, StoryLevel story, PlacedDungeon placed) {
		int lord = occupant(level, story, placed.dungeon()).map(HistoricalFigure::id).orElse(placed.dungeon().lord());
		return placed.dungeon().make() == Make.VAULT || lord < 0 ? "its master" : Names.within(story.history().figureName(lord));
	}

	/** Runes run along the bars of the gate. Whoever reads them aloud needs no lever, but a wrong word is heard. */
	private static void readGate(ServerPlayer player, ServerLevel level, PlacedDungeon placed, BlockPos pos) {
		switch (Runebook.gate(player, StoryModule.storyOf(level).orElseThrow().history().siteName(placed.site()), placed.site())) {
			case RIGHT -> open(player, level, placed);
			case WRONG -> { if (isSealed(level, StoryModule.storyOf(level).orElseThrow(), placed)) noise(level, placed, pos, PICK, player); }
			default -> { }
		}
	}

	private static void open(ServerPlayer player, ServerLevel level, PlacedDungeon placed) {
		DelvingData data = DelvingData.of(level);
		passing(level).pulled.remove(placed.site());
		data.of(placed.site()).solved = true;
		data.setDirty();
		raise(level, placed, Spot.Kind.RIDDLE_BAR);
		player.sendOverlayMessage(Component.literal("The gate rises."));
		player.giveExperiencePoints(15);
	}

	private static void pull(ServerPlayer player, ServerLevel level, PlacedDungeon placed, Spot lever) {
		DelvingData data = DelvingData.of(level);
		DelvingData.State state = data.of(placed.site());
		Riddle riddle = placed.dungeon().riddle();
		BlockPos pos = placed.at(lever);
		if (state.solved || riddle == null) {
			player.sendOverlayMessage(Component.literal("The gate is open already."));
			return;
		}
		Map<Integer, Integer> pulled = passing(level).pulled;
		int before = pulled.getOrDefault(placed.site(), 0);
		if (riddle.isRight(before, lever.number())) {
			level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, 0.8F + 0.15F * before);
			if (before + 1 < riddle.right().size()) {
				pulled.put(placed.site(), before + 1);
				player.sendOverlayMessage(Component.literal("Something in the wall moves."));
				return;
			}
			open(player, level, placed);
			return;
		}
		pulled.remove(placed.site());
		level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5F, 0.5F);
		say(player, "The lever falls back, and the walls ring with it. " + riddle.clue(), ChatFormatting.GRAY);
		if (isSealed(level, StoryModule.storyOf(level).orElseThrow(), placed)) noise(level, placed, pos, PICK, player);
	}

	/** Takes away the bars of a gate. */
	private static void raise(ServerLevel level, PlacedDungeon placed, Spot.Kind bars) {
		for (Spot bar : placed.spots(bars)) {
			BlockPos pos = placed.at(bar);
			if (level.getBlockState(pos).is(Blocks.IRON_BARS)) level.removeBlock(pos, false);
		}
		placed.spots(bars).stream().findFirst().map(placed::at).ifPresent(pos -> level.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.5F, 0.6F));
	}

	private static void collapse(ServerLevel level, PlacedDungeon placed, int room) {
		for (Spot stone : placed.spots(Spot.Kind.CRACK)) if (stone.number() == room) level.destroyBlock(placed.at(stone), false);
	}

	private static boolean mayBreak(ServerPlayer player, LivingWorld living, BlockPos pos) {
		ServerLevel level = player.level();
		StoryLevel story = living.story();
		PlacedDungeon placed = story.dungeonAt(pos, WALLS).orElse(null);
		if (placed == null) return true;
		Spot spot = placed.spotAt(pos);
		if (spot != null && spot.kind() == Spot.Kind.CRACK) {
			collapse(level, placed, spot.number());
			return false;
		}
		if (!isSealed(level, story, placed) || !isIntruder(player)) return true;
		if (spot != null && spot.kind() == Spot.Kind.HOARD) {
			player.sendOverlayMessage(Component.literal("Not while " + keeper(level, story, placed) + " keeps watch."));
			return false;
		}
		noise(level, placed, pos, PICK, player);
		if (placed.dungeon().make().isBuilt() && passing(level).warned.add(player.getUUID())) say(player, "This stone was cut to last. Digging here is slow, and loud.", ChatFormatting.GRAY);
		return true;
	}

	// --- The end of it ------------------------------------------------------------------------------------------------

	/** Call it after history knows of the death. */
	static void died(LivingEntity entity, LivingWorld living, ServerLevel level, ServerPlayer slayer) {
		int site = Warders.siteOf(entity);
		if (site < 0 || !Warders.isMaster(entity)) return;
		StoryLevel story = living.story();
		PlacedDungeon placed = story.dungeonOf(site).orElse(null);
		if (placed == null) return;
		DelvingData data = DelvingData.of(level);
		DelvingData.State state = data.of(site);
		state.slain = true;
		data.setDirty();
		if (isSealed(level, story, placed)) return;
		ServerPlayer winner = slayer != null ? slayer : entity.getKillCredit() instanceof ServerPlayer p ? p : null;
		if (winner == null) return;
		state.by = Legends.nameOf(winner);
		state.year = story.year();
		// The death of a beast is a deed of its own.
		if (placed.dungeon().make().isBuilt()) StoryData.of(level).add(new Deed(Deed.Kind.CLEARED, site, site, story.year(), state.by));
		String name = Names.within(story.history().siteName(site));
		for (ServerPlayer player : raiders(level, placed, state)) {
			player.giveExperiencePoints(EXPERIENCE * placed.dungeon().danger());
			Progress.did(player, Milestone.CLEARED_DUNGEON);
			if (!HudWatch.announce(player, Names.sentences(name + " is silent"), "Nobody keeps watch over the hoard any more.")) say(player, Names.sentences(name + " is silent. Nobody keeps watch over the hoard any more."), ChatFormatting.GOLD);
		}
	}

	private static List<ServerPlayer> raiders(ServerLevel level, PlacedDungeon placed, DelvingData.State state) {
		return level.players().stream().filter(p -> state.raiders.contains(p.getUUID()) && placed.contains(p.blockPosition(), 16)).toList();
	}

	/** Fills the hoard once its chest is there, and ends whatever else still keeps watch. */
	private static void open(ServerLevel level, LivingWorld living, PlacedDungeon placed, DelvingData.State state, List<ServerPlayer> players) {
		BlockPos hoard = placed.at(placed.spots(Spot.Kind.HOARD).getFirst());
		if (!state.done.contains(hoard.asLong()) || !level.isLoaded(hoard)) return;
		StoryLevel story = living.story();
		StoryLevel.PlacedSite place = story.place(placed.site()).orElse(null);
		if (place == null) return;
		state.opened = true;
		DelvingData.of(level).setDirty();
		int danger = placed.dungeon().danger();
		Random random = new Random(placed.dungeon().seed() * 7_919L + state.again);
		if (state.again == 0) Stores.fill(level, story, place);
		Container chest = Stores.chest(level, hoard);
		for (Artifact artifact : Inhabitants.treasuresOf(story, place)) {
			if (state.again > 0 && LivingData.of(level).treasures().contains(artifact.id())) continue;
			Inhabitants.hide(level, hoard, artifact, story.history());
			living.upkeep().placed(artifact.id());
		}
		Stores.put(chest, item("dfworlds:silver_coin", Math.max(5, SILVER[danger] / (1 + state.again))));
		List<Tier> finds = new ArrayList<>(List.of(state.again > 0 ? FINDS[1] : FINDS[danger]));
		// Nobody has to share the best piece with everyone.
		for (int i = 1; i < raiders(level, placed, state).size(); i++) finds.add(danger >= 3 ? Tier.RARE : Tier.FINE);
		for (Tier tier : finds) Stores.put(chest, Loot.stack(level, hoard, Finder.of(tier, random), random));
		raise(level, placed, Spot.Kind.MASTER_BAR);
		for (Mob mob : Warders.of(level, placed.site(), around(placed))) if (!Warders.isMaster(mob)) Warders.crumble(mob);
		state.raiders.clear();
	}

	/** Something that history brought to such a place later. */
	static void keep(ServerLevel level, StoryLevel story, PlacedDungeon placed, Artifact artifact) {
		if (DelvingData.of(level).of(placed.site()).opened) Inhabitants.hide(level, placed.at(placed.spots(Spot.Kind.HOARD).getFirst()), artifact, story.history());
	}

	/** One line for whoever arrives, and for the journal. Empty if there is nothing below. */
	static Optional<String> describe(ServerLevel level, StoryLevel story, int site) { return story.dungeonOf(site).flatMap(d -> describe(level, story, d)); }

	private static Optional<String> describe(ServerLevel level, StoryLevel story, PlacedDungeon placed) {
		DelvingData.State state = DelvingData.of(level).of(placed.site());
		if (isSealed(level, story, placed)) return Optional.of(placed.dungeon().warning());
		if (!state.by.isEmpty()) return Optional.of(state.by + " put an end to what kept watch here in the year " + state.year + ".");
		return Optional.of("Nobody keeps watch here any more.");
	}
}
