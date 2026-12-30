package io.github.gwmandrona.dfworlds.guide;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.LecternBlock;

/**
 * The {@link Guide} as an item: a written book with a mark on it, so that players without the mod can own and read it too.
 * It has no pages until somebody needs them, which keeps it small. The mod's own screen shows the guide without them.
 */
public final class GuideBook {
	private static final String MARK = "dfworlds_guide";
	/** Public for tests. */
	public static final AttachmentType<Boolean> WAS_GIVEN = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "was_given_guide"), builder -> builder.persistent(Codec.BOOL).copyOnDeath());

	private GuideBook() {
	}

	/** Called once when the mod starts. */
	public static void init() {
		Progress.init();
		UseItemCallback.EVENT.register((user, level, hand) -> {
			ItemStack held = user.getItemInHand(hand);
			if (!(user instanceof ServerPlayer player) || !isGuide(held)) {
				return InteractionResult.PASS;
			}
			if (ServerPlayNetworking.canSend(player, EmbarkPayloads.Offer.TYPE)) {
				// Their own game has opened it already.
				return InteractionResult.SUCCESS;
			}
			write(held);
			player.containerMenu.broadcastChanges();
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((user, level, hand, hit) -> {
			if (user instanceof ServerPlayer && level.getBlockState(hit.getBlockPos()).getBlock() instanceof LecternBlock && isGuide(user.getItemInHand(hand))) {
				write(user.getItemInHand(hand));
			}
			return InteractionResult.PASS;
		});
	}

	public static boolean isGuide(ItemStack stack) {
		return stack.is(Items.WRITTEN_BOOK) && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr(MARK, false);
	}

	/** The same as what the recipe {@code guide.json} makes. Public for tests. */
	public static ItemStack create() {
		ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
		stack.set(DataComponents.WRITTEN_BOOK_CONTENT, content(List.of()));
		stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("knowledge_book"));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(MARK, true));
		return stack;
	}

	/** Writes down the text as it is now. An old book may have an older one. */
	private static void write(ItemStack guide) {
		guide.set(DataComponents.WRITTEN_BOOK_CONTENT, content(Guide.book().shortBook().leaves().stream()
			.map(leaf -> Filterable.<Component>passThrough(page(leaf))).toList()));
	}

	private static Component page(ShortBook.Leaf leaf) {
		if (leaf.entries().isEmpty()) {
			return Component.literal(leaf.text());
		}
		MutableComponent page = Component.empty().append(Component.literal(leaf.text()).withStyle(ChatFormatting.BOLD)).append("\n");
		for (ShortBook.Entry entry : leaf.entries()) {
			page.append("\n").append(Component.literal(entry.title()).withStyle(style -> style.withColor(ChatFormatting.DARK_BLUE)
				.withClickEvent(new ClickEvent.ChangePage(entry.leaf()))));
		}
		return page;
	}

	private static WrittenBookContent content(List<Filterable<Component>> pages) {
		return new WrittenBookContent(Filterable.passThrough("The Adventurer's Guide"), "those who came before", 0, pages, true);
	}

	/** Gives a new character their guide, on top of the goods they chose. Nobody gets a second one. */
	public static void give(ServerPlayer player) {
		if (player.setAttached(WAS_GIVEN, true) == null) {
			ItemStack guide = create();
			if (!player.addItem(guide)) {
				player.spawnAtLocation(player.level(), guide);
			}
		}
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(WAS_GIVEN);
		Progress.forget(player);
	}

	/** For characters from before there was a guide, and players without the mod. */
	public static void catchUp(ServerPlayer player) {
		if (player.hasAttached(WAS_GIVEN) || !CreatureModule.isDfLevel(player.level())) {
			return;
		}
		player.setAttached(WAS_GIVEN, true);
		player.sendSystemMessage(Component.literal(player.addItem(create())
			? "You now carry The Adventurer's Guide, a book about how things work here. Use it to read it."
			: "There is a guide book now, but your hands are full. Craft one from a log and a plank."));
	}
}
