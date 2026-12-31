package io.github.gwmandrona.dfworlds.kitchen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** What is in a cask, and since when. A cask that somebody picks up keeps all of it. */
final class CaskBlockEntity extends BlockEntity {
	static final int LEAST = 4, MOST = 8;
	private static final int CHECK = 200, DIM = 7, POINT = 5;
	private static final long OPEN = Long.MIN_VALUE;

	/**
	 * @param pieces how much went in, and later how many bottles are left
	 * @param since   when it was closed, by the clock of the world, or {@link #OPEN}. Later if it lay somewhere that did it no good.
	 * @param checked when somebody last looked where it lies
	 */
	record Content(Liquor liquor, int pieces, String taste, long since, long checked, String label) implements TooltipProvider {
		private static final Codec<Content> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codecs.named(Liquor.class).fieldOf("liquor").forGetter(Content::liquor),
			Codec.INT.fieldOf("pieces").forGetter(Content::pieces),
			Codec.STRING.optionalFieldOf("taste", "").forGetter(Content::taste),
			Codec.LONG.optionalFieldOf("since", OPEN).forGetter(Content::since),
			Codec.LONG.optionalFieldOf("checked", OPEN).forGetter(Content::checked),
			Codec.STRING.optionalFieldOf("label", "").forGetter(Content::label)
		).apply(i, Content::new));

		boolean isSealed() { return since != OPEN; }

		@Override
		public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
			lines.accept(Component.literal(liquor.title() + ", " + pieces + (isSealed() ? " bottles" : " of " + MOST)).withStyle(ChatFormatting.GOLD));
			if (!label.isEmpty()) lines.accept(Component.literal(label).withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	static final DataComponentType<Content> CONTENT = DataComponentType.<Content>builder().persistent(Content.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Content.CODEC)).build();

	/** Null if it is empty. */
	private Content content;

	CaskBlockEntity(BlockPos pos, BlockState state) { super(Cookery.CASK_ENTITY, pos, state); }

	Content content() { return content; }

	static boolean isSealed(ItemStack cask) { return cask.has(CONTENT) && cask.get(CONTENT).isSealed(); }

	/** True for whatever goes into some cask, and for what a drink goes into. */
	static boolean isOfUse(ItemStack held) { return held.is(Items.WATER_BUCKET) || held.is(Items.GLASS_BOTTLE) || !held.isEmpty() && Liquor.from(Cookery.nameOf(held)) != null || isTaste(held); }

	private static boolean isTaste(ItemStack held) {
		Ingredient part = Cookery.ingredientOf(held);
		return part != null && (part.fare() == Fare.FRUIT || part.fare() == Fare.SWEET || part.fare() == Fare.SPICE);
	}

	void set(Content next) {
		content = next;
		setChanged();
		boolean sealed = next != null && next.isSealed();
		if (level != null && getBlockState().getValue(CaskBlock.SEALED) != sealed) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(CaskBlock.SEALED, sealed));
	}

	/** Cool, dark and under the ground, or at least under a roof. */
	boolean isCellar() {
		for (Direction side : Direction.values()) {
			BlockPos next = worldPosition.relative(side);
			if (level.getBrightness(LightLayer.SKY, next) > 0 || level.getBrightness(LightLayer.BLOCK, next) > DIM) return false;
		}
		return true;
	}

	/** Without a cellar, nothing gets better than mellow. Once there is one, it goes on from there. Also makes up for the time that nobody was near. */
	private void settle(ServerLevel level) {
		if (content == null || !content.isSealed()) return;
		long now = Cookery.clock(level), age = Math.max(0, now - content.since);
		if (age > Age.MELLOW.from() && !isCellar()) age = Math.clamp(content.checked - content.since, Age.MELLOW.from(), age);
		if (now == content.checked && now - age == content.since) return;
		content = new Content(content.liquor, content.pieces, content.taste, now - age, now, content.label);
		setChanged();
	}

	void tick(ServerLevel level) {
		if ((level.getGameTime() + worldPosition.asLong()) % CHECK == 0) settle(level);
	}

	/** Null while it is open or still ferments. */
	Age age(ServerLevel level) {
		settle(level);
		return content == null || !content.isSealed() ? null : Age.of(Cookery.clock(level) - content.since);
	}

	private void say(ServerPlayer player, String words, SoundEvent sound) {
		player.sendOverlayMessage(Component.literal(words));
		if (sound != null) player.level().playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.8F, 1);
	}

	/** Someone clicks it with something that could go in, or with a bottle. */
	void use(ServerPlayer player, ItemStack held) {
		if (held.is(Items.GLASS_BOTTLE)) {
			draw(player, held);
		} else if (content != null && content.isSealed()) {
			look(player);
		} else if (held.is(Items.WATER_BUCKET)) {
			if (content == null || content.pieces < LEAST) {
				say(player, "Put at least " + LEAST + " of one crop in first.", null);
				return;
			}
			set(new Content(content.liquor, content.pieces, content.taste, Cookery.clock(player.level()), Cookery.clock(player.level()), label(player)));
			player.setItemInHand(player.getMainHandItem() == held ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND, player.hasInfiniteMaterials() ? held : new ItemStack(Items.BUCKET));
			say(player, "You close the cask. In half a day it will be " + content.liquor.title() + ".", SoundEvents.BARREL_CLOSE);
		} else {
			fill(player, held);
		}
	}

	private void fill(ServerPlayer player, ItemStack held) {
		Liquor liquor = Liquor.from(Cookery.nameOf(held));
		if (liquor != null && (content == null || content.liquor == liquor)) {
			int before = content == null ? 0 : content.pieces, more = Math.min(held.getCount(), MOST - before);
			if (more <= 0) {
				say(player, "It is full. Add a bucket of water.", null);
				return;
			}
			ItemStackTemplate stays = held.getItem().getCraftingRemainder();
			if (stays != null && !player.hasInfiniteMaterials()) Stove.give(player, stays.create().copyWithCount(more));
			held.consume(more, player);
			set(new Content(liquor, before + more, content == null ? "" : content.taste, OPEN, OPEN, ""));
			say(player, liquor.title() + ": " + content.pieces + " of " + MOST + ". " + (content.pieces < LEAST ? "It takes at least " + LEAST + "." : "Now a bucket of water, or something for the taste."), SoundEvents.COMPOSTER_FILL);
		} else if (content == null) {
			say(player, "Nothing to drink comes of that.", null);
		} else if (!isTaste(held)) {
			say(player, "That does not go with " + content.liquor.title() + ".", null);
		} else if (!content.taste.isEmpty()) {
			say(player, "One taste is enough.", null);
		} else {
			String taste = Cookery.nameOf(held);
			ItemStackTemplate stays = held.getItem().getCraftingRemainder();
			if (stays != null && !player.hasInfiniteMaterials()) Stove.give(player, stays.create());
			held.consume(1, player);
			set(new Content(content.liquor, content.pieces, taste, OPEN, OPEN, ""));
			say(player, content.liquor.title() + " with " + Ingredient.of(taste).word() + ". Now a bucket of water.", SoundEvents.COMPOSTER_FILL);
		}
	}

	private void draw(ServerPlayer player, ItemStack bottles) {
		Age age = age(player.level());
		if (age == null) {
			look(player);
			return;
		}
		Pour pour = new Pour(content.liquor, age, content.taste, content.label, Cookery.skill(player));
		bottles.consume(1, player);
		Stove.give(player, Cookery.bottle(pour, 1));
		if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.COOK, POINT * (age.ordinal() + 1));
		if (age.compareTo(Age.OLD) >= 0) Progress.did(player, Milestone.AGED_DRINK);
		int left = content.pieces - 1;
		String title = pour.title();
		set(left == 0 ? null : new Content(content.liquor, left, content.taste, content.since, content.checked, content.label));
		say(player, title + ". " + (left == 0 ? "That was the last of it." : left + " left."), SoundEvents.BOTTLE_FILL);
	}

	/** Says how it is going, and gives back what is in an open cask to whoever crouches. */
	void look(ServerPlayer player) {
		if (content == null) {
			say(player, "It is empty. Put in " + LEAST + " to " + MOST + " of one crop, then a bucket of water.", null);
		} else if (!content.isSealed()) {
			if (player.isShiftKeyDown() && Ingredient.of(content.liquor.base()) != Ingredient.of("honey_bottle")) {
				Stove.give(player, io.github.gwmandrona.dfworlds.alchemy.Alchemy.stackOf(content.liquor.base()).copyWithCount(content.pieces));
				set(null);
				return;
			}
			say(player, content.pieces + " of " + MOST + " for " + content.liquor.title() + ". " + (content.pieces < LEAST ? "It takes at least " + LEAST + "." : "Now a bucket of water."), null);
		} else {
			Age age = age(player.level());
			long passed = Cookery.clock(player.level()) - content.since;
			Age next = age == null ? Age.YOUNG : age.next();
			String soon = next == null ? "" : next == Age.OLD && !isCellar() ? " It gets no better here. It wants a dark cellar." : " " + next.title() + " in " + time(next.from() - passed) + ".";
			say(player, (age == null ? content.liquor.title() + " still ferments." : age.title() + " " + content.liquor.title() + ", " + content.pieces + (content.pieces == 1 ? " bottle." : " bottles.")) + soon, SoundEvents.BARREL_OPEN);
		}
	}

	private static String time(long ticks) {
		double days = ticks / (double) Age.DAY;
		return days >= 1.5 ? Math.round(days) + " days" : days >= 0.75 ? "a day" : days >= 0.25 ? "half a day" : "a few hours";
	}

	private String label(ServerPlayer player) {
		ServerLevel level = player.level();
		StoryLevel story = Cookery.storyOf(level);
		String where = story == null ? "" : story.placeAt(worldPosition.getX(), worldPosition.getZ()).map(p -> " in " + Names.title(p.site().name())).orElse("");
		return "Laid down by " + player.getName().getString() + where + StoryModule.moment(level).map(m -> " in the year " + m.year()).orElse("");
	}

	@Override
	protected void applyImplicitComponents(DataComponentGetter from) {
		super.applyImplicitComponents(from);
		content = from.get(CONTENT);
	}

	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder to) {
		super.collectImplicitComponents(to);
		if (content != null) to.set(CONTENT, content);
	}

	@Override
	public void removeComponentsFromTag(ValueOutput output) { output.discard("content"); }

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		content = input.read("content", Content.CODEC).orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("content", Content.CODEC, content);
	}
}
