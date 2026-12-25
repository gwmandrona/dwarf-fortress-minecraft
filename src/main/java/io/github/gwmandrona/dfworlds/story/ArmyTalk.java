package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.army.Ranks;
import io.github.gwmandrona.dfworlds.creature.Kin;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What the captain of an army has to say. */
final class ArmyTalk {
	static final String WHY = "army.why", STRENGTH = "army.strength", JOIN = "army.join", SWEAR = "army.swear", TASK = "army.task",
		REPORT = "army.report", LEAVE = "army.leave", BACK = "army.back";
	private static final TalkView.Reply FAREWELL = new TalkView.Reply(TalkView.FAREWELL, "Farewell.");

	private final Armies armies;
	private final StoryLevel story;
	private final ServerPlayer player;
	private final Host host;
	private final ArmyData.Army army;
	private final boolean hasScreen;

	ArmyTalk(Armies armies, ServerLevel level, StoryLevel story, ServerPlayer player, Host host) {
		this.armies = armies;
		this.story = story;
		this.player = player;
		this.host = host;
		army = host.army;
		hasScreen = ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE);
	}

	/** False if this army attacks the player rather than talk. */
	boolean talk() {
		if (Kin.isHostile(player, army.orders.civ())) return false;
		if (host.isFighting()) {
			player.sendOverlayMessage(Component.literal("There is no time to talk!"));
			return true;
		}
		armies.generalOf(army).ifPresent(figure -> new PersonalTalk(player.level(), story, player).meet(figure));
		armies.learn(army, player);
		say((isSworn() ? "Good to have you with us. " : "Hold, traveler. We are soldiers of " + armies.peopleName(army.orders.civ()) + ". ") + plan(), usual());
		return true;
	}

	/** The id comes from the client, so nothing about it is certain. */
	void reply(String id) {
		if (host.isFighting() || Kin.isHostile(player, army.orders.civ())) {
			Listening.end(player);
			return;
		}
		String foe = armies.peopleName(army.orders.foe());
		if (id.equals(WHY)) {
			say(new Teller(story.history()).causeOfWar(army.orders.civ(), army.orders.foe()), usual());
		} else if (id.equals(STRENGTH)) {
			say(Names.sentences("we are " + Ranks.describe(army.size, army.mustered)) + ". " + aboutEnemy(), usual());
		} else if (id.equals(BACK)) {
			say(plan(), usual());
		} else if (id.equals(JOIN) && !isSworn()) {
			if (armies.isSwornToEnemyOf(army, player)) {
				say("You march with " + foe + ". Go back to them, before I forget my manners.", List.of(FAREWELL));
				return;
			}
			say("We can use every blade. Fight beside us until this is over, and you will be paid. But know that " + foe + " will hold it against you.",
				List.of(new TalkView.Reply(SWEAR, "I am with you."), new TalkView.Reply(BACK, "Then I would rather not.")));
		} else if (id.equals(SWEAR) && !isSworn() && !armies.isSwornToEnemyOf(army, player)) {
			armies.swear(army, player);
			say("Then you are one of us. Stay close, and strike when we strike.", usual());
		} else if (id.equals(TASK) && isSworn()) {
			say(task(), usual());
		} else if (id.equals(REPORT) && isSworn() && oath().seen() && !oath().scouted()) {
			armies.scouted(army, player);
			say("That is worth more than ten soldiers. Now we know where to strike.", usual());
		} else if (id.equals(LEAVE) && isSworn()) {
			armies.release(army, player);
			say("I will not hold you. But there is no pay for those who leave.", usual());
		}
	}

	private boolean isSworn() { return army.sworn.containsKey(player.getUUID()); }
	private ArmyData.Oath oath() { return army.sworn.get(player.getUUID()); }

	private List<TalkView.Reply> usual() {
		List<TalkView.Reply> replies = new ArrayList<>(List.of(new TalkView.Reply(WHY, "What is this war about?"), new TalkView.Reply(STRENGTH, "How strong are you?")));
		if (!isSworn()) replies.add(new TalkView.Reply(JOIN, "Let me fight for you."));
		else {
			if (oath().seen() && !oath().scouted()) replies.add(new TalkView.Reply(REPORT, "I have seen the enemy."));
			else if (!oath().scouted()) replies.add(new TalkView.Reply(TASK, "Can I do more than fight?"));
			replies.add(new TalkView.Reply(LEAVE, "I am leaving."));
		}
		replies.add(FAREWELL);
		return replies;
	}

	/** Where they are going, and how far it is. */
	private String plan() {
		String town = armies.nameOf(army.orders.target()), foe = armies.peopleName(army.orders.foe());
		if (army.is(ArmyData.Kind.DEFENDERS)) return army.isMarching() ? "The army of " + foe + " is coming for " + town + ", and we will stop it on the way."
			: "The army of " + foe + " will come this way to get to " + town + ". It will not get past us.";
		return switch (army.stage) {
			case MUSTERS -> "We gather here. Soon we march on " + town + ".";
			case MARCHES -> "We march on " + town + ". " + where(army.orders.target());
			case CAMPS -> "We rest here, and then we march on " + town + ". " + where(army.orders.target());
			case WAITS, BESIEGES, ATTACKS -> "There lies " + town + ". We attack soon.";
		};
	}

	private String where(int site) {
		return story.place(site).map(p -> "It is " + Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ()) + ".").orElse("");
	}

	private String aboutEnemy() {
		ArmyData.Army enemy = armies.opponentOf(army).orElse(null);
		if (enemy != null) return "The enemy has sent an army too, " + Ranks.describe(enemy.size, enemy.mustered) + ", they say.";
		return army.edge < 100 ? "But they know that we are coming." : army.edge > 100 ? "And we know where they are weak." : "The town has its guards, and we have ours.";
	}

	private String task() {
		ArmyData.Army enemy = armies.opponentOf(army).orElse(null);
		if (enemy == null) return "Have a look at " + armies.nameOf(army.orders.target()) + " before we get there. " + where(army.orders.target()) + " Then come back and tell me what you saw.";
		var at = enemy.position();
		return "Find the army of " + armies.peopleName(enemy.orders.civ()) + ". It should be " + Compass.describe(at.x() - player.getBlockX(), at.z() - player.getBlockZ())
			+ ". Get close enough to count them, then come back and tell me what you saw.";
	}

	private void say(String words, List<TalkView.Reply> replies) {
		Listening.begin(player, host.leader(), hasScreen);
		String name = host.leader().getName().getString();
		if (hasScreen) {
			ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(host.leader().getId(), name, "captain of " + armies.peopleName(army.orders.civ()), words, replies)));
			return;
		}
		player.sendSystemMessage(Component.literal(name + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(words).withStyle(ChatFormatting.WHITE)));
		replies.stream().filter(r -> r != FAREWELL).forEach(r -> player.sendSystemMessage(Component.literal("[" + r.text() + "]").withStyle(style -> style
			.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/df give " + r.id())))));
	}
}
