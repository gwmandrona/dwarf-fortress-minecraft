package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.faith.ShrinePayloads;
import io.github.gwmandrona.dfworlds.faith.ShrineView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Standing before the altar of a god. Works like a conversation, with the god's favor where the portrait would be. */
final class ShrineScreen extends TalkScreen {
	private static final int ICON = 32;
	private static final int BAR = PORTRAIT - 12;

	private final ShrineView shrine;
	private final BlockPos altar;
	private final ItemStack icon;

	private ShrineScreen(ShrineView shrine) {
		super(new TalkView(-1, shrine.god(), shrine.title(), shrine.words(), shrine.replies()), reply -> act(shrine, reply));
		this.shrine = shrine;
		altar = new BlockPos(shrine.x(), shrine.y(), shrine.z());
		icon = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(shrine.icon())));
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ShrinePayloads.Show.TYPE, (show, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() == null || client.gui.screen() instanceof ShrineScreen) {
				client.gui.setScreen(new ShrineScreen(show.view()));
			}
		});
	}

	private static void act(ShrineView shrine, TalkView.Reply reply) {
		if (reply.id().equals(TalkView.FAREWELL)) {
			Minecraft.getInstance().gui.setScreen(null);
		} else {
			ClientPlayNetworking.send(new ShrinePayloads.Act(new BlockPos(shrine.x(), shrine.y(), shrine.z()), reply.id()));
		}
	}

	@Override
	protected boolean isWithinReach() {
		return minecraft.player.isAlive() && minecraft.player.blockPosition().closerThan(altar, TALKING_DISTANCE);
	}

	@Override
	protected void portrait(GuiGraphicsExtractor graphics, int y) {
		int middle = left + 11 + PORTRAIT / 2;
		graphics.pose().pushMatrix();
		graphics.pose().translate(middle - ICON / 2F, y + 8);
		graphics.pose().scale(ICON / 16F, ICON / 16F);
		graphics.item(icon, 0, 0);
		graphics.pose().popMatrix();
		// From the middle to the right for favor, and to the left for anger.
		int bar = y + 48;
		int color = shrine.favor() < 0 ? Look.BAD : Look.GOLD;
		int end = middle + shrine.favor() * (BAR / 2) / 100;
		graphics.fill(middle - BAR / 2, bar, middle + BAR / 2, bar + 4, Look.BAR_BACK);
		graphics.fill(Math.min(middle, end), bar, Math.max(middle, end), bar + 4, color);
		graphics.fill(middle, bar - 1, middle + 1, bar + 5, Look.FAINT);
		int line = bar + 9;
		for (FormattedCharSequence words : font.split(Component.literal(shrine.regard()), PORTRAIT - 6)) {
			graphics.text(font, words, middle - font.width(words) / 2, line, shrine.favor() < 0 ? Look.BAD : Look.FAINT, true);
			line += 9;
		}
	}
}
