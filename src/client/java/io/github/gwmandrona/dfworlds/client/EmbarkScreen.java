package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.embark.Descriptions;
import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import io.github.gwmandrona.dfworlds.embark.Good;
import io.github.gwmandrona.dfworlds.embark.Loadout;
import io.github.gwmandrona.dfworlds.embark.People;
import io.github.gwmandrona.dfworlds.embark.Setting;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.ui.WorldSketch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Who the player will be, where they come from and what they bring. Everything is filled in from the start, so a player in
 * a hurry only has to press the button.
 */
final class EmbarkScreen extends StoneScreen {
	enum Tab {
		PEOPLE("Your people", new ItemStack(Items.PLAYER_HEAD)),
		HOME("Your hometown", new ItemStack(Items.OAK_DOOR)),
		SKILLS("Skills", new ItemStack(Items.IRON_SWORD)),
		GOODS("Goods", new ItemStack(Items.CHEST));

		private final String title;
		private final ItemStack icon;

		Tab(String title, ItemStack icon) {
			this.title = title;
			this.icon = icon;
		}
	}

	private static final int ROW = 21;
	private static final int SKILL_ROW = 15;
	private static final int CELL = 22;
	private static final int COLUMNS = 6;
	private static final int MAP = 76;
	/** The width of the word before the field for the name. */
	private static final int NAME = 30;
	/** The peoples of Dwarf Fortress's adventure mode. A player looks for these, so say so when one is missing. */
	private static final List<String> EXPECTED = List.of("DWARF", "HUMAN", "ELF", "GOBLIN");

	private final EmbarkPayloads.Offer offer;
	/** False while the welcome page shows. */
	private boolean welcomed;
	private Tab tab = Tab.PEOPLE;
	/** The skill or good that is described, which stays after the pointer leaves it. */
	private Skill skill;
	private Good good;
	/** Null for an outsider. */
	private People people;
	private People.Home home;
	private Loadout loadout;
	/** True once the player changed skills or goods. Until then, each people brings its own usual things. */
	private boolean ownChoice;
	private boolean waiting;
	/** What the player typed, or null while the suggested name stands. */
	private String ownName;
	private EditBox name;
	private int scroll;
	private SketchTexture texture;

	/** @param before the screen this one replaces, to keep what was chosen there, or null */
	EmbarkScreen(EmbarkPayloads.Offer offer, EmbarkScreen before) {
		super(Component.literal("Embark"));
		this.offer = offer;
		people = offer.peoples().stream().filter(p -> p.race().equals("DWARF")).findFirst()
			.orElse(offer.peoples().isEmpty() ? null : offer.peoples().getFirst());
		if (before != null) {
			welcomed = before.welcomed;
			tab = before.tab;
			skill = before.skill;
			good = before.good;
			people = before.people == null ? null
				: offer.peoples().stream().filter(p -> p.civId() == before.people.civId()).findFirst().orElse(people);
		}
		home = people == null ? null : people.homes().getFirst();
		if (before != null && before.home != null && people != null) {
			home = people.homes().stream().filter(h -> h.siteId() == before.home.siteId()).findFirst().orElse(home);
		}
		ownChoice = before != null && before.ownChoice;
		ownName = before == null ? null : before.ownName;
		loadout = ownChoice ? before.loadout.soldTo(race()) : Loadout.usual(race());
	}

	private String race() {
		return people == null ? "" : people.race();
	}

	/** The name that suits where they come from, unless the player has a better one. */
	private String name() {
		String usual = offer.names().getOrDefault(-1, "");
		return ownName != null ? ownName : people == null ? usual : offer.names().getOrDefault(people.civId(), usual);
	}

	@Override
	protected void init() {
		super.init();
		name = new EditBox(font, 0, 0, PAGE - NAME, 16, Component.literal("Name"));
		name.setMaxLength(Legends.LONGEST_NAME);
		name.setHint(Component.literal("Your name"));
		name.setValue(name());
		name.setResponder(typed -> {
			if (!typed.equals(name())) {
				ownName = typed;
			}
		});
		// Not a renderable widget, because those are drawn before the stone.
		addWidget(name);
	}

