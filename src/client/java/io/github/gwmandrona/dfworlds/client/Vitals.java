package io.github.gwmandrona.dfworlds.client;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Health, food, armor, air, experience and the hotbar, in the places where Minecraft has them. */
final class Vitals {
	private static final int HALF = 91;
	private static final int ICON = 9;
	/** What the level number needs in the middle. */
	private static final int MIDDLE = 11;
	private static final int BAR = HALF - ICON - 2 - MIDDLE;
	/** Above the lower edge of the screen, as are all of these. */
	private static final int BARS = 38, ARMOR = 48, EXPERIENCE = 26;

	private static final int HEALTH = 0xffd8433c, POISONED = 0xff8f9a2c, WITHERED = 0xff4a4650, FROZEN = 0xff7fc4e8, ABSORPTION = 0xffe6b93c;
	private static final int FOOD = 0xffd08a3a, SPOILED = 0xff8a9a3a, AIR = 0xff58a8e0, STEEL = 0xffb9bcc6, LEARNED = 0xff86d45a, MOUNT = 0xffc8604a;
	private static final int LOST = 0xff8c4a44;
	/** Below this share of health, or of food, the bar throbs. */
	private static final float LOW = 0.3F;

	private static final Identifier HEART = sprite("hud/heart/full");
	private static final Identifier VEHICLE_HEART = sprite("hud/heart/vehicle_full");
	private static final Identifier DRUMSTICK = sprite("hud/food_full");
	private static final Identifier SHIRT = sprite("hud/armor_full");
	private static final Identifier BUBBLE = sprite("hud/air");

	/** What the bar still shows of health that was just lost, as a share. */
	private static float trail;

	private Vitals() {
	}

	private static Identifier sprite(String path) {
		return Identifier.withDefaultNamespace(path);
	}

	static void register(BooleanSupplier shown) {
		replace(VanillaHudElements.HEALTH_BAR, shown, Vitals::health);
		replace(VanillaHudElements.ARMOR_BAR, shown, Vitals::armor);
		replace(VanillaHudElements.FOOD_BAR, shown, Vitals::food);
		replace(VanillaHudElements.AIR_BAR, shown, Vitals::air);
		replace(VanillaHudElements.MOUNT_HEALTH, shown, Vitals::mount);
		// Riding and other players' waypoints keep Minecraft's own bar.
		BooleanSupplier learning = () -> shown.getAsBoolean() && showsExperience(Minecraft.getInstance());
		replace(VanillaHudElements.INFO_BAR, learning, Vitals::experience);
		replace(VanillaHudElements.INFO_BAR_FOREGROUND, learning, graphics -> { });
		replace(VanillaHudElements.EXPERIENCE_LEVEL, shown, Vitals::level);
		replace(VanillaHudElements.HOTBAR, shown, Vitals::hotbar);
	}

