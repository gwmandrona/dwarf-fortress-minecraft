package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.travel.Danger;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.WorldSketch;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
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
public final class JournalScreen extends StoneScreen {
	public enum Tab {
		CHARACTER("You", new ItemStack(Items.IRON_SWORD)),
		SKILLS("Skills", new ItemStack(Items.IRON_PICKAXE)),
		PARTY("Party", new ItemStack(Items.SHIELD)),
		RELATIONSHIPS("Relationships", new ItemStack(Items.POPPY)),
		BEASTS("Beasts", new ItemStack(Items.BONE)),
		PROMISES("Promises", new ItemStack(Items.WRITABLE_BOOK)),
		/** Only while the player follows the trail of a villain. */
		INQUIRY("The trail", new ItemStack(Items.SPYGLASS)),
		/** Only while something threatens the whole world. */
		THREAT("The great threat", new ItemStack(Items.WITHER_SKELETON_SKULL)),
		HISTORY("Places and history", new ItemStack(Items.BOOKSHELF)),
		MAP("World map", new ItemStack(Items.FILLED_MAP)),
		FORTRESS("Your fortress", new ItemStack(Items.BELL)),
		SETTINGS("World settings", new ItemStack(Items.COMPARATOR)),
		FIRST_STEPS("First steps", new ItemStack(Items.LANTERN)),
		/** Only in worlds with lasting wounds. */
		WOUNDS("Wounds", new ItemStack(Items.WOOL.white())),
		/** Opened from the first page, and has no tab of its own. */
		LEGEND("Your legend", new ItemStack(Items.PLAYER_HEAD)),
		/** Opened from the first page, like the legend. */
		REALM("Your realm", new ItemStack(Items.GOLDEN_HELMET)),
		/** Opened from the first page, like the legend. */
		FAITH("Your faith", new ItemStack(Items.ENCHANTED_BOOK)),
		/** Opened from the first page, like the legend. */
		WORK("Your work", new ItemStack(Items.IRON_PICKAXE)),
		/** Opened from the page about work. */
		GUILDS("Your guilds", new ItemStack(Items.SHIELD)),
		/** Opened from the first page, like the legend. */
		HOMES("Your homes", new ItemStack(Items.OAK_DOOR));

		private final String title;
		private final ItemStack icon;

		Tab(String title, ItemStack icon) {
			this.title = title;
			this.icon = icon;
		}
	}

	/** As many as fit on the first page. */
	private static final int BEST_SKILLS = 7;
	/** As many as fit below the portrait. One fewer fits when the player's origin is there too. */
	private static final int MOST_CIVILIZATIONS = 5;
	private static final int MAP = Look.HEIGHT - 2 * MARGIN + 2;

	/** Dark enough to stand out on the pale map. */
	private static final int MAP_GOAL = 0xff8a2f1c;

	private AdventurerView view;
	private final SkillsPage skills;
	private final FirstStepsPage firstSteps = new FirstStepsPage(this);
	private final RelationshipsPage relationships = new RelationshipsPage(this);
	private final BeastsPage beasts = new BeastsPage(this);
	private final FortressPage fortress = new FortressPage(this);
	private final SettingsPage settings = new SettingsPage(this);
	private final LegendPage legend = new LegendPage(this);
	private final RealmPage realm = new RealmPage(this, "Your realm", RealmPayloads.Ask::new);
	private final RealmPage faith = new RealmPage(this, "Your faith", RealmPayloads.AskFaith::new);
	private final RealmPage work = new RealmPage(this, "Your work", RealmPayloads.AskWork::new);
	private final RealmPage threat = new RealmPage(this, "The great threat", RealmPayloads.AskDoom::new);
	private final RealmPage guilds = new RealmPage(this, "Your guilds", RealmPayloads.AskGuilds::new);
	private final RealmPage homes = new RealmPage(this, "Your homes", RealmPayloads.AskHomes::new);
	private WorldSketch sketch;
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
	/** Where the player asked to travel, or null. The answer is in {@link #offer} once it arrives. */
	private TravelView.Goal asked;
	private TravelView offer;
	/** True from saving a new marker until the server has given it an id. */
	private boolean awaitingMarker;
	private SketchTexture texture;
	/** {@link io.github.gwmandrona.dfworlds.ui.Borders#cells()} of the borders on the map. */
	private int[] realms = {};
	/** Which faith has the temple in each town. */
	private Borders temples = Borders.NONE;
	/** True while the map shows {@link #temples} instead of who holds the land. */
	private boolean showsFaiths;

