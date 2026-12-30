package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.ui.HudPayloads;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** What comes up for a moment and goes away again: skills that were just practiced, and the name of a place on arrival. */
final class Notices {
	private static final int HEIGHT = 16, GAP = 2, PAD = 5;
	private static final int MOST = 3;
	private static final int SHOWN = 70, SHOWN_RANK = 120, FADE = 12;
	private static final int ARRIVAL = 90, FADE_IN = 12, FADE_OUT = 25;

	private static final class Practice {
		private final Skill skill;
		private int experience;
		/** What the bar shows, which follows the experience. */
		private float drawn;
		private int left;
		private boolean promoted;

		private Practice(Skill skill) {
			this.skill = skill;
		}
	}

	/** The latest last. */
	private static final List<Practice> PRACTICES = new ArrayList<>();
	private static HudPayloads.Arrived arrival;
	private static int arrivalLeft;
	/** The title of a page in the guide. */
	private static String page = "";
	private static int pageLeft;

	private Notices() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(HudPayloads.Learned.TYPE, (learned, context) -> learned(context.client(), learned));
		ClientPlayNetworking.registerGlobalReceiver(HudPayloads.Arrived.TYPE, (arrived, context) -> {
			arrival = arrived;
			arrivalLeft = ARRIVAL;
		});
	}

	/** Points to a page of the guide, which the key for it opens as long as this is there. */
	static void page(String title, int ticks) {
		page = title;
		pageLeft = ticks;
	}

	private static float progress(int experience) {
		int level = SkillLevels.levelAt(experience);
		if (level >= SkillLevels.MAX) {
			return 1;
		}
		int from = SkillLevels.experienceFor(level);
		return (experience - from) / (float) (SkillLevels.experienceFor(level + 1) - from);
	}

	private static void learned(Minecraft client, HudPayloads.Learned learned) {
		if (!HudOptions.shows(HudOptions.Part.SKILLS)) {
			if (learned.promoted()) {
				client.gui.hud.setOverlayMessage(Component.literal(learned.skill().title() + ": " + SkillLevels.nameOf(SkillLevels.levelAt(learned.experience()))), false);
			}
			return;
		}
		Practice practice = PRACTICES.stream().filter(p -> p.skill == learned.skill()).findFirst().orElse(null);
		if (practice == null) {
			practice = new Practice(learned.skill());
			practice.drawn = progress(learned.experience());
			PRACTICES.add(practice);
			while (PRACTICES.size() > MOST) {
				PRACTICES.removeFirst();
			}
		}
		practice.experience = learned.experience();
		if (learned.promoted()) {
			practice.promoted = true;
			practice.drawn = 0;
		}
		practice.left = practice.promoted ? SHOWN_RANK : SHOWN;
	}

	static void clear() {
		PRACTICES.clear();
		arrival = null;
		pageLeft = 0;
	}

	static void tick() {
		pageLeft = Math.max(0, pageLeft - 1);
		PRACTICES.removeIf(practice -> --practice.left <= 0);
		PRACTICES.forEach(practice -> practice.drawn = Mth.lerp(0.25F, practice.drawn, progress(practice.experience)));
		if (arrival != null && --arrivalLeft <= 0) {
			arrival = null;
		}
	}

	static void draw(GuiGraphicsExtractor graphics) {
		skills(graphics);
		arrival(graphics);
	}

	private static void skills(GuiGraphicsExtractor graphics) {
		int wide = Glass.panelWidth(graphics, MiniMap.FRAME), x = graphics.guiWidth() - MiniMap.GAP - wide, y = graphics.guiHeight() - 3 - HEIGHT - PurseChip.room();
		if (pageLeft > 0) {
			float alpha = Math.min(1, pageLeft / (float) FADE);
			int height = 2 * Glass.lineHeight() + 5;
			y += HEIGHT - height;
			graphics.fill(x, y, x + wide, y + height, Glass.faded(Glass.PANE, alpha));
			graphics.fill(x, y, x + 2, y + height, Glass.faded(Look.GOLD, alpha));
			int below = Glass.small(graphics, page, x + PAD + 1, y + 3, wide - 2 * PAD, 1, Glass.faded(Look.INK, alpha));
			Glass.small(graphics, GuideKeys.nameOf("guide") + ": read in the guide", x + PAD + 1, below, Glass.faded(Look.FAINT, alpha));
			y -= HEIGHT + GAP;
		}
		for (Practice practice : PRACTICES.reversed()) {
			float alpha = Math.min(1, practice.left / (float) FADE);
			int accent = practice.promoted ? Look.GOLD : Look.INK;
			graphics.fill(x, y, x + wide, y + HEIGHT, Glass.faded(Glass.PANE, alpha));
			String rank = SkillLevels.nameOf(SkillLevels.levelAt(practice.experience));
			int width = Glass.widthOf(rank);
			if (practice.promoted) {
				Look.rise(graphics, x + wide - PAD - width - 6, y + 4, Glass.faded(Look.GOLD, alpha));
			}
			Glass.small(graphics, practice.skill.title(), x + PAD, y + 3, wide - 2 * PAD - width - (practice.promoted ? 8 : 2), 1, Glass.faded(accent, alpha));
			Glass.small(graphics, rank, x + wide - PAD - width, y + 3, Glass.faded(practice.promoted ? Look.GOLD : Look.FAINT, alpha));
			int left = x + PAD, below = y + HEIGHT - 4, filled = Math.round(practice.drawn * (wide - 2 * PAD));
			graphics.fill(left, below, x + wide - PAD, below + 2, Glass.faded(Glass.TROUGH, alpha));
			graphics.fill(left, below, left + filled, below + 2, Glass.faded(Look.GOLD, alpha));
			y -= HEIGHT + GAP;
		}
	}

	private static void arrival(GuiGraphicsExtractor graphics) {
		if (arrival == null) {
			return;
		}
		float left = arrivalLeft - graphics.partialTicks(), alpha = Math.clamp(Math.min((ARRIVAL - left) / FADE_IN, left / FADE_OUT), 0, 1);
		if (alpha < 0.05F) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		int middle = graphics.guiWidth() / 2, y = graphics.guiHeight() / 4;
		int width = font.width(arrival.name());
		// Long names still have to fit between the panels.
		float scale = 2 * width <= graphics.guiWidth() - 250 ? 2 : 1;
		graphics.pose().pushMatrix();
		graphics.pose().translate(middle, y);
		graphics.pose().scale(scale);
		graphics.text(font, arrival.name(), -width / 2, 0, Glass.faded(Look.GOLD, alpha), true);
		graphics.pose().popMatrix();
		y += Math.round(9 * scale) + 2;
		// The line grows out of the middle.
		int half = Math.round(Math.max(40, width * scale / 2 + 8) * Math.min(1, (ARRIVAL - left) / (2F * FADE_IN)));
		Glass.fadingLine(graphics, middle, y, half, Glass.faded(Look.GOLD, alpha));
		y += 5;
		for (FormattedCharSequence line : font.split(Component.literal(arrival.about()), 200)) {
			graphics.text(font, line, middle - font.width(line) / 2, y, Glass.faded(Look.INK, alpha), true);
			y += 10;
		}
	}
}
