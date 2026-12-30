package io.github.gwmandrona.dfworlds.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** What the blocks of a ship do when somebody on board uses them. */
final class DeckWork {
	private DeckWork() {}

	static void use(Ship ship, ServerLevel level, ServerPlayer player, BlockPos cell, BlockState state, ItemStack held) {
		if (Ship.isPlank(held) && !state.is(ShipBlocks.HELM) && !Hull.isHold(state) && ship.mend()) {
			held.consume(1, player);
			sound(level, player, Ship.sound("block.wood.place"));
			player.sendOverlayMessage(Component.literal("Hull: " + Math.round(ship.strength()) + " of " + Math.round(ship.soundness())));
			return;
		}
		if (state.is(ShipBlocks.HELM)) {
			helm(ship, level, player, held);
		} else if (state.is(ShipBlocks.BALLISTA)) {
			Vec3 ahead = ship.outward(Vec3.atLowerCornerOf(state.getValue(BallistaBlock.FACING).getUnitVec3i()));
			if (BallistaBlock.fire(level, player, state, ship.toWorld(Vec3.atCenterOf(cell)), ahead)) ship.unwind(cell);
		} else if (Hull.isHold(state)) {
			if (ship.captain() != null && ship.captain().guards(ship)) {
				player.sendOverlayMessage(Component.literal("The crew guards its cargo."));
				return;
			}
			open(ship, player, cell, state);
		} else if (state.getBlock() instanceof DoorBlock) {
			BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? cell.above() : cell.below();
			ship.change(cell, state.cycle(DoorBlock.OPEN));
			BlockState half = ship.hull().getBlockState(other);
			if (half.getBlock() instanceof DoorBlock) ship.change(other, half.setValue(DoorBlock.OPEN, !state.getValue(DoorBlock.OPEN)));
			sound(level, player, state.getValue(DoorBlock.OPEN) ? SoundEvents.WOODEN_DOOR_CLOSE : SoundEvents.WOODEN_DOOR_OPEN);
		} else if (state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock) {
			ship.change(cell, state.cycle(BlockStateProperties.OPEN));
			sound(level, player, SoundEvents.WOODEN_TRAPDOOR_OPEN);
		} else if (state.is(Blocks.CRAFTING_TABLE)) {
			player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new CraftingMenu(id, inventory), Component.translatable("container.crafting")));
		} else if (state.getBlock() instanceof BedBlock) {
			player.sendOverlayMessage(Component.literal("The sea rocks you, but you cannot sleep through the night on board."));
		}
	}

	/** Those who would fight for her. */
	static boolean crewStands(Ship ship) { return ship.getPassengers().stream().anyMatch(e -> e instanceof Mob mob && mob.isAlive() && ship.rider(e).with == null); }

	private static void helm(Ship ship, ServerLevel level, ServerPlayer player, ItemStack held) {
		if (ship.captain() != null) {
			if (crewStands(ship)) {
				player.sendOverlayMessage(Component.literal("Her crew holds the helm."));
				return;
			}
			ship.release();
			ship.setSails(Ship.STOP);
			ship.setOwner(player.getUUID());
			player.sendSystemMessage(Component.literal(ship.title() + " is yours now.").withStyle(net.minecraft.ChatFormatting.GOLD));
			Fleet.of(level).note(ship);
		}
		if (ship.owner() == null) {
			ship.setOwner(player.getUUID());
			Fleet.of(level).note(ship);
		}
		boolean mine = player.getUUID().equals(ship.owner());
		if (!mine && ship.getPassengers().stream().noneMatch(e -> e.getUUID().equals(ship.owner()))) {
			player.sendOverlayMessage(Component.literal("She belongs to someone else. You can steer her when they are on board."));
			return;
		}
		if (mine && held.has(DataComponents.CUSTOM_NAME)) {
			ship.setTitle(held.getHoverName().getString());
			Fleet.of(level).note(ship);
			player.sendOverlayMessage(Component.literal("You name her " + ship.title() + "."));
			return;
		}
		if (mine && player.isShiftKeyDown()) {
			Shipwright.moor(level, player, ship);
			return;
		}
		if (!ship.isHelmFree() && !ship.isSteeredBy(player)) {
			player.sendOverlayMessage(Component.literal("Somebody else is at the helm."));
			return;
		}
		ship.takeHelm(player);
	}

	private static void open(Ship ship, ServerPlayer player, BlockPos cell, BlockState state) {
		SimpleContainer hold = ship.hull().hold(cell);
		Container guarded = new Container() {
			@Override
			public int getContainerSize() { return hold.getContainerSize(); }

			@Override
			public boolean isEmpty() { return hold.isEmpty(); }

			@Override
			public ItemStack getItem(int slot) { return hold.getItem(slot); }

			@Override
			public ItemStack removeItem(int slot, int count) { return hold.removeItem(slot, count); }

			@Override
			public ItemStack removeItemNoUpdate(int slot) { return hold.removeItemNoUpdate(slot); }

			@Override
			public void setItem(int slot, ItemStack stack) { hold.setItem(slot, stack); }

			@Override
			public void setChanged() { hold.setChanged(); }

			@Override
			public boolean stillValid(net.minecraft.world.entity.player.Player who) {
				return !ship.isRemoved() && !ship.isSinking() && who.getVehicle() == ship && who.getEyePosition().distanceTo(ship.toWorld(Vec3.atCenterOf(cell))) < 8;
			}

			@Override
			public void clearContent() { hold.clearContent(); }
		};
		player.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.threeRows(id, inventory, guarded), state.getBlock().getName()));
		sound((ServerLevel) ship.level(), player, SoundEvents.BARREL_OPEN);
	}

	private static void sound(ServerLevel level, ServerPlayer at, net.minecraft.sounds.SoundEvent sound) { level.playSound(null, at.blockPosition(), sound, SoundSource.BLOCKS, 0.8F, 1); }
}
