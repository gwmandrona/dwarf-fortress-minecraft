package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.property.Valuation;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Choice;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Lot;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Verb;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** Buying land and houses from whoever speaks for a town: a map of the town on the left, and what there is on the right. */
final class PropertyScreen extends StoneScreen {
	private static final double REACH = 11;
	private static final int ROW = 13, ROWS = 12, LIST_TOP = 28;
	private static final int MAP = 118, MAP_LEFT = (PAGE - MAP) / 2;
	private static final int GROUND = 0xff3b4436, HOUSE = 0xff8d8d97, OTHER = 0xffb3a68c, WALL = 0xff6d6d76;
	/** Ticks for which an area stays outlined. */
	private static final int OUTLINED = 2400;
	private static final double OVER = 0.03;

	private static PropertyPayloads.Outline outline;
	private static long outlinedUntil;

	private PropertyPayloads.Show show;
	/** The id of a lot, or an empty string for the list. */
	private String picked = "";
	private int scroll;
	/** True once the player has said that they want to sell. */
	private boolean isSure;

	private PropertyScreen(PropertyPayloads.Show show) {
		super(Component.literal(show.title()));
		this.show = show;
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(PropertyPayloads.Show.TYPE, (show, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() instanceof PropertyScreen open) {
				open.show = show;
				open.isSure = false;
			} else if (client.gui.screen() == null || client.gui.screen() instanceof TalkScreen) {
				client.gui.setScreen(new PropertyScreen(show));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(PropertyPayloads.Outline.TYPE, (sent, context) -> {
			outline = sent;
			outlinedUntil = context.client().level.getGameTime() + OUTLINED;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> outline = null));
		LevelExtractionEvents.END_EXTRACTION.register(context -> {
			Minecraft client = Minecraft.getInstance();
			if (outline == null || client.level == null) {
				return;
			}
			if (client.level.getGameTime() > outlinedUntil) {
				outline = null;
				return;
			}
			int color = outline.own() ? Look.GOOD : Look.GOLD;
			Gizmos.cuboid(new AABB(outline.minX() - OVER, outline.minY() - OVER, outline.minZ() - OVER, outline.maxX() + 1 + OVER, outline.maxY() + 1 + OVER, outline.maxZ() + 1 + OVER),
				GizmoStyle.strokeAndFill(color, 3, color & 0xffffff | 0x18000000));
		});
	}

	/** Ends the talk if the seller dies or is left behind. */
	@Override
	public void tick() {
		Entity seller = minecraft.level == null ? null : minecraft.level.getEntity(show.seller());
		if (minecraft.player == null || !minecraft.player.isAlive() || seller == null || !seller.isAlive() || seller.distanceTo(minecraft.player) > REACH) {
			onClose();
		}
	}

	/** For tests, which cannot click. */
	void pick(String lot) {
		picked = lot;
		isSure = false;
	}

	PropertyPayloads.Show show() {
		return show;
	}

	private Lot chosen() {
		return show.lots().stream().filter(l -> l.id().equals(picked)).findFirst().orElse(null);
	}

	void act(Lot lot, Verb verb, int copper) {
		ClientPlayNetworking.send(new PropertyPayloads.Act(show.seller(), lot.id(), verb, copper));
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		Look.panel(graphics, left, top, true);
		int x = left + MARGIN, y = top + MARGIN;
		heading(graphics, show.title(), x, y, PAGE);
		map(graphics, x + MAP_LEFT, y + 15);
		y += 15 + MAP + 4;
		text(graphics, "Your purse", x, y, Look.FAINT);
		CoinText.draw(graphics, font, Money.of(minecraft.player), x + font.width("Your purse") + 6, y, Look.INK);
		lines(graphics, show.answer().isEmpty() ? show.note() : show.answer(), x, y + 11, PAGE, show.answer().isEmpty() ? Look.FAINT : Look.INK);
		Lot lot = chosen();
		int right = left + Look.WIDTH - MARGIN - PAGE;
		if (lot == null) {
			list(graphics, right);
		} else {
			details(graphics, lot, right);
		}
	}

	private static int color(Lot lot) {
		return lot.own() ? Look.GOOD : Look.GOLD;
	}

	private void map(GuiGraphicsExtractor graphics, int x, int y) {
		int far = Math.max(show.wall() + 6, 40);
		for (PropertyPayloads.Building b : show.buildings()) {
			far = Math.max(far, Math.max(Math.abs(b.x()) + b.reachX(), Math.abs(b.z()) + b.reachZ()) + 4);
		}
		for (Lot lot : show.lots()) {
			far = Math.max(far, Math.max(Math.abs(lot.x()) + lot.reachX(), Math.abs(lot.z()) + lot.reachZ()) + 4);
		}
		double scale = MAP / 2.0 / far;
		graphics.fill(x, y, x + MAP, y + MAP, GROUND);
		int cx = x + MAP / 2, cy = y + MAP / 2;
		if (show.wall() > 0) {
			int half = (int) (show.wall() * scale);
			graphics.outline(cx - half, cy - half, 2 * half + 1, 2 * half + 1, WALL);
		}
		for (PropertyPayloads.Building b : show.buildings()) {
			box(graphics, cx, cy, scale, b.x(), b.z(), b.reachX(), b.reachZ(), b.isHome() ? HOUSE : OTHER);
		}
		Lot pointed = null;
		for (Lot lot : show.lots()) {
			int x1 = cx + (int) Math.round((lot.x() - lot.reachX()) * scale), y1 = cy + (int) Math.round((lot.z() - lot.reachZ()) * scale);
			int w = Math.max(4, (int) Math.round((2 * lot.reachX() + 1) * scale)), h = Math.max(4, (int) Math.round((2 * lot.reachZ() + 1) * scale));
			boolean over = hovered(graphics, x1, y1, w, h);
			graphics.fill(x1, y1, x1 + w, y1 + h, color(lot) & 0xffffff | 0x70000000);
			graphics.outline(x1, y1, w, h, lot.id().equals(picked) || over ? Look.INK : color(lot));
			clickable(x1, y1, w, h, () -> pick(lot.id()));
			pointed = over ? lot : pointed;
		}
		int youX = cx + (int) Math.round(show.youX() * scale), youY = cy + (int) Math.round(show.youZ() * scale);
		if (youX > x + 2 && youX < x + MAP - 2 && youY > y + 2 && youY < y + MAP - 2) {
			graphics.fill(youX - 2, youY - 2, youX + 2, youY + 2, Look.BAR_BACK);
			graphics.fill(youX - 1, youY - 1, youX + 1, youY + 1, Look.INK);
		}
		graphics.outline(x, y, MAP, MAP, Look.FAINT);
		text(graphics, "N", cx - 2, y + 2, Look.FAINT);
		if (pointed != null) {
			graphics.setTooltipForNextFrame(Component.literal(titleOf(pointed)), graphics.mouseX(), graphics.mouseY());
		}
	}

	private static void box(GuiGraphicsExtractor graphics, int cx, int cy, double scale, int x, int z, int reachX, int reachZ, int color) {
		int x1 = cx + (int) Math.round((x - reachX) * scale), y1 = cy + (int) Math.round((z - reachZ) * scale);
		graphics.fill(x1, y1, x1 + Math.max(2, (int) Math.round((2 * reachX + 1) * scale)), y1 + Math.max(2, (int) Math.round((2 * reachZ + 1) * scale)), color);
	}

	private static String titleOf(Lot lot) {
		return lot.own() ? "Yours: " + lot.kind().title().toLowerCase(java.util.Locale.ROOT) : lot.kind().title();
	}

	private void list(GuiGraphicsExtractor graphics, int x) {
		int y = top + MARGIN;
		heading(graphics, "Land and houses", x, y, PAGE);
		y = top + LIST_TOP;
		if (show.lots().isEmpty()) {
			lines(graphics, "There is nothing for sale here now.", x, y, PAGE, Look.FAINT);
			return;
		}
		scroll = Math.clamp(scroll, 0, Math.max(0, show.lots().size() - ROWS));
		for (Lot lot : show.lots().subList(scroll, Math.min(show.lots().size(), scroll + ROWS))) {
			if (hovered(graphics, x, y - 2, PAGE, ROW)) {
				graphics.fill(x - 2, y - 2, x + PAGE, y - 2 + ROW, Look.HIGHLIGHT);
			}
			text(graphics, lot.own() ? "Yours" : shortTitle(lot), x, y, lot.own() ? Look.GOOD : Look.INK);
			Choice buy = lot.choices().stream().filter(c -> c.verb() == Verb.BUY).findFirst().orElse(null);
			if (buy != null) {
				CoinText.draw(graphics, font, buy.copper(), x + PAGE - CoinText.width(font, buy.copper()), y, buy.problem().isEmpty() ? Look.INK : Look.FAINT);
			} else {
				String kind = shortTitle(lot);
				text(graphics, kind, x + PAGE - font.width(kind), y, Look.FAINT);
			}
			clickable(x - 2, y - 2, PAGE + 2, ROW, () -> pick(lot.id()));
			y += ROW;
		}
		if (scroll + ROWS < show.lots().size()) {
			text(graphics, "...", x + PAGE - 8, y - 2, Look.GOLD);
		}
	}

	private static String shortTitle(Lot lot) {
		return switch (lot.kind()) {
			case PLOT -> "Plot";
			case ESTATE -> "Large plot";
			case HOUSE -> "House";
			case ROOM -> "Home";
		};
	}

	private void details(GuiGraphicsExtractor graphics, Lot lot, int x) {
		int y = top + MARGIN;
		heading(graphics, titleOf(lot), x, y, PAGE);
		y = lines(graphics, lot.about(), x, y + 15, PAGE, Look.FAINT) + 3;
		text(graphics, "Usual price", x, y, Look.INK);
		CoinText.draw(graphics, font, lot.base(), x + PAGE - CoinText.width(font, lot.base()), y, Look.INK);
		y += 10;
		int foot = top + Look.HEIGHT - MARGIN - 14, bottom = foot - 18 * lot.choices().size();
		for (Valuation.Reason reason : lot.reasons()) {
			if (y > bottom - 20) {
				break;
			}
			String percent = (reason.percent() > 0 ? "+" : "") + reason.percent() + "%";
			graphics.text(font, font.split(Component.literal(reason.words()), PAGE - font.width(percent) - 4).getFirst(), x, y, Look.FAINT, true);
			text(graphics, percent, x + PAGE - font.width(percent), y, reason.percent() > 0 ? Look.BAD : Look.GOOD);
			y += 9;
		}
		String problem = lot.choices().stream().map(Choice::problem).filter(p -> !p.isEmpty()).findFirst().orElse("");
		int high = 9 * font.split(Component.literal(problem), PAGE).size();
		if (!problem.isEmpty()) {
			lines(graphics, problem, x, bottom - high - 1, PAGE, Look.BAD);
		}
		y = bottom;
		for (Choice choice : lot.choices()) {
			choice(graphics, lot, choice, x, y);
			y += 18;
		}
		int half = (PAGE - 3) / 2;
		button(graphics, "Show edges", x, y, half + 8, () -> {
			act(lot, Verb.SHOW, 0);
			onClose();
		});
		button(graphics, "Back", x + half + 11, y, PAGE - half - 11, () -> pick(""));
	}

	private void choice(GuiGraphicsExtractor graphics, Lot lot, Choice choice, int x, int y) {
		boolean sale = choice.verb() == Verb.SELL, open = choice.problem().isEmpty();
		String label = switch (choice.verb()) {
			case BUY -> "Buy for";
			case SELL -> isSure ? "Really sell for" : "Sell for";
			case BUILD -> "Have a house built";
			case RANSOM -> "Pay to keep it";
			case SHOW -> "";
		};
		boolean over = open && hovered(graphics, x, y, PAGE, 16);
		graphics.fill(x, y, x + PAGE, y + 16, over ? Look.FAINT : Look.HIGHLIGHT);
		graphics.outline(x, y, PAGE, 16, open ? Look.GOLD : Look.FAINT);
		int coins = CoinText.width(font, choice.copper()), wide = font.width(label) + 5 + coins, at = x + (PAGE - wide) / 2;
		text(graphics, label, at, y + 4, open ? Look.INK : Look.FAINT);
		CoinText.draw(graphics, font, choice.copper(), at + wide - coins, y + 4, open ? Look.INK : Look.FAINT);
		if (hovered(graphics, x, y, PAGE, 16)) {
			String hint = !open ? choice.problem() : choice.verb() == Verb.BUILD ? "Townspeople build a house in the middle of your land. They need the middle free of what you built."
				: sale ? "Everything on it goes with it. You get " + Coins.words(choice.copper()) + "." : "";
			if (!hint.isEmpty()) {
				graphics.setTooltipForNextFrame(font, font.split(Component.literal(hint), 180), graphics.mouseX(), graphics.mouseY());
			}
		}
		if (open) {
			clickable(x, y, PAGE, 16, () -> {
				if (sale && !isSure) {
					isSure = true;
				} else {
					act(lot, choice.verb(), choice.copper());
				}
			});
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		scroll -= (int) Math.signum(scrollY);
		return true;
	}
}