	/** @param sketch the world map, or null if it has not arrived yet */
	JournalScreen(AdventurerView view, WorldSketch sketch, Tab tab) {
		super(Component.literal("Journal"));
		this.view = view;
		skills = new SkillsPage(this, view.skills(), Minecraft.getInstance().player);
		this.sketch = sketch;
		this.tab = tab;
		place = view.places().stream().filter(p -> p.name().equals(view.place())).mapToInt(AdventurerView.Place::id).findFirst()
			.orElse(view.places().isEmpty() ? -1 : view.places().getFirst().id());
		TravelView.Goal goal = TravelClient.headingFor();
		if (goal != null && goal.marker() && view.marker(goal.id()) != null) {
			marker = goal.id();
		} else if (goal != null && !goal.marker() && view.place(goal.id()) != null) {
			place = goal.id();
		}
	}

	/** Shows this place on the map and among the places, if the player knows it. */
	void choose(int id) {
		if (view.place(id) != null) {
			place = id;
			marker = MapMarker.NEW;
		}
	}

	/** What the server says about the journey the player asked for. */
	void setOffer(TravelView offer) {
		if (offer.goal().equals(asked)) {
			this.offer = offer;
		}
	}

	/** The world map as this screen shows it, or null if it has not arrived yet. */
	WorldSketch drawnMap() {
		// Lines thinner than a pixel on the screen would come and go.
		return sketch == null ? null : sketch.with(borders(), Math.max(1, Math.round(sketch.width() / (float) MAP)));
	}

	/** What the map is colored by. */
	private Borders borders() {
		return showsFaiths ? temples : view.borders();
	}

	void setTemples(Borders temples) {
		if (showsFaiths && !temples.equals(this.temples)) {
			forgetTexture();
		}
		this.temples = temples;
	}

	private void showFaiths(boolean shown) {
		if (shown) {
			faith.refresh();
		}
		showsFaiths = shown;
		forgetTexture();
	}

	/** What the server knows after a change made here. */
	void setView(AdventurerView view) {
		if (!view.borders().equals(this.view.borders())) {
			forgetTexture();
		}
		this.view = view;
		if (tab == Tab.INQUIRY && view.inquiry() == null) {
			// The trail ended while the journal was open.
			open(Tab.PROMISES);
		}
		if (awaitingMarker) {
			awaitingMarker = false;
			marker = view.markers().stream().mapToInt(MapMarker::id).max().orElse(MapMarker.NEW);
		}
	}

	void scrollToTop() {
		listScroll = 0;
		textScroll = 0;
	}

	BeastsPage beasts() { return beasts; }

	/** Another subject begins at its beginning. */
	void scrollTextToTop() { textScroll = 0; }

	FortressPage fortress() {
		return fortress;
	}

	SettingsPage settings() {
		return settings;
	}

	LegendPage legend() {
		return legend;
	}

	RealmPage realm() {
		return realm;
	}

	RealmPage faith() {
		return faith;
	}

	RealmPage work() {
		return work;
	}

	RealmPage threat() {
		return threat;
	}

	RealmPage guilds() {
		return guilds;
	}

	RealmPage homes() {
		return homes;
	}

	FirstStepsPage firstSteps() {
		return firstSteps;
	}

	/** The map can arrive after the journal opens. */
	void setSketch(WorldSketch sketch) {
		this.sketch = sketch;
	}

