package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.lore.Book;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;

/** Books from the world's history as items, and what a player gains from reading them. */
final class Books {
	/** The events a book tells of. Every book of this mod has it. */
	private static final String EVENTS = "dfworlds_events";
	private static final String TEACHES = "dfworlds_teaches";
	/** Vanilla allows no longer title. */
	private static final int LONGEST_TITLE = 32;
	/** How long after opening a slab a player can still say its words. The screen closes before the command comes. */
	private static final int REMEMBERED_TICKS = 6000;

	private record Lesson(int artifactId, long until) {}

	private static final Map<ServerPlayer, Lesson> LESSONS = new WeakHashMap<>();

	private Books() {}

	static void init() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			// The game opens the book by itself.
			if (player instanceof ServerPlayer reader) opened(reader, reader.getItemInHand(hand));
			return InteractionResult.PASS;
		});
	}

	static ItemStack create(Book book) {
		return write(new ItemStack(Items.WRITTEN_BOOK), book);
	}

	/** Puts the text into a book. Its other components stay as they are. */
	static ItemStack write(ItemStack stack, Book book) {
		List<Filterable<Component>> pages = new ArrayList<>();
		for (String page : book.pages()) pages.add(Filterable.passThrough(Component.literal(page)));
		if (book.teaches()) {
			pages.add(Filterable.passThrough(Component.literal("Below this, the words themselves are set down. Whoever says them can never take them back.\n\n")
				.append(Component.literal("[Say the words]").withStyle(style -> style.withColor(ChatFormatting.DARK_RED).withUnderlined(true)
					.withClickEvent(new ClickEvent.RunCommand("/df learn"))))));
		}
		String title = book.title().length() <= LONGEST_TITLE ? book.title() : book.title().substring(0, LONGEST_TITLE - 3).stripTrailing() + "...";
		stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title),
			book.author().isEmpty() ? "unknown hands" : book.author(), 0, List.copyOf(pages), true));
		if (!title.equals(book.title())) {
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(book.title()).withStyle(style -> style.withItalic(false)));
		}
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			tag.putIntArray(EVENTS, book.eventIds().stream().mapToInt(i -> i).toArray());
			if (book.teaches()) tag.putBoolean(TEACHES, true);
		});
		return stack;
	}

	/** Slabs are read like books, but look like what they are. */
	static ItemStack carve(ItemStack stack, Artifact slab) {
		String stone = slab.material().toLowerCase(java.util.Locale.ROOT);
		String model = stone.contains("marble") || stone.contains("chalk") || stone.contains("quartz") ? "quartz_slab"
			: stone.contains("slate") || stone.contains("basalt") || stone.contains("gabbro") || stone.contains("obsidian") || stone.contains("slade") ? "polished_deepslate_slab"
			: stone.contains("sand") ? "smooth_sandstone_slab" : "smooth_stone_slab";
		stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(model));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		return stack;
	}

	/** True for every book this mod has written. */
	static boolean isOurs(ItemStack stack) {
		return tag(stack).copyTag().contains(EVENTS);
	}

	static boolean teaches(ItemStack stack) {
		return tag(stack).copyTag().getBooleanOr(TEACHES, false);
	}

	private static CustomData tag(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
	}

	/** The player looks into a book: what it tells of goes into their journal. */
	static void opened(ServerPlayer player, ItemStack stack) {
		if (!isOurs(stack)) return;
		Progress.did(player, Milestone.READ_BOOK);
		if (teaches(stack)) LESSONS.put(player, new Lesson(Relics.idOf(stack), player.level().getGameTime() + REMEMBERED_TICKS));
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) return;
		StoryData data = StoryData.of(player.level());
		StoryData.Journal journal = data.journal(player.getUUID());
		Teller teller = new Teller(story.history());
		int learned = 0;
		for (int id : tag(stack).copyTag().getIntArray(EVENTS).orElse(new int[0])) {
			HistoricalEvent event = story.world().event(id);
			// The book may come from another world.
			if (event != null && teller.tell(event).isPresent() && journal.knownEvents().add(id)) learned++;
		}
		if (learned == 0) return;
		data.setDirty();
		EverydaySkills.heardSomethingNew(player);
		player.sendOverlayMessage(Component.literal(learned == 1 ? "One new thing for your journal." : learned + " new things for your journal."));
	}

	/** The player says the words from the last page of a slab or book. */
	static void learn(StoryLevel story, ServerPlayer player) {
		Lesson lesson = LESSONS.get(player);
		boolean holds = teaches(player.getItemInHand(InteractionHand.MAIN_HAND)) || teaches(player.getItemInHand(InteractionHand.OFF_HAND));
		if (!holds && (lesson == null || lesson.until() < player.level().getGameTime())) {
			player.sendSystemMessage(Component.literal("You do not know the words. They are said to be written on slabs in the towers of necromancers."));
			return;
		}
		if (!Necromancers.learn(player)) {
			player.sendSystemMessage(Component.literal("You know the secrets of life and death already."));
			return;
		}
		int site = story.placeAt(player.getBlockX(), player.getBlockZ()).map(p -> p.site().id()).orElse(-1);
		StoryData.of(player.level()).add(new Deed(Deed.Kind.LEARNED_SECRETS, lesson == null ? -1 : lesson.artifactId(), site, story.year(), Legends.nameOf(player)));
	}
}
