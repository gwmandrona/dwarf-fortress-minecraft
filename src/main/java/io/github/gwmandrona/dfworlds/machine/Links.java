package io.github.gwmandrona.dfworlds.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Which lever works which machine, however far apart they are. A block at the end of a link counts as if a redstone
 * signal reached it, so this works for Minecraft's own doors, pistons and lamps as well. Saved with the level.
 */
public final class Links extends SavedData {
	/** As far as a player can link things. */
	static final int REACH = 128;

	/** One mechanism's worth. */
	static final class Link {
		private static final Codec<Link> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("from").forGetter(l -> l.from),
			BlockPos.CODEC.fieldOf("to").forGetter(l -> l.to),
			Codec.BOOL.fieldOf("on").forGetter(l -> l.on)
		).apply(i, Link::new));

		final BlockPos from;
		final BlockPos to;
		private boolean on;
		/** What the block at the end knows. */
		private boolean told;

		private Link(BlockPos from, BlockPos to, boolean on) {
			this.from = from;
			this.to = to;
			this.on = on;
			told = on;
		}
	}

	private static final Codec<Links> CODEC = Link.CODEC.listOf().xmap(Links::new, links -> List.copyOf(links.all));
	private static final SavedDataType<Links> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "mechanisms"), Links::new, CODEC,
		DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final List<Link> all;
	/** The ends that have a signal now. */
	private final Set<BlockPos> live = new HashSet<>();

	private Links() {
		this(List.of());
	}

	private Links(List<Link> all) {
		this.all = new ArrayList<>(all);
		refresh();
	}

	static Links of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Asked for every block that looks for a redstone signal, so this has to be quick. */
	public static boolean isOn(ServerLevel level, BlockPos pos) {
		Links links = of(level);
		return !links.live.isEmpty() && links.live.contains(pos);
	}

	private void refresh() {
		live.clear();
		for (Link link : all) {
			if (link.on) live.add(link.to);
		}
	}

	/** Whether anything happens at a block that gets a signal through a mechanism. */
	static boolean canWork(BlockState state) {
		Block block = state.getBlock();
		return Machines.takesSignals(block) || block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock || block instanceof PistonBaseBlock
			|| block instanceof DispenserBlock || block instanceof RedstoneLampBlock || block instanceof CopperBulbBlock || block instanceof NoteBlock || block instanceof BellBlock
			|| block instanceof PoweredRailBlock || block instanceof HopperBlock || block instanceof TntBlock || block instanceof CrafterBlock;
	}

	List<Link> all() {
		return List.copyOf(all);
	}

	boolean has(BlockPos from, BlockPos to) {
		return all.stream().anyMatch(l -> l.from.equals(from) && l.to.equals(to));
	}

	void add(BlockPos from, BlockPos to) {
		all.add(new Link(from.immutable(), to.immutable(), false));
		setDirty();
	}

	/** Takes away all that begins or ends here, and gives how many there were. */
	int cut(ServerLevel level, BlockPos pos) {
		return cut(level, all.stream().filter(l -> l.from.equals(pos) || l.to.equals(pos)).toList());
	}

	boolean cut(ServerLevel level, BlockPos from, BlockPos to) {
		return cut(level, all.stream().filter(l -> l.from.equals(from) && l.to.equals(to)).toList()) > 0;
	}

	private int cut(ServerLevel level, List<Link> gone) {
		if (gone.isEmpty()) return 0;
		all.removeAll(gone);
		refresh();
		setDirty();
		for (Link link : gone) {
			if (link.told) tell(level, link.to);
		}
		return gone.size();
	}

	private static boolean isLoaded(ServerLevel level, BlockPos pos) {
		return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
	}

	private static void tell(ServerLevel level, BlockPos pos) {
		if (!isLoaded(level, pos)) return;
		Block block = level.getBlockState(pos).getBlock();
		// Doors do not listen to other doors, so the news has to come from something else.
		level.neighborChanged(pos, Blocks.LEVER, null);
		// Redstone also spreads along rails, which wait for their neighbors.
		if (block instanceof PoweredRailBlock) level.updateNeighborsAt(pos, block);
	}

	/** Looks at every lever. Links whose ends are gone fall off as mechanisms. */
	void tick(ServerLevel level) {
		if (all.isEmpty()) return;
		List<Link> broken = new ArrayList<>(), changed = new ArrayList<>();
		for (Link link : all) {
			if (isLoaded(level, link.from)) {
				BlockState lever = level.getBlockState(link.from);
				if (!lever.isSignalSource()) {
					broken.add(link);
					Block.popResource(level, link.from, new ItemStack(Machines.MECHANISM));
					continue;
				}
				boolean on = lever.getOwnSignal(level, link.from) > 0;
				if (on != link.on) {
					link.on = on;
					setDirty();
				}
			}
			if (isLoaded(level, link.to)) {
				BlockState end = level.getBlockState(link.to);
				// While it draws back, a piston is another block for a moment.
				if (!canWork(end) && !end.is(Blocks.MOVING_PISTON)) {
					broken.add(link);
					Block.popResource(level, link.to, new ItemStack(Machines.MECHANISM));
				} else if (link.on != link.told) {
					changed.add(link);
				}
			}
		}
		if (broken.isEmpty() && changed.isEmpty()) return;
		all.removeAll(broken);
		refresh();
		for (Link link : changed) {
			link.told = link.on;
			tell(level, link.to);
		}
		for (Link link : broken) {
			if (link.told) tell(level, link.to);
		}
		setDirty();
	}
}
