package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** What is in a pot, how far it is, and what came out. */
final class PotBlockEntity extends BlockEntity {
	static final double REACH = 8;
	/** Ten seconds, whatever it is. */
	static final int WORK = 200;
	private static final int SHOW_TICKS = 4, POINT = 2;
	private static final double ONE_MORE = 0.5;

	private final List<ItemStack> parts = new ArrayList<>();
	private ItemStack made = ItemStack.EMPTY;
	/** 0 unless it cooks. */
	private int work;
	private UUID cook = new UUID(0, 0);
	private String word = "";
	private final Set<ServerPlayer> watchers = new HashSet<>();

	PotBlockEntity(BlockPos pos, BlockState state) { super(Cookery.POT_ENTITY, pos, state); }

	List<ItemStack> parts() { return parts; }
	ItemStack made() { return made; }
	boolean isLit() { return work > 0; }
	float progress() { return work / (float) WORK; }
	String word() { return word; }
	List<Ingredient> ingredients() { return parts.stream().map(Cookery::ingredientOf).toList(); }

	void watch(ServerPlayer player) { watchers.add(player); }
	void leave(ServerPlayer player) { watchers.remove(player); }

	void say(String words) {
		word = words;
		setChanged();
		show();
	}

	private void show() {
		watchers.removeIf(player -> player.hasDisconnected() || player.isRemoved() || !Stove.isNear(player, this));
		watchers.forEach(player -> Stove.show(player, this));
	}

	/** Puts one of these in. @return why not, or null */
	String put(ItemStack stack) {
		if (isLit()) return "Not while it cooks.";
		if (Cookery.ingredientOf(stack) == null) return "Nobody cooks with that.";
		if (parts.size() >= Kitchen.MOST) return "The pot is full.";
		parts.add(stack.split(1));
		say("");
		return null;
	}

	ItemStack takeOut(int at) {
		if (isLit() || at < 0 || at >= parts.size()) return ItemStack.EMPTY;
		ItemStack out = parts.remove(at);
		say("");
		return out;
	}

	ItemStack collect() {
		ItemStack out = made;
		made = ItemStack.EMPTY;
		say("");
		return out;
	}

	void light(ServerPlayer player) {
		if (isLit()) return;
		if (!made.isEmpty()) {
			say("Take out what is done first.");
		} else if (parts.size() < Kitchen.LEAST) {
			say("It takes at least two things.");
		} else {
			work = 1;
			cook = player.getUUID();
			setLit(true);
			level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
			say("");
		}
	}

	private void setLit(boolean on) {
		if (getBlockState().getValue(PotBlock.LIT) != on) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(PotBlock.LIT, on));
	}

	void tick(ServerLevel level) {
		if (!isLit()) return;
		if (++work > WORK) finish(level);
		else if (work % SHOW_TICKS == 0) show();
		setChanged();
	}

	/** What a player knows, what every people knows, and what the town around it is famous for. */
	private Recipe find(ServerLevel level, ServerPlayer player) {
		List<Recipe> all = new ArrayList<>(Recipe.KNOWN);
		if (player != null) all.addAll(Cookbook.of(player));
		StoryLevel story = Cookery.storyOf(level);
		if (story != null) story.placeAt(worldPosition.getX(), worldPosition.getZ()).ifPresent(place -> all.add(Cookery.dishOf(level, place, Goods.peopleOf(story.history(), place.site()))));
		return Kitchen.find(ingredients(), all);
	}

	private void finish(ServerLevel level) {
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(cook);
		List<Ingredient> ingredients = ingredients();
		Recipe recipe = find(level, player);
		Dish dish = recipe == null ? Kitchen.improvise(ingredients) : recipe.dish(ingredients);
		int servings = parts.size() + (player != null && Cookery.share(player) >= ONE_MORE ? 1 : 0);
		made = Cookery.plate(dish, Cookery.clock(level) / Freshness.QUARTER, player == null ? 0 : Cookery.skill(player), player == null ? "" : player.getName().getString(), servings);
		// Buckets and bottles come back.
		for (ItemStack part : parts) {
			ItemStackTemplate stays = part.getItem().getCraftingRemainder();
			if (stays == null) continue;
			if (player != null) Stove.give(player, stays.create());
			else Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stays.create());
		}
		parts.clear();
		work = 0;
		setLit(false);
		level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8F, 0.8F);
		if (player != null) {
			if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.COOK, servings * dish.filling() * POINT);
			Progress.did(player, Milestone.COOKED);
			if (recipe != null) Cookbook.learn(player, recipe, "You found out how to make something");
		}
		say("Done: " + dish.title() + ".");
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		for (ItemStack stack : parts) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
		Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), made);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		parts.clear();
		input.read("parts", ItemStack.CODEC.listOf()).orElse(List.of()).stream().filter(s -> Objects.nonNull(Cookery.ingredientOf(s))).forEach(parts::add);
		made = input.read("made", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		work = parts.size() < Kitchen.LEAST ? 0 : input.getIntOr("work", 0);
		cook = input.read("cook", UUIDUtil.CODEC).orElse(new UUID(0, 0));
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.store("parts", ItemStack.CODEC.listOf(), parts);
		output.store("made", ItemStack.OPTIONAL_CODEC, made);
		output.putInt("work", work);
		output.store("cook", UUIDUtil.CODEC, cook);
	}
}
