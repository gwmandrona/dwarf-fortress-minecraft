package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.TravelView;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A journey drawn on the world map as a row of dots. */
final class RouteLine {
	private static final int INK = 0xff7a1f12;
	private static final int DOTS_APART = 4;

	private RouteLine() {
	}

	/** @param mapX turns a block position into one on the screen, and so does {@code mapZ} */
	static void draw(GuiGraphicsExtractor graphics, List<TravelView.Point> path, IntUnaryOperator mapX, IntUnaryOperator mapZ) {
		double untilNext = DOTS_APART;
		for (int i = 1; i < path.size(); i++) {
			double x = mapX.applyAsInt(path.get(i - 1).x()), y = mapZ.applyAsInt(path.get(i - 1).z());
			double dx = mapX.applyAsInt(path.get(i).x()) - x, dy = mapZ.applyAsInt(path.get(i).z()) - y;
			double length = Math.hypot(dx, dy);
			double at = untilNext;
			for (; at < length; at += DOTS_APART) {
				int px = (int) Math.round(x + dx * at / length), py = (int) Math.round(y + dy * at / length);
				graphics.fill(px, py, px + 2, py + 2, INK);
			}
			untilNext = at - length;
		}
	}

	/** The block position this far along the way, with {@code share} from 0 to 1. */
	static TravelView.Point at(List<TravelView.Point> path, double share) {
		double left = share * length(path);
		for (int i = 1; i < path.size(); i++) {
			TravelView.Point from = path.get(i - 1), to = path.get(i);
			double length = Math.hypot(to.x() - from.x(), to.z() - from.z());
			if (left <= length && length > 0) {
				return new TravelView.Point((int) (from.x() + (to.x() - from.x()) * left / length), (int) (from.z() + (to.z() - from.z()) * left / length));
			}
			left -= length;
		}
		return path.getLast();
	}

	private static double length(List<TravelView.Point> path) {
		double length = 0;
		for (int i = 1; i < path.size(); i++) {
			length += Math.hypot(path.get(i).x() - path.get(i - 1).x(), path.get(i).z() - path.get(i - 1).z());
		}
		return length;
	}
}
