package io.github.gwmandrona.dfworlds.fighting;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A style as its founder wrote it down. It teaches as much as a master, and asks for nothing but practice. */
public final class ManualItem extends Item {
	/** Whose style it is. */
	private static final DataComponentType<Integer> FOUNDER = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Fighting.id("style"),
		DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	private static final DataComponentType<List<String>> ABOUT = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Fighting.id("style_about"),
		DataComponentType.<List<String>>builder().persistent(Codec.STRING.listOf()).networkSynchronized(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list())).build());
	public static final Item MANUAL = register();

	private ManualItem(Item.Properties properties) {
		super(properties);
	}

	private static Item register() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Fighting.id("fighting_manual"));
		return Registry.register(BuiltInRegistries.ITEM, key, new ManualItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).setId(key)));
	}

	static void init() {
		// The fields above do it.
	}

	static ItemStack of(ServerLevel level, School school) {
		ItemStack stack = new ItemStack(MANUAL);
		String founder = StoryModule.storyOf(level).map(story -> Names.title(story.history().figureName(school.founder()))).orElse("somebody");
		stack.set(FOUNDER, school.founder());
		stack.set(ABOUT, List.of(school.title(), "A style for " + school.weapon().plural() + ", by " + founder, "Teaches " + school.first().title() + ", " + school.stance().title() + " and " + school.second().title()));
		return stack;
	}

	/** Some manual of this world, more often of a style that nobody teaches any more. Empty if the world has no styles. */
	public static ItemStack any(ServerLevel level, Random random) {
		List<School> all = Fighting.schools(level).all();
		if (all.isEmpty()) {
			return ItemStack.EMPTY;
		}
		List<School> lost = all.stream().filter(school -> Masters.of(level, school).isEmpty()).toList();
		List<School> from = lost.isEmpty() || random.nextInt(4) == 0 ? all : lost;
		return of(level, from.get(random.nextInt(from.size())));
	}

	/** For chests: a manual once in a while, and mostly nothing. */
	public static List<ItemStack> perhaps(ServerLevel level, Random random, int oneIn) {
		List<ItemStack> found = new ArrayList<>();
		if (random.nextInt(oneIn) == 0) {
			ItemStack manual = any(level, random);
			if (!manual.isEmpty()) {
				found.add(manual);
			}
		}
		return found;
	}

	@Override
	public Component getName(ItemStack stack) {
		List<String> about = stack.getOrDefault(ABOUT, List.<String>of());
		return about.isEmpty() ? super.getName(stack) : Component.literal("Manual of " + about.getFirst().replaceFirst("^The", "the"));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		stack.getOrDefault(ABOUT, List.<String>of()).stream().skip(1).forEach(line -> lines.accept(Component.literal(line).withStyle(ChatFormatting.GRAY)));
		lines.accept(Component.literal("Use it to study").withStyle(ChatFormatting.DARK_AQUA));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer reader)) {
			return InteractionResult.SUCCESS;
		}
		Integer founder = player.getItemInHand(hand).get(FOUNDER);
		Optional<School> known = founder == null ? Optional.empty() : Fighting.schools(reader.level()).of(founder);
		if (known.isEmpty()) {
			reader.sendOverlayMessage(Component.literal("You cannot make sense of these drawings."));
			return InteractionResult.SUCCESS;
		}
		School school = known.get();
		Training training = Fighting.of(reader);
		int left = training.practiceLeft(school);
		if (training.pupil(school.founder()).lessons() >= School.LESSONS) {
			reader.sendOverlayMessage(Component.literal("You know everything in it. Somebody else may want it."));
		} else if (left > 0) {
			reader.sendOverlayMessage(Component.literal("The next pages make no sense yet. Use " + school.first().title() + " " + (left == 1 ? "once" : left + " times") + " more in a fight."));
		} else {
			Masters.teach(reader, school);
			reader.level().playSound(null, reader.blockPosition(), SoundEvents.BOOK_PAGE_TURN, reader.getSoundSource(), 1, 1);
			reader.getCooldowns().addCooldown(player.getItemInHand(hand), 40);
		}
		return InteractionResult.SUCCESS;
	}
}
