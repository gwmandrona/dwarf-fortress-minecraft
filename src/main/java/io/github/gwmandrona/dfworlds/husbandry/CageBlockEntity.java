package io.github.gwmandrona.dfworlds.husbandry;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Keeps the animal that sits in a cage, as Minecraft saves it. */
public final class CageBlockEntity extends BlockEntity {
	static final String ANIMAL = "animal";
	private static final int DISPLAY_ID = -1;

	private CompoundTag animal;
	/** Whoever put the trap there, or null. */
	private UUID trapper;
	/** For the picture in the cage only. */
	private Mob shown;

	CageBlockEntity(BlockPos pos, BlockState state) {
		super(Cages.TYPE, pos, state);
	}

	public boolean isEmpty() {
		return animal == null;
	}

	/** The saved animal, or null. */
	CompoundTag animal() {
		return animal;
	}

	UUID trapper() {
		return trapper;
	}

	void setTrapper(UUID trapper) {
		this.trapper = trapper;
		setChanged();
	}

	/** @param animal null for nothing */
	void hold(CompoundTag animal) {
		this.animal = animal;
		shown = null;
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
		}
	}

	/** Brings the animal to life, without putting it in the world. Null if there is none, or if it cannot be read any more. */
	Mob wake(Level level) {
		if (animal == null) {
			return null;
		}
		Entity entity = EntityType.loadEntityRecursive(animal.copy(), level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), EntityProcessor.NOP);
		if (!(entity instanceof Mob mob)) {
			return null;
		}
		mob.snapTo(worldPosition.getX() + 0.5, worldPosition.getY() + 0.2, worldPosition.getZ() + 0.5, 0, 0);
		return mob;
	}

	/** The same one each time, to look at. */
	public Mob shown() {
		if (shown == null && level != null) {
			shown = wake(level);
			if (shown != null && level.isClientSide()) {
				// A player's game gives no number to what is not in the world, but cannot draw it without one.
				shown.setId(DISPLAY_ID);
			}
		}
		return shown;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		animal = input.read(ANIMAL, CompoundTag.CODEC).orElse(null);
		trapper = input.read("trapper", UUIDUtil.CODEC).orElse(null);
		shown = null;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable(ANIMAL, CompoundTag.CODEC, animal);
		output.storeNullable("trapper", UUIDUtil.CODEC, trapper);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return saveCustomOnly(registries);
	}
}