	@Override
	protected void init() {
		super.init();
		if (tab == Tab.FORTRESS) {
			fortress.refresh();
		} else if (tab == Tab.SETTINGS) {
			settings.refresh();
		} else if (tab == Tab.LEGEND) {
			legend.refresh();
		} else if (tab == Tab.REALM) {
			realm.refresh();
		} else if (tab == Tab.FAITH) {
			faith.refresh();
		} else if (tab == Tab.WORK) {
			work.refresh();
		} else if (tab == Tab.THREAT) {
			threat.refresh();
		} else if (tab == Tab.GUILDS) {
			guilds.refresh();
		} else if (tab == Tab.HOMES) {
			homes.refresh();
		} else if (tab == Tab.BEASTS) {
			beasts.refresh();
		}
		if (draft != null) {
			// The window changed its size.
			edit(draft.named(draftName.getValue()));
		}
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
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		tabs(graphics, false);
		Look.panel(graphics, left, top, tab != Tab.MAP && tab != Tab.SETTINGS && !(tab == Tab.RELATIONSHIPS && relationships.isSpread(view.people())));
		tabs(graphics, true);
		switch (tab) {
			case CHARACTER -> character(graphics);
			case SKILLS -> skills.draw(graphics, view.skills(), left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case LEGEND -> legend.draw(graphics, listScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case REALM -> realm.draw(graphics, listScroll, textScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case WORK -> withLink(graphics, work, "Your guilds", Tab.GUILDS);
			case GUILDS -> withLink(graphics, guilds, "Your work", Tab.WORK);
			case THREAT -> threat.draw(graphics, listScroll, textScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case HOMES -> homes.draw(graphics, listScroll, textScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case FAITH -> {
				int right = left + Look.WIDTH - MARGIN - PAGE, bottom = top + Look.HEIGHT - MARGIN - 16;
				faith.draw(graphics, listScroll, textScroll, left + MARGIN, right, top + MARGIN, bottom - 2, PAGE);
				button(graphics, "Faiths on the map", right, bottom, PAGE, () -> {
					showFaiths(true);
					open(Tab.MAP);
				});
			}
			case PARTY -> party(graphics);
			case RELATIONSHIPS -> relationships.draw(graphics, view.people(), listScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case BEASTS -> beasts.draw(graphics, listScroll, textScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case PROMISES -> promises(graphics);
			case INQUIRY -> InquiryPage.draw(this, graphics, view.inquiry(), textScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case HISTORY -> history(graphics);
			case MAP -> map(graphics);
			case FORTRESS -> fortress.draw(graphics, textScroll, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case SETTINGS -> settings.draw(graphics, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case FIRST_STEPS -> firstSteps.draw(graphics, left + MARGIN, left + Look.WIDTH - MARGIN - PAGE, top + MARGIN, top + Look.HEIGHT - MARGIN + 2, PAGE);
			case WOUNDS -> WoundsPage.draw(this, graphics, left + MARGIN, top + MARGIN, PAGE);
		}
	}

	boolean hasWoundsTab() {
		return minecraft.player != null && Injuries.isOn(minecraft.player);
	}

	void open(Tab next) {
		tab = next;
		firstSteps.refresh();
		if (next == Tab.FORTRESS) {
			fortress.refresh();
		} else if (next == Tab.SETTINGS) {
			settings.refresh();
		} else if (next == Tab.LEGEND) {
			legend.refresh();
		} else if (next == Tab.REALM) {
			realm.refresh();
		} else if (next == Tab.FAITH) {
			faith.refresh();
		} else if (next == Tab.WORK) {
			work.refresh();
		} else if (next == Tab.THREAT) {
			threat.refresh();
		} else if (next == Tab.GUILDS) {
			guilds.refresh();
		} else if (next == Tab.HOMES) {
			homes.refresh();
		} else if (next == Tab.BEASTS) {
			beasts.refresh();
		}
		listScroll = 0;
		textScroll = 0;
		sure = false;
		stopEditing();
	}

	@Override
	public void tick() {
		super.tick();
		if (tab == Tab.FORTRESS) {
			fortress.tick();
		} else if (tab == Tab.SETTINGS) {
			settings.tick();
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int step = -(int) Math.signum(scrollY);
		if (tab == Tab.SETTINGS) {
			settings.scroll(x < left + Look.WIDTH / 2, step);
			return true;
		}
		if (x < left + Look.WIDTH / 2) {
			int rows = tab == Tab.PROMISES ? view.promises().size() : tab == Tab.HISTORY ? view.places().size()
				: tab == Tab.RELATIONSHIPS ? view.people().size() : tab == Tab.LEGEND ? legend.rows() : tab == Tab.REALM ? realm.rows() : tab == Tab.FAITH ? faith.rows() : tab == Tab.WORK ? work.rows() : tab == Tab.THREAT ? threat.rows() : tab == Tab.GUILDS ? guilds.rows() : tab == Tab.HOMES ? homes.rows() : tab == Tab.BEASTS ? beasts.rows() : 1;
			listScroll = Math.clamp(listScroll + step, 0, Math.max(0, rows - 1));
		} else {
			AdventurerView.Place chosen = view.place(place);
			int rows = tab == Tab.HISTORY && chosen != null ? chosen.known().size() : tab == Tab.FORTRESS ? fortress.rows()
				: tab == Tab.REALM ? realm.towns() : tab == Tab.FAITH ? faith.towns() : tab == Tab.WORK ? work.towns() : tab == Tab.THREAT ? threat.towns() : tab == Tab.GUILDS ? guilds.towns() : tab == Tab.HOMES ? homes.towns() : tab == Tab.BEASTS ? beasts.lines(PAGE) : tab == Tab.INQUIRY && view.inquiry() != null ? view.inquiry().clues().size() : 1;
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

	/** From left to right. What does not matter now is left out. */
	List<Tab> shownTabs() {
		List<Tab> shown = new ArrayList<>(List.of(Tab.values()));
		shown.remove(Tab.LEGEND);
		shown.remove(Tab.REALM);
		shown.remove(Tab.FAITH);
		shown.remove(Tab.WORK);
		shown.remove(Tab.GUILDS);
		shown.remove(Tab.HOMES);
		if (!hasWoundsTab()) {
			shown.remove(Tab.WOUNDS);
		}
		if (view.inquiry() == null) {
			shown.remove(Tab.INQUIRY);
		}
		if (ThreatSky.title().isEmpty()) {
			shown.remove(Tab.THREAT);
		}
		return shown;
	}

	private void tabs(GuiGraphicsExtractor graphics, boolean selected) {
		List<Tab> shown = shownTabs();
		for (int i = 0; i < shown.size(); i++) {
			Tab each = shown.get(i);
			if ((each == (tab == Tab.LEGEND || tab == Tab.REALM || tab == Tab.FAITH || tab == Tab.WORK || tab == Tab.GUILDS || tab == Tab.HOMES ? Tab.CHARACTER : tab)) == selected) {
				tab(graphics, i, shown.size(), each.title, each.icon, selected, () -> open(each));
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
		fy = lines(graphics, seen + (seen == 1 ? " place seen" : " places seen"), fx, fy, PAGE - 54, Look.FAINT) + 1;
		lines(graphics, kept + (kept == 1 ? " promise kept" : " promises kept"), fx, fy, PAGE - 54, Look.FAINT);

		y += 70;
		List<AdventurerView.Civilization> civilizations = new ArrayList<>(view.civilizations());
		int room = MOST_CIVILIZATIONS;
		if (!view.origin().isEmpty()) {
			text(graphics, font.plainSubstrByWidth(capital(view.origin()), PAGE + 6), x, y, Look.INK);
			y += 14;
			room--;
		}
		while (civilizations.size() > room) {
			// Those who care least about the player go first.
			civilizations.remove(Collections.min(civilizations, Comparator.comparingInt(c -> Math.abs(c.score()))));
		}
		heading(graphics, "Standing", x, y, PAGE);
		y += 14;
		for (AdventurerView.Civilization civilization : civilizations) {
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
		int third = (PAGE - 6) / 3, below = top + Look.HEIGHT - MARGIN - 16;
		pageButton(graphics, "Skills", Tab.SKILLS, x, below - 18, third);
		pageButton(graphics, "Work", Tab.WORK, x + third + 3, below - 18, third);
		pageButton(graphics, "Legend", Tab.LEGEND, x + PAGE - third, below - 18, third);
		pageButton(graphics, "Realm", Tab.REALM, x, below, third);
		pageButton(graphics, "Faith", Tab.FAITH, x + third + 3, below, third);
		pageButton(graphics, "Homes", Tab.HOMES, x + PAGE - third, below, third);
	}

	/** A page with a way to another one below it. */
	private void withLink(GuiGraphicsExtractor graphics, RealmPage page, String label, Tab other) {
		int right = left + Look.WIDTH - MARGIN - PAGE, bottom = top + Look.HEIGHT - MARGIN - 16;
		page.draw(graphics, listScroll, textScroll, left + MARGIN, right, top + MARGIN, bottom - 2, PAGE);
		pageButton(graphics, label, other, right, bottom, PAGE);
	}

	private void pageButton(GuiGraphicsExtractor graphics, String label, Tab page, int x, int y, int width) {
		button(graphics, label, x, y, width, () -> open(page));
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
			clickable(x - 3, y - 3, PAGE + 6, 33, () -> {
				companion = each.figureId();
				sure = false;
			});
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

	/** Someone's upper body, 40 by 54. */
	static void portrait(GuiGraphicsExtractor graphics, int x, int y, LivingEntity body) {
		// Large enough that the name above the head falls outside.
		EntityPortraitWidget.extractEntityInInventoryFollowsMouse(graphics, x + 1, y + 1, x + 39, y + 53, 26, 0.0625F, body);
	}

	/** As much of the words as fits on one line. */
	String fit(String words, int width) {
		return font.plainSubstrByWidth(words, width);
	}

	int widthOf(String words) {
		return font.width(words);
	}

	/** Of the text when {@link #lines} draws it. */
	int height(String words, int width) {
		return font.split(Component.literal(words), width).size() * 9;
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
			portrait(graphics, x, y, body);
		}
		int fx = x + 46;
		int fy = lines(graphics, capital(chosen.people()), fx, y, PAGE - 46, Look.FAINT) + 3;
		float health = health(chosen);
		text(graphics, "Health " + (int) Math.ceil(health) + " / " + (int) chosen.maxHealth(), fx, fy, health <= chosen.maxHealth() * 0.3F ? Look.BAD : Look.INK);
		text(graphics, "Armor " + chosen.armor(), fx, fy + 10, Look.INK);
		if (!chosen.wounds().isEmpty()) {
			text(graphics, "Wounded", fx, fy + 20, Look.BAD);
			if (hovered(graphics, fx, fy + 20, PAGE - 46, 9)) {
				graphics.setTooltipForNextFrame(Component.literal(capital(chosen.wounds())), graphics.mouseX(), graphics.mouseY());
			}
		}

		y += 59;
		text(graphics, "Gear", x, y, Look.GOLD);
		int gx = x + 30;
		for (AdventurerView.Gear gear : chosen.gear()) {
			graphics.fill(gx, y - 4, gx + 18, y + 14, Look.HIGHLIGHT);
			graphics.item(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(gear.item()))), gx + 1, y - 3);
			if (hovered(graphics, gx, y - 4, 18, 18)) {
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
			clickable(x - 3, y - 3, PAGE + 6, rowHeight, () -> promise = index);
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
		// What it pays stands on a line of its own.
		String[] words = chosen.plea().split("\n", 2);
		AdventurerView.Place target = view.place(chosen.placeId());
		String pay = words.length > 1 ? words[1] : "", way = "";
		if (chosen.state() != AdventurerView.State.KEPT && target != null) {
			way = chosen.state() == AdventurerView.State.RETURN ? "It is done. Return to " + target.name() + ", " + chosen.direction() + "."
				: target.name() + " is " + chosen.direction() + ".";
		}
		// A long story gives way to what the player needs to know.
		int below = 9 * (font.split(Component.literal(pay), PAGE).size() + font.split(Component.literal(way), PAGE).size()) + 14;
		int most = Math.max(1, (top + Look.HEIGHT - MARGIN - 18 - below - y) / 9);
		List<FormattedCharSequence> story = font.split(Component.literal("\"" + words[0] + "\""), PAGE);
		if (story.size() > most && hovered(graphics, x, y, PAGE, most * 9)) {
			// Whoever points at it can read all of it.
			lines(graphics, "\"" + words[0] + "\"", x, y, PAGE, Look.INK);
			return;
		}
		for (FormattedCharSequence line : story.subList(0, Math.min(most, story.size()))) {
			graphics.text(font, line, x, y, Look.INK, true);
			y += 9;
		}
		if (story.size() > most) {
			graphics.text(font, "...", x + PAGE - font.width("..."), y - 4, Look.FAINT, true);
		}
		y += 6;
		if (!pay.isEmpty()) {
			y = lines(graphics, pay, x, y, PAGE, Look.GOLD) + 4;
		}
		if (chosen.state() == AdventurerView.State.KEPT) {
			lines(graphics, "You kept this promise.", x, y, PAGE, Look.GOOD);
		} else if (target != null) {
			lines(graphics, way, x, y, PAGE, Look.INK);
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
			clickable(x - 3, y - 3, PAGE + 6, 21, () -> {
				place = each.id();
				textScroll = 0;
			});
			y += 21;
		}
		AdventurerView.Place chosen = view.place(place);
		x = left + Look.WIDTH - MARGIN - PAGE;
		int bottom = top + Look.HEIGHT - MARGIN - 20;
		button(graphics, chosen == null ? "Legends of the world" : "Legends of this place", x, bottom + 4, PAGE, () -> {
			if (chosen == null) {
				LibraryScreen.open();
			} else {
				LibraryScreen.open(Shelf.PLACES, new Ref(Ref.Kind.SITE, chosen.id()));
			}
		});
		if (chosen == null) {
			return;
		}
		y = top + MARGIN + 1;
		heading(graphics, chosen.name(), x, y, PAGE);
		y = lines(graphics, chosen.fate(), x, y + 15, PAGE, Look.FAINT) + 6;
		for (String line : chosen.known().subList(textScroll, chosen.known().size())) {
			if (y + font.split(Component.literal(line), PAGE).size() * 9 > bottom) {
				text(graphics, "...", x + PAGE - 8, bottom - 8, Look.GOLD);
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
			realms = borders().cells();
			texture = new SketchTexture(drawnMap());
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
			clickable(px - 5, py - 5, 11, 11, () -> {
				stopEditing();
				place = each.id();
				marker = MapMarker.NEW;
				sure = false;
			});
			if (hovered(graphics, px - 5, py - 5, 11, 11)) {
				graphics.setTooltipForNextFrame(Component.literal(each.name()), graphics.mouseX(), graphics.mouseY());
			}
		}
		if (offer != null) {
			RouteLine.draw(graphics, offer.path(), blockX -> x + mapX(blockX), blockZ -> y + mapY(blockZ));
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
		String colors = showsFaiths ? "Colors: faiths" : "Colors: realms";
		int wide = font.width(colors) + 6;
		graphics.fill(x, y + MAP - 12, x + wide, y + MAP, 0xc0e6d3a3);
		text(graphics, colors, x + 3, y + MAP - 10, hovered(graphics, x, y + MAP - 12, wide, 12) ? 0xff000000 : 0xff4a3018);
		clickable(x, y + MAP - 12, wide, 12, () -> showFaiths(!showsFaiths));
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
		if (asked != null) {
			journey(graphics, tx, y, width, bottom);
			return;
		}
		button(graphics, "Add a marker", tx, bottom, width, () -> placing = true);
		MapMarker marked = view.marker(marker);
		if (marked != null) {
			heading(graphics, font.plainSubstrByWidth(marked.name(), width - 8), tx, y + 1, width);
			whereabouts(graphics, marked, tx, y + 16, width);
			button(graphics, "Travel here", tx, bottom - 80, width, () -> ask(new TravelView.Goal(true, marked.id())));
			button(graphics, marked.followed() ? "Unpin" : "Pin to compass", tx, bottom - 60, width, () -> save(marked.following(!marked.followed())));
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
		button(graphics, "Travel here", tx, bottom - 40, width, () -> ask(new TravelView.Goal(false, chosen.id())));
		button(graphics, "Pin to compass", tx, bottom - 20, width, () -> pin(chosen));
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

	private void ask(TravelView.Goal goal) {
		asked = goal;
		offer = null;
		TravelClient.ask(goal);
	}

	/** What the way there would be like, and the button to go. */
	private void journey(GuiGraphicsExtractor graphics, int x, int y, int width, int bottom) {
		button(graphics, "Back", x, bottom, width, this::stopEditing);
		if (offer == null) {
			lines(graphics, "Looking for a way...", x, y + 1, width, Look.FAINT);
			return;
		}
		heading(graphics, font.plainSubstrByWidth(offer.name(), width - 8), x, y + 1, width);
		int ty = y + 16;
		if (!offer.problem().isEmpty()) {
			lines(graphics, offer.problem(), x, ty, width, Look.INK);
			return;
		}
		ty = lines(graphics, offer.blocks() + " blocks, " + offer.hours() + ".", x, ty, width, Look.INK) + 3;
		ty = lines(graphics, "You arrive " + offer.arrival() + ".", x, ty, width, Look.INK) + 3;
		String danger = switch (offer.danger()) {
			case SAFE -> "The way looks safe.";
			case SOME -> "Some danger";
			case HIGH -> "Dangerous";
			case GRAVE -> "Very dangerous";
		};
		if (offer.danger() != Danger.Level.SAFE) {
			danger += offer.dangers().isEmpty() ? "." : ": " + String.join(", ", offer.dangers().subList(0, Math.min(2, offer.dangers().size()))) + ".";
		}
		int color = offer.danger() == Danger.Level.SAFE ? Look.GOOD : offer.danger() == Danger.Level.SOME ? Look.GOLD : Look.BAD;
		ty = lines(graphics, danger, x, ty, width, color) + 3;
		if (!offer.company().isEmpty()) {
			ty = lines(graphics, "With you: " + offer.company() + ".", x, ty, width, Look.FAINT) + 3;
		}
		if (!offer.behind().isEmpty()) {
			lines(graphics, "Not with you: " + offer.behind() + ".", x, ty, width, Look.BAD);
		}
		button(graphics, "Set out", x, bottom - 20, width, () -> TravelClient.setOut(asked));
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
			clickable(cx - 1, y + 39, 15, 15, () -> draft = draft.colored(color));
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
		clickable(px - 4, py - 4, 9, 9, () -> {
			stopEditing();
			marker = of.id();
			sure = false;
		});
		if (hovered(graphics, px - 4, py - 4, 9, 9)) {
			graphics.setTooltipForNextFrame(Component.literal(of.name()), graphics.mouseX(), graphics.mouseY());
		}
	}

	/** Who holds the land at this spot on the map, or an empty string. */
	private String realmAt(double mapX, double mapY) {
		Borders borders = borders();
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

	/** Pins the marker that is already on this place, or puts one there. */
	private void pin(AdventurerView.Place on) {
		MapMarker there = view.markers().stream().filter(m -> m.x() == on.x() && m.z() == on.z()).findFirst().orElse(null);
		if (there == null) {
			save(new MapMarker(MapMarker.NEW, on.name(), on.x(), 0, on.z(), MapMarker.Color.WHITE, true));
		} else {
			marker = there.id();
			save(there.following(true));
		}
	}

	private void save(MapMarker changed) {
		awaitingMarker |= changed.id() == MapMarker.NEW;
		ClientPlayNetworking.send(new Payloads.SaveMarker(changed));
	}

	private void stopEditing() {
		asked = null;
		offer = null;
		placing = false;
		draft = null;
		if (draftName != null) {
			removeWidget(draftName);
			draftName = null;
		}
	}

	private int mapX(int block) {
		return sketch.pointX(block, MAP);
	}

	private int mapY(int block) {
		return sketch.pointY(block, MAP);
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

	static String capital(String words) {
		return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}
}
