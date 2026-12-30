package io.github.gwmandrona.dfworlds.ship;

import com.mojang.serialization.Codec;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The blocks of a ship. Its own coordinates begin at 0 in one lower corner, and the bow points south. Nothing in here
 * knows where the ship is in the world.
 */
public final class Hull implements BlockGetter {
	private static final int CARGO_SLOTS = 27;
	/** Wool that hangs at least this far down is a sail, if there is enough of it. */
	private static final int SAIL_DROP = 3, SAIL_SIZE = 9;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	public final int sizeX, sizeY, sizeZ;
	/** The layer that lies under the surface of the water, just below it. */
	public final int waterline;
	private final BlockState[] cells;
	private final Map<Integer, SimpleContainer> cargo = new TreeMap<>();
	/** What else a block remembers, such as the words on a sign. */
	private final Map<Integer, CompoundTag> memories = new HashMap<>();
	/** Counts changes, so that whoever draws the ship knows when to look again. */
	private int version;
	/** For wool in a sail: which row it is from the top and how many there are. */
	private byte[] sailRow, sailRows;
	private boolean[] dry;
	private List<Vec3> stands;
	private List<BlockPos> skin;

	Hull(int sizeX, int sizeY, int sizeZ, int waterline) {
		this.sizeX = sizeX;
		this.sizeY = sizeY;
		this.sizeZ = sizeZ;
		this.waterline = waterline;
		cells = new BlockState[sizeX * sizeY * sizeZ];
		Arrays.fill(cells, AIR);
	}

	// --- Cells -------------------------------------------------------------------------------------------------------

	boolean has(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < sizeX && y < sizeY && z < sizeZ; }

	private int index(int x, int y, int z) { return (y * sizeZ + z) * sizeX + x; }

	int index(BlockPos pos) { return index(pos.getX(), pos.getY(), pos.getZ()); }

	BlockPos cell(int index) { return new BlockPos(index % sizeX, index / sizeX / sizeZ, index / sizeX % sizeZ); }

	public BlockState get(int x, int y, int z) { return has(x, y, z) ? cells[index(x, y, z)] : AIR; }

	void set(BlockPos pos, BlockState state) {
		if (!has(pos.getX(), pos.getY(), pos.getZ())) return;
		cells[index(pos)] = state;
		version++;
		sailRow = null;
		dry = null;
		stands = null;
		skin = null;
	}

