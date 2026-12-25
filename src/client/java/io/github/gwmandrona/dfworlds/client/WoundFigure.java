package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.injury.BodyPart;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Wound;
import io.github.gwmandrona.dfworlds.injury.Wounds;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** A small body that shows where the player is hurt, seen from behind so left is left. */
final class WoundFigure {
	/** In units of the figure's scale. */
	static final int WIDTH = 10;
	static final int HEIGHT = 18;

	private static final int HEALTHY = 0xff6a6a74;
	private static final int EDGE = 0xc0101014;
	/** Right of the hotbar, past the attack indicator or the off-hand slot that can be there. */
	private static final int FROM_MIDDLE = 91 + 33;

	private WoundFigure() {
	}

	/** Only shown while the player has a wound. */
	static void init() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Identifier.fromNamespaceAndPath("dfworlds", "wounds"), graphics -> {
			Minecraft client = Minecraft.getInstance();
			if (client.player == null || client.player.isSpectator() || AdventurerHud.showsState()) {
				return;
			}
			Wounds wounds = Injuries.of(client.player);
			if (!wounds.isEmpty()) {
				draw(graphics, wounds, graphics.guiWidth() / 2 + FROM_MIDDLE, graphics.guiHeight() - HEIGHT - 3, 1);
			}
		});
	}

	static void draw(GuiGraphicsExtractor graphics, Wounds wounds, int x, int y, int scale) {
		for (BodyPart part : BodyPart.values()) {
			int[] box = box(part);
			graphics.fill(x + box[0] * scale - 1, y + box[1] * scale - 1, x + box[2] * scale + 1, y + box[3] * scale + 1, EDGE);
		}
		for (BodyPart part : BodyPart.values()) {
			int[] box = box(part);
			graphics.fill(x + box[0] * scale, y + box[1] * scale, x + box[2] * scale, y + box[3] * scale, color(wounds, part));
		}
	}

	/** Left, top, right and bottom. */
	private static int[] box(BodyPart part) {
		return switch (part) {
			case HEAD -> new int[] {3, 0, 7, 4};
			case TORSO -> new int[] {3, 5, 7, 11};
			case SHIELD_ARM -> new int[] {0, 5, 2, 11};
			case SWORD_ARM -> new int[] {8, 5, 10, 11};
			case LEFT_LEG -> new int[] {2, 12, 4, 18};
			case RIGHT_LEG -> new int[] {6, 12, 8, 18};
		};
	}

	/** The worst wound decides. */
	private static int color(Wounds wounds, BodyPart part) {
		boolean hurt = false;
		for (Wound wound : wounds.list()) {
			if (wound.part() == part) {
				if (!wound.treated()) {
					return Look.BAD;
				}
				hurt = true;
			}
		}
		return hurt ? Look.GOLD : HEALTHY;
	}
}
