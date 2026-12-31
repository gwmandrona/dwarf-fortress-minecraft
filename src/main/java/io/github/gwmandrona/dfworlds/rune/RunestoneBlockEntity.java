package io.github.gwmandrona.dfworlds.rune;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Keeps what is written on a runestone: either what people of old times left there, or what a player carved. */
public final class RunestoneBlockEntity extends BlockEntity {
	private Clue clue;
	private Carving carving;

	RunestoneBlockEntity(BlockPos pos, BlockState state) { super(Runes.STONE_ENTITY, pos, state); }

	/** Null unless it is an old one. */
	Clue clue() { return clue; }

	/** Null unless a player carved it. */
	Carving carving() { return carving; }

	public boolean isOld() { return clue != null; }

	public List<Integer> signs() { return clue != null ? clue.signs() : carving != null ? carving.signs() : List.of(); }

	void write(Clue old) {
		clue = old;
		changed();
	}

	void carve(Carving by) {
		carving = by;
		changed();
	}

	private void changed() {
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	void read(ServerPlayer player) {
		if (clue != null) Runebook.find(player, clue, true);
		else if (carving == null) player.sendOverlayMessage(Component.literal("Nothing is carved into it yet. A rune chisel would do."));
		else Runebook.look(player, carving.signs());
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		clue = input.read("clue", RubbingItem.CLUE).orElse(null);
		carving = input.read("carving", Carving.CODEC).orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("clue", RubbingItem.CLUE, clue);
		output.storeNullable("carving", Carving.CODEC, carving);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) { return saveCustomOnly(registries); }
}
