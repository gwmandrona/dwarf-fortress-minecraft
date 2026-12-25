package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.ui.CompassMark;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.Sighting;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

/** Checks that what the server sends for the screens arrives unchanged. */
public class InterfaceGameTest {
	@GameTest
	public void screensSurviveSending(GameTestHelper helper) {
		AdventurerView view = new AdventurerView("Urist", "dwarf of Home", 125, "", new SkillSheet(Map.of(Skill.ARCHER, 1250)),
			List.of(new AdventurerView.Civilization("The Golden Lanterns", "goblins", -100)),
			List.of(new AdventurerView.Promise("Slay it", "Amûk", "Home", "Help!", AdventurerView.State.RETURN, -1, "")),
			List.of(new AdventurerView.Place(7, "Home", "town", "Fine.", false, true, -3000, 4000, "right here", List.of("One.", "Two."))),
			List.of(new AdventurerView.Companion(45, 12, "Nambi", "human of Home", AdventurerView.Reach.NEAR, true, 13.5F, 20, 6, "right here",
				new SkillSheet(Map.of(Skill.SWORDSMAN, 900)), List.of(new AdventurerView.Gear("minecraft:iron_sword", "Iron Sword", true)), "broken rib")),
			List.of(new MapMarker(1, "Cave", -20, 64, 30, MapMarker.Color.LIME, true)),
			new Borders(3, 2, List.of(new Borders.Realm("The Golden Lanterns", 0xa3342b)), List.of(-1, 4, 0, 2)),
			List.of(new AdventurerView.Person(45, -1, "Nambi", "human of Home", "right here", true, "happy", -100, "Talked today", "honey",
				List.of("My wife is Amûk."), List.of("You struck me."), "weaver, 43",
				List.of(new Lineage.Relative(1, "Amûk", "mother", "died in 98", false)))),
			new AdventurerView.Inquiry("the fire", List.of("Amûk did it."), "Who?", "Home", "right here", List.of("They like honey."), 2, 7, "They want gold."));
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		Payloads.Contents.CODEC.encode(buffer, new Payloads.Contents(view));
		check(Payloads.Contents.CODEC.decode(buffer).view().equals(view), "the journal changed on the way");

		TalkView talk = new TalkView(12, "Nambi", "priest", "Hello.", List.of(new TalkView.Reply("story", "Tell me.")));
		Payloads.Talk.CODEC.encode(buffer, new Payloads.Talk(talk));
		check(Payloads.Talk.CODEC.decode(buffer).view().equals(talk), "the conversation changed on the way");
		MapMarker marker = new MapMarker(MapMarker.NEW, "", 1, 2, 3, MapMarker.Color.WHITE, false);
		Payloads.SaveMarker.CODEC.encode(buffer, new Payloads.SaveMarker(marker));
		check(Payloads.SaveMarker.CODEC.decode(buffer).marker().equals(marker), "the marker changed on the way");
		Payloads.Marks marks = new Payloads.Marks("5f3a", List.of(new CompassMark("Cave", 0xe0452c, -20, 64, 30)));
		Payloads.Marks.CODEC.encode(buffer, marks);
		check(Payloads.Marks.CODEC.decode(buffer).equals(marks), "the compass changed on the way");
		Payloads.Nearby nearby = new Payloads.Nearby(List.of(new Sighting(12, Sighting.Kind.PERSON), new Sighting(900, Sighting.Kind.ENEMY)));
		Payloads.Nearby.CODEC.encode(buffer, nearby);
		check(Payloads.Nearby.CODEC.decode(buffer).equals(nearby), "the people nearby changed on the way");
		check(buffer.readableBytes() == 0, "something was left over");
		helper.succeed();
	}

	@GameTest
	public void markersAreKeptWithTheWorld(GameTestHelper helper) {
		UUID player = UUID.randomUUID();
		MapMarkers markers = new MapMarkers();
		MapMarker cave = new MapMarker(MapMarker.NEW, "  Cave\n", 10, 40, -20, MapMarker.Color.RED, false);
		check(markers.save(player, cave) && markers.save(player, cave.named("")), "a marker was refused");
		check(markers.save(player, markers.of(player).getFirst().following(true).colored(MapMarker.Color.LIME)), "the change was refused");
		check(!markers.save(player, cave.withId(77)), "a marker that does not exist was changed");
		markers.remove(player, 2);
		markers.remove(UUID.randomUUID(), 1);
		Tag saved = MapMarkers.CODEC.encodeStart(NbtOps.INSTANCE, markers).getOrThrow();
		MapMarkers loaded = MapMarkers.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
		check(loaded.of(player).equals(List.of(new MapMarker(1, "Cave", 10, 40, -20, MapMarker.Color.LIME, true))), "wrong: " + loaded.of(player));
		helper.succeed();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}
}
