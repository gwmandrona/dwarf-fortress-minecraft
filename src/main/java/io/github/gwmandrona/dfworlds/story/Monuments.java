package io.github.gwmandrona.dfworlds.story;

import com.mojang.logging.LogUtils;
import io.github.gwmandrona.dfworlds.legend.Feat;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import org.slf4j.Logger;

/** Puts up the statues that history speaks of, digs the graves of adventurers, and tells whoever looks at one what it is for. */
final class Monuments {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** From the middle of the square to the middle of each corner, which nothing else stands in. */
	private static final int CORNER = 5;
	/** Beside the gate of a town inside a mountain. */
	private static final int GATE_X = 9, GATE_Z = 7;
	/** The corners of a square can be a little higher or lower than its middle. */
	private static final int DEEPEST = 4;
	private static final int STATUE_HEIGHT = 5;
	/** From the last house to the graves, and from one grave to the next. */
	private static final int OUTSIDE = 5, ROW = 4;
	private static final int GRAVES_IN_ROW = 8;
	private static final int REACH = 10;
	/** How many a grave can hold: two barrels. */
	private static final int GRAVE_GOODS = 54;
	private static final int DEEDS_READ = 3;
	private static final int STONE_GRAY = 0x8C8C88;
	/** Nobody can take anything from it, or put anything on it. */
	private static final int LOCKED = 0x3F3F3F;

	private final LivingWorld living;
	private final ServerLevel level;

	Monuments(LivingWorld living, ServerLevel level) {
		this.living = living;
		this.level = level;
	}

	// --- Statues -----------------------------------------------------------------------------------------------------

	/** Builds what the people here have decided on since somebody last came by. Everything here has to be loaded. */
	void raise(StoryLevel.PlacedSite place) {
		LegendData data = LegendData.of(level);
		int site = place.site().id();
		for (HistoricalEvent event : living.since()) {
			if (!event.isType(Events.STATUE) || History.id(event, History.SITE) != site) continue;
			String hero = event.fields().get(Legend.HERO);
			List<LegendData.Monument> here = data.monuments().stream().filter(m -> m.kind() == LegendData.Kind.STATUE && m.site() == site).toList();
			if (here.size() >= Chronicler.MOST_STATUES || here.stream().anyMatch(m -> m.hero().equals(hero))) continue;
			// If something is in the way, they wait until it is gone.
			spots(place).stream().filter(spot -> here.stream().noneMatch(m -> m.pos().getX() == spot.getX() && Math.abs(m.pos().getZ() - spot.getZ()) <= 1))
				.map(this::footing).flatMap(Optional::stream).findFirst()
				.ifPresent(foot -> data.add(new LegendData.Monument(LegendData.Kind.STATUE, hero, site, build(place, foot, hero, event))));
		}
	}

	private List<BlockPos> spots(StoryLevel.PlacedSite place) {
		int x = place.centerX(), y = place.gateY(), z = place.centerZ();
		// The houses of a village stand closer together on the northern side.
		if (living.story().isVillage(place.site())) return List.of(new BlockPos(x + CORNER, y, z + CORNER), new BlockPos(x - CORNER, y, z + CORNER));
		return place.plan().underground() ? List.of(new BlockPos(x - GATE_X, y, z + GATE_Z), new BlockPos(x + GATE_X, y, z + GATE_Z))
			: List.of(new BlockPos(x + CORNER, y, z + CORNER), new BlockPos(x - CORNER, y, z + CORNER), new BlockPos(x + CORNER, y, z - CORNER), new BlockPos(x - CORNER, y, z - CORNER));
	}

