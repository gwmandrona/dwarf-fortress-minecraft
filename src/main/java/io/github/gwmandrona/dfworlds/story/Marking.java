package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.ui.MarkingPayloads;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** The marking rod, with which a player shows their settlers what to dig and build. It is a stick with a mark on it. */
public final class Marking {
	private static final String MARK = "dfworlds_marking_rod";
	/** Where each player has begun. */
	private static final Map<UUID, Plan.Click> CORNERS = new HashMap<>();
	/** The last two corners of players whose game has no screen to choose on. */
	private static final Map<UUID, Plan.Click[]> MARKED = new HashMap<>();

	private Marking() {
	}

	static void init() {
		MarkingPayloads.register();
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !holdsRod(player) || player.isSpectator()) return InteractionResult.PASS;
			if (player instanceof ServerPlayer marker) mark(marker, new Plan.Click(Groundwork.spotOf(hit.getBlockPos()), Groundwork.sideOf(hit.getDirection())));
			return InteractionResult.SUCCESS;
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (hand != InteractionHand.MAIN_HAND || !holdsRod(player)) return InteractionResult.PASS;
			if (player instanceof ServerPlayer marker && CORNERS.remove(marker.getUUID()) != null) marker.sendOverlayMessage(Component.literal("Never mind. Click a first corner again."));
			return InteractionResult.SUCCESS;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			CORNERS.remove(handler.player.getUUID());
			MARKED.remove(handler.player.getUUID());
		});
		ServerPlayNetworking.registerGlobalReceiver(MarkingPayloads.Give.TYPE, (give, context) ->
			order(context.player(), Plan.of(give.kind(), give.first(), give.second(), give.size(), isWall(give.door()) ? give.door() : Side.SOUTH, give.material())));
		ServerPlayNetworking.registerGlobalReceiver(MarkingPayloads.Change.TYPE, (change, context) -> {
			StoryModule.livingOf(context.player().level()).ifPresent(living -> living.forts().reorder(context.player(), change.order(), change.cancel()));
			Founding.show(context.player());
		});
		ServerPlayNetworking.registerGlobalReceiver(MarkingPayloads.TakeRod.TYPE, (take, context) -> takeRod(context.player()));
	}

	private static boolean isWall(Side side) { return side != Side.UP && side != Side.DOWN; }

	public static boolean holdsRod(Player player) { return isRod(player.getMainHandItem()); }

	private static boolean isRod(ItemStack stack) {
		return stack.is(Items.STICK) && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr(MARK, false);
	}

	static ItemStack createRod() {
		ItemStack rod = new ItemStack(Items.STICK);
		rod.set(DataComponents.ITEM_NAME, Component.literal("Marking rod"));
		rod.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("blaze_rod"));
		rod.set(DataComponents.MAX_STACK_SIZE, 1);
		Style plain = Style.EMPTY.withColor(ChatFormatting.GRAY).withItalic(false);
		rod.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Click two corners in your fortress").withStyle(plain),
			Component.literal("to have something dug or built.").withStyle(plain), Component.literal("Use it in the air to start over.").withStyle(plain))));
		CustomData.update(DataComponents.CUSTOM_DATA, rod, tag -> tag.putBoolean(MARK, true));
		return rod;
	}

	/** Gives one to whoever has a fortress and no rod. */
	static void takeRod(ServerPlayer player) {
		boolean overseer = StoryModule.livingOf(player.level()).flatMap(living -> living.forts().commandedAt(player)).isPresent();
		String news = !overseer ? "Only the overseer of a fortress needs a marking rod, and only in it."
			: player.getInventory().contains(Marking::isRod) ? "You already carry a marking rod."
			: player.addItem(createRod()) ? "You have a marking rod now. Hold it, and click two corners." : "Your hands are full.";
		player.sendSystemMessage(Component.literal(news));
	}

	/** The player clicked a block with the rod. */
	static void mark(ServerPlayer player, Plan.Click click) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElse(null);
		FortData.Fort fort = living == null ? null : living.forts().commandedAt(player).orElse(null);
		if (fort == null) {
			player.sendOverlayMessage(Component.literal("This only works in a fortress that is yours to run."));
			return;
		}
		Plan.Click first = CORNERS.remove(player.getUUID());
		if (first == null) {
			CORNERS.put(player.getUUID(), click);
			player.sendOverlayMessage(Component.literal("Now click the opposite corner."));
			show(living, player);
			return;
		}
		MARKED.put(player.getUUID(), new Plan.Click[] {first, click});
		player.sendOverlayMessage(Component.empty());
		if (ServerPlayNetworking.canSend(player, MarkingPayloads.Choose.TYPE)) {
			ServerPlayNetworking.send(player, new MarkingPayloads.Choose(first, click,
				living.forts().materials(fort).entrySet().stream().map(e -> new MarkingPayloads.Material(e.getKey(), e.getValue())).toList()));
		} else {
			player.sendSystemMessage(Component.literal("Now say what to do, with /df order and one of: "
				+ String.join(", ", Stream.of(PlanKind.values()).map(k -> k.name().toLowerCase(Locale.ROOT)).toList()) + ". Add a number for how high or deep, and what to build with: /df order house 3 oak_planks"));
		}
	}

	private static void order(ServerPlayer player, Plan plan) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElse(null);
		if (living == null) return;
		Optional<String> problem = living.forts().order(player, plan);
		player.sendSystemMessage(problem.map(p -> Component.literal(p).withStyle(ChatFormatting.RED)).orElseGet(() ->
			Component.literal("Ordered: " + plan.title() + ". This is work for a " + plan.job().title().toLowerCase(Locale.ROOT) + ".").withStyle(ChatFormatting.GOLD)));
		show(living, player);
	}

	/** For players whose game lacks the screen: the kind, then a size, then a material, of which the last two can be left out. */
	static void order(ServerPlayer player, String words) {
		String[] parts = words.strip().toLowerCase(Locale.ROOT).split("\\s+");
		Plan.Click[] marked = MARKED.get(player.getUUID());
		PlanKind kind = Stream.of(PlanKind.values()).filter(k -> k.name().toLowerCase(Locale.ROOT).equals(parts[0])).findFirst().orElse(null);
		FortData.Fort fort = StoryModule.livingOf(player.level()).flatMap(living -> living.forts().commandedAt(player)).orElse(null);
		if (kind == null || marked == null || fort == null) {
			player.sendSystemMessage(Component.literal(kind == null ? "Settlers do not know how to do that." : "First click two corners in your fortress with a marking rod. /df rod gives you one."));
			return;
		}
		int size = kind.usual();
		String material = "";
		for (int i = 1; i < parts.length; i++) {
			if (parts[i].matches("\\d{1,3}")) size = Integer.parseInt(parts[i]);
			else material = parts[i];
		}
		if (material.isEmpty() && kind.isBuilt()) material = StoryModule.livingOf(player.level()).orElseThrow().forts().materials(fort).keySet().iterator().next();
		order(player, Plan.of(kind, marked[0], marked[1], size, doorFor(player, marked), material));
	}

	/** On the side where the player stands. */
	private static Side doorFor(ServerPlayer player, Plan.Click[] marked) {
		return Side.towards(player.getX() - (marked[0].at().x() + marked[1].at().x() + 1) / 2.0, player.getZ() - (marked[0].at().z() + marked[1].at().z() + 1) / 2.0);
	}

	// --- What is marked ----------------------------------------------------------------------------------------------

	/** Called every second. */
	static void show(LivingWorld living, ServerLevel level) {
		level.players().stream().filter(Marking::holdsRod).forEach(player -> show(living, player));
	}

	private static void show(LivingWorld living, ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, MarkingPayloads.Areas.TYPE)) return;
		List<MarkingPayloads.Area> marked = living.forts().commandedAt(player).map(fort -> fort.orders.stream()
			.map(o -> new MarkingPayloads.Area(o.plan().kind(), o.plan().low(), o.plan().high())).toList()).orElse(List.of());
		ServerPlayNetworking.send(player, new MarkingPayloads.Areas(Optional.ofNullable(CORNERS.get(player.getUUID())), marked));
	}
}
