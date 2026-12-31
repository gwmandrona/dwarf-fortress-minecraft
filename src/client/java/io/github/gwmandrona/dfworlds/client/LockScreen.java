package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.guild.LockPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** A lock from the inside. The pins go up in an order that nobody can see, but fingers feel where the next one is. */
final class LockScreen extends StoneScreen {
	private static final int WIDTH = 220, HEIGHT = 122, PIN = 16, GAP = 8, SHAFT = 48, LIFT = 22;
	private static final int BRASS = 0xffc9a24a, BRASS_LIGHT = 0xfff0d080, BRASS_DARK = 0xff7c5c22, STEEL = 0xffa8b0bc, STEEL_DARK = 0xff5c6470, HOLE = 0xff15151a, WALL = 0xff3a3d46;
	/** Ticks until a wrong pin has fallen back, and until the screen closes by itself. */
	private static final int FALLS = 6, STAYS = 50;

	private LockPayloads.Lock lock;
	/** Where each pin is drawn, from 0 to 1. They move there little by little. */
	private float[] lift;
	private int fell, over;

	private LockScreen(LockPayloads.Lock lock) {
		super(Component.literal("Lock"));
		this.lock = lock;
		lift = new float[lock.set().size()];
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(LockPayloads.Lock.TYPE, (sent, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() instanceof LockScreen open && !(open.lock.over() && !sent.over())) open.take(sent);
			else if (!sent.over() && client.gui.screen() == null) client.gui.setScreen(new LockScreen(sent));
		});
	}

	private void take(LockPayloads.Lock sent) {
		if (sent.set().size() != lift.length) lift = new float[sent.set().size()];
		if (sent.pushed() >= 0 && !sent.set().get(sent.pushed())) {
			lift[sent.pushed()] = 0.8F;
			fell = FALLS;
		}
		lock = sent;
	}

	private void push(int pin) {
		if (!lock.over() && ClientPlayNetworking.canSend(LockPayloads.Push.TYPE)) ClientPlayNetworking.send(new LockPayloads.Push(pin));
	}

	int upForTest() { return (int) lock.set().stream().filter(up -> up).count(); }

	@Override
	public void removed() {
		push(-1);
		super.removed();
	}

	@Override
	public void tick() {
		super.tick();
		for (int i = 0; i < lift.length; i++) lift[i] += ((lock.set().get(i) ? 1 : 0) - lift[i]) * 0.45F;
		if (fell > 0) fell--;
		if (lock.over() && over++ > STAYS) onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int pin = event.key() - InputConstants.KEY_1;
		if (pin >= 0 && pin < lift.length) {
			push(pin);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		int x = (width - WIDTH) / 2, y = (height - HEIGHT) / 2, all = lift.length * (PIN + GAP) - GAP, first = x + (WIDTH - all) / 2, shaft = y + 30;
		Look.frame(graphics, x, y, WIDTH, HEIGHT);
		heading(graphics, lock.over() ? "The lock" : "Which pin is next?", x + 12, y + 11, WIDTH - 24);
		// The body of the lock, with a line where every pin has to end.
		graphics.fill(first - 8, shaft - 3, first + all + 8, shaft + SHAFT + 5, BRASS_DARK);
		graphics.fill(first - 7, shaft - 2, first + all + 7, shaft + SHAFT + 4, WALL);
		for (int i = 0; i < lift.length; i++) {
			int left = first + i * (PIN + GAP), up = Math.round(lift[i] * LIFT), foot = shaft + SHAFT - up;
			graphics.fill(left - 1, shaft, left + PIN + 1, shaft + SHAFT, HOLE);
			boolean set = lock.set().get(i), hover = !lock.over() && !set && hovered(graphics, left - 2, shaft, PIN + 4, SHAFT);
			// A spring, a steel pin and a brass one below it.
			for (int coil = shaft + 1; coil < foot - 30; coil += 3) graphics.fill(left + 4, coil, left + PIN - 4, coil + 1, STEEL_DARK);
			graphics.fill(left + 1, foot - 28, left + PIN - 1, foot - 17, STEEL_DARK);
			graphics.fill(left + 2, foot - 28, left + PIN - 4, foot - 18, STEEL);
			graphics.fill(left + 1, foot - 16, left + PIN - 1, foot - 3, BRASS_DARK);
			graphics.fill(left + 2, foot - 16, left + PIN - 3, foot - 4, hover || set ? BRASS_LIGHT : BRASS);
			graphics.fill(left + 4, foot - 3, left + PIN - 4, foot - 1, BRASS_DARK);
			text(graphics, String.valueOf(i + 1), left + PIN / 2 - 3, shaft + SHAFT + 7, set ? Look.GOOD : hover ? Look.INK : Look.FAINT);
			int pin = i;
			if (!set && !lock.over()) clickable(left - 2, shaft - 2, PIN + 4, SHAFT + 18, () -> push(pin));
		}
		int line = shaft + SHAFT - 17 - LIFT + 1;
		graphics.fill(first - 7, line, first + all + 7, line + 1, fell > 0 ? Look.BAD : Look.GOLD);
		int below = lines(graphics, lock.words(), x + 12, y + HEIGHT - 26, WIDTH - 24, fell > 0 ? Look.BAD : lock.over() ? Look.GOLD : Look.INK);
		if (!lock.over() && below <= y + HEIGHT - 14) text(graphics, "Your tools hold " + lock.left() + " more slips.", x + 12, y + HEIGHT - 16, Look.FAINT);
	}
}
