package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.WorldSketch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The adventurer's journal: who you are, what you promised, what you have learned, and where it all is. */
public final class JournalScreen extends Screen {
	public enum Tab {
		CHARACTER("You", new ItemStack(Items.IRON_SWORD)),
		PROMISES("Promises", new ItemStack(Items.WRITABLE_BOOK)),
		HISTORY("Places and history", new ItemStack(Items.BOOKSHELF)),
		MAP("World map", new ItemStack(Items.FILLED_MAP)),
		/** Only in worlds with lasting wounds. */
		WOUNDS("Wounds", new ItemStack(Items.WOOL.white()));

		private final String title;
		private final ItemStack icon;

		Tab(String title, ItemStack icon) {
			this.title = title;
			this.icon = icon;
		}
	}

	private static final int MARGIN = 12;
	private static final int PAGE = Look.WIDTH / 2 - MARGIN - 8;
	private static final int MAP = Look.HEIGHT - 2 * MARGIN + 2;

	/** Dark enough to stand out on the pale map. */
	private static final int MAP_GOAL = 0xff8a2f1c;

	private record Hit(int x, int y, int width, int height, Runnable action) {
		boolean contains(double px, double py) {
			return px >= x && px < x + width && py >= y && py < y + height;
		}
	}

	private final AdventurerView view;
	private WorldSketch sketch;
	private final List<Hit> hits = new ArrayList<>();
	private Tab tab;
	/** How many rows or paragraphs are scrolled away, on the left and on the right. */
	private int listScroll;
	private int textScroll;
	private int promise;
	private int place;
	private int left;
	private int top;
	private SketchTexture texture;

	/** @param sketch the world map, or null if it has not arrived yet */
	JournalScreen(AdventurerView view, WorldSketch sketch, Tab tab) {
		super(Component.literal("Journal"));
		this.view = view;
		this.sketch = sketch;
		this.tab = tab;
		place = view.places().stream().filter(p -> p.name().equals(view.place())).mapToInt(AdventurerView.Place::id).findFirst()
			.orElse(view.places().isEmpty() ? -1 : view.places().getFirst().id());
	}

	/** The map can arrive after the journal opens. */
	void setSketch(WorldSketch sketch) {
		this.sketch = sketch;
	}

