package io.github.gwmandrona.dfworlds.husbandry;

import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;

/** Shows a player how one of their animals is doing, and passes on what they tell it. */
final class AnimalTalk {
	private static final double REACH = 8;
	private static final String DRILL = "drill", REST = "undrill", FREE = "free", FREE_FOR_SURE = "free.sure", BACK = "back", OPEN = "open", RIDE = "ride", ORDER = "order.";

	private final ServerPlayer player;
	private final Mob mob;
	/** Null if it is not in one. */
	private final CageBlockEntity cage;

	private AnimalTalk(ServerPlayer player, Mob mob, CageBlockEntity cage) {
		this.player = player;
		this.mob = mob;
		this.cage = cage;
	}

	static void init() {
		AnimalPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(AnimalPayloads.Act.TYPE, (act, context) -> act(context.player(), act.entityId(), act.cage(), act.id()));
	}

	/** A player chose something on the screen of the animal in the cage, or of the one outside if its id is not negative. */
	static void act(ServerPlayer player, int entityId, BlockPos cage, String id) {
		if (!player.isAlive()) {
			return;
		}
		AnimalTalk talk = entityId < 0 ? in(player, cage) : player.level().getEntity(entityId) instanceof Mob mob ? with(player, mob) : null;
		if (talk != null) {
			talk.act(id);
		}
	}

	/** Shows the animal in a cage. */
	static void at(ServerPlayer player, BlockPos pos) {
		AnimalTalk talk = in(player, pos);
		if (talk != null) {
			talk.show(false);
		}
	}

	/** False if this is not the player's animal. */
	static boolean open(ServerPlayer player, Mob mob) {
		AnimalTalk talk = with(player, mob);
		if (talk == null) {
			return false;
		}
		talk.show(false);
		return true;
	}

	private static AnimalTalk with(ServerPlayer player, Mob mob) {
		boolean theirs = Animals.isHound(mob) ? ((Wolf) mob).isOwnedBy(player) : Animals.isOwnedBy(mob, player);
		return theirs && mob.isAlive() && player.distanceTo(mob) <= REACH + mob.getBbWidth() ? new AnimalTalk(player, mob, null) : null;
	}

	private static AnimalTalk in(ServerPlayer player, BlockPos pos) {
		if (!player.blockPosition().closerThan(pos, REACH) || !(player.level().getBlockEntity(pos) instanceof CageBlockEntity cage)) {
			return null;
		}
		Mob mob = cage.wake(player.level());
		return mob == null ? null : new AnimalTalk(player, mob, cage);
	}

	private void act(String id) {
		Training training = Animals.trainingOf(mob);
		if (id.equals(OPEN) && cage != null) {
			open(training);
			return;
		}
		boolean hound = Animals.isHound(mob);
		if (training == null && hound && id.equals(DRILL)) {
			training = Training.of(player.getUUID(), Stage.TAME, false).told(((Wolf) mob).isOrderedToSit() ? Training.Order.STAY : Training.Order.FOLLOW);
		}
		if (training == null || cage != null || !hound && !player.getUUID().equals(training.owner())) {
			return;
		}
		boolean obeys = training.stage().obeys();
		if (id.startsWith(ORDER) && obeys && !hound) {
			for (Training.Order order : Training.Order.values()) {
				if (id.equals(ORDER + order.name())) {
					// Even if it roams already, because it may roam somewhere else from now on.
					Animals.set(mob, training.told(Training.Order.STAY));
					Animals.set(mob, training.told(order));
				}
			}
		} else if (id.equals(DRILL) && obeys && Animals.canFight(mob)) {
			Animals.set(mob, training.drill(true));
		} else if (id.equals(REST)) {
			Animals.set(mob, training.drill(false));
		} else if (id.equals(RIDE) && HusbandryModule.mount(player, mob)) {
			return;
		} else if (id.equals(FREE_FOR_SURE) && !hound) {
			Animals.set(mob, null);
			player.sendSystemMessage(Component.literal("You set " + Animals.nameOf(mob) + " free."));
			return;
		}
		show(id.equals(FREE) && !hound);
	}

