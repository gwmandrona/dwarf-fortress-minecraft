package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Crime;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;

/** A town's book, open where it stands. Each reader turns their own pages, and taking the book is theft. */
final class ReadingMenu extends LecternMenu {
	private final BlockEntity from;
	private final int slot;
	private final ItemStack book;

	private ReadingMenu(int id, BlockEntity from, int slot, ItemStack book) {
		// The reader sees a copy, so nothing leaves the shelf until they take it.
		super(id, new SimpleContainer(book.copy()), new SimpleContainerData(1));
		this.from = from;
		this.slot = slot;
		this.book = book;
	}

	/** @param slot of the shelf. Lecterns have only one. */
	static void open(ServerPlayer player, BlockEntity from, int slot) {
		ItemStack book = bookIn(from, slot);
		player.openMenu(new SimpleMenuProvider((id, inventory, reader) -> new ReadingMenu(id, from, slot, book), Component.translatable("container.lectern")));
		Books.opened(player, book);
	}

	private static ItemStack bookIn(BlockEntity from, int slot) {
		return switch (from) {
			case ChiseledBookShelfBlockEntity shelf -> shelf.getItem(slot);
			case LecternBlockEntity lectern -> lectern.getBook();
			default -> ItemStack.EMPTY;
		};
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (button != BUTTON_TAKE_BOOK) return super.clickMenuButton(player, button);
		if (!(player instanceof ServerPlayer reader) || !player.mayBuild()) return false;
		// Someone else may have been faster.
		if (stillValid(player) && bookIn(from, slot) == book && !book.isEmpty()) take(reader);
		reader.closeContainer();
		return true;
	}

	private void take(ServerPlayer reader) {
		ItemStack taken = book.copy();
		ServerLevel level = reader.level();
		if (from instanceof ChiseledBookShelfBlockEntity shelf) {
			shelf.setItem(slot, ItemStack.EMPTY);
		} else if (from instanceof LecternBlockEntity lectern) {
			lectern.setBook(ItemStack.EMPTY);
			LecternBlock.resetBookState(reader, level, lectern.getBlockPos(), lectern.getBlockState(), false);
		}
		if (!reader.addItem(taken)) reader.spawnAtLocation(level, taken);
		Crime.took(reader, from);
	}

	@Override
	public boolean stillValid(Player player) {
		return !from.isRemoved() && player.isWithinBlockInteractionRange(from.getBlockPos(), 4);
	}
}