	/** Leaving is not an answer, but a player can always reach the menu, and with it the way out of the world. */
	@Override
	public void onClose() {
		minecraft.gui.setScreen(new PauseScreen(true));
	}

	@Override
	public void removed() {
		if (texture != null) {
			texture.close();
			texture = null;
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (!welcomed) {
			return true;
		}
		int rows = switch (tab) {
			case PEOPLE -> offer.peoples().size() + 1 - bottomRows(ROW);
			case HOME -> people == null ? 0 : people.homes().size() - bottomRows(ROW);
			case SKILLS -> SkillsPage.known(minecraft.player).size() - bottomRows(SKILL_ROW);
			case GOODS -> 0;
		};
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, rows));
		return true;
	}

	/** How many rows of a list fit below its heading. */
	private static int bottomRows(int height) {
		return (Look.HEIGHT - 2 * MARGIN - 18 - 22) / height;
	}

	private void open(Tab next) {
		setFocused(null);
		tab = next;
		scroll = 0;
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		name.setVisible(welcomed && tab == Tab.PEOPLE);
		if (!welcomed) {
			welcome(graphics);
			return;
		}
		tabs(graphics, false);
		Look.panel(graphics, left, top, true);
		tabs(graphics, true);
		int x = left + MARGIN;
		int y = top + MARGIN;
		int right = left + Look.WIDTH - MARGIN - PAGE;
		switch (tab) {
			case PEOPLE -> people(graphics, x, y, right);
			case HOME -> home(graphics, x, y, right);
			case SKILLS -> skills(graphics, x, y, right);
			case GOODS -> goods(graphics, x, y, right);
		}
		int bottom = top + Look.HEIGHT - MARGIN - 16;
		if (tab == Tab.PEOPLE) {
			text(graphics, "Name", x, bottom + 4, Look.GOLD);
			name.setPosition(x + NAME, bottom);
			name.extractRenderState(graphics);
			lines(graphics, offer.problem(), x, bottom - 19, PAGE, Look.BAD);
		} else if (offer.problem().isEmpty()) {
			text(graphics, loadout.pointsLeft() + " of " + Loadout.POINTS + " points left", x, bottom + 4,
				loadout.pointsLeft() > 0 ? Look.GOLD : Look.FAINT);
		} else {
			lines(graphics, offer.problem(), x, bottom - 1, PAGE, Look.BAD);
		}
		button(graphics, waiting ? "Setting out..." : "Set out", right, bottom, PAGE, this::setOut);
	}

	/** What kind of world this is, and what the player is about to be asked. */
	private void welcome(GuiGraphicsExtractor graphics) {
		Look.panel(graphics, left, top, false);
		Setting setting = offer.setting();
		int x = left + MARGIN;
		int y = top + MARGIN;
		int width = Look.WIDTH - 2 * MARGIN;
		// Only the first character goes by the name of the account.
		boolean first = offer.names().size() <= 1;
		heading(graphics, !first ? "Someone new" : setting.world().isEmpty() ? "Welcome" : "Welcome to " + within(setting.world()), x, y + 1, width);
		y = lines(graphics, first ? "This world was made in Dwarf Fortress. For " + setting.year()
			+ " years its peoples built, fought and told tales, and all of it left traces that you can find."
			: "It is the year " + setting.year() + ", and the world goes on. Whoever you were is part of its story now. Their friends, their enemies and what they left behind are still out there.",
			x, y + 18, width, Look.INK) + 4;
		y = lines(graphics, count(setting.towns(), "living town", "living towns") + ", " + count(setting.ruins(), "ruin", "ruins") + ", "
			+ count(setting.beasts(), "beast of legend", "beasts of legend") + ".", x, y, width, Look.GOLD) + 7;
		y = lines(graphics, first ? "First, make a character:" : "Now make another character:", x, y, width, Look.INK) + 5;
		y = choice(graphics, Tab.PEOPLE, "Who raised you, and who your enemies are.", x, y);
		y = choice(graphics, Tab.HOME, "The town where you start and are known.", x, y);
		y = choice(graphics, Tab.SKILLS, "What you are good at. All of them grow with use.", x, y);
		choice(graphics, Tab.GOODS, "What you carry on the first day.", x, y);
		int bottom = top + Look.HEIGHT - MARGIN - 16;
		// Not where the next page has its button to set out, or a double click would skip every choice.
		button(graphics, "Make my character", x, bottom, PAGE, () -> welcomed = true);
		text(graphics, "All is filled in already.", left + Look.WIDTH - MARGIN - PAGE, bottom + 4, Look.FAINT);
	}

	private int choice(GuiGraphicsExtractor graphics, Tab of, String meaning, int x, int y) {
		graphics.item(of.icon, x, y - 4);
		text(graphics, of.title, x + 22, y, Look.GOLD);
		text(graphics, meaning, x + 22, y + 9, Look.FAINT);
		return y + 21;
	}

	private static String count(int number, String one, String many) {
		return number + " " + (number == 1 ? one : many);
	}

	private static String within(String name) {
		return name.startsWith("The ") ? "the " + name.substring(4) : name;
	}

	private void setOut() {
		if (!waiting) {
			waiting = true;
			ClientPlayNetworking.send(new EmbarkPayloads.SetOut(home == null ? -1 : home.siteId(), loadout, name()));
		}
	}

	private void tabs(GuiGraphicsExtractor graphics, boolean selected) {
		for (Tab each : Tab.values()) {
			if ((each == tab) == selected) {
				tab(graphics, each.ordinal(), Tab.values().length, each.title, each.icon, selected, () -> open(each));
			}
		}
	}

	private void row(GuiGraphicsExtractor graphics, int x, int y, String name, String detail, boolean chosen, Runnable choose) {
		if (chosen) {
			graphics.fill(x - 3, y - 3, x + PAGE + 3, y + ROW - 3, Look.HIGHLIGHT);
		}
		text(graphics, font.plainSubstrByWidth(name, PAGE + 6), x, y, chosen ? Look.GOLD : Look.INK);
		text(graphics, font.plainSubstrByWidth(detail, PAGE), x, y + 9, Look.FAINT);
		clickable(x - 3, y - 3, PAGE + 6, ROW, choose);
	}

	private void scrollHint(GuiGraphicsExtractor graphics, int x, int y, int rows, int fitting) {
		if (rows > fitting) {
			String shown = scroll + 1 + "-" + Math.min(rows, scroll + fitting) + " of " + rows;
			text(graphics, shown, x + PAGE - font.width(shown), y + 1, Look.FAINT);
		}
	}

	private void choose(People next) {
		people = next;
		home = next == null ? null : next.homes().getFirst();
		loadout = ownChoice ? loadout.soldTo(race()) : Loadout.usual(race());
		name.setValue(name());
	}

	private void people(GuiGraphicsExtractor graphics, int x, int y, int right) {
		heading(graphics, "Your people", x, y + 1, PAGE);
		int fitting = bottomRows(ROW);
		scrollHint(graphics, x, y, offer.peoples().size() + 1, fitting);
		int rowY = y + 18;
		for (int i = scroll; i < Math.min(scroll + fitting, offer.peoples().size() + 1); i++) {
			if (i == offer.peoples().size()) {
				row(graphics, x, rowY, "An outsider", "from far away", people == null, () -> choose(null));
			} else {
				People each = offer.peoples().get(i);
				String towns = each.homes().size() == 1 ? "1 town" : each.homes().size() + " towns";
				row(graphics, x, rowY, withoutThe(each.name()), Names.people(each.race()) + ", " + towns, each == people, () -> choose(each));
			}
			rowY += ROW;
		}

		heading(graphics, people == null ? "An outsider" : capital(Names.people(people.race())), right, y + 1, PAGE);
		int ty = lines(graphics, Descriptions.ofPeople(race()), right, y + 18, PAGE, Look.INK) + 5;
		if (people == null) {
			ty = lines(graphics, "Nobody knows you, and nobody hates you yet.", right, ty, PAGE, Look.INK) + 5;
			ty = lines(graphics, "You start where this world begins, with no town to call home.", right, ty, PAGE, Look.INK) + 5;
		} else {
			ty = lines(graphics, "You start in one of their towns, respected by your own people.", right, ty, PAGE, Look.GOOD) + 5;
			if (people.isGoblin()) {
				ty = lines(graphics, "Goblins leave you in peace unless you strike first. Most other peoples distrust you.", right, ty, PAGE, Look.INK) + 5;
			}
			if (people.enemies().isEmpty()) {
				ty = lines(graphics, "They are at war with nobody.", right, ty, PAGE, Look.INK) + 5;
			} else {
				ty = lines(graphics, "At war, so your enemies too:", right, ty, PAGE, Look.INK);
				int most = 3;
				for (String enemy : people.enemies().subList(0, Math.min(most, people.enemies().size()))) {
					text(graphics, font.plainSubstrByWidth(withoutThe(enemy), PAGE + 6), right, ty, Look.BAD);
					ty += 9;
				}
				if (people.enemies().size() > most) {
					text(graphics, "and " + (people.enemies().size() - most) + " more", right, ty, Look.BAD);
					ty += 9;
				}
				ty += 5;
			}
		}
		String gone = missingPeoples();
		String without = "No living town: " + gone + ".";
		if (!gone.isEmpty() && ty + height(without) <= top + Look.HEIGHT - MARGIN - 18) {
			lines(graphics, without, right, ty, PAGE, Look.FAINT);
		}
	}

	private int height(String words) {
		return font.split(Component.literal(words), PAGE).size() * 9;
	}

	private String missingPeoples() {
		List<String> gone = new ArrayList<>();
		for (String race : EXPECTED) {
			if (offer.peoples().stream().noneMatch(p -> p.race().equals(race))) {
				gone.add(Names.people(race));
			}
		}
		return String.join(", ", gone);
	}

	private static String capital(String words) {
		return Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}

	private static String withoutThe(String name) {
		return name.startsWith("The ") ? name.substring(4) : name;
	}

	private void home(GuiGraphicsExtractor graphics, int x, int y, int right) {
		heading(graphics, "Your hometown", x, y + 1, PAGE);
		if (people == null) {
			lines(graphics, "An outsider has none. Choose a people first if you want a home.", x, y + 18, PAGE, Look.FAINT);
		} else {
			int fitting = bottomRows(ROW);
			scrollHint(graphics, x, y, people.homes().size(), fitting);
			int rowY = y + 18;
			for (int i = scroll; i < Math.min(scroll + fitting, people.homes().size()); i++) {
				People.Home each = people.homes().get(i);
				String known = each.people() == 1 ? "1 known person" : each.people() + " known people";
				row(graphics, x, rowY, each.name(), each.type() + ", " + known, each == home, () -> home = each);
				rowY += ROW;
			}
		}
		map(graphics, right + (PAGE - MAP) / 2, y);
		if (home != null) {
			int ty = lines(graphics, home.about(), right, y + MAP + 4, PAGE, Look.INK) + 3;
			String story = home.story().isEmpty() ? "Nothing much ever happened there." : home.story();
			if (ty + height(story) <= top + Look.HEIGHT - MARGIN - 17) {
				lines(graphics, story, right, ty, PAGE, Look.FAINT);
			}
		}
	}

	private void map(GuiGraphicsExtractor graphics, int x, int y) {
		WorldSketch sketch = DfWorldsClient.sketch();
		graphics.fill(x - 1, y - 1, x + MAP + 1, y + MAP + 1, Look.BAR_BACK);
		if (sketch == null) {
			lines(graphics, "The map is still being drawn.", x + 4, y + 4, MAP - 8, Look.FAINT);
			return;
		}
		if (texture == null) {
			texture = new SketchTexture(sketch);
		}
		graphics.blit(GuiPipeline.TEXTURED, texture.location(), x, y, 0, 0, MAP, MAP, sketch.width(), sketch.height(), sketch.width(), sketch.height());
		if (people == null) {
			return;
		}
		for (People.Home each : people.homes()) {
			int px = x + (int) ((each.x() / (double) sketch.blocksPerPixel() + sketch.originX()) * MAP / sketch.width());
			int py = y + (int) ((each.z() / (double) sketch.blocksPerPixel() + sketch.originY()) * MAP / sketch.height());
			if (each == home) {
				graphics.fill(px - 4, py - 4, px + 5, py + 5, Look.BAR_BACK);
				graphics.fill(px - 3, py - 3, px + 4, py + 4, Look.GOLD);
			} else {
				graphics.fill(px - 2, py - 2, px + 3, py + 3, Look.BAR_BACK);
				graphics.fill(px - 1, py - 1, px + 2, py + 2, Look.INK);
			}
			clickable(px - 4, py - 4, 9, 9, () -> home = each);
			if (hovered(graphics, px - 4, py - 4, 9, 9)) {
				graphics.setTooltipForNextFrame(Component.literal(each.name()), graphics.mouseX(), graphics.mouseY());
			}
		}
	}

	/** For tests: chooses this town and the people who live there. */
	void startIn(int siteId) {
		for (People each : offer.peoples()) {
			for (People.Home town : each.homes()) {
				if (town.siteId() == siteId) {
					choose(each);
					home = town;
				}
			}
		}
	}

	/** Changes skills or goods if the rules allow it. */
	private void change(Loadout next) {
		if (next.isAllowed(race())) {
			loadout = next;
			ownChoice = true;
		}
	}

	/** A small square button. Faint if it would do nothing. */
	private void step(GuiGraphicsExtractor graphics, String sign, int x, int y, Loadout next) {
		boolean possible = next.isAllowed(race());
		graphics.fill(x, y, x + 11, y + 11, possible && hovered(graphics, x, y, 11, 11) ? Look.FAINT : Look.HIGHLIGHT);
		text(graphics, sign, x + (12 - font.width(sign)) / 2, y + 2, possible ? Look.INK : 0xff5a5a62);
		clickable(x, y, 11, 11, () -> change(next));
	}

	private void skills(GuiGraphicsExtractor graphics, int x, int y, int right) {
		heading(graphics, "Skills", x, y + 1, PAGE);
		List<Skill> skills = SkillsPage.known(minecraft.player);
		int fitting = bottomRows(SKILL_ROW);
		scrollHint(graphics, x, y, skills.size(), fitting);
		int rowY = y + 17;
		for (int i = scroll; i < Math.min(scroll + fitting, skills.size()); i++) {
			Skill each = skills.get(i);
			int level = loadout.level(each);
			if (hovered(graphics, x - 3, rowY - 2, PAGE + 6, SKILL_ROW)) {
				skill = each;
			}
			if (skill == each) {
				graphics.fill(x - 3, rowY - 2, x + PAGE + 3, rowY + SKILL_ROW - 2, Look.HIGHLIGHT);
			}
			text(graphics, each.title(), x, rowY + 2, level == 0 ? Look.FAINT : Look.INK);
			step(graphics, "-", x + PAGE - 38, rowY, loadout.with(each, level - 1));
			String number = String.valueOf(level);
			text(graphics, number, x + PAGE - 19 - font.width(number) / 2, rowY + 2, level == 0 ? Look.FAINT : Look.GOLD);
			step(graphics, "+", x + PAGE - 11, rowY, loadout.with(each, level + 1));
			rowY += SKILL_ROW;
		}

		heading(graphics, skill == null ? "What you can do" : skill.title(), right, y + 1, PAGE);
		int ty = y + 18;
		if (skill != null) {
			int level = loadout.level(skill);
			ty = lines(graphics, level == 0 ? "You never learned this." : SkillLevels.nameOf(level) + ": " + skill.effect(level), right, ty, PAGE, Look.INK) + 5;
			ty = lines(graphics, "At its best, Legendary: " + skill.effect(SkillLevels.LEGENDARY), right, ty, PAGE, Look.FAINT) + 5;
			ty = lines(graphics, "To get better: " + skill.practice(), right, ty, PAGE, Look.FAINT) + 5;
			lines(graphics, level == Loadout.HIGHEST_SKILL ? "You learn the rest in play."
				: SkillLevels.nameOf(level + 1) + " costs " + (level + 1) + (level == 0 ? " point." : " more points."), right, ty, PAGE, Look.GOLD);
			return;
		}
		for (Skill each : skills) {
			if (loadout.level(each) > 0 && ty < top + Look.HEIGHT - MARGIN - 75) {
				text(graphics, each.title() + ": " + SkillLevels.nameOf(loadout.level(each)), right, ty, Look.INK);
				ty += 11;
			}
		}
		lines(graphics, "Each skill gives a small bonus that grows as you use it. Point at one to read about it.", right, ty + 5, PAGE, Look.FAINT);
	}

	private void goods(GuiGraphicsExtractor graphics, int x, int y, int right) {
		heading(graphics, "Goods", x, y + 1, PAGE);
		List<Good> sold = Good.soldTo(race());
		for (int i = 0; i < sold.size(); i++) {
			Good each = sold.get(i);
			int cx = x + 1 + i % COLUMNS * (CELL + 1);
			int cy = y + 15 + i / COLUMNS * (CELL + 1);
			int helpings = loadout.helpings(each);
			boolean pointing = hovered(graphics, cx, cy, CELL, CELL);
			graphics.fill(cx, cy, cx + CELL, cy + CELL, pointing ? Look.FAINT : Look.HIGHLIGHT);
			if (helpings > 0) {
				graphics.outline(cx, cy, CELL, CELL, Look.GOLD);
			}
			ItemStack stack = stack(each);
			graphics.item(stack, cx + 3, cy + 3);
			if (helpings > 0) {
				graphics.itemDecorations(font, stack, cx + 3, cy + 3, String.valueOf(each.count() * helpings));
			}
			clickable(cx, cy, CELL, CELL, () -> change(loadout.with(each, helpings + 1)), () -> change(loadout.with(each, helpings - 1)));
			if (pointing) {
				good = each;
			}
		}

		// Below the goods, because a tooltip would hide the list beside them.
		int by = y + 15 + 5 * (CELL + 1) + 1;
		if (good == null || !good.isSoldTo(race())) {
			lines(graphics, "Click to add, right-click to put back. Point at something to read about it.", x, by, PAGE, Look.FAINT);
		} else {
			int helpings = loadout.helpings(good);
			boolean more = loadout.with(good, helpings + 1).isAllowed(race());
			text(graphics, name(good, 1), x, by, Look.INK);
			lines(graphics, good.about(), x, by + 9, PAGE, Look.FAINT);
			String price = "Costs " + good.price() + (more ? "" : helpings == good.most() ? ", no room for more" : ", too expensive");
			text(graphics, price, x, by + 27, more ? Look.GOLD : Look.BAD);
		}

		heading(graphics, "What you bring", right, y + 1, PAGE);
		int ty = y + 15;
		int end = top + Look.HEIGHT - MARGIN - 31;
		for (Good each : sold) {
			int helpings = loadout.helpings(each);
			if (helpings == 0) {
				continue;
			}
			if (ty + 10 > end) {
				text(graphics, "...", right, ty, Look.FAINT);
				break;
			}
			String price = String.valueOf(each.price() * helpings);
			text(graphics, font.plainSubstrByWidth(name(each, helpings), PAGE - 16), right, ty, each == good ? Look.GOLD : Look.INK);
			text(graphics, price, right + PAGE - font.width(price), ty, Look.FAINT);
			ty += 10;
		}
		String clear = "Put it all back";
		int cy = end + 2;
		boolean pointing = hovered(graphics, right, cy, font.width(clear), 9);
		if (!loadout.goods().isEmpty()) {
			text(graphics, clear, right, cy, pointing ? Look.GOLD : Look.FAINT);
			clickable(right, cy - 1, font.width(clear), 10, () -> change(new Loadout(loadout.skills(), Map.of())));
		}
	}

	private static ItemStack stack(Good good) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(good.item())));
	}

	private static String name(Good good, int helpings) {
		String name = good.title().isEmpty() ? stack(good).getHoverName().getString() : good.title();
		int count = good.count() * helpings;
		return count == 1 ? name : name + " x" + count;
	}
}
