package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;

/** Checks that what the server sends for the screens arrives unchanged. */
public class InterfaceGameTest {
	@GameTest
	public void screensSurviveSending(GameTestHelper helper) {
		AdventurerView view = new AdventurerView("Urist", 125, "", new SkillSheet(Map.of(Skill.ARCHER, 1250)),
			List.of(new AdventurerView.Civilization("The Golden Lanterns", "goblins", -100)),
			List.of(new AdventurerView.Promise("Slay it", "Amûk", "Home", "Help!", AdventurerView.State.RETURN, -1, "")),
			List.of(new AdventurerView.Place(7, "Home", "town", "Fine.", false, true, -3000, 4000, "right here", List.of("One.", "Two."))));
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		Payloads.Contents.CODEC.encode(buffer, new Payloads.Contents(view));
		check(Payloads.Contents.CODEC.decode(buffer).view().equals(view), "the journal changed on the way");

		TalkView talk = new TalkView(12, "Nambi", "priest", "Hello.", List.of(new TalkView.Reply("story", "Tell me.")));
		Payloads.Talk.CODEC.encode(buffer, new Payloads.Talk(talk));
		check(Payloads.Talk.CODEC.decode(buffer).view().equals(talk), "the conversation changed on the way");
		check(buffer.readableBytes() == 0, "something was left over");
		helper.succeed();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}
}
