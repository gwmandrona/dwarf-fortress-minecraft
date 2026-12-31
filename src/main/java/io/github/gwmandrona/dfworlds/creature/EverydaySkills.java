package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.guild.Secret;
import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.coin.Market;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.LongStream;
import io.github.gwmandrona.dfworlds.season.Farming;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * The skills of work and travel. Like {@link PlayerSkills}, they leave an untrained player's game as it is in vanilla.
 * Creative players learn none of them. Legendary takes 18,000 experience.
 */
public final class EverydaySkills {
	/** Cooked and prepared food. Leaves out food that can be packed into blocks and unpacked again without end. */
	static final TagKey<Item> MEALS = TagKey.create(Registries.ITEM, CreatureData.id("meals"));

	private static final int ORE = 30;
	private static final int HARDEST_STONE = 10;
	private static final int LOG = 10;
	private static final int CROP = 5;
	private static final int CATCH = 60;
	/** For each point of hunger the food restores. */
	private static final int COOKED_POINT = 2;
	/** Cake is a block, so it has no food value to read. It restores this much. */
	private static final int CAKE_POINTS = 14;
	private static final int INGOT = 15;
	private static final int ANVIL_LEVEL = 30;
	/** On top of what the trade teaches the villager. */
	private static final int TRADE = 10;
	private static final int PROMISE_KEPT = 300;
	private static final int TOWN_RECLAIMED = 500;
	private static final int SOMETHING_NEW_HEARD = 20;
	private static final int TALE_TOLD = 60;
	private static final int SWIM_CHECK_TICKS = 40;
	private static final int CM_PER_BLOCK = 100;

	private static final Codec<WorkedGround> WORKED_CODEC = Codec.unboundedMap(Codec.STRING,
		Codec.LONG_STREAM.xmap(LongStream::toArray, LongStream::of)).xmap(EverydaySkills::readWorked, EverydaySkills::writeWorked);
	private static final AttachmentType<WorkedGround> WORKED =
		AttachmentRegistry.createPersistent(CreatureData.id("worked_ground"), WORKED_CODEC);

	/** The swimming statistic when each player was last checked. */
	private static final Map<ServerPlayer, Integer> SWUM = new WeakHashMap<>();

	private EverydaySkills() {
	}

