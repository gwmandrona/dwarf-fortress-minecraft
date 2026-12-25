package io.github.gwmandrona.dfworlds.husbandry;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Cage traps, and the animals in them. Their pictures and recipe come from tools/make_animals.py. */
public final class Cages {
	private static final Logger LOGGER = LogUtils.getLogger();

	public static final Block CAGE = Blocks.register(ResourceKey.create(Registries.BLOCK, Animals.id("cage")), CageBlock::new,
		BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion().pushReaction(PushReaction.IMMOVEABLE).explosionResistance(1200));
	public static final BlockEntityType<CageBlockEntity> TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Animals.id("cage"),
		FabricBlockEntityTypeBuilder.create(CageBlockEntity::new, CAGE).build());
	private static final Item ITEM = item();

	private Cages() {
	}

	private static Item item() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Animals.id("cage"));
		BlockItem item = new BlockItem(CAGE, new Item.Properties().useBlockDescriptionPrefix().setId(key));
		item.registerBlocks(Item.BY_BLOCK, item);
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> tab.accept(ITEM));
	}

	/** Traps are for wild animals. Those that know people walk around the plate. */
	static boolean isPrey(Mob mob) {
		return mob.isAlive() && Animals.speciesOf(mob) != null && !Animals.isTrained(mob) && !mob.isPassenger();
	}

	static CompoundTag save(Mob mob) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(mob.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, mob.registryAccess());
			mob.save(output);
			return output.buildResult();
		}
	}

	/** Shuts a cage around an animal, and takes it out of the world. */
	static void shut(ServerLevel level, BlockPos pos, Mob mob) {
		if (!(level.getBlockEntity(pos) instanceof CageBlockEntity cage) || !cage.isEmpty()) {
			return;
		}
		mob.ejectPassengers();
		mob.setTarget(null);
		mob.setPersistenceRequired();
		mob.setDeltaMovement(Vec3.ZERO);
		CompoundTag saved = save(mob);
		String name = Animals.nameOf(mob);
		mob.discard();
		level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(CageBlock.CLOSED, true));
		cage.hold(saved);
		level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.5F, 0.7F);
		UUID trapper = cage.trapper();
		Player player = trapper == null ? null : level.getPlayerByUUID(trapper);
		if (player instanceof ServerPlayer catcher) {
			catcher.sendSystemMessage(Component.literal("Your cage trap caught " + Animals.withArticle(name) + ", at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "."));
		}
	}

	/** Makes a trap of an empty cage. */
	static void setAgain(ServerLevel level, BlockPos pos) {
		level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(CageBlock.CLOSED, false));
		level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1, 0.8F);
	}

	/** The cage as an item, with whatever is in it. */
	static ItemStack packed(CageBlockEntity cage) {
		Mob mob = cage.isEmpty() || cage.getLevel() == null ? null : cage.wake(cage.getLevel());
		return mob == null ? new ItemStack(ITEM) : packed(mob, cage.animal());
	}

	private static ItemStack packed(Mob mob, CompoundTag saved) {
		ItemStack stack = new ItemStack(ITEM);
		CompoundTag data = new CompoundTag();
		data.put(CageBlockEntity.ANIMAL, saved.copy());
		stack.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(TYPE, data));
		stack.set(DataComponents.ITEM_NAME, Component.literal(Animals.nameOf(mob) + " in a Cage"));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		return stack;
	}

	/**
	 * A cage with an animal that is not from this world yet.
	 *
	 * @param training null for a wild one
	 */
	public static ItemStack with(ServerLevel level, Species species, Training training) {
		Mob mob = Animals.create(level, BlockPos.ZERO, species);
		if (mob == null) {
			return new ItemStack(ITEM);
		}
		mob.setPersistenceRequired();
		if (training != null) {
			Animals.set(mob, training);
		}
		return packed(mob, save(mob));
	}

	/** False if this is nothing for the animal in the cage. */
	static boolean feed(ServerPlayer player, CageBlockEntity cage, ItemStack food) {
		Mob mob = food.isEmpty() || cage.isEmpty() ? null : cage.wake(player.level());
		if (mob == null || !Animals.eats(mob, food) || !Animals.feed(player, mob, food, cage.getBlockPos())) {
			return false;
		}
		cage.hold(save(mob));
		return true;
	}

	/** Lets the animal out on the player's side, or wherever there is room. Gives null if there is none. */
	static Mob open(ServerPlayer player, CageBlockEntity cage) {
		ServerLevel level = player.level();
		Mob mob = cage.wake(level);
		if (mob == null) {
			return null;
		}
		BlockPos pos = cage.getBlockPos();
		Vec3 middle = Vec3.atBottomCenterOf(pos);
		Direction towards = Direction.getApproximateNearest(player.getX() - middle.x, 0, player.getZ() - middle.z);
		double away = 0.55 + mob.getBbWidth() / 2;
		for (Direction side : List.of(towards, towards.getClockWise(), towards.getCounterClockWise(), towards.getOpposite(), Direction.UP)) {
			Vec3 spot = side == Direction.UP ? middle.add(0, 1.01, 0) : middle.add(side.getStepX() * away, 0.01, side.getStepZ() * away);
			mob.snapTo(spot.x, spot.y, spot.z, side == Direction.UP ? 0 : side.toYRot(), 0);
			if (!level.noCollision(mob)) {
				continue;
			}
			if (level.getEntity(mob.getUUID()) != null) {
				// A copy of the cage was opened before.
				mob.setUUID(UUID.randomUUID());
			}
			if (!level.addFreshEntity(mob)) {
				return null;
			}
			cage.hold(null);
			level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1.5F, 0.7F);
			return mob;
		}
		return null;
	}
}
