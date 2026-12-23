package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.WorldSketch;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The adventurer's journal: who you are, who travels with you, what you promised, what you have learned, and where it all is. */
public final class JournalScreen extends Screen {
	public enum Tab {
		CHARACTER("You", new ItemStack(Items.IRON_SWORD)),
		SKILLS("Skills", new ItemStack(Items.IRON_PICKAXE)),
		PARTY("Party", new ItemStack(Items.SHIELD)),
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

	/** As many as fit on the first page. */
	private static final int BEST_SKILLS = 8;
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

	private AdventurerView view;
	private final SkillsPage skills;
	private WorldSketch sketch;
	private final List<Hit> hits = new ArrayList<>();
	private Tab tab;
	/** How many rows or paragraphs are scrolled away, on the left and on the right. */
	private int listScroll;
	private int textScroll;
	private int promise;
	private int place;
	/** The figure id of the companion on the party page. */
	private int companion = -1;
	/** The marker chosen on the map, which hides the chosen place. */
	private int marker = MapMarker.NEW;
	/** The marker being made or changed, or null. */
	private MapMarker draft;
	private EditBox draftName;
	/** True while the next click on the map says where the marker goes. */
	private boolean placing;
	/** True once a button that cannot be undone was clicked. It takes a second click. */
	private boolean sure;
	/** True from saving a new marker until the server has given it an id. */
	private boolean awaitingMarker;
	private int left;
	private int top;
	private SketchTexture texture;
	/** {@link io.github.gwmandrona.dfworlds.ui.Borders#cells()} of the borders on the map. */
	private int[] realms = {};

	/** @param sketch the world map, or null if it has not arrived yet */
	JournalScreen(AdventurerView view, WorldSketch sketch, Tab tab) {
		super(Component.literal("Journal"));
		this.view = view;
		skills = new SkillsPage(this, view.skills(), Minecraft.getInstance().player);
		this.sketch = sketch;
		this.tab = tab;
		place = view.places().stream().filter(p -> p.name().equals(view.place())).mapToInt(AdventurerView.Place::id).findFirst()
			.orElse(view.places().isEmpty() ? -1 : view.places().getFirst().id());
	}

	/** What the server knows after a change made here. */
	void setView(AdventurerView view) {
		if (!view.borders().equals(this.view.borders())) {
			forgetTexture();
		}
		this.view = view;
		if (awaitingMarker) {
			awaitingMarker = false;
			marker = view.markers().stream().mapToInt(MapMarker::id).max().orElse(MapMarker.NEW);
		}
	}

	/** The map can arrive after the journal opens. */
	void setSketch(WorldSketch sketch) {
		this.sketch = sketch;
	}