	@Override
	protected void init() {
		left = (width - Look.WIDTH) / 2;
		top = (height - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		if (texture != null) {
			texture.close();
			texture = null;
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (Hit hit : List.copyOf(hits)) {
			if (hit.contains(event.x(), event.y())) {
				hit.action().run();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		hits.clear();
		tabs(graphics, false);
		Look.panel(graphics, left, top, tab != Tab.MAP);
		tabs(graphics, true);
		switch (tab) {
			case CHARACTER -> character(graphics);
			case PROMISES -> promises(graphics);
			case HISTORY -> history(graphics);
			case MAP -> map(graphics);
			case WOUNDS -> WoundsPage.draw(this, graphics, left + MARGIN, top + MARGIN, PAGE);
		}
	}

	private boolean hasWoundsTab() {
		return minecraft.player != null && Injuries.isOn(minecraft.player);
	}

	private void open(Tab next) {
		tab = next;
		listScroll = 0;
		textScroll = 0;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int step = -(int) Math.signum(scrollY);
		if (x < left + Look.WIDTH / 2) {
			int rows = tab == Tab.PROMISES ? view.promises().size() : tab == Tab.HISTORY ? view.places().size() : 1;
			listScroll = Math.clamp(listScroll + step, 0, Math.max(0, rows - 1));
		} else {
			AdventurerView.Place chosen = view.place(place);
			int rows = tab == Tab.HISTORY && chosen != null ? chosen.known().size() : 1;
			textScroll = Math.clamp(textScroll + step, 0, Math.max(0, rows - 1));
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (DfWorldsClient.journalKey().matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Shows that a list goes on below. */
	private void more(GuiGraphicsExtractor graphics, int x) {
		text(graphics, "...", x + PAGE - 8, top + Look.HEIGHT - MARGIN - 6, Look.GOLD);
	}

	private void tabs(GuiGraphicsExtractor graphics, boolean selected) {
		for (Tab each : Tab.values()) {
			if ((each == tab) != selected || each == Tab.WOUNDS && !hasWoundsTab()) {
				continue;
			}
			int x = left + 10 + each.ordinal() * (Look.TAB + 2);
			int y = top - Look.TAB + (selected ? 6 : 4);
			Look.tab(graphics, x, y, selected);
			graphics.item(each.icon, x + 6, y + 6);
			hits.add(new Hit(x, y, Look.TAB, Look.TAB - 4, () -> open(each)));
			if (graphics.mouseX() >= x && graphics.mouseX() < x + Look.TAB && graphics.mouseY() >= y && graphics.mouseY() < y + Look.TAB - 4) {
				graphics.setTooltipForNextFrame(Component.literal(each.title), graphics.mouseX(), graphics.mouseY());
			}
		}
	}

	private void character(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN;
		int y = top + MARGIN;
		graphics.fill(x, y, x + 48, y + 66, Look.HIGHLIGHT);
		graphics.outline(x, y, 48, 66, Look.FAINT);
		if (minecraft.player != null) {
			EntityPortraitWidget.extractEntityInInventoryFollowsMouse(graphics, x + 1, y + 1, x + 47, y + 65, 28, 0.0625F, minecraft.player);
		}
		int fx = x + 54;
		heading(graphics, view.name(), fx, y + 1, PAGE - 54);
		int fy = y + 16;
		fy = lines(graphics, "Year " + view.year(), fx, fy, PAGE - 54, Look.INK) + 2;
		fy = lines(graphics, view.place().isEmpty() ? "In the wilds" : "In " + view.place(), fx, fy, PAGE - 54, Look.INK) + 2;
		long kept = view.promises().stream().filter(p -> p.state() == AdventurerView.State.KEPT).count();
		long seen = view.places().stream().filter(AdventurerView.Place::visited).count();
		fy = lines(graphics, seen + " places seen", fx, fy, PAGE - 54, Look.FAINT) + 1;
		lines(graphics, kept + (kept == 1 ? " promise kept" : " promises kept"), fx, fy, PAGE - 54, Look.FAINT);

		y += 70;
		heading(graphics, "Standing", x, y, PAGE);
		y += 14;
		for (AdventurerView.Civilization civilization : view.civilizations().stream().limit(5).toList()) {
			String name = civilization.name().startsWith("The ") ? civilization.name().substring(4) : civilization.name();
			text(graphics, font.plainSubstrByWidth(name, PAGE + 6), x, y, Look.INK);
			String rank = civilization.rank().title();
			int color = civilization.score() <= -15 ? Look.BAD : civilization.score() >= 25 ? Look.GOOD : Look.FAINT;
			text(graphics, civilization.people(), x, y + 9, Look.FAINT);
			text(graphics, rank, x + PAGE - font.width(rank), y + 9, color);
			y += 19;
		}

		x = left + Look.WIDTH - MARGIN - PAGE;
		y = top + MARGIN;
		heading(graphics, "Skills", x, y + 1, PAGE);
		y += 17;
		List<Skill> skills = new ArrayList<>(List.of(Skill.values()));
		// Only as many as fit. A skill nobody practiced comes last.
		skills.sort(Comparator.comparingInt((Skill s) -> view.skills().experience(s)).reversed());
		for (Skill skill : skills.subList(0, 9)) {
			int experience = view.skills().experience(skill);
			int level = view.skills().level(skill);
			String rank = experience == 0 ? "-" : SkillLevels.nameOf(level);
			text(graphics, skill.title(), x, y, experience == 0 ? Look.FAINT : Look.INK);
			text(graphics, rank, x + PAGE - font.width(rank), y, experience == 0 ? Look.FAINT : Look.INK);
			int from = SkillLevels.experienceFor(level);
			int next = level >= SkillLevels.MAX ? from + 1 : SkillLevels.experienceFor(level + 1);
			graphics.fill(x, y + 11, x + PAGE, y + 13, Look.BAR_BACK);
			graphics.fill(x, y + 11, x + (int) ((long) PAGE * Math.min(experience - from, next - from) / (next - from)), y + 13, Look.GOLD);
			y += 18;
		}
	}

	private void promises(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN;
		int y = top + MARGIN;
		heading(graphics, "Promises", x, y + 1, PAGE);
		y += 18;
		if (view.promises().isEmpty()) {
			lines(graphics, "You have made none yet. Talk to people in the towns.", x, y, PAGE, Look.FAINT);
			return;
		}
		for (int i = listScroll; i < view.promises().size(); i++) {
			AdventurerView.Promise each = view.promises().get(i);
			List<FormattedCharSequence> title = font.split(Component.literal(each.title()), PAGE - 14);
			int rowHeight = title.size() * 9 + 6;
			if (y + rowHeight > top + Look.HEIGHT - MARGIN) {
				more(graphics, x);
				break;
			}
			if (i == promise) {
				graphics.fill(x - 3, y - 3, x + PAGE + 3, y + rowHeight - 3, Look.HIGHLIGHT);
			}
			int mark = each.state() == AdventurerView.State.OPEN ? Look.BAD : each.state() == AdventurerView.State.RETURN ? Look.GOLD : Look.GOOD;
			graphics.fill(x, y + 1, x + 6, y + 7, Look.INK);
			graphics.fill(x + 1, y + 2, x + 5, y + 6, mark);
			int index = i;
			hits.add(new Hit(x - 3, y - 3, PAGE + 6, rowHeight, () -> promise = index));
			for (FormattedCharSequence line : title) {
				graphics.text(font, line, x + 12, y, each.state() == AdventurerView.State.KEPT ? Look.FAINT : Look.INK, true);
				y += 9;
			}
			y += 6;
		}

		AdventurerView.Promise chosen = view.promises().get(Math.min(promise, view.promises().size() - 1));
		x = left + Look.WIDTH - MARGIN - PAGE;
		y = top + MARGIN + 1;
		for (FormattedCharSequence line : font.split(Component.literal(chosen.title()).withStyle(Style.EMPTY.withBold(true)), PAGE)) {
			graphics.text(font, line, x, y, Look.INK, true);
			y += 10;
		}
		y = lines(graphics, "Asked by " + chosen.giver() + " of " + chosen.giverPlace(), x, y + 3, PAGE, Look.FAINT) + 6;
		y = lines(graphics, "\"" + chosen.plea() + "\"", x, y, PAGE, Look.INK) + 8;
		AdventurerView.Place target = view.place(chosen.placeId());
		if (chosen.state() == AdventurerView.State.KEPT) {
			lines(graphics, "You kept this promise.", x, y, PAGE, Look.GOOD);
		} else if (target != null) {
			String prefix = chosen.state() == AdventurerView.State.RETURN ? "It is done. Return to " : "";
			lines(graphics, prefix + target.name() + (prefix.isEmpty() ? " is " + chosen.direction() + "." : ", " + chosen.direction() + "."),
				x, y, PAGE, Look.INK);
			button(graphics, "Show on map", x, top + Look.HEIGHT - MARGIN - 16, PAGE, () -> {
				place = target.id();
				open(Tab.MAP);
			});
		}
	}

	private void history(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN;
		int y = top + MARGIN;
		heading(graphics, "Places", x, y + 1, PAGE);
		y += 18;
		for (AdventurerView.Place each : view.places().subList(listScroll, view.places().size())) {
			if (y + 20 > top + Look.HEIGHT - MARGIN) {
				more(graphics, x);
				break;
			}
			if (each.id() == place) {
				graphics.fill(x - 3, y - 3, x + PAGE + 3, y + 18, Look.HIGHLIGHT);
			}
			icon(graphics, each, x, y + 3);
			text(graphics, each.name(), x + 12, y, Look.INK);
			text(graphics, each.type() + (each.ruined() ? ", in ruins" : each.visited() ? "" : ", not seen"), x + 12, y + 9, Look.FAINT);
			hits.add(new Hit(x - 3, y - 3, PAGE + 6, 21, () -> {
				place = each.id();
				textScroll = 0;
			}));
			y += 21;
		}
		AdventurerView.Place chosen = view.place(place);
		if (chosen == null) {
			return;
		}
		x = left + Look.WIDTH - MARGIN - PAGE;
		y = top + MARGIN + 1;
		heading(graphics, chosen.name(), x, y, PAGE);
		y = lines(graphics, chosen.fate(), x, y + 15, PAGE, Look.FAINT) + 6;
		for (String line : chosen.known().subList(textScroll, chosen.known().size())) {
			if (y + font.split(Component.literal(line), PAGE).size() * 9 > top + Look.HEIGHT - MARGIN) {
				more(graphics, x);
				break;
			}
			y = lines(graphics, line, x, y, PAGE, Look.INK) + 5;
		}
		if (chosen.known().isEmpty()) {
			lines(graphics, "You know none of its stories. Ask the people there, or read the engravings.", x, y, PAGE, Look.FAINT);
		}
	}

	private void map(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN - 1;
		int y = top + MARGIN - 1;
		if (sketch == null) {
			lines(graphics, "The map is still being drawn.", x, y + 1, MAP, Look.FAINT);
			return;
		}
		if (texture == null) {
			texture = new SketchTexture(sketch);
		}
		graphics.fill(x - 1, y - 1, x + MAP + 1, y + MAP + 1, Look.INK);
		graphics.blit(GuiPipeline.TEXTURED, texture.location(), x, y, 0, 0, MAP, MAP, sketch.width(), sketch.height(), sketch.width(), sketch.height());
		List<Integer> goals = view.promises().stream().filter(p -> p.state() != AdventurerView.State.KEPT).map(AdventurerView.Promise::placeId).toList();
		for (AdventurerView.Place each : view.places()) {
			int px = x + mapX(each.x());
			int py = y + mapY(each.z());
			if (goals.contains(each.id())) {
				graphics.outline(px - 6, py - 6, 13, 13, MAP_GOAL);
			}
			icon(graphics, each, px - 4, py - 4);
			if (each.id() == place) {
				graphics.outline(px - 7, py - 7, 15, 15, 0xff2b1a0a);
			}
			hits.add(new Hit(px - 5, py - 5, 11, 11, () -> place = each.id()));
		}
		if (minecraft.player != null) {
			sprite(graphics, "player", x + mapX(minecraft.player.getBlockX()) - 4, y + mapY(minecraft.player.getBlockZ()) - 4);
		}
		AdventurerView.Place chosen = view.place(place);
		int tx = x + MAP + 9;
		int width = left + Look.WIDTH - MARGIN - tx;
		if (chosen == null) {
			lines(graphics, "Places appear here once you see them or hear of them.", tx, y + 1, width, Look.FAINT);
			return;
		}
		heading(graphics, chosen.name(), tx, y + 1, width);
		int ty = lines(graphics, chosen.type() + (chosen.ruined() ? ", in ruins" : ""), tx, y + 16, width, Look.FAINT) + 5;
		ty = lines(graphics, chosen.fate(), tx, ty, width, Look.INK) + 5;
		ty = lines(graphics, capital(chosen.direction()) + ".", tx, ty, width, Look.INK) + 8;
		for (AdventurerView.Promise each : view.promises()) {
			if (each.placeId() == chosen.id() && each.state() != AdventurerView.State.KEPT) {
				ty = lines(graphics, each.title(), tx, ty, width, Look.BAD) + 4;
			}
		}
	}

	private int mapX(int block) {
		return (int) ((block / (double) sketch.blocksPerPixel() + sketch.originX()) * MAP / sketch.width());
	}

	private int mapY(int block) {
		return (int) ((block / (double) sketch.blocksPerPixel() + sketch.originY()) * MAP / sketch.height());
	}

	private void icon(GuiGraphicsExtractor graphics, AdventurerView.Place place, int x, int y) {
		String name = switch (place.type()) {
			case "town", "hamlet", "monastery", "castle", "fort" -> "plains_village";
			case "fortress", "mountain halls", "hillocks" -> "snowy_village";
			case "forest retreat" -> "jungle_temple";
			case "dark fortress", "dark pits" -> "woodland_mansion";
			case "tower" -> "trial_chambers";
			case "camp" -> "abandoned_camp";
			default -> "target_x";
		};
		sprite(graphics, place.ruined() ? "ancient_city" : name, x, y);
	}

	private void sprite(GuiGraphicsExtractor graphics, String name, int x, int y) {
		graphics.blit(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("textures/map/decorations/" + name + ".png"), x, y, 0, 0, 8, 8, 8, 8);
	}

	void button(GuiGraphicsExtractor graphics, String label, int x, int y, int width, Runnable action) {
		boolean hovered = graphics.mouseX() >= x && graphics.mouseX() < x + width && graphics.mouseY() >= y && graphics.mouseY() < y + 16;
		graphics.fill(x, y, x + width, y + 16, hovered ? Look.FAINT : Look.HIGHLIGHT);
		graphics.outline(x, y, width, 16, Look.FAINT);
		text(graphics, label, x + (width - font.width(label)) / 2, y + 4, Look.INK);
		hits.add(new Hit(x, y, width, 16, action));
	}

	void heading(GuiGraphicsExtractor graphics, String words, int x, int y, int width) {
		graphics.text(font, Component.literal(words).withStyle(Style.EMPTY.withBold(true)), x, y, Look.INK, true);
		graphics.fill(x, y + 10, x + width, y + 11, Look.GOLD);
	}

	void text(GuiGraphicsExtractor graphics, String words, int x, int y, int color) {
		graphics.text(font, words, x, y, color, true);
	}

	/** Draws wrapped text and returns the y below it. */
	int lines(GuiGraphicsExtractor graphics, String words, int x, int y, int width, int color) {
		for (FormattedCharSequence line : font.split(Component.literal(words), width)) {
			graphics.text(font, line, x, y, color, true);
			y += 9;
		}
		return y;
	}

	private static String capital(String words) {
		return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}
}