	static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer worker && learns(worker)) {
				broke(worker, worker.level(), pos, state);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(EverydaySkills::tick));
	}

	public static boolean learns(ServerPlayer player) {
		return CreatureModule.isDfLevel(player.level()) && !player.hasInfiniteMaterials();
	}

	/** A player's bonus, or 0 outside worlds made from an export. */
	private static double bonus(Player player, Skill skill) {
		return player instanceof ServerPlayer known && CreatureModule.isDfLevel(known.level()) ? PlayerSkills.of(known).bonus(skill) : 0;
	}

	private static void broke(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
		ItemStack tool = player.getMainHandItem();
		if (isRipe(state)) {
			PlayerSkills.practice(player, Skill.GROWER, CROP);
			if (player.getRandom().nextDouble() < bonus(player, Skill.GROWER)) {
				oneMore(player, level, pos, state, tool);
			}
			if (Farming.isRich(level, pos)) oneMore(player, level, pos, state, tool);
		} else if (state.is(BlockTags.LOGS)) {
			if (tool.is(ItemTags.AXES) && !isWorked(level, pos)) {
				PlayerSkills.practice(player, Skill.WOOD_CUTTER, LOG);
			}
			// A new tree may grow here.
			setWorked(level, pos, false);
		} else if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			if (tool.is(ItemTags.PICKAXES) && !isWorked(level, pos)) {
				PlayerSkills.practice(player, Skill.MINER, state.is(ConventionalBlockTags.ORES) ? ORE
					: Math.clamp(Math.round(state.getDestroySpeed(level, pos) * 3), 1, HARDEST_STONE));
			}
			if (state.is(ConventionalBlockTags.ORES) && !isWorked(level, pos) && player.hasCorrectToolForDrops(state) && Secrets.works(player, Secret.RICH_VEIN, 5)) oneMore(player, level, pos, state, tool);
			setWorked(level, pos, true);
		}
	}

	private static boolean isRipe(BlockState state) {
		return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)
			|| state.is(Blocks.NETHER_WART) && state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE
			|| state.is(Blocks.COCOA) && state.getValue(CocoaBlock.AGE) == CocoaBlock.MAX_AGE;
	}

	/** Drops one more of what the plant gives, and never just another seed when it gives something better. */
	private static void oneMore(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
		List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, tool);
		drops.stream().filter(drop -> !drop.is(state.getBlock().asItem())).findFirst().or(() -> drops.stream().findFirst())
			.ifPresent(drop -> Block.popResource(level, pos, drop.copyWithCount(1)));
	}

	/** Someone placed a block, so breaking it again teaches nothing. */
	public static void placed(ServerLevel level, BlockPos pos, BlockState state) {
		if (CreatureModule.isDfLevel(level) && (state.is(BlockTags.LOGS) || state.is(BlockTags.MINEABLE_WITH_PICKAXE))) {
			setWorked(level, pos, true);
		}
	}

	/** True for ground that a player dug into, and for blocks they placed. */
	public static boolean isWorked(ServerLevel level, BlockPos pos) {
		WorkedGround worked = level.getChunk(pos).getAttached(WORKED);
		return worked != null && worked.isMarked(pos.getX(), pos.getY(), pos.getZ());
	}

	/** True if a player dug or built anything in this chunk that {@link #isWorked} knows of. */
	public static boolean isAnyWorked(ChunkAccess chunk) {
		WorkedGround worked = chunk.getAttached(WORKED);
		return worked != null && !worked.isEmpty();
	}

	private static void setWorked(ServerLevel level, BlockPos pos, boolean marked) {
		ChunkAccess chunk = level.getChunk(pos);
		WorkedGround worked = chunk.getAttached(WORKED);
		if (worked == null) {
			if (!marked) {
				return;
			}
			worked = new WorkedGround();
		}
		if (marked) {
			worked.mark(pos.getX(), pos.getY(), pos.getZ());
		} else {
			worked.clear(pos.getX(), pos.getY(), pos.getZ());
		}
		// Also tells the chunk that it has something to save.
		chunk.setAttached(WORKED, worked);
	}

	/** @param openWater false in the small pools that automatic fishing uses */
	public static void caught(ServerPlayer player, boolean openWater) {
		if (openWater && learns(player)) {
			PlayerSkills.practice(player, Skill.FISHERMAN, CATCH);
		}
	}

	/** How long until a fish shows interest, in ticks. */
	public static int fishingWait(Player player, int ticks) {
		return (int) Math.round(ticks * (1 - bonus(player, Skill.FISHERMAN)));
	}

	/** A player took food that they cooked or made. */
	public static void cooked(Player player, ItemStack food, int count) {
		if (player instanceof ServerPlayer cook && food.is(MEALS) && learns(cook)) {
			FoodProperties value = food.get(DataComponents.FOOD);
			PlayerSkills.practice(cook, Skill.COOK, count * COOKED_POINT * (value == null ? CAKE_POINTS : value.nutrition()));
		}
	}

	public static FoodProperties meal(Player eater, ItemStack food, FoodProperties value) {
		double bonus = food.is(MEALS) ? bonus(eater, Skill.COOK) : 0;
		return bonus == 0 ? value
			: new FoodProperties(value.nutrition(), (float) (value.saturation() * (1 + bonus)), value.canAlwaysEat());
	}

	/** A player made a weapon, tool or piece of armor of this many bars of metal. */
	public static void smithed(ServerPlayer smith, int bars) {
		PlayerSkills.practice(smith, Skill.METALSMITH, bars * INGOT);
	}

	public static void usedAnvil(Player player, int levels) {
		if (player instanceof ServerPlayer smith && learns(smith)) {
			PlayerSkills.practice(smith, Skill.METALSMITH, levels * ANVIL_LEVEL);
		}
	}

	public static int anvilCost(Player player, int levels) {
		return levels <= 1 ? levels : levels - (int) (levels * bonus(player, Skill.METALSMITH));
	}

	public static void traded(Player player, MerchantOffer offer) {
		Market.traded(player, offer);
		if (player instanceof ServerPlayer trader && learns(trader)) {
			PlayerSkills.practice(trader, Skill.APPRAISER, TRADE + offer.getXp());
		}
	}

	/** Lowers what a villager asks for, after vanilla has worked out its own discounts. */
	public static void discount(Player player, Iterable<MerchantOffer> offers) {
		double bonus = bonus(player, Skill.APPRAISER);
		if (bonus > 0) {
			offers.forEach(offer -> offer.addToSpecialPriceDiff(-(int) (offer.getBaseCostA().getCount() * bonus)));
		}
	}

	public static void keptPromise(ServerPlayer player) {
		persuaded(player, PROMISE_KEPT);
	}

	public static void reclaimedTown(ServerPlayer player) {
		persuaded(player, TOWN_RECLAIMED);
	}

	/** Someone told the player a story or news they did not know. */
	public static void heardSomethingNew(ServerPlayer player) {
		persuaded(player, SOMETHING_NEW_HEARD);
	}

	/** Win or lose, standing up in front of a crowd teaches something. */
	public static void toldTale(ServerPlayer player) {
		persuaded(player, TALE_TOLD);
	}

	private static void persuaded(ServerPlayer player, int amount) {
		if (learns(player)) {
			PlayerSkills.practice(player, Skill.PERSUADER, amount);
		}
	}

	private static void tick(ServerPlayer player) {
		ItemStack tool = player.getMainHandItem();
		PlayerSkills.setBonus(player, Attributes.BLOCK_BREAK_SPEED, CreatureData.id("tool_skill"),
			tool.is(ItemTags.PICKAXES) ? bonus(player, Skill.MINER) : tool.is(ItemTags.AXES) ? bonus(player, Skill.WOOD_CUTTER) : 0,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		PlayerSkills.setBonus(player, Attributes.WATER_MOVEMENT_EFFICIENCY, CreatureData.id("swimmer_skill"), bonus(player, Skill.SWIMMER),
			AttributeModifier.Operation.ADD_VALUE);
		if (player.tickCount % SWIM_CHECK_TICKS == 0) {
			swim(player);
		}
	}

	/** Counts distance, not time, so swimming against a wall teaches nothing. */
	private static void swim(ServerPlayer player) {
		int now = player.getStats().getValue(Stats.CUSTOM.get(Stats.SWIM_ONE_CM));
		Integer before = SWUM.putIfAbsent(player, now);
		if (before == null || now == before) {
			return;
		}
		int blocks = Math.max(0, now - before) / CM_PER_BLOCK;
		// What is left of a block counts next time.
		SWUM.put(player, now < before ? now : before + blocks * CM_PER_BLOCK);
		if (blocks > 0 && learns(player)) {
			PlayerSkills.practice(player, Skill.SWIMMER, blocks);
		}
	}

	private static WorkedGround readWorked(Map<String, long[]> saved) {
		Map<Integer, long[]> sections = new HashMap<>();
		saved.forEach((section, bits) -> sections.put(Integer.valueOf(section), bits));
		return new WorkedGround(sections);
	}

	private static Map<String, long[]> writeWorked(WorkedGround worked) {
		Map<String, long[]> saved = new HashMap<>();
		worked.save().forEach((section, bits) -> saved.put(section.toString(), bits));
		return saved;
	}
}
