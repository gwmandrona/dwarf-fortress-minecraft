package io.github.gwmandrona.dfworlds.embark;

import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;

/** Puts a new character into the world with everything they chose. */
final class Arrival {
	/** What everyone grows up hearing about their own town. */
	private static final int STORIES = 3;
	/** South of the middle of a town: on its square, or before the gate of one inside a mountain. */
	private static final int SQUARE = 4;
	private static final int BEFORE_THE_GATE = 9;
	private static final int SEARCH = 12;

	private Arrival() {
	}

	/** Brings the character home, where they are known and know a few stories. */
	static void settle(ServerPlayer player, StoryLevel story, StoryLevel.PlacedSite home, Map<Integer, Integer> impressions) {
		ServerLevel level = player.level();
		Standing.begin(player, impressions);
		StoryData data = StoryData.of(level);
		new Teller(story.history()).memories(home.site(), STORIES).forEach(e -> data.journal(player.getUUID()).knownEvents().add(e.id()));
		data.setDirty();

		BlockPos pos = spotIn(level, story, home);
		// The middle of town is to the north.
		player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 180, 0, true);
		// A bed replaces this, as it would the world's own starting point.
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), pos, 180, 0), true), false);
	}

	/** Open ground near the middle of the town, never a roof or water if there is anything better. */
	static BlockPos spotIn(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite home) {
		int x = home.centerX(), z = home.centerZ() + (home.plan().underground() ? BEFORE_THE_GATE : SQUARE);
		for (int reach = 0; reach <= SEARCH; reach++) {
			for (int dz = reach; dz >= -reach; dz--) {
				for (int dx = -reach; dx <= reach; dx++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) == reach) {
						BlockPos pos = top(level, x + dx, z + dz);
						if (Math.abs(pos.getY() - 1 - story.ground().at(pos.getX(), pos.getZ())) <= 1 && canStand(level, pos)) {
							return pos;
						}
					}
				}
			}
		}
		return top(level, x, z);
	}

	private static BlockPos top(ServerLevel level, int x, int z) {
		// Asking for the chunk makes sure that it exists, town and all.
		return new BlockPos(x, level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1, z);
	}

	private static boolean canStand(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) && isFree(level, pos) && isFree(level, pos.above());
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
	}

	static void equip(ServerPlayer player, Loadout loadout) {
		PlayerSkills.begin(player, loadout.skills());
		loadout.goods().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
			for (int i = 0; i < entry.getValue(); i++) {
				switch (entry.getKey()) {
					case DOG -> bring(player, EntityTypes.WOLF);
					case CAT -> bring(player, EntityTypes.CAT);
					default -> give(player, item(entry.getKey()));
				}
			}
		});
	}

	static ItemStack item(Good good) {
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(good.item())), good.count());
		if (!good.title().isEmpty()) {
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(good.title()));
		}
		return stack;
	}

	/** Armor is worn and a shield is held, unless something is there already. */
	private static void give(ServerPlayer player, ItemStack stack) {
		Equippable wearable = stack.get(DataComponents.EQUIPPABLE);
		EquipmentSlot slot = stack.is(Items.SHIELD) ? EquipmentSlot.OFFHAND
			: wearable != null && wearable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? wearable.slot() : null;
		if (slot != null && player.getItemBySlot(slot).isEmpty()) {
			player.setItemSlot(slot, stack);
		} else if (!player.addItem(stack)) {
			player.spawnAtLocation(player.level(), stack);
		}
	}

	private static void bring(ServerPlayer player, EntityType<? extends TamableAnimal> type) {
		TamableAnimal animal = type.create(player.level(), null, player.blockPosition(), EntitySpawnReason.EVENT, false, false);
		if (animal != null) {
			animal.setAge(0);
			animal.tame(player);
			player.level().addFreshEntity(animal);
		}
	}
}