	public int version() { return version; }

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) { return null; }

	@Override
	public BlockState getBlockState(BlockPos pos) { return get(pos.getX(), pos.getY(), pos.getZ()); }

	@Override
	public FluidState getFluidState(BlockPos pos) { return Fluids.EMPTY.defaultFluidState(); }

	@Override
	public int getHeight() { return sizeY; }

	@Override
	public int getMinY() { return 0; }

	public int blocks() {
		int count = 0;
		for (BlockState state : cells) if (!state.isAir()) count++;
		return count;
	}

	// --- Sails -------------------------------------------------------------------------------------------------------

	/** Every piece of wool that hangs together, if it is large enough and hangs far enough down. */
	private void findSails() {
		if (sailRow != null) return;
		byte[] row = new byte[cells.length], rows = new byte[cells.length];
		boolean[] seen = new boolean[cells.length];
		for (int i = 0; i < cells.length; i++) {
			if (seen[i] || !cells[i].is(BlockTags.WOOL)) continue;
			List<BlockPos> cloth = new ArrayList<>();
			cloth.add(cell(i));
			seen[i] = true;
			int low = Integer.MAX_VALUE, high = 0;
			for (int next = 0; next < cloth.size(); next++) {
				BlockPos at = cloth.get(next);
				low = Math.min(low, at.getY());
				high = Math.max(high, at.getY());
				for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
					if (!has(near.getX(), near.getY(), near.getZ()) || seen[index(near)] || !cells[index(near)].is(BlockTags.WOOL)) continue;
					seen[index(near)] = true;
					cloth.add(near.immutable());
				}
			}
			if (cloth.size() < SAIL_SIZE || high - low + 1 < SAIL_DROP) continue;
			for (BlockPos at : cloth) {
				row[index(at)] = (byte) (high - at.getY() + 1);
				rows[index(at)] = (byte) (high - low + 1);
			}
		}
		sailRow = row;
		sailRows = rows;
	}

	public boolean isSail(int x, int y, int z) {
		if (!has(x, y, z)) return false;
		findSails();
		return sailRow[index(x, y, z)] > 0;
	}

	/** Whether this cloth is to be seen. @param set how much of the sails is let down, from 0 to 1 */
	public boolean isSet(int x, int y, int z, float set) {
		if (!isSail(x, y, z)) return true;
		int at = index(x, y, z);
		return sailRow[at] <= Math.max(1, Math.round(sailRows[at] * set));
	}

	int cloth() {
		findSails();
		int count = 0;
		for (byte row : sailRow) if (row > 0) count++;
		return count;
	}

	// --- Water -------------------------------------------------------------------------------------------------------

	/** True for a place inside the hull that the sea cannot get to. */
	public boolean isDry(int x, int y, int z) {
		if (!has(x, y, z) || y > waterline) return false;
		if (dry == null) dry = findDry();
		return dry[index(x, y, z)];
	}

	private boolean[] findDry() {
		boolean[] wet = new boolean[cells.length];
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		for (int y = 0; y <= waterline; y++) {
			for (int x = 0; x < sizeX; x++) {
				for (int z = 0; z < sizeZ; z++) {
					if (x == 0 || z == 0 || y == 0 || x == sizeX - 1 || z == sizeZ - 1) flood(wet, next, new BlockPos(x, y, z));
				}
			}
		}
		while (!next.isEmpty()) {
			BlockPos at = next.poll();
			for (Direction way : Direction.values()) flood(wet, next, at.relative(way));
		}
		boolean[] result = new boolean[cells.length];
		for (int i = 0; i < cells.length; i++) result[i] = !wet[i];
		return result;
	}

	private void flood(boolean[] wet, ArrayDeque<BlockPos> next, BlockPos at) {
		if (!has(at.getX(), at.getY(), at.getZ()) || at.getY() > waterline) return;
		int index = index(at);
		if (wet[index] || cells[index].isCollisionShapeFullBlock(this, at) || !cells[index].getCollisionShape(this, at).isEmpty()) return;
		wet[index] = true;
		next.add(at);
	}

	// --- Walking on it -----------------------------------------------------------------------------------------------

	private VoxelShape shape(int x, int y, int z, boolean doorsToo) {
		BlockState state = get(x, y, z);
		if (state.isAir() || isSail(x, y, z) || !doorsToo && state.getBlock() instanceof DoorBlock) return Shapes.empty();
		return state.getCollisionShape(this, new BlockPos(x, y, z), CollisionContext.empty());
	}

	/** Everything solid that touches a box. */
	List<VoxelShape> shapes(AABB box, boolean doorsToo) {
		List<VoxelShape> shapes = new ArrayList<>();
		for (int y = Mth.floor(box.minY) - 1; y <= Mth.floor(box.maxY); y++) {
			for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
				for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
					VoxelShape shape = shape(x, y, z, doorsToo);
					if (!shape.isEmpty()) shapes.add(shape.move(x, y, z));
				}
			}
		}
		return shapes;
	}

	boolean fits(AABB box, boolean doorsToo) {
		for (VoxelShape shape : shapes(box, doorsToo)) {
			for (AABB part : shape.toAabbs()) if (part.intersects(box)) return false;
		}
		return true;
	}

	boolean isLadder(Vec3 feet) { return getBlockState(BlockPos.containing(feet)).is(BlockTags.CLIMBABLE); }

	/** Whether any part of the ship is above or below this place. */
	public boolean spans(double x, double z) {
		int cx = Mth.floor(x), cz = Mth.floor(z);
		if (cx < 0 || cz < 0 || cx >= sizeX || cz >= sizeZ) return false;
		for (int y = 0; y < sizeY; y++) if (!get(cx, y, cz).isAir() && !isSail(cx, y, cz)) return true;
		return false;
	}

	/** Every place where somebody can stand, in the middle of its block. */
	List<Vec3> stands() {
		if (stands != null) return stands;
		List<Vec3> found = new ArrayList<>();
		for (int y = 0; y < sizeY; y++) {
			for (int z = 0; z < sizeZ; z++) {
				for (int x = 0; x < sizeX; x++) {
					VoxelShape shape = shape(x, y, z, false);
					if (shape.isEmpty()) continue;
					double top = shape.max(Direction.Axis.Y);
					if (top > 1) continue;
					Vec3 at = new Vec3(x + 0.5, y + top, z + 0.5);
					if (fits(box(at, 0.6, 1.8).move(0, 0.001, 0), false)) found.add(at);
				}
			}
		}
		return stands = found;
	}

	static AABB box(Vec3 feet, double width, double height) {
		return new AABB(feet.x - width / 2, feet.y, feet.z - width / 2, feet.x + width / 2, feet.y + height, feet.z + width / 2);
	}

	/** The place nearest to this one where somebody can stand, or null on a wreck without any. */
	Vec3 nearestStand(Vec3 to) {
		Vec3 best = null;
		double least = Double.MAX_VALUE;
		for (Vec3 stand : stands()) {
			// Rather far along the deck than up in the rigging.
			double up = stand.y - to.y, away = stand.distanceToSqr(to) + up * up * 3;
			if (away < least) {
				least = away;
				best = stand;
			}
		}
		return best;
	}

	/** The deck under somebody's feet, or null if there is none so near. */
	Vec3 deckUnder(Vec3 feet, double reach) {
		if (!spans(feet.x, feet.z)) return null;
		int x = Mth.floor(feet.x), z = Mth.floor(feet.z);
		for (int y = Mth.floor(feet.y + 0.6); y >= feet.y - reach - 1 && y >= 0; y--) {
			VoxelShape shape = shape(x, y, z, true);
			if (shape.isEmpty()) continue;
			double top = y + shape.max(Direction.Axis.Y);
			if (top > feet.y + 0.6 || top < feet.y - reach) continue;
			Vec3 at = new Vec3(feet.x, top, feet.z);
			return fits(box(at, 0.6, 1.5).move(0, 0.001, 0), true) ? at : null;
		}
		return null;
	}

	/** The solid blocks that others can run into, up to the railing. */
	List<BlockPos> skin() {
		if (skin != null) return skin;
		List<BlockPos> found = new ArrayList<>();
		for (int i = 0; i < cells.length; i++) {
			BlockPos at = cell(i);
			if (at.getY() > waterline + 1 || cells[i].isAir()) continue;
			for (Direction way : Direction.values()) {
				BlockPos next = at.relative(way);
				if (way != Direction.UP && getBlockState(next).isAir() && !isDry(next.getX(), next.getY(), next.getZ())) {
					found.add(at);
					break;
				}
			}
		}
		return skin = found;
	}

	/** The first block that a line meets, or null. */
	public BlockHitResult clip(Vec3 from, Vec3 to, boolean outlines) {
		AABB all = new AABB(0, 0, 0, sizeX, sizeY, sizeZ).inflate(0.5);
		if (!all.contains(from) && all.clip(from, to).isEmpty()) return null;
		BlockHitResult hit = clip(new ClipContext(from, to, outlines ? ClipContext.Block.OUTLINE : ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
		return hit.getType() == BlockHitResult.Type.MISS ? null : hit;
	}

	BlockPos find(Block block) {
		for (int i = 0; i < cells.length; i++) if (cells[i].is(block)) return cell(i);
		return null;
	}

	List<BlockPos> findAll(Block block) {
		List<BlockPos> found = new ArrayList<>();
		for (int i = 0; i < cells.length; i++) if (cells[i].is(block)) found.add(cell(i));
		return found;
	}

	// --- Cargo -------------------------------------------------------------------------------------------------------

	static boolean isHold(BlockState state) { return state.is(Blocks.BARREL) || state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST); }

	/** What is in this barrel or chest, or null for any other block. */
	SimpleContainer hold(BlockPos pos) { return isHold(getBlockState(pos)) ? cargo.computeIfAbsent(index(pos), at -> new SimpleContainer(CARGO_SLOTS)) : null; }

	/** All barrels and chests, also the empty ones. */
	List<SimpleContainer> holds() {
		List<SimpleContainer> holds = new ArrayList<>();
		for (int i = 0; i < cells.length; i++) if (isHold(cells[i])) holds.add(hold(cell(i)));
		return holds;
	}

	void remember(BlockPos pos, CompoundTag memory) { memories.put(index(pos), memory); }

	CompoundTag memory(BlockPos pos) { return memories.get(index(pos)); }

	// --- Sending and saving ------------------------------------------------------------------------------------------

	/** The same block many times in a row is written once. Pairs of a number in the palette and how many follow. */
	private int[] runs(List<BlockState> palette) {
		Map<BlockState, Integer> known = new HashMap<>();
		List<Integer> runs = new ArrayList<>();
		for (int i = 0; i < cells.length; ) {
			int end = i;
			while (end < cells.length && cells[end] == cells[i]) end++;
			runs.add(known.computeIfAbsent(cells[i], state -> {
				palette.add(state);
				return palette.size() - 1;
			}));
			runs.add(end - i);
			i = end;
		}
		return runs.stream().mapToInt(Integer::intValue).toArray();
	}

	private void fill(List<BlockState> palette, int[] runs) {
		int at = 0;
		for (int i = 0; i + 1 < runs.length; i += 2) {
			BlockState state = runs[i] >= 0 && runs[i] < palette.size() ? palette.get(runs[i]) : AIR;
			for (int n = 0; n < runs[i + 1] && at < cells.length; n++) cells[at++] = state;
		}
	}

	void write(RegistryFriendlyByteBuf buffer) {
		List<BlockState> palette = new ArrayList<>();
		int[] runs = runs(palette);
		buffer.writeVarInt(sizeX).writeVarInt(sizeY).writeVarInt(sizeZ).writeVarInt(waterline);
		buffer.writeVarInt(palette.size());
		for (BlockState state : palette) buffer.writeVarInt(Block.getId(state));
		buffer.writeVarIntArray(runs);
	}

	static Hull read(RegistryFriendlyByteBuf buffer) {
		Hull hull = new Hull(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
		List<BlockState> palette = new ArrayList<>();
		int size = buffer.readVarInt();
		for (int i = 0; i < size; i++) palette.add(Block.stateById(buffer.readVarInt()));
		hull.fill(palette, buffer.readVarIntArray());
		return hull;
	}

	void save(ValueOutput output) {
		List<BlockState> palette = new ArrayList<>();
		int[] runs = runs(palette);
		output.putIntArray("size", new int[] {sizeX, sizeY, sizeZ, waterline});
		output.store("palette", BlockState.CODEC.listOf(), palette);
		output.putIntArray("runs", runs);
		ValueOutput.ValueOutputList holds = output.childrenList("cargo");
		cargo.forEach((at, hold) -> {
			if (hold.isEmpty() || !isHold(cells[at])) return;
			ValueOutput child = holds.addChild();
			child.putInt("at", at);
			ContainerHelper.saveAllItems(child, hold.getItems());
		});
		output.store("memories", Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), CompoundTag.CODEC), memories);
	}

	static Hull load(ValueInput input) {
		int[] size = input.getIntArray("size").orElse(new int[] {1, 1, 1, 0});
		Hull hull = new Hull(size[0], size[1], size[2], size[3]);
		hull.fill(input.read("palette", BlockState.CODEC.listOf()).orElse(List.of()), input.getIntArray("runs").orElse(new int[0]));
		for (ValueInput child : input.childrenListOrEmpty("cargo")) {
			NonNullList<net.minecraft.world.item.ItemStack> items = NonNullList.withSize(CARGO_SLOTS, net.minecraft.world.item.ItemStack.EMPTY);
			ContainerHelper.loadAllItems(child, items);
			SimpleContainer hold = new SimpleContainer(CARGO_SLOTS);
			for (int i = 0; i < CARGO_SLOTS; i++) hold.setItem(i, items.get(i));
			hull.cargo.put(child.getIntOr("at", 0), hold);
		}
		input.read("memories", Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), CompoundTag.CODEC)).ifPresent(hull.memories::putAll);
		return hull;
	}
}
