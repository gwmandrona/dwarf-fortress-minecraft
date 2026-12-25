package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Wound;
import io.github.gwmandrona.dfworlds.injury.Wounds;
import io.github.gwmandrona.dfworlds.ui.HudView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Down the left side of the screen: what is going on with the player, and how their companions fare. */
final class StatePanel {
	private static final int LEFT = 3, TOP = 3, GAP = 2;
	private static final int NARROW = 112;
	private static final int TEXT = LEFT + 6;
	private static final int MOST_ROWS = 5, MOST_MATES = 5;
	/** Gear with less than this share of its uses left is worth a word. */
	private static final double WORN = 0.1;
	private static final EquipmentSlot[] GEAR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

	private StatePanel() {
	}

	static void draw(GuiGraphicsExtractor graphics, HudView view) {
		LocalPlayer player = Minecraft.getInstance().player;
		int width = Glass.panelWidth(graphics, NARROW), y = TOP;
		if (HudOptions.shows(HudOptions.Part.STATE)) {
			y = wounds(graphics, Injuries.of(player), y, width);
			y = conditions(graphics, conditions(view, player), y, width);
		}
		if (HudOptions.shows(HudOptions.Part.PARTY)) {
			party(graphics, view, y == TOP ? y : y + 3, width);
		}
	}

	/** What the server knows, and then what the client can see for itself. */
	static List<HudView.Condition> conditions(HudView view, LocalPlayer player) {
		List<HudView.Condition> all = new ArrayList<>(view.conditions());
		for (EquipmentSlot slot : GEAR) {
			ItemStack worn = player.getItemBySlot(slot);
			int left = worn.getMaxDamage() - worn.getDamageValue();
			if (worn.isDamageableItem() && left <= worn.getMaxDamage() * WORN) {
				all.add(new HudView.Condition(worn.getHoverName().getString(), "About to break: " + (left == 1 ? "1 use left" : left + " uses left"), HudView.Mood.NOTABLE));
			}
		}
		return all;
	}

	private static int wounds(GuiGraphicsExtractor graphics, Wounds wounds, int y, int width) {
		if (wounds.isEmpty()) {
			return y;
		}
		int line = Glass.lineHeight(), height = Math.max(WoundFigure.HEIGHT + 6, (wounds.list().size() + 1) * line + 5);
		boolean open = !wounds.untreated().isEmpty();
		Glass.row(graphics, LEFT, y, width, height, open ? Look.BAD : Look.GOLD);
		WoundFigure.draw(graphics, wounds, TEXT + 1, y + (height - WoundFigure.HEIGHT) / 2, 1);
		int x = TEXT + WoundFigure.WIDTH + 6, at = y + 3;
		for (Wound wound : wounds.list()) {
			Glass.small(graphics, JournalScreen.capital(wound.title()), x, at, wound.treated() ? Look.FAINT : Look.INK);
			at += line;
		}
		String advice = !open ? "Treated, and healing" : "Press " + DfWorldsClient.journalKey().getTranslatedKeyMessage().getString() + " to treat " + (wounds.untreated().size() == 1 ? "it" : "them");
		Glass.small(graphics, advice, x, at, wounds.areBleeding() ? Look.BAD : Look.FAINT);
		return y + height + GAP;
	}

	private static int conditions(GuiGraphicsExtractor graphics, List<HudView.Condition> all, int y, int width) {
		int shown = all.size() > MOST_ROWS ? MOST_ROWS - 1 : all.size(), room = width - TEXT + LEFT - 3;
		for (HudView.Condition condition : all.subList(0, shown)) {
			int lines = Glass.countLines(condition.title(), room, 1) + Glass.countLines(condition.detail(), room, 2);
			int height = lines * Glass.lineHeight() + 5;
			Glass.row(graphics, LEFT, y, width, height, Glass.colorOf(condition.mood()));
			int below = Glass.small(graphics, condition.title(), TEXT, y + 3, room, 1, Look.INK);
			Glass.small(graphics, condition.detail(), TEXT, below, room, 2, Look.FAINT);
			y += height + GAP;
		}
		if (shown < all.size()) {
			Glass.small(graphics, "and " + (all.size() - shown) + " more", TEXT, y + 1, Look.FAINT);
			y += Glass.lineHeight() + GAP;
		}
		return y;
	}

	private static void party(GuiGraphicsExtractor graphics, HudView view, int y, int width) {
		List<HudView.Mate> party = view.party();
		int line = Glass.lineHeight();
		int shown = party.size() > MOST_MATES ? MOST_MATES - 1 : party.size();
		for (HudView.Mate mate : party.subList(0, shown)) {
			// The client knows the health of whoever is close, without a delay.
			LivingEntity body = mate.isAway() ? null : Minecraft.getInstance().level.getEntity(mate.entityId()) instanceof LivingEntity near ? near : null;
			float health = body == null ? mate.health() : body.getHealth(), most = Math.max(1, body == null ? mate.maxHealth() : body.getMaxHealth());
			String state = mate.isAway() ? "Out of sight" : mate.hurt() ? "Wounded" : mate.waiting() ? "Waiting" : "";
			int height = line + (mate.isAway() ? 4 : 8), states = Glass.widthOf(state);
			Glass.pane(graphics, LEFT, y, width, height);
			Glass.small(graphics, mate.name(), LEFT + 4, y + 3, width - 11 - states, 1, mate.isAway() ? Look.FAINT : Look.INK);
			Glass.small(graphics, state, LEFT + width - 4 - states, y + 3, mate.hurt() ? Look.BAD : Look.FAINT);
			if (!mate.isAway()) {
				float share = health / most;
				Glass.bar(graphics, LEFT + 4, y + line + 3, width - 8, 2, share, share < 0.35F ? Look.BAD : share < 0.7F ? Look.GOLD : Look.GOOD);
			}
			y += height + GAP;
		}
		String rest = shown < party.size() ? "and " + (party.size() - shown) + " more" : "";
		if (!view.followers().isEmpty()) {
			rest += (rest.isEmpty() ? "With you: " : ", ") + view.followers();
		}
		if (!rest.isEmpty()) {
			Glass.pane(graphics, LEFT, y, width, line + 4);
			Glass.small(graphics, rest, LEFT + 4, y + 3, width - 8, 1, Look.FAINT);
		}
	}
}
