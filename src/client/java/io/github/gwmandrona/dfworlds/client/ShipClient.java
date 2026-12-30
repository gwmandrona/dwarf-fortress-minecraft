package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ship.DeckBody;
import io.github.gwmandrona.dfworlds.ship.Hull;
import io.github.gwmandrona.dfworlds.ship.Ship;
import io.github.gwmandrona.dfworlds.ship.ShipBlocks;
import io.github.gwmandrona.dfworlds.ship.ShipPayloads;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Walks the player about on ships, lets them use what is on board, and shows how the ship does. */
public final class ShipClient {
	private static final double SNEAK = 0.3, SPRINT = 1.3;
	/** So far over the edge, one falls. */
	private static final double EDGE = 0.15;
	private static final int LEAVE_AGAIN = 6;
	private static final double KNOTS = 20 * 1.94;
	private static final int WIDTH = 128, MARGIN = 4;

	/** A block of a ship that the player looks at. */
	private record Aim(Ship ship, BlockPos cell, BlockState state) {}

	private static int leaving;
	private static Vec3 told = Vec3.ZERO;
	private static Aim aim;

	private ShipClient() {}

	static void init() {
		ShipRenderer.register();
		Ship.walker = ShipClient::walk;
		listen(ShipPayloads.Blocks.TYPE);
		listen(ShipPayloads.Change.TYPE);
		listen(ShipPayloads.Spots.TYPE);
		listen(ShipPayloads.Place.TYPE);
		ClientTickEvents.END_CLIENT_TICK.register(ShipClient::tick);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "ship"), ShipClient::draw);
	}

	private static <T extends CustomPacketPayload> void listen(CustomPacketPayload.Type<T> type) {
		ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> ShipPayloads.receive(context.client().level, context.player(), payload));
	}

	// --- Walking -----------------------------------------------------------------------------------------------------

	private static void walk(Ship ship, Player who) {
		if (!(who instanceof LocalPlayer player) || ship.hull() == null) return;
		Hull hull = ship.hull();
		DeckBody body = ship.bodyOf(player);
		// The server pushes whoever is hit. Nothing else moves a passenger.
		Vec3 push = player.getDeltaMovement();
		if (push.lengthSqr() > 1e-6) body.push(ship.inward(push));
		Vec3 wish = Vec3.ZERO;
		boolean sneaks = player.isShiftKeyDown(), sprints = false, jumps = false;
		if (!ship.isSteeredBy(player) && player.isAlive()) {
			Vec2 move = player.input.getMoveVector();
			sprints = player.input.keyPresses.sprint() && move.y > 0 && !sneaks;
			jumps = player.input.keyPresses.jump();
			double yaw = Math.toRadians(player.getYRot());
			wish = ship.inward(new Vec3(move.x * Math.cos(yaw) - move.y * Math.sin(yaw), 0, move.x * Math.sin(yaw) + move.y * Math.cos(yaw)));
			wish = wish.scale(sneaks ? SNEAK : player.isUsingItem() ? 0.25 : sprints ? SPRINT : 1);
		}
		// Sprinting changes the speed in Minecraft as well, but not reliably while riding.
		double pace = player.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
		double now = player.getSpeed() / (player.isSprinting() ? 1.3 : 1);
		body.step(hull, wish, now > 0.02 ? now : pace, jumps, sprints, sneaks);
		if (leaving > 0) leaving--;
		Vec3 at = body.at();
		boolean over = !body.isOnDeck() && !beside(hull, at) || player.getAbilities().flying || at.y < -4;
		if (over && leaving == 0) {
			leaving = LEAVE_AGAIN;
			ClientPlayNetworking.send(new ShipPayloads.Walk(ship.getId(), at, false));
			ClientPlayNetworking.send(new ShipPayloads.Leave(ship.getId(), body.speed()));
		} else if (at.distanceToSqr(told) > 1e-6 || player.tickCount % 20 == 0) {
			told = at;
			ClientPlayNetworking.send(new ShipPayloads.Walk(ship.getId(), at, body.isOnDeck()));
		}
	}

	/** Whether this place is inside the ship that the player is on, where the sea cannot get to. */
	public static boolean isDry(Vec3 at) {
		if (Minecraft.getInstance().player == null || !(Minecraft.getInstance().player.getVehicle() instanceof Ship ship) || ship.hull() == null) return false;
		BlockPos cell = BlockPos.containing(ship.toLocal(at));
		return ship.hull().isDry(cell.getX(), cell.getY(), cell.getZ());
	}

	private static boolean beside(Hull hull, Vec3 at) {
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (hull.spans(at.x + dx * EDGE, at.z + dz * EDGE)) return true;
		return false;
	}

	private static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		aim = null;
		if (player == null || client.level == null || player.isSpectator()) return;
		aim = look(client, player);
		if (player.isPassenger() || player.getAbilities().flying || player.getDeltaMovement().y > 0) return;
		// The server takes them on board in a moment. Until then, they do not fall through the deck.
		for (Ship ship : Ship.near(client.level, player.getBoundingBox())) {
			Vec3 at = ship.toLocal(player.position());
			if (ship.hull().spans(at.x, at.z) && !ship.hull().isDry((int) at.x, (int) at.y, (int) at.z)
				&& ship.hull().clip(at.add(0, 0.5, 0), at.add(0, -0.6, 0), false) != null) player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1));
		}
	}

	// --- Using -------------------------------------------------------------------------------------------------------

	private static Aim look(Minecraft client, LocalPlayer player) {
		Vec3 eye = player.getEyePosition(), to = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
		double nearest = client.hitResult == null || client.hitResult.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : client.hitResult.getLocation().distanceToSqr(eye);
		Aim found = null;
		for (Ship ship : Ship.near(client.level, new AABB(eye, to))) {
			BlockHitResult hit = ship.hull().clip(ship.toLocal(eye), ship.toLocal(to), true);
			if (hit == null) continue;
			BlockPos cell = hit.getBlockPos();
			double away = ship.toWorld(hit.getLocation()).distanceToSqr(eye);
			if (away >= nearest) continue;
			nearest = away;
			found = new Aim(ship, cell, ship.hull().getBlockState(cell));
		}
		return found;
	}

	private static String nameOf(BlockState state) {
		if (state.is(ShipBlocks.HELM) || state.is(ShipBlocks.BALLISTA)) return state.getBlock().getName().getString();
		if (state.getBlock() instanceof BarrelBlock || state.getBlock() instanceof ChestBlock) return "Cargo";
		return "";
	}

	private static boolean does(BlockState state) {
		return !nameOf(state).isEmpty() || state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock
			|| state.getBlock() instanceof CraftingTableBlock || state.getBlock() instanceof BedBlock;
	}

	/** True if the player used something of a ship, and Minecraft has nothing left to do. */
	public static boolean use(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null || player.isSpectator()) return false;
		Aim at = look(client, player);
		if (at == null) return false;
		ItemStack held = player.getMainHandItem();
		boolean aboard = player.getVehicle() == at.ship;
		if (!aboard || does(at.state) || held.is(ItemTags.PLANKS)) {
			ClientPlayNetworking.send(new ShipPayloads.Use(at.ship.getId(), at.cell, true));
			player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
			return true;
		}
		return held.getItem() instanceof BlockItem;
	}

	/** True if a ship is in the way of the player's blow. */
	public static boolean strikes(Minecraft client) { return client.player != null && client.level != null && !client.player.isSpectator() && look(client, client.player) != null; }

	// --- What is shown -----------------------------------------------------------------------------------------------

	private static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		if (aim != null && !nameOf(aim.state).isEmpty()) {
			String name = nameOf(aim.state);
			Glass.small(graphics, name, (graphics.guiWidth() - Glass.widthOf(name)) / 2, graphics.guiHeight() / 2 + 10, Look.INK);
		}
		if (!(client.player.getVehicle() instanceof Ship ship) || ship.hull() == null) return;
		int line = Glass.lineHeight(), height = MARGIN * 2 + line * 2 + 8, x = (graphics.guiWidth() - WIDTH) / 2, y = graphics.guiHeight() - 82 - height;
		if (!ship.isSteeredBy(client.player) && ship.strength() >= ship.soundness()) return;
		Glass.pane(graphics, x, y, WIDTH, height);
		int top = y + MARGIN;
		Glass.small(graphics, Glass.clip(ship.title(), WIDTH - MARGIN * 2 - 44), x + MARGIN, top, Look.GOLD);
		String speed = Math.round(Math.abs(ship.speed()) * KNOTS * 2) / 2.0 + " kn";
		Glass.small(graphics, speed, x + WIDTH - MARGIN - Glass.widthOf(speed), top, Look.INK);
		String set = switch (ship.sails()) {
			case Ship.BACK -> "Rowing back";
			case Ship.OARS -> "Rowing";
			case Ship.HALF -> "Half sail";
			case Ship.FULL -> "Full sail";
			default -> "At anchor";
		};
		Glass.small(graphics, set, x + MARGIN, top + line, Look.INK);
		String wind = ship.wind() > 1.08 ? "Fresh wind" : ship.wind() < 0.92 ? "Light wind" : "Fair wind";
		Glass.small(graphics, wind, x + WIDTH - MARGIN - Glass.widthOf(wind), top + line, Look.FAINT);
		float share = ship.strength() / Math.max(1, ship.soundness());
		Glass.bar(graphics, x + MARGIN, top + line * 2 + 2, WIDTH - MARGIN * 2, 4, share, share > 0.5F ? Look.GOOD : share > 0.25F ? Look.GOLD : Look.BAD);
	}
}