	private static void replace(Identifier element, BooleanSupplier shown, Consumer<GuiGraphicsExtractor> drawing) {
		HudElementRegistry.replaceElement(element, original -> new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				original.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				if (shown.getAsBoolean()) {
					drawing.accept(graphics);
				} else {
					original.extractRenderState(graphics);
				}
			}
		});
	}

	private static boolean showsExperience(Minecraft client) {
		return client.player != null && client.player.jumpableVehicle() == null && !client.player.connection.getWaypointManager().hasWaypoints();
	}

	/** Whoever is looked through. Null while that is no player. */
	private static Player player() {
		return Minecraft.getInstance().getCameraEntity() instanceof Player player ? player : null;
	}

	/** Between 0 and 1, once a second. */
	private static float throb() {
		return (Mth.sin((float) (System.currentTimeMillis() % 1000 / 1000.0 * 2 * Math.PI)) + 1) / 2;
	}

	private static void icon(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y) {
		graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, ICON, ICON);
	}

	private static void number(GuiGraphicsExtractor graphics, String words, int x, int y) {
		Glass.small(graphics, words, x, y + (ICON + 2 - Glass.lineHeight()) / 2, Look.INK);
	}

	private static void health(GuiGraphicsExtractor graphics) {
		Player player = player();
		if (player == null) {
			return;
		}
		int x = graphics.guiWidth() / 2 - HALF, y = graphics.guiHeight() - BARS;
		float absorbed = player.getAbsorptionAmount(), most = Math.max(player.getMaxHealth(), 1), all = most + absorbed;
		float share = player.getHealth() / all;
		icon(graphics, HEART, x, y);
		int left = x + ICON + 2;
		trail = share >= trail ? share : Math.max(share, trail - Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks() * 0.015F);
		Glass.bar(graphics, left, y, BAR, ICON, trail, LOST);
		// What was lost stays in a paler red for a moment. The rest of the bar goes over it.
		int color = player.hasEffect(MobEffects.POISON) ? POISONED : player.hasEffect(MobEffects.WITHER) ? WITHERED : player.isFullyFrozen() ? FROZEN : HEALTH;
		Glass.fillBar(graphics, left, y, BAR, ICON, share, color);
		if (absorbed > 0) {
			int from = left + Math.round(share * BAR), to = Math.min(left + BAR, from + Math.max(2, Math.round(absorbed / all * BAR)));
			graphics.fill(from, y, to, y + ICON, ABSORPTION);
		}
		if (player.getHealth() / most <= LOW) {
			graphics.outline(left - 1, y - 1, BAR + 2, ICON + 2, Glass.faded(Look.BAD, throb()));
		}
		number(graphics, points(player.getHealth()) + " / " + points(most) + (absorbed > 0 ? " +" + points(absorbed) : ""), left + 3, y);
	}

	/** Someone with a sliver of health is not dead yet. */
	private static int points(float health) {
		return Mth.ceil(health);
	}

	private static void armor(GuiGraphicsExtractor graphics) {
		Player player = player();
		if (player == null || player.getArmorValue() <= 0) {
			return;
		}
		int x = graphics.guiWidth() / 2 - HALF, y = graphics.guiHeight() - ARMOR;
		icon(graphics, SHIRT, x, y - 1);
		String words = String.valueOf(player.getArmorValue());
		number(graphics, words, x + ICON + 2, y - 1);
		int from = x + ICON + 5 + Glass.widthOf("20");
		Glass.bar(graphics, from, y + 3, x + ICON + 2 + BAR - from, 2, player.getArmorValue() / 20F, STEEL);
	}

	private static void food(GuiGraphicsExtractor graphics) {
		Player player = player();
		if (player == null) {
			return;
		}
		int right = graphics.guiWidth() / 2 + HALF, y = graphics.guiHeight() - BARS;
		int food = player.getFoodData().getFoodLevel();
		icon(graphics, DRUMSTICK, right - ICON, y);
		int left = right - ICON - 2 - BAR;
		Glass.bar(graphics, left, y, BAR, ICON, food / 20F, player.hasEffect(MobEffects.HUNGER) ? SPOILED : FOOD);
		if (food / 20F <= LOW) {
			graphics.outline(left - 1, y - 1, BAR + 2, ICON + 2, Glass.faded(FOOD, throb()));
		}
		number(graphics, food + " / 20", left + 3, y);
	}

	private static void air(GuiGraphicsExtractor graphics) {
		Player player = player();
		if (player == null || player.getAirSupply() >= player.getMaxAirSupply()) {
			return;
		}
		int right = graphics.guiWidth() / 2 + HALF, y = graphics.guiHeight() - ARMOR;
		icon(graphics, BUBBLE, right - ICON, y - 1);
		float share = Math.max(0, player.getAirSupply()) / (float) player.getMaxAirSupply();
		Glass.bar(graphics, right - ICON - 2 - BAR, y + 2, BAR, 4, share, share <= LOW ? Look.BAD : AIR);
	}

	/** Takes the place of the food, as in Minecraft. */
	private static void mount(GuiGraphicsExtractor graphics) {
		Player player = player();
		if (player == null || !(player.getVehicle() instanceof LivingEntity mount) || !mount.showVehicleHealth()) {
			return;
		}
		int right = graphics.guiWidth() / 2 + HALF, y = graphics.guiHeight() - BARS;
		icon(graphics, VEHICLE_HEART, right - ICON, y);
		int left = right - ICON - 2 - BAR;
		Glass.bar(graphics, left, y, BAR, ICON, mount.getHealth() / Math.max(1, mount.getMaxHealth()), MOUNT);
		number(graphics, points(mount.getHealth()) + " / " + points(mount.getMaxHealth()), left + 3, y);
	}

	private static void experience(GuiGraphicsExtractor graphics) {
		int x = graphics.guiWidth() / 2 - HALF, y = graphics.guiHeight() - EXPERIENCE;
		Glass.bar(graphics, x, y, 2 * HALF, 2, Minecraft.getInstance().player.experienceProgress, LEARNED);
	}

	private static void level(GuiGraphicsExtractor graphics) {
		String level = String.valueOf(Minecraft.getInstance().player.experienceLevel);
		boolean fits = Minecraft.getInstance().font.width(level) <= 2 * MIDDLE - 4;
		int y = graphics.guiHeight() - BARS + 1;
		if (fits) {
			graphics.centeredText(Minecraft.getInstance().font, level, graphics.guiWidth() / 2, y, LEARNED);
		} else {
			Glass.small(graphics, level, graphics.guiWidth() / 2 - Glass.widthOf(level) / 2, y + 1, LEARNED);
		}
	}

	// --- The hotbar --------------------------------------------------------------------------------------------------

	private static void hotbar(GuiGraphicsExtractor graphics) {
		Player player = player();
		if (player == null) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		int left = graphics.guiWidth() / 2 - HALF, top = graphics.guiHeight() - 22;
		Glass.pane(graphics, left, top, 2 * HALF, 21);
		for (int slot = 1; slot < 9; slot++) {
			graphics.fill(left + 1 + slot * 20, top + 4, left + 2 + slot * 20, top + 17, 0x18ffffff);
		}
		int chosen = left + 1 + player.getInventory().getSelectedSlot() * 20;
		graphics.fill(chosen, top, chosen + 20, top + 21, 0x30ffffff);
		graphics.outline(chosen, top, 20, 21, Look.GOLD);
		for (int slot = 0; slot < 9; slot++) {
			slot(graphics, player, player.getInventory().getItem(slot), left + 3 + slot * 20, top + 3, slot + 1);
		}
		boolean onLeft = player.getMainArm().getOpposite() == HumanoidArm.LEFT;
		ItemStack offhand = player.getOffhandItem();
		if (!offhand.isEmpty()) {
			int x = onLeft ? left - 27 : left + 2 * HALF + 7;
			Glass.pane(graphics, x, top, 20, 21);
			slot(graphics, player, offhand, x + 2, top + 3, 10);
		}
		float strength = client.player.getAttackStrengthScale(0);
		if (client.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR && strength < 1) {
			int x = onLeft ? left + 2 * HALF + 3 : left - 6;
			int filled = Math.round(strength * 21);
			graphics.fill(x, top, x + 3, top + 21, Glass.TROUGH);
			graphics.fill(x, top + 21 - filled, x + 3, top + 21, Look.INK);
		}
	}

	/** Items hop when they arrive, as in Minecraft. */
	private static void slot(GuiGraphicsExtractor graphics, Player player, ItemStack stack, int x, int y, int seed) {
		if (stack.isEmpty()) {
			return;
		}
		float pop = Math.max(0, stack.getPopTime() - graphics.deltaTracker().getGameTimeDeltaPartialTick(false));
		float squeeze = 1 + pop / 5;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 8, y + 12);
		graphics.pose().scale(1 / squeeze, (squeeze + 1) / 2);
		graphics.pose().translate(-(x + 8), -(y + 12));
		graphics.item(player, stack, x, y, seed);
		graphics.pose().popMatrix();
		graphics.itemDecorations(Minecraft.getInstance().font, stack, x, y);
	}
}