	/** Where the lowest layer goes, or empty if there is no room for a statue. */
	private Optional<BlockPos> footing(BlockPos spot) {
		int highest = Integer.MIN_VALUE, lowest = Integer.MAX_VALUE;
		for (BlockPos pos : around(spot)) {
			int top = SafeGround.top(level, pos.getX(), pos.getZ()).getY();
			highest = Math.max(highest, top);
			lowest = Math.min(lowest, top);
		}
		BlockPos foot = spot.atY(highest);
		if (highest - lowest > DEEPEST) return Optional.empty();
		for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-1, 0, -1), foot.offset(1, STATUE_HEIGHT - 1, 1))) {
			if (!isFree(pos)) return Optional.empty();
		}
		for (BlockPos pos : around(foot)) {
			BlockPos ground = SafeGround.top(level, pos.getX(), pos.getZ()).below();
			if (level.getBlockEntity(ground) != null || !level.getFluidState(ground).isEmpty() || living.story().isBuilt(ground.above())) return Optional.empty();
		}
		return Optional.of(foot);
	}

	private static List<BlockPos> around(BlockPos middle) {
		List<BlockPos> all = new ArrayList<>();
		BlockPos.betweenClosed(middle.offset(-1, 0, -1), middle.offset(1, 0, 1)).forEach(pos -> all.add(pos.immutable()));
		return all;
	}

	/** Nobody minds a few flowers. */
	private boolean isFree(BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return (state.canBeReplaced() || state.is(BlockTags.FLOWERS)) && state.getFluidState().isEmpty();
	}

	/** Gives the block that the sign hangs on. */
	private BlockPos build(StoryLevel.PlacedSite place, BlockPos foot, String hero, HistoricalEvent event) {
		for (BlockPos pos : around(foot)) {
			set(pos, pos.equals(foot) ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICK_SLAB.defaultBlockState());
			for (BlockPos under = pos.below(); under.getY() >= foot.getY() - DEEPEST && isFree(under); under = under.below()) set(under, Blocks.STONE_BRICKS.defaultBlockState());
		}
		BlockPos block = foot.above();
		set(block, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
		// They look at whoever crosses the square.
		int dz = place.centerZ() - foot.getZ();
		Direction front = place.plan().underground() || dz > 0 ? Direction.SOUTH : Direction.NORTH;
		sign(block, front, hero, Legend.of(living.story().history(), living.since(), hero).byname(), "In the year " + event.year());
		Feat.Kind feat = Legend.of(living.story().history(), living.since(), hero).greatestFor(place.site().id()).map(Feat::kind).orElse(Feat.Kind.HELP);
		stand(block.above(), front, hero, feat);
		return block;
	}

	private void stand(BlockPos pos, Direction front, String hero, Feat.Kind feat) {
		ArmorStand statue = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.STRUCTURE);
		if (statue == null) return;
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("ShowArms", true);
		tag.putBoolean("NoBasePlate", true);
		tag.putBoolean("Invulnerable", true);
		tag.putInt("DisabledSlots", LOCKED);
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(statue.problemPath(), LOGGER)) {
			statue.load(TagValueInput.create(problems, level.registryAccess(), tag));
		}
		statue.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, front.toYRot(), 0);
		statue.setYBodyRot(front.toYRot());
		statue.setYHeadRot(front.toYRot());
		statue.setRightArmPose(new net.minecraft.core.Rotations(-75, 0, 12));
		statue.setLeftArmPose(new net.minecraft.core.Rotations(-8, 0, -12));
		statue.setItemSlot(EquipmentSlot.HEAD, head(hero));
		statue.setItemSlot(EquipmentSlot.CHEST, carved(Items.LEATHER_CHESTPLATE));
		statue.setItemSlot(EquipmentSlot.LEGS, carved(Items.LEATHER_LEGGINGS));
		statue.setItemSlot(EquipmentSlot.FEET, carved(Items.LEATHER_BOOTS));
		statue.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(switch (feat) {
			case FOUNDING -> Items.IRON_PICKAXE;
			case ROAD, SEAL, CLEANSING -> Items.LANTERN;
			case VILLAIN, HELP -> Items.BOOK;
			case TREASURE -> Items.GOLDEN_SWORD;
			default -> Items.STONE_SWORD;
		}));
		level.addFreshEntity(statue);
	}

	private ItemStack head(String hero) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		LegendData.of(level).face(hero).ifPresent(face -> head.set(DataComponents.PROFILE, face));
		return head;
	}

	private static ItemStack carved(Item armor) {
		ItemStack stack = new ItemStack(armor);
		stack.set(DataComponents.DYED_COLOR, new DyedItemColor(STONE_GRAY));
		return stack;
	}

	// --- Graves ------------------------------------------------------------------------------------------------------

	/**
	 * Buries someone with everything they had.
	 *
	 * @param where where they fell, or null if nobody could dig there
	 * @param home  the town they came from, or -1
	 * @return empty if there is no place for a grave at all, so nothing was buried
	 */
	Optional<BlockPos> bury(String hero, String byname, BlockPos where, int home, List<ItemStack> goods) {
		StoryLevel story = living.story();
		StoryLevel.PlacedSite town = where == null ? null : story.placeAt(where.getX(), where.getZ()).orElse(null);
		Optional<BlockPos> found = where == null ? Optional.empty() : town == null ? room(where.getX(), where.getZ()) : graveyard(town);
		if (found.isEmpty()) found = story.place(home).flatMap(this::graveyard);
		if (found.isEmpty()) return Optional.empty();
		BlockPos stone = found.get(), first = stone.south();
		set(stone, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
		set(stone.above(), Blocks.POTTED_POPPY.defaultBlockState());
		sign(stone, Direction.SOUTH, hero, byname, "Died in the year " + story.year());
		List<Container> barrels = new ArrayList<>();
		for (BlockPos pos : List.of(first.below(), first.south().below())) {
			set(pos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
			if (level.getBlockEntity(pos) instanceof Container barrel) barrels.add(barrel);
		}
		int next = 0;
		for (ItemStack stack : goods) {
			if (next < GRAVE_GOODS && next / 27 < barrels.size()) barrels.get(next / 27).setItem(next % 27, stack);
			else Block.popResource(level, first, stack);
			next++;
		}
		LegendData.of(level).add(new LegendData.Monument(LegendData.Kind.GRAVE, hero, town == null ? -1 : town.site().id(), stone));
		return Optional.of(stone);
	}

	/** West of the last house, in rows. */
	private Optional<BlockPos> graveyard(StoryLevel.PlacedSite town) {
		int radius = Math.max(town.plan().radius(), living.story().built().place(town.site().id()).map(p -> p.plan().radius()).orElse(0));
		int graves = (int) LegendData.of(level).monuments().stream().filter(m -> m.kind() == LegendData.Kind.GRAVE && m.site() == town.site().id()).count();
		return room(town.centerX() - radius - OUTSIDE - graves / GRAVES_IN_ROW * ROW, town.centerZ() - ROW * GRAVES_IN_ROW / 2 + graves % GRAVES_IN_ROW * ROW);
	}

	/** Open ground nearby that is level enough. Gives where the stone goes, with the grave to the south of it. */
	private Optional<BlockPos> room(int x, int z) {
		for (int ring = 0; ring <= REACH; ring++) {
			for (int dx = -ring; dx <= ring; dx++) {
				for (int dz = -ring; dz <= ring; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
					BlockPos stone = SafeGround.top(level, x + dx, z + dz);
					if (isRoom(stone)) return Optional.of(stone);
				}
			}
		}
		return Optional.empty();
	}

	private boolean isRoom(BlockPos stone) {
		for (int south = 0; south <= 2; south++) {
			BlockPos pos = stone.south(south), ground = pos.below();
			if (!isFree(pos) || !isFree(pos.above()) || !level.getBlockState(ground).isCollisionShapeFullBlock(level, ground) || level.getBlockEntity(ground) != null
				|| level.getBlockState(ground).getDestroySpeed(level, ground) < 0 || living.story().isBuilt(ground) || living.story().isBuilt(pos)) return false;
		}
		return true;
	}

	// --- What they say -----------------------------------------------------------------------------------------------

	/** Hangs a sign on this block that nobody can write on. */
	private void sign(BlockPos on, Direction side, String... lines) {
		BlockPos pos = on.relative(side);
		set(pos, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, side));
		if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return;
		SignText.Mutable text = SignText.EMPTY.asMutable();
		int line = 0;
		// Long names take two lines, which leaves one each for the byname and the year.
		for (String words : lines) {
			for (String part : split(words)) {
				if (line < SignText.LINES) text.setLine(line++, Component.literal(part));
			}
		}
		sign.setText(text.asImmutable(), SignTextSlot.FRONT);
		sign.setWaxed(true);
		sign.setChanged();
	}

	/** A line of a sign holds about 15 letters. */
	private static List<String> split(String words) {
		int space = words.length() <= 16 ? -1 : words.lastIndexOf(' ', 16);
		return words.isEmpty() ? List.of() : space < 0 ? List.of(words) : List.of(words.substring(0, space), words.substring(space + 1));
	}

	/** Tells a player what this is for, if it belongs to a statue or a headstone. */
	boolean read(ServerPlayer player, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof Container) return false;
		LegendData.Monument monument = LegendData.of(level).monuments().stream().filter(m -> m.pos().distManhattan(pos) <= 1).findFirst().orElse(null);
		BlockState state = level.getBlockState(pos);
		if (monument == null || !state.is(Blocks.CHISELED_STONE_BRICKS) && !state.is(Blocks.OAK_WALL_SIGN)) return false;
		History history = living.story().history();
		Legend legend = Legend.of(history, living.since(), monument.hero());
		Teller teller = new Teller(history);
		StoryData data = StoryData.of(level);
		player.sendSystemMessage(Component.literal((monument.kind() == LegendData.Kind.GRAVE ? "Here lies " : "") + legend.fullName()).withStyle(ChatFormatting.GOLD));
		List<HistoricalEvent> told = new ArrayList<>(legend.feats().stream().sorted(java.util.Comparator.comparingInt(Feat::worth).reversed()).limit(DEEDS_READ).map(Feat::event).toList());
		Legend.heroNamed(history, monument.hero()).ifPresent(hero -> living.since().stream()
			.filter(e -> History.id(e, "hfid") == hero.id() && (e.isType("hf died") || e.isType(Events.RETIRED))).forEach(told::add));
		told.sort(History.ORDER);
		told.forEach(event -> teller.tell(event).ifPresent(line -> {
			player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.ITALIC));
			data.journal(player.getUUID()).knownEvents().add(event.id());
		}));
		if (told.isEmpty()) player.sendSystemMessage(Component.literal("Nobody remembers what they did.").withStyle(ChatFormatting.GRAY));
		data.setDirty();
		return true;
	}

	private void set(BlockPos pos, BlockState state) { level.setBlock(pos, state, Block.UPDATE_ALL); }
}