	@Override
	protected void init() {
		left = (width - Look.WIDTH) / 2;
		top = (height - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
		if (draft != null) {
			// The window changed its size.
			edit(draft.named(draftName.getValue()));
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		forgetTexture();
	}

	/** The map is drawn again when it is next shown. */
	private void forgetTexture() {
		if (texture != null) {
			texture.close();
			texture = null;
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (tab == Tab.MAP && sketch != null && overMap(event.x(), event.y()) && (placing || event.isRightMouse())) {
			placeMarker(event.x(), event.y());
			return true;
		}
		// What was drawn last is on top.
		for (Hit hit : List.copyOf(hits).reversed()) {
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
			case SKILLS -> skills.draw(graphics, view.skills(), left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case PARTY -> party(graphics);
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
		sure = false;
		stopEditing();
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
		if (draft != null || placing) {
			if (event.isEscape()) {
				stopEditing();
				return true;
			}
			if (draft != null && event.isConfirmation()) {
				saveDraft();
				return true;
			}
			// The journal's own key is also a letter.
			return super.keyPressed(event);
		}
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
			if (over(graphics, x, y, Look.TAB, Look.TAB - 4)) {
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
		List<Skill> skills = new ArrayList<>(SkillsPage.known(minecraft.player));
		// Only as many as fit. A skill nobody practiced comes last.
		skills.sort(Comparator.comparingInt((Skill s) -> view.skills().experience(s)).reversed());
		for (Skill skill : skills.subList(0, BEST_SKILLS)) {
			SkillsPage.line(this, graphics, skill, view.skills(), x, y, PAGE);
			y += 18;
		}
		button(graphics, "See all skills", x, top + Look.HEIGHT - MARGIN - 16, PAGE, () -> open(Tab.SKILLS));
	}

	void skill(GuiGraphicsExtractor graphics, Skill skill, SkillSheet sheet, int x, int y) {
		boolean none = sheet.experience(skill) == 0;
		String rank = none ? "-" : SkillLevels.nameOf(sheet.level(skill));
		text(graphics, skill.title(), x, y, none ? Look.FAINT : Look.INK);
		text(graphics, rank, x + PAGE - font.width(rank), y, none ? Look.FAINT : Look.INK);
	}

	private void party(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN;
		int y = top + MARGIN;
		heading(graphics, "Party", x, y + 1, PAGE);
		y += 18;
		if (view.party().isEmpty()) {
			lines(graphics, "You travel alone. People who trust you may come along if you ask. Keep a promise to their town first.",
				x, y, PAGE, Look.FAINT);
			return;
		}
		AdventurerView.Companion chosen = view.party().stream().filter(c -> c.figureId() == companion).findFirst().orElse(view.party().getFirst());
		for (AdventurerView.Companion each : view.party()) {
			if (each == chosen) {
				graphics.fill(x - 3, y - 3, x + PAGE + 3, y + 30, Look.HIGHLIGHT);
			}
			hits.add(new Hit(x - 3, y - 3, PAGE + 6, 33, () -> {
				companion = each.figureId();
				sure = false;
			}));
			text(graphics, font.plainSubstrByWidth(each.name(), PAGE), x, y, Look.INK);
			boolean lost = each.reach() == AdventurerView.Reach.LOST;
			text(graphics, lost ? "Out of sight" : each.waiting() ? "Waiting" : "Following", x, y + 10, Look.FAINT);
			if (!lost) {
				health(graphics, each, x, y + 21, PAGE);
			}
			y += 36;
		}
		lines(graphics, "To hand over a weapon, armor or food, hold it, crouch and use it on them.", x, top + Look.HEIGHT - MARGIN - 27, PAGE, Look.FAINT);
		companion(graphics, chosen, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN);
	}

	private void companion(GuiGraphicsExtractor graphics, AdventurerView.Companion chosen, int x, int y) {
		heading(graphics, font.plainSubstrByWidth(chosen.name(), PAGE - 10), x, y + 1, PAGE);
		y += 16;
		if (chosen.reach() == AdventurerView.Reach.LOST) {
			y = lines(graphics, capital(chosen.people()), x, y, PAGE, Look.FAINT) + 6;
			lines(graphics, "Too far away to see. " + (chosen.direction().isEmpty() ? "Nobody knows where." : "Last seen " + chosen.direction() + "."),
				x, y, PAGE, Look.INK);
			return;
		}
		graphics.fill(x, y, x + 40, y + 54, Look.HIGHLIGHT);
		graphics.outline(x, y, 40, 54, Look.FAINT);
		LivingEntity body = body(chosen);
		if (body != null) {
			// Large enough that the name above the head falls outside.
			EntityPortraitWidget.extractEntityInInventoryFollowsMouse(graphics, x + 1, y + 1, x + 39, y + 53, 26, 0.0625F, body);
		}
		int fx = x + 46;
		int fy = lines(graphics, capital(chosen.people()), fx, y, PAGE - 46, Look.FAINT) + 3;
		float health = health(chosen);
		text(graphics, "Health " + (int) Math.ceil(health) + " / " + (int) chosen.maxHealth(), fx, fy, health <= chosen.maxHealth() * 0.3F ? Look.BAD : Look.INK);
		text(graphics, "Armor " + chosen.armor(), fx, fy + 10, Look.INK);
		if (!chosen.wounds().isEmpty()) {
			text(graphics, "Wounded", fx, fy + 20, Look.BAD);
			if (over(graphics, fx, fy + 20, PAGE - 46, 9)) {
				graphics.setTooltipForNextFrame(Component.literal(capital(chosen.wounds())), graphics.mouseX(), graphics.mouseY());
			}
		}

		y += 59;
		text(graphics, "Gear", x, y, Look.GOLD);
		int gx = x + 30;
		for (AdventurerView.Gear gear : chosen.gear()) {
			graphics.fill(gx, y - 4, gx + 18, y + 14, Look.HIGHLIGHT);
			graphics.item(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(gear.item()))), gx + 1, y - 3);
			if (over(graphics, gx, y - 4, 18, 18)) {
				graphics.setTooltipForNextFrame(Component.literal(gear.name() + (gear.lent() ? " (from you)" : " (their own)")), graphics.mouseX(), graphics.mouseY());
			}
			gx += 18;
		}
		y += 19;
		text(graphics, "Skills", x, y, Look.GOLD);
		y += 11;
		List<Skill> skills = Arrays.stream(Skill.values()).filter(s -> chosen.skills().experience(s) > 0)
			.sorted(Comparator.comparingInt((Skill s) -> chosen.skills().experience(s)).reversed()).limit(5).toList();
		if (skills.isEmpty()) {
			text(graphics, "Still learning to fight", x, y, Look.FAINT);
		}
		for (Skill each : skills) {
			skill(graphics, each, chosen.skills(), x, y);
			y += 10;
		}

		y = top + Look.HEIGHT - MARGIN - 16;
		if (chosen.reach() == AdventurerView.Reach.FAR) {
			lines(graphics, "Too far away to hear you, " + chosen.direction() + ".", x, y - 3, PAGE, Look.FAINT);
			return;
		}
		int half = PAGE / 2 - 2;
		button(graphics, chosen.waiting() ? "Follow me" : "Wait here", x, y, half,
			() -> order(chosen, chosen.waiting() ? AdventurerView.Order.FOLLOW : AdventurerView.Order.WAIT));
		button(graphics, sure ? "Really part?" : "Part ways", x + PAGE - half, y, half, () -> {
			if (sure) {
				order(chosen, AdventurerView.Order.PART);
			} else {
				sure = true;
			}
		});
	}

	private void order(AdventurerView.Companion to, AdventurerView.Order order) {
		sure = false;
		ClientPlayNetworking.send(new Payloads.Order(to.figureId(), order));
	}

	/** The companion as this client sees them, or null. */
	private LivingEntity body(AdventurerView.Companion companion) {
		return minecraft.level != null && minecraft.level.getEntity(companion.entityId()) instanceof LivingEntity body ? body : null;
	}

	/** Up to date even in a fight, as long as the companion is in view. */
	private float health(AdventurerView.Companion companion) {
		LivingEntity body = body(companion);
		return body == null ? companion.health() : body.getHealth();
	}

	private void health(GuiGraphicsExtractor graphics, AdventurerView.Companion companion, int x, int y, int width) {
		float part = Math.clamp(health(companion) / Math.max(1, companion.maxHealth()), 0, 1);
		graphics.fill(x, y, x + width, y + 4, Look.BAR_BACK);
		graphics.fill(x, y, x + Math.round(width * part), y + 4, part <= 0.3F ? Look.BAD : Look.GOOD);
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
				marker = MapMarker.NEW;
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
			realms = view.borders().cells();
			// Lines thinner than a pixel on the screen would come and go.
			texture = new SketchTexture(sketch.with(view.borders(), Math.max(1, Math.round(sketch.width() / (float) MAP))));
		}
		graphics.fill(x - 1, y - 1, x + MAP + 1, y + MAP + 1, Look.INK);
		graphics.blit(GuiPipeline.TEXTURED, texture.location(), x, y, 0, 0, MAP, MAP, sketch.width(), sketch.height(), sketch.width(), sketch.height());
		String realm = realmAt(graphics.mouseX() - x, graphics.mouseY() - y);
		if (!realm.isEmpty() && !placing) {
			// Whatever stands there says its own name instead.
			graphics.setTooltipForNextFrame(Component.literal(realm), graphics.mouseX(), graphics.mouseY());
		}
		List<Integer> goals = view.promises().stream().filter(p -> p.state() != AdventurerView.State.KEPT).map(AdventurerView.Promise::placeId).toList();
		for (AdventurerView.Place each : view.places()) {
			int px = x + mapX(each.x());
			int py = y + mapY(each.z());
			if (goals.contains(each.id())) {
				graphics.outline(px - 6, py - 6, 13, 13, MAP_GOAL);
			}
			icon(graphics, each, px - 4, py - 4);
			if (each.id() == place && marker == MapMarker.NEW && draft == null) {
				graphics.outline(px - 7, py - 7, 15, 15, 0xff2b1a0a);
			}
			hits.add(new Hit(px - 5, py - 5, 11, 11, () -> {
				stopEditing();
				place = each.id();
				marker = MapMarker.NEW;
				sure = false;
			}));
			if (over(graphics, px - 5, py - 5, 11, 11)) {
				graphics.setTooltipForNextFrame(Component.literal(each.name()), graphics.mouseX(), graphics.mouseY());
			}
		}
		for (MapMarker each : view.markers()) {
			if (draft == null || draft.id() != each.id()) {
				marker(graphics, each, each.id() == marker && draft == null);
			}
		}
		if (draft != null) {
			marker(graphics, draft, true);
		}
		if (minecraft.player != null) {
			sprite(graphics, "player", x + mapX(minecraft.player.getBlockX()) - 4, y + mapY(minecraft.player.getBlockZ()) - 4);
		}
		AdventurerView.Place chosen = view.place(place);
		int tx = x + MAP + 9;
		int width = left + Look.WIDTH - MARGIN - tx;
		int bottom = top + Look.HEIGHT - MARGIN - 16;
		if (placing) {
			int ty = lines(graphics, "Click the map where the marker should go.", tx, y + 1, width, Look.INK) + 8;
			button(graphics, "Where I stand", tx, ty, width, this::placeHere);
			button(graphics, "Cancel", tx, bottom, width, this::stopEditing);
			return;
		}
		if (draft != null) {
			draft(graphics, tx, y, width, bottom);
			return;
		}
		button(graphics, "Add a marker", tx, bottom, width, () -> placing = true);
		MapMarker marked = view.marker(marker);
		if (marked != null) {
			heading(graphics, font.plainSubstrByWidth(marked.name(), width - 8), tx, y + 1, width);
			whereabouts(graphics, marked, tx, y + 16, width);
			button(graphics, marked.followed() ? "Stop following" : "Follow", tx, bottom - 60, width, () -> save(marked.following(!marked.followed())));
			button(graphics, "Edit", tx, bottom - 40, width, () -> edit(marked));
			button(graphics, sure ? "Really remove?" : "Remove", tx, bottom - 20, width, () -> {
				if (sure) {
					ClientPlayNetworking.send(new Payloads.RemoveMarker(marked.id()));
				}
				sure = !sure;
			});
			return;
		}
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

	private void draft(GuiGraphicsExtractor graphics, int x, int y, int width, int bottom) {
		heading(graphics, draft.id() == MapMarker.NEW ? "New marker" : "Edit marker", x, y + 1, width);
		draftName.setPosition(x, y + 17);
		draftName.setWidth(width);
		draftName.extractRenderState(graphics);
		int cx = x;
		for (MapMarker.Color color : MapMarker.Color.values()) {
			graphics.fill(cx, y + 40, cx + 13, y + 53, 0xff000000 | color.rgb());
			graphics.outline(cx - 1, y + 39, 15, 15, draft.color() == color ? Look.INK : Look.BAR_BACK);
			hits.add(new Hit(cx - 1, y + 39, 15, 15, () -> draft = draft.colored(color)));
			cx += 17;
		}
		whereabouts(graphics, draft, x, y + 61, width);
		button(graphics, "Move it", x, bottom - 40, width, () -> placing = true);
		button(graphics, "Save", x, bottom - 20, width, this::saveDraft);
		button(graphics, "Cancel", x, bottom, width, this::stopEditing);
	}

	private void whereabouts(GuiGraphicsExtractor graphics, MapMarker of, int x, int y, int width) {
		y = lines(graphics, of.x() + ", " + of.z(), x, y, width, Look.FAINT) + 3;
		if (minecraft.player != null) {
			lines(graphics, capital(Compass.describe(of.x() - minecraft.player.getBlockX(), of.z() - minecraft.player.getBlockZ())) + ".", x, y, width, Look.INK);
		}
	}

	private void marker(GuiGraphicsExtractor graphics, MapMarker of, boolean chosen) {
		int px = left + MARGIN - 1 + mapX(of.x());
		int py = top + MARGIN - 1 + mapY(of.z());
		sprite(graphics, of.color().name().toLowerCase(Locale.ROOT) + "_banner", px - 4, py - 4);
		if (chosen) {
			graphics.outline(px - 6, py - 6, 13, 13, 0xff2b1a0a);
		}
		if (of == draft) {
			return;
		}
		hits.add(new Hit(px - 4, py - 4, 9, 9, () -> {
			stopEditing();
			marker = of.id();
			sure = false;
		}));
		if (over(graphics, px - 4, py - 4, 9, 9)) {
			graphics.setTooltipForNextFrame(Component.literal(of.name()), graphics.mouseX(), graphics.mouseY());
		}
	}

	/** Who holds the land at this spot on the map, or an empty string. */
	private String realmAt(double mapX, double mapY) {
		Borders borders = view.borders();
		if (borders.realms().isEmpty() || mapX < 0 || mapY < 0 || mapX >= MAP || mapY >= MAP) {
			return "";
		}
		int realm = realms[(int) (mapY * borders.height() / MAP) * borders.width() + (int) (mapX * borders.width() / MAP)];
		return realm < 0 ? "" : borders.realms().get(realm).name();
	}

	private boolean overMap(double x, double y) {
		int mapLeft = left + MARGIN - 1;
		int mapTop = top + MARGIN - 1;
		return x >= mapLeft && x < mapLeft + MAP && y >= mapTop && y < mapTop + MAP;
	}

	/** Puts the marker on the map where the player clicked. On a known place, it takes that place's spot and name. */
	private void placeMarker(double clickX, double clickY) {
		double px = clickX - left - MARGIN + 1;
		double py = clickY - top - MARGIN + 1;
		AdventurerView.Place at = view.places().stream()
			.filter(p -> Math.abs(mapX(p.x()) - px) < 5 && Math.abs(mapY(p.z()) - py) < 5).findFirst().orElse(null);
		if (at != null) {
			drop(at.x(), at.z(), at.name());
		} else {
			drop((int) Math.floor((px * sketch.width() / MAP - sketch.originX()) * sketch.blocksPerPixel()),
				(int) Math.floor((py * sketch.height() / MAP - sketch.originY()) * sketch.blocksPerPixel()), "");
		}
	}

	private void placeHere() {
		if (minecraft.player != null) {
			drop(minecraft.player.getBlockX(), minecraft.player.getBlockZ(), "");
		}
	}

	/** Moves the marker being edited there, or starts a new one. */
	private void drop(int x, int z, String name) {
		placing = false;
		if (draft == null) {
			edit(new MapMarker(MapMarker.NEW, name, x, 0, z, MapMarker.Color.RED, false));
		} else {
			draft = draft.at(x, draft.y(), z);
			setFocused(draftName);
		}
	}

	private void edit(MapMarker toEdit) {
		if (draftName != null) {
			removeWidget(draftName);
		}
		draft = toEdit;
		draftName = new EditBox(font, 0, 0, 100, 16, Component.literal("Name"));
		draftName.setMaxLength(MapMarker.LONGEST_NAME);
		draftName.setHint(Component.literal("Name"));
		draftName.setValue(toEdit.name());
		// Not a renderable widget, because those are drawn before the stone.
		addWidget(draftName);
		setFocused(draftName);
	}

	private void saveDraft() {
		save(draft.named(draftName.getValue()));
		stopEditing();
	}

	private void save(MapMarker changed) {
		awaitingMarker |= changed.id() == MapMarker.NEW;
		ClientPlayNetworking.send(new Payloads.SaveMarker(changed));
	}

	private void stopEditing() {
		placing = false;
		draft = null;
		if (draftName != null) {
			removeWidget(draftName);
			draftName = null;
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

	private static boolean over(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		return graphics.mouseX() >= x && graphics.mouseX() < x + width && graphics.mouseY() >= y && graphics.mouseY() < y + height;
	}

	void button(GuiGraphicsExtractor graphics, String label, int x, int y, int width, Runnable action) {
		boolean hovered = over(graphics, x, y, width, 16);
		graphics.fill(x, y, x + width, y + 16, hovered ? Look.FAINT : Look.HIGHLIGHT);
		graphics.outline(x, y, width, 16, Look.FAINT);
		text(graphics, label, x + (width - font.width(label)) / 2, y + 4, Look.INK);
		hits.add(new Hit(x, y, width, 16, action));
	}

	void heading(GuiGraphicsExtractor graphics, String words, int x, int y, int width) {
		graphics.text(font, Component.literal(words).withStyle(Style.EMPTY.withBold(true)), x, y, Look.INK, true);
		graphics.fill(x, y + 10, x + width, y + 11, Look.GOLD);
	}

	void clickable(int x, int y, int width, int height, Runnable action) {
		hits.add(new Hit(x, y, width, height, action));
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