	private void open(Training training) {
		if (training != null && training.owner() != null && !training.owner().equals(player.getUUID())) {
			player.sendOverlayMessage(Component.literal("It belongs to someone else."));
			return;
		}
		Mob free = Cages.open(player, cage);
		if (free == null) {
			player.sendOverlayMessage(Component.literal("There is no room for it around the cage."));
		} else if (training != null) {
			// Whoever opens the cage of an animal from the market has bought it.
			Animals.set(free, training.ownedBy(player.getUUID()).told(training.stage().obeys() ? Training.Order.FOLLOW : Training.Order.ROAM));
		}
	}

	private void show(boolean leaving) {
		Training training = Animals.trainingOf(mob);
		Species species = Animals.speciesOf(mob);
		String kind;
		if (species == null) {
			kind = training != null && training.war() ? "War dog" : "Wolf";
		} else {
			kind = training == null ? "Wild" : training.stage().title() + (training.war() ? ", trained for war" : "");
			if (!species.title().equals(Animals.nameOf(mob))) {
				kind = species.title() + ", " + kind.toLowerCase(Locale.ROOT);
			}
		}
		ServerPlayNetworking.send(player, new AnimalPayloads.Show(cage == null ? mob.getId() : -1, cage == null ? mob.blockPosition() : cage.getBlockPos(), Animals.nameOf(mob), kind,
			leaving ? "It will forget you and go back to the wild. Set it free?" : words(training, species), leaving ? leaving() : replies(training, species)));
	}

	private static List<TalkView.Reply> leaving() {
		return List.of(new TalkView.Reply(FREE_FOR_SURE, "Yes, set it free"), new TalkView.Reply(BACK, "No, keep it"));
	}

	private String words(Training training, Species species) {
		String food = Animals.dietOf(mob).title();
		if (training == null) {
			return species == null ? "It is yours for good. It can still learn to fight better." : "It is wild. Hold out " + food + " to teach it. The more often you try, the better you get at it.";
		}
		StringBuilder words = new StringBuilder();
		if (species != null) {
			words.append(training.stage().obeys() ? "It does what you say. " : "It leaves people alone, but does not obey yet. ");
		}
		if (training.drilled()) {
			words.append("Its next good lesson makes a war animal of it. ");
		}
		if (training.needsLessons()) {
			words.append("It eats ").append(food).append(training.isReady() ? ", and is ready for a lesson. " : ", and rests until its next lesson. ");
		}
		if (training.stage() == Stage.TAME) {
			words.append("It will never go wild again.");
		} else if (!HusbandryModule.forgets(player.level())) {
			words.append("It does not forget what it learned.");
		} else if (cage != null) {
			words.append("In its cage, it does not forget what it learned.");
		} else {
			int minutes = training.minutesLeft();
			words.append("Without a lesson, it ").append(training.stage().obeys() ? "forgets some of its training" : "goes wild").append(" in ")
				.append(minutes < 60 ? Math.max(1, minutes) + " min" : minutes / 60 + " h " + minutes % 60 + " min").append(" of play.");
		}
		return words.toString();
	}

	private List<TalkView.Reply> replies(Training training, Species species) {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (cage != null) {
			replies.add(new TalkView.Reply(OPEN, training == null ? "Open the cage and let it go" : "Open the cage"));
		} else {
			boolean obeys = training != null && training.stage().obeys();
			if (obeys && species != null) {
				for (Training.Order order : Training.Order.values()) {
					replies.add(new TalkView.Reply(ORDER + order.name(), order.words() + (order == training.order() ? "  (now)" : "")));
				}
				if (Riding.carries(mob) && !mob.isBaby()) {
					replies.add(new TalkView.Reply(RIDE, "Climb on its back"));
				}
			}
			if ((obeys || species == null) && Animals.canFight(mob) && (training == null || !training.war())) {
				replies.add(training != null && training.drilled() ? new TalkView.Reply(REST, "Stop training it for war") : new TalkView.Reply(DRILL, "Train it for war"));
			}
			if (species != null) {
				replies.add(new TalkView.Reply(FREE, "Set it free"));
			}
		}
		replies.add(new TalkView.Reply(TalkView.FAREWELL, "Nothing now"));
		return replies;
	}
}
