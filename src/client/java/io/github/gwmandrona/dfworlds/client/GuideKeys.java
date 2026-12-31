package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.client.mixin.ContainerScreenAccess;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.guide.Guide;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import io.github.gwmandrona.dfworlds.guide.GuidePayloads;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** The ways into the guide, and what the server has told about how far the player is. */
final class GuideKeys {
	/** Ticks for which the key opens the page that was just pointed out. */
	private static final int HINTED = 300;
	private static final Map<String, Guide.Page> BY_THING = Guide.book().byThing();

	private static KeyMapping key;
	private static Set<String> known = Set.of();
	private static Set<String> done = Set.of();
	private static final Set<String> READ = new HashSet<>();
	private static Guide.Page hinted;
	private static int hintLeft;

	private GuideKeys() {
	}

	static void register() {
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dfworlds.guide", InputConstants.KEY_K, KeyMapping.Category.GAMEPLAY));
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!level.isClientSide() || !GuideBook.isGuide(player.getItemInHand(hand))) {
				return InteractionResult.PASS;
			}
			GuideScreen.open(null);
			return InteractionResult.SUCCESS;
		});
		ClientPlayNetworking.registerGlobalReceiver(GuidePayloads.Now.TYPE, (now, context) -> {
			known = Set.copyOf(now.known());
			done = Set.copyOf(now.done());
			READ.clear();
			READ.addAll(now.read());
		});
		ClientPlayNetworking.registerGlobalReceiver(GuidePayloads.Hint.TYPE, (hint, context) -> Guide.book().page(hint.page()).ifPresent(page -> {
			hinted = page;
			hintLeft = HINTED;
			Notices.page(page.title(), HINTED);
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			known = Set.of();
			done = Set.of();
			READ.clear();
			hintLeft = 0;
			RecipePicture.forget();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			hintLeft = Math.max(0, hintLeft - 1);
			while (key.consumeClick()) {
				if (client.player != null && client.gui.screen() == null) {
					GuideScreen.open(hinted());
				}
			}
		});
		// Key mappings do nothing while a screen is open.
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof AbstractContainerScreen<?> container) {
				ScreenKeyboardEvents.allowKeyPress(screen).register((same, event) -> {
					ContainerScreenAccess access = (ContainerScreenAccess) container;
					if (!key.matches(event) || container.isInputCaptured()) {
						return true;
					}
					SlotWidget slot = access.dfworlds$hovered();
					Guide.Page page = slot == null ? null : pageOf(slot.slot().getItem()).orElse(null);
					if (page == null) {
						return true;
					}
					container.onClose();
					GuideScreen.open(page);
					return false;
				});
			}
		});
	}

	static KeyMapping key() {
		return key;
	}

	/** The page that the key opens at the moment, or null. */
	static Guide.Page hinted() {
		return hintLeft > 0 ? hinted : null;
	}

	/** The key that the player has set for something, by its name in {@link Guide#KEYS}. */
	static String nameOf(String name) {
		KeyMapping mapping = switch (name) {
			case "journal" -> DfWorldsClient.journalKey();
			case "legends" -> DfWorldsClient.legendsKey();
			case "minimap" -> AdventurerHud.mapKey();
			case "compass" -> AdventurerHud.compassKey();
			case "hud" -> AdventurerHud.hudKey();
			case "guide" -> key;
			case "move" -> MovesClient.moveKey();
			case "moves" -> MovesClient.pageKey();
			default -> throw new IllegalArgumentException("No key is called " + name);
		};
		return mapping.isUnbound() ? "(not set)" : mapping.getTranslatedKeyMessage().getString();
	}

	// --- How far the player is ---------------------------------------------------------------------------------------

	/** What opens sealed parts, or null if the player wants to see them all. */
	static Set<String> known() {
		return HudOptions.unsealed() ? null : known;
	}

	static Set<String> done() {
		return done;
	}

	/** True for pages about something that the player has met and not read about yet. */
	static boolean isNew(Guide.Page page) {
		return !READ.contains(page.id()) && Guide.book().openedBy(known).contains(page);
	}

	static void read(Guide.Page page) {
		if (READ.add(page.id()) && ClientPlayNetworking.canSend(GuidePayloads.Read.TYPE)) {
			ClientPlayNetworking.send(new GuidePayloads.Read(page.id()));
		}
		if (page.equals(hinted)) {
			hintLeft = 0;
			Notices.page("", 0);
		}
	}

	// --- What things are ---------------------------------------------------------------------------------------------

	static Optional<Guide.Page> pageOf(ItemStack stack) {
		return stack.isEmpty() ? Optional.empty() : GuideBook.isGuide(stack) ? Guide.book().page("this-guide")
			: Optional.ofNullable(BY_THING.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
	}

	/** The page about what is in front of the player. */
	static Optional<Guide.Page> inFront() {
		HitResult hit = Minecraft.getInstance().hitResult;
		if (hit instanceof EntityHitResult entity) {
			return Optional.ofNullable(BY_THING.get(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getEntity().getType()).toString()));
		}
		if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK && Minecraft.getInstance().level != null) {
			return Optional.ofNullable(BY_THING.get(BuiltInRegistries.BLOCK.getKey(Minecraft.getInstance().level.getBlockState(block.getBlockPos()).getBlock()).toString()));
		}
		return Optional.empty();
	}

	/** What people call an item, block or creature. */
	static String nameOfThing(String id) {
		if (!id.contains(":")) {
			return Role.valueOf(id).name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
		}
		Identifier key = Identifier.parse(id);
		return BuiltInRegistries.ITEM.getOptional(key).map(item -> new ItemStack(item).getHoverName().getString())
			.or(() -> BuiltInRegistries.BLOCK.getOptional(key).map(block -> block.getName().getString()))
			.or(() -> BuiltInRegistries.ENTITY_TYPE.getOptional(key).map(EntityType::getDescription).map(name -> name.getString())).orElse("");
	}
}
