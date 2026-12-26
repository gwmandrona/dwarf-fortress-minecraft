package io.github.gwmandrona.dfworlds.machine;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

/** All blocks and items of the dwarven machines. Their pictures, models, recipes and names come from tools/make_machines.py. */
public final class Machines {
	private static final List<Item> ITEMS = new ArrayList<>();
	/** Chains that run over a winch. */
	static final net.minecraft.sounds.SoundEvent RATTLE = net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN;

	static final Item MECHANISM = register("mechanism", new Item(new Item.Properties().setId(itemKey("mechanism"))));

	static final Block AXLE = block("axle", AxleBlock::new, wood());
	static final Block GEAR_BOX = block("gear_box", GearBoxBlock::new, wood());
	static final Block WATER_WHEEL = block("water_wheel", WaterWheelBlock::new, wood());
	static final Block WINDMILL = block("windmill", WindmillBlock::new, wood());
	static final Block SCREW_PUMP = block("screw_pump", PumpBlock::new, iron());
	static final Block SCREW = part("pump_screw", ScrewBlock::new, iron());
	static final Block MILLSTONE = block("millstone", MillstoneBlock::new, stone());
	static final Block FLOODGATE = block("floodgate", FloodgateBlock::new, stone());
	static final Block GATE_SECTION = part("gate_section", GateSectionBlock::new, iron());
	static final Block DRAWBRIDGE = block("drawbridge", DrawbridgeBlock::new, stone());
	static final Block BRIDGE_SECTION = part("bridge_section", BridgeSectionBlock::new, iron());
	static final Block STONE_TRAP = block("stone_fall_trap", StoneTrapBlock::new, stone());
	static final Block WEAPON_TRAP = block("weapon_trap", WeaponTrapBlock::new, stone());
	static final Block SPIKES = block("floor_spikes", SpikesBlock::new, stone());
	static final Block PLATE = block("dwarven_pressure_plate", PlateBlock::new, stone());
	static final Block ALARM = block("siege_alarm", AlarmBlock::new, iron());
	static final Block HAUL_STOP = block("hauling_stop", HaulStopBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.DETECTOR_RAIL));

	/** For everything that a player's game draws in motion. */
	public static final BlockEntityType<SourceBlockEntity> SOURCE = entity("power_source", SourceBlockEntity::new, WATER_WHEEL, WINDMILL);
	static final BlockEntityType<PumpBlockEntity> PUMP_ENTITY = entity("screw_pump", PumpBlockEntity::new, SCREW_PUMP);
	static final BlockEntityType<MillstoneBlockEntity> MILLSTONE_ENTITY = entity("millstone", MillstoneBlockEntity::new, MILLSTONE);
	static final BlockEntityType<TrapBlockEntity> TRAP = entity("trap", TrapBlockEntity::new, STONE_TRAP, WEAPON_TRAP);
	static final BlockEntityType<HaulStopBlockEntity> HAUL_STOP_ENTITY = entity("hauling_stop", HaulStopBlockEntity::new, HAUL_STOP);

	private Machines() {
	}

	private static BlockBehaviour.Properties solid(BlockBehaviour.Properties properties) {
		// Without forceSolidOn, water would wash away whatever is thin.
		return properties.noOcclusion().forceSolidOn().pushReaction(PushReaction.IMMOVEABLE);
	}

	private static BlockBehaviour.Properties wood() {
		return solid(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS));
	}

	private static BlockBehaviour.Properties stone() {
		return solid(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS));
	}

	private static BlockBehaviour.Properties iron() {
		return solid(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS)).explosionResistance(12);
	}

	private static ResourceKey<Item> itemKey(String name) {
		return ResourceKey.create(Registries.ITEM, id(name));
	}

	private static Item register(String name, Item item) {
		ITEMS.add(item);
		return Registry.register(BuiltInRegistries.ITEM, itemKey(name), item);
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		Block block = part(name, factory, properties);
		BlockItem item = new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(itemKey(name)));
		item.registerBlocks(Item.BY_BLOCK, item);
		register(name, item);
		return block;
	}

	/** What a machine puts there by itself, so nobody can carry it. */
	private static Block part(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		return Blocks.register(ResourceKey.create(Registries.BLOCK, id(name)), factory, properties);
	}

	private static <T extends BlockEntity> BlockEntityType<T> entity(String name, FabricBlockEntityTypeBuilder.Factory<T> factory, Block... blocks) {
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id(name), FabricBlockEntityTypeBuilder.create(factory, blocks).build());
	}

	/** Those of these blocks that do something when a signal reaches them. */
	static boolean takesSignals(Block block) {
		return block == GEAR_BOX || block == SCREW_PUMP || block == FLOODGATE || block == DRAWBRIDGE || block == SPIKES || block == HAUL_STOP;
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(tab -> ITEMS.forEach(tab::accept));
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}
}
