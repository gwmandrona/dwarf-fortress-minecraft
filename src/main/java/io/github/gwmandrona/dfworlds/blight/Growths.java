package io.github.gwmandrona.dfworlds.blight;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.NightSpawner;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.function.Function;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What people go to cursed lands for, and what they wear there. Sliver barbs only sprout after the land has shown what it can
 * do, and gutter cruor is made of them. Pictures, names and recipes come from tools/make_blight.py.
 */
public final class Growths {
	/** Ticks that gutter cruor lasts. */
	static final int CRUOR = 3600;
	private static final int HOOD_LASTS = 240;
	/** How far from a player barbs sprout, how many at most, and how often a spot is tried. */
	private static final int NEAR = 5, FAR = 18, MOST = 3, TRIES = 16;

	/** Those that sprouted by themselves wither when nobody picks them. */
	private static final class Barb extends VegetationBlock {
		private static final BooleanProperty WILD = BooleanProperty.create("wild");
		private static final VoxelShape SHAPE = Block.column(10, 0, 13);
		private static final int WITHER_ODDS = 12;

		private Barb(BlockBehaviour.Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(WILD, false));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(WILD); }

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

		@Override
		protected boolean mayPlaceOn(BlockState ground, BlockGetter level, BlockPos pos) { return isSoil(ground); }

		@Override
		protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
			if (state.getValue(WILD) && random.nextInt(WITHER_ODDS) == 0) level.removeBlock(pos, false);
		}
	}

	/** Whoever drinks it smells like the dead. */
	private static final class Cruor extends Item {
		private Cruor(Item.Properties properties) { super(properties); }

		@Override
		public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity drinker) {
			if (drinker instanceof ServerPlayer player) {
				player.setAttached(PASSES, level.getGameTime() + CRUOR);
				((ServerLevel) level).getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32), mob -> mob.getTarget() == player && !mob.canAttack(player)).forEach(mob -> mob.setTarget(null));
			}
			return super.finishUsingItem(stack, level, drinker);
		}
	}

	/** Game time until which the dead take a player for one of their own. */
	private static final AttachmentType<Long> PASSES = AttachmentRegistry.createPersistent(id("passes_for_dead"), Codec.LONG);

	static final Block BARB = Blocks.register(ResourceKey.create(Registries.BLOCK, id("sliver_barb")), Barb::new,
		BlockBehaviour.Properties.ofFullCopy(Blocks.WITHER_ROSE).lightLevel(state -> 5).randomTicks());
	public static final Item SLIVER_BARB = register("sliver_barb", p -> new BlockItem(BARB, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item GUTTER_CRUOR = register("gutter_cruor", Cruor::new, new Item.Properties().stacksTo(16).component(DataComponents.CONSUMABLE, Consumables.DEFAULT_DRINK).usingConvertsTo(Items.GLASS_BOTTLE)
		.component(DataComponents.LORE, lore("For 3 minutes, the dead take you", "for one of their own.")));
	public static final Item HOOD = register("waxed_hood", Item::new, new Item.Properties().durability(HOOD_LASTS).repairable(Items.HONEYCOMB)
		.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setEquipSound(SoundEvents.ARMOR_EQUIP_LEATHER).setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, id("waxed"))).setDamageOnHurt(false).build())
		.component(DataComponents.LORE, lore("Keeps cursed rain and clouds", "off your skin.")));

	static {
		((BlockItem) SLIVER_BARB).registerBlocks(Item.BY_BLOCK, SLIVER_BARB);
	}

	private Growths() {
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> tab.accept(SLIVER_BARB));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(tab -> tab.accept(GUTTER_CRUOR));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(tab -> tab.accept(HOOD));
	}

	private static Item register(String name, Function<Item.Properties, Item> maker, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, maker.apply(properties.setId(key)));
	}

	private static ItemLore lore(String... lines) {
		return new ItemLore(java.util.Arrays.stream(lines).map(line -> (Component) Component.literal(line).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY))).toList());
	}

	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	/** True for a player whom the dead take for one of their own. */
	public static boolean passesForDead(LivingEntity who) { return passesFor(who) > 0; }

	/** Ticks until the dead notice, or 0. */
	static long passesFor(LivingEntity who) {
		Long until = who instanceof ServerPlayer player ? player.getAttached(PASSES) : null;
		return until == null ? 0 : Math.clamp(until - who.level().getGameTime(), 0, CRUOR);
	}

	/** Earth, sand and the like, which nobody has worked on. */
	static boolean isSoil(BlockState ground) {
		return !ground.is(Blocks.FARMLAND) && (ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.MYCELIUM) || ground.is(Blocks.PODZOL) || ground.is(Blocks.SOUL_SAND)
			|| ground.is(Blocks.SOUL_SOIL) || ground.is(Blocks.MUD) || ground.is(Blocks.GRAVEL) || ground.is(BlockTags.TERRACOTTA)) && !Landscape.isMadeByPeople(ground);
	}

	/** Has barbs come up around a player, but never where somebody lives. @return how many */
	static int sprout(ServerLevel level, ServerPlayer player) {
		if (Landscape.isSettled(level, player.blockPosition(), 12)) return 0;
		int grown = 0;
		for (int i = 0; i < TRIES && grown < MOST; i++) {
			BlockPos pos = NightSpawner.ground(level, player.blockPosition(), level.getRandom().nextDouble() * Math.PI * 2, NEAR + level.getRandom().nextInt(FAR - NEAR)).orElse(null);
			// Snow and grass give way, but nothing else does.
			if (pos == null || !(level.getBlockState(pos).isAir() || level.getBlockState(pos).is(Blocks.SHORT_GRASS) || level.getBlockState(pos).is(Blocks.SHORT_DRY_GRASS)) || !isSoil(level.getBlockState(pos.below()))) continue;
			level.setBlockAndUpdate(pos, BARB.defaultBlockState().setValue(Barb.WILD, true));
			grown++;
		}
		return grown;
	}
}
