package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.fortress.Piece;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.ui.MarkingPayloads;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Asks what the settlers should do with an area that the player has marked. It leaves the view of the area free. */
final class OrderScreen extends StoneScreen {
	private static final int WIDTH = 172;
	private static final int INNER = WIDTH - 2 * MARGIN;
	/** What the player chose the last time, which is often what they want again. */
	private static PlanKind lastKind = PlanKind.DIG;
	private static String lastMaterial = "";

	private final MarkingPayloads.Choose marked;
	private PlanKind kind = lastKind;
	private int size = lastKind.usual();
	private int material;
	private Side door;
	/** Kept because counting the blocks of a large one takes a moment. */
	private Plan plan;
	private String problem;
	private int blocks;

	private OrderScreen(MarkingPayloads.Choose marked) {
		super(Component.literal("Give an order"));
		this.marked = marked;
		for (int i = 0; i < marked.materials().size(); i++) {
			if (marked.materials().get(i).item().equals(lastMaterial)) material = i;
		}
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(MarkingPayloads.Choose.TYPE, (choose, context) -> {
			if (context.client().gui.screen() == null) {
				context.client().gui.setScreen(new OrderScreen(choose));
			}
		});
	}

	@Override
	protected void init() {
		left = 8;
		top = (height - Look.HEIGHT) / 2;
		if (door == null) door = MarkedAreas.sideOf(minecraft, marked.first(), marked.second());
		change();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
	}

	Plan plan() {
		return plan;
	}

	String problem() {
		return problem;
	}

	void choose(PlanKind kind, String item) {
		this.kind = kind;
		size = kind.usual();
		for (int i = 0; i < marked.materials().size(); i++) {
			if (marked.materials().get(i).item().equals(item)) material = i;
		}
		change();
	}

	private void change() {
		plan = Plan.of(kind, marked.first(), marked.second(), size, door, kind.isBuilt() ? marked.materials().get(material).item() : "");
		problem = plan.problem().orElse("");
		blocks = !problem.isEmpty() || !kind.isBuilt() ? 0 : (int) plan.pieces().stream().filter(p -> p.part() == Piece.Part.BLOCK || p.part() == Piece.Part.GROUND).count();
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		Look.frame(graphics, left, top, WIDTH, Look.HEIGHT);
		int x = left + MARGIN, y = top + MARGIN;
		heading(graphics, "What to do here?", x, y + 1, INNER);
		y += 17;
		for (PlanKind each : PlanKind.values()) {
			boolean over = hovered(graphics, x, y - 2, INNER, 11);
			if (each == kind) graphics.fill(x - 2, y - 2, x + INNER + 2, y + 9, Look.HIGHLIGHT);
			text(graphics, each.title(), x + 2, y, over ? Look.GOLD : Look.INK);
			if (over) graphics.setTooltipForNextFrame(font.split(Component.literal(each.about()), 180), graphics.mouseX(), graphics.mouseY());
			clickable(x, y - 2, INNER, 11, () -> choose(each, marked.materials().get(material).item()));
			y += 11;
		}
		y += 4;
		if (!kind.sizeName().isEmpty()) {
			y = choice(graphics, kind.sizeName(), Integer.toString(size), x, y, 60, step -> size = Math.clamp(size + step, kind.smallest(), kind.largest()));
		}
		if (kind.isBuilt()) {
			MarkingPayloads.Material chosen = marked.materials().get(material);
			y = choice(graphics, "", nameOf(chosen.item()), x, y, INNER, step -> material = Math.floorMod(material + step, marked.materials().size()));
			if (problem.isEmpty()) {
				text(graphics, "Takes up to " + blocks + ", " + chosen.count() + " in store", x, y, chosen.count() < blocks ? Look.GOLD : Look.FAINT);
				y += 10;
			}
		}
		if (kind == PlanKind.HOUSE) {
			y = choice(graphics, "Door to the", door.name().toLowerCase(), x, y, 60, step -> door = turn(door, step));
		}
		lines(graphics, problem.isEmpty() ? plan.width() + " x " + plan.depth() + (kind == PlanKind.FELL ? "" : " x " + plan.height()) + ", for a " + plan.job().title().toLowerCase() : problem,
			x, y, INNER, problem.isEmpty() ? Look.FAINT : Look.BAD);
		int bottom = top + Look.HEIGHT - MARGIN - 16, half = INNER / 2 - 2;
		button(graphics, "Do it", x, bottom, half, this::give);
		button(graphics, "Not now", x + INNER - half, bottom, half, this::onClose);
	}

	@FunctionalInterface
	private interface Step {
		void by(int step);
	}

	/** A value between two arrows, at the right edge. Gives the y below it. */
	private int choice(GuiGraphicsExtractor graphics, String label, String value, int x, int y, int width, Step step) {
		text(graphics, label, x, y + 2, Look.INK);
		int at = x + INNER - width;
		graphics.fill(at, y, at + width, y + 12, hovered(graphics, at, y, width, 12) ? Look.FAINT : Look.HIGHLIGHT);
		Look.arrow(graphics, at + 5, y + 6, -1, Look.GOLD);
		Look.arrow(graphics, at + width - 5, y + 6, 1, Look.GOLD);
		text(graphics, value, at + (width - font.width(value)) / 2, y + 2, Look.INK);
		clickable(at, y, width / 2, 12, () -> take(step, -1));
		clickable(at + width / 2, y, width / 2, 12, () -> take(step, 1));
		return y + 14;
	}

	private void take(Step step, int by) {
		step.by(by);
		change();
	}

	private static Side turn(Side door, int step) {
		List<Side> around = List.of(Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST);
		return around.get(Math.floorMod(around.indexOf(door) + step, around.size()));
	}

	private static String nameOf(String item) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(item)).getDefaultInstance().getHoverName().getString();
	}

	private void give() {
		if (!problem.isEmpty()) return;
		lastKind = kind;
		if (kind.isBuilt()) lastMaterial = marked.materials().get(material).item();
		ClientPlayNetworking.send(new MarkingPayloads.Give(kind, marked.first(), marked.second(), size, door, plan.material()));
		onClose();
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (kind.sizeName().isEmpty()) return false;
		take(step -> size = Math.clamp(size + step, kind.smallest(), kind.largest()), (int) Math.signum(scrollY));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation()) {
			give();
			return true;
		}
		return super.keyPressed(event);
	}
}
