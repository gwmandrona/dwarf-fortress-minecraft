package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.kitchen.Age;
import io.github.gwmandrona.dfworlds.kitchen.Palate;
import io.github.gwmandrona.dfworlds.kitchen.Pour;
import io.github.gwmandrona.dfworlds.kitchen.Serving;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Wait on the guests of a tavern. They come in one after another, hint at what they want, and do not wait for ever. */
final class Evenings implements Work {
	/** On a guest, together with the tag that keeps their usual day away from them. */
	static final String GUEST_TAG = "dfworlds.guest";
	private static final String SERVE = "job.serve:";
	private static final String OWN = SERVE + "own";
	private static final String HAPPY = "happy:";
	/** Seconds. */
	private static final int PATIENCE = 75, HASTE = 50, QUICK = 25, NEXT = 7;
	private static final int AT_ONCE = 3;
	private static final int TIP = 2, OWN_TIP = 6;
	private static final double UNSEEN = 9;

	/** Somebody who came for an evening. */
	private static final class Guest {
		private final Villager body;
		private final int figure;
		private final BlockPos seat;
		private final int dish;
		private final String order;
		private int waited;
		private boolean asked;

		private Guest(Villager body, int figure, BlockPos seat, int dish, String order) {
			this.body = body;
			this.figure = figure;
			this.seat = seat;
			this.dish = dish;
			this.order = order;
		}
	}

	/** Who is waiting for each player. Not saved: whoever comes back begins with new guests, and keeps those they had. */
	private static final Map<UUID, List<Guest>> GUESTS = new HashMap<>();
	private static final Map<UUID, Integer> PAUSES = new HashMap<>();

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && villager.entityTags().contains(GUEST_TAG) && GUESTS.values().stream().flatMap(List::stream).noneMatch(g -> g.body == villager)) {
				release(villager);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			GUESTS.clear();
			PAUSES.clear();
		});
	}

	private static void release(Villager villager) {
		villager.removeTag(GUEST_TAG);
		villager.removeTag(Routines.BUSY_TAG);
	}

	static Optional<StoryLevel.PlacedPlot> tavernOf(Town town) {
		return town.story().plotsOf(town.id()).stream().filter(p -> p.plot().use() == TownPlan.Use.TAVERN).findFirst();
	}

	@Override
	public Assignment plan(Town town, HistoricalFigure boss, Assignment task, Random random) {
		return tavernOf(town).isEmpty() ? null : task.about(-1, -1, "", task.title(), task.text() + " Tonight there is " + menu(town) + ".");
	}

	private static String menu(Town town) {
		List<String> dishes = Menu.of(town.race()).stream().map(d -> d.name() + " (" + d.about() + ")").toList();
		return String.join(", ", dishes.subList(0, dishes.size() - 1)) + " and " + dishes.getLast();
	}

	@Override
	public void tick(Shift shift) {
		Assignment task = shift.task();
		StoryLevel.PlacedPlot tavern = tavernOf(shift.town()).orElse(null);
		if (tavern == null || isReady(task)) {
			return;
		}
		UUID player = shift.player().getUUID();
		List<Guest> guests = GUESTS.computeIfAbsent(player, id -> new ArrayList<>());
		boolean here = tavern.contains(shift.player().getX(), shift.player().getY(), shift.player().getZ());
		for (Guest guest : List.copyOf(guests)) {
			if (!guest.body.isAlive() || guest.body.isRemoved()) {
				guests.remove(guest);
				continue;
			}
			seat(guest);
			if (!guest.body.blockPosition().closerThan(guest.seat, 3.5)) {
				continue;
			}
			if (!guest.asked) {
				guest.asked = true;
				shift.tell(shift.nameOf(guest.figure) + ": \"" + guest.order + "\"");
				shift.level().playSound(null, guest.body.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1, 1);
			}
			if (++guest.waited > patience(task)) {
				guests.remove(guest);
				leave(guest, false);
				shift.tell(shift.nameOf(guest.figure) + " waited long enough, and goes home thirsty.");
				shift = served(shift, guest, -1);
				if (isReady(shift.task())) {
					return;
				}
			} else if (guest.waited % 8 == 0) {
				shift.level().sendParticles(guest.waited > patience(task) * 2 / 3 ? ParticleTypes.ANGRY_VILLAGER : ParticleTypes.NOTE, guest.body.getX(), guest.body.getEyeY() + 0.6, guest.body.getZ(), 1, 0.1, 0.1, 0.1, 0);
			}
		}
		if (!here) {
			return;
		}
		int pause = PAUSES.merge(player, -1, Integer::sum);
		if (pause <= 0 && guests.size() < AT_ONCE && shift.task().done() + guests.size() < task.count()) {
			PAUSES.put(player, guests.isEmpty() ? 2 : NEXT);
			Guest guest = invite(shift, tavern, guests);
			if (guest != null) {
				guests.add(guest);
			} else if (guests.isEmpty()) {
				shift.hint("Nobody is awake to come. Try again in the evening.");
			}
		}
	}

	private static int patience(Assignment task) {
		return task.special() ? HASTE : PATIENCE;
	}

	private static Guest invite(Shift shift, StoryLevel.PlacedPlot tavern, List<Guest> here) {
		int boss = Bosses.of(shift.town(), shift.post().job()).map(HistoricalFigure::id).orElse(-1);
		List<Villager> people = new ArrayList<>(shift.bodies().stream().filter(v -> !v.isSleeping() && !Companions.isTravelling(v) && Inhabitants.figureId(v) != boss
			&& (!v.entityTags().contains(Routines.BUSY_TAG)) && here.stream().noneMatch(g -> g.figure == Inhabitants.figureId(v))).toList());
		if (people.isEmpty()) {
			return null;
		}
		Collections.shuffle(people, new Random(shift.player().getRandom().nextLong()));
		// Everybody once before anybody comes twice.
		people.sort((a, b) -> Boolean.compare(came(shift, a), came(shift, b)));
		List<BlockPos> seats = seats(shift.level(), tavern).stream().filter(s -> here.stream().noneMatch(g -> g.seat.closerThan(s, 2.5)) && !s.closerThan(shift.player().blockPosition(), 2)).toList();
		if (seats.isEmpty()) {
			return null;
		}
		Villager body = people.getFirst();
		int figure = Inhabitants.figureId(body);
		List<Menu.Dish> menu = Menu.of(shift.town().race());
		boolean known = JobData.of(shift.level()).worker(shift.player().getUUID()).knowsTasteOf(figure);
		int dish = Menu.usual(figure, menu.size());
		body.addTag(GUEST_TAG);
		body.addTag(Routines.BUSY_TAG);
		return new Guest(body, figure, seats.get(shift.player().getRandom().nextInt(seats.size())), dish, Menu.order(menu.get(dish), known, new Random(shift.player().getRandom().nextLong())));
	}

	private static boolean came(Shift shift, Villager someone) {
		int figure = Inhabitants.figureId(someone);
		return shift.task().notes().contains("came:" + figure) || shift.task().notes().contains(HAPPY + figure);
	}

	/** Where someone can stand on the ground floor. */
	static List<BlockPos> seats(ServerLevel level, StoryLevel.PlacedPlot tavern) {
		List<BlockPos> seats = new ArrayList<>();
		int half = tavern.plot().width() / 2 - 1, front = tavern.plot().depth() / 2 - 1;
		for (int x = -half; x <= half; x++) {
			for (int z = -front; z <= front; z++) {
				BlockPos pos = tavern.at(x, 1, z);
				if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
					seats.add(pos);
				}
			}
		}
		return seats;
	}

	/** Brings a guest to their place, and keeps them there. */
	private static void seat(Guest guest) {
		if (guest.body.blockPosition().closerThan(guest.seat, 1.8)) {
			return;
		}
		guest.waited += guest.asked ? 0 : 1;
		boolean seen = guest.body.level().getNearestPlayer(guest.body, UNSEEN) != null;
		// Some live far away, and doors are hard.
		if (!guest.asked && (guest.waited > 12 || !seen)) {
			guest.body.teleportTo(guest.seat.getX() + 0.5, guest.seat.getY(), guest.seat.getZ() + 0.5);
			guest.waited = 0;
		} else {
			BehaviorUtils.setWalkAndLookTargetMemories(guest.body, guest.seat, 0.6F, 1);
		}
	}

	private static void leave(Guest guest, boolean happy) {
		release(guest.body);
		if (guest.body.level() instanceof ServerLevel level) {
			level.sendParticles(happy ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.ANGRY_VILLAGER, guest.body.getX(), guest.body.getEyeY() + 0.4, guest.body.getZ(), 5, 0.3, 0.2, 0.3, 0);
			level.playSound(null, guest.body.blockPosition(), happy ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1, 1);
		}
	}

	/** @param tip copper, or -1 if they left without being served what they wanted */
	private Shift served(Shift shift, Guest guest, int tip) {
		Assignment now = shift.task().with(tip < 0 ? "came:" + guest.figure : HAPPY + guest.figure).done(shift.task().done() + 1);
		if (tip > 0) {
			now = now.with("tip:" + tip);
		}
		Shift after = shift.save(now);
		if (isReady(now)) {
			end(after);
			HistoricalFigure boss = Bosses.of(shift.town(), shift.post().job()).orElse(null);
			after.tell("The last guest is gone, and you wipe the tables. " + (boss == null ? "" : Jobs.finish(after, boss)));
		}
		return after;
	}

	private static Guest guest(Shift shift, HistoricalFigure speaker) {
		return GUESTS.getOrDefault(shift.player().getUUID(), List.of()).stream().filter(g -> g.figure == speaker.id() && g.asked).findFirst().orElse(null);
	}

	@Override
	public Answer greet(Shift shift, HistoricalFigure speaker) {
		Guest guest = guest(shift, speaker);
		if (guest == null) {
			return null;
		}
		List<Menu.Dish> menu = Menu.of(shift.town().race());
		List<TalkView.Reply> replies = new ArrayList<>();
		for (int i = 0; i < menu.size(); i++) {
			replies.add(new TalkView.Reply(SERVE + i, menu.get(i).name() + " (" + menu.get(i).about() + ")"));
		}
		ItemStack own = own(shift);
		if (!own.isEmpty()) replies.add(new TalkView.Reply(OWN, "I made this myself: " + own.getHoverName().getString() + "."));
		return new Answer(guest.order, replies);
	}

	@Override
	public Answer answer(Shift shift, HistoricalFigure speaker, String id) {
		Guest guest = id.startsWith(SERVE) ? guest(shift, speaker) : null;
		if (guest == null) {
			return null;
		}
		if (id.equals(OWN)) return tryOwn(shift, speaker, guest);
		GUESTS.get(shift.player().getUUID()).remove(guest);
		boolean right = id.equals(SERVE + guest.dish);
		leave(guest, right);
		if (!right) {
			served(shift, guest, -1);
			return new Answer("That is not what I meant at all. Never mind. I will drink at home.", null);
		}
		JobData data = JobData.of(shift.level());
		boolean known = data.worker(shift.player().getUUID()).knowsTasteOf(guest.figure);
		data.served(shift.player().getUUID(), guest.figure);
		Society.befriend(shift.player(), guest.figure, known ? 2 : 1, "You always know what I like to have in the tavern.");
		int tip = TIP + (guest.waited <= QUICK ? TIP : 0) + (known ? TIP : 0);
		served(shift, guest, tip);
		return new Answer((known ? "You remembered! " : "Just the thing. ") + (guest.waited <= QUICK ? "And so quick. " : "") + "Here, this is for you. (" + tip + " copper)", null);
	}

	/** A dish or a drink from the player's own kitchen: in their hand, or else the first in their pack. */
	private static ItemStack own(Shift shift) {
		ItemStack held = shift.player().getMainHandItem();
		if (isOwn(held)) return held;
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) if (isOwn(shift.player().getInventory().getItem(slot))) return shift.player().getInventory().getItem(slot);
		return ItemStack.EMPTY;
	}

	private static boolean isOwn(ItemStack stack) { return Serving.in(stack).isPresent() || Pour.in(stack).isPresent(); }

	/** Good for the player's name if the guest likes it, and nobody can stand everything. */
	private Answer tryOwn(Shift shift, HistoricalFigure speaker, Guest guest) {
		ItemStack own = own(shift);
		if (own.isEmpty()) return new Answer("You have nothing there.", null);
		Palate palate = Palate.of(speaker.id(), speaker.race());
		Palate.Verdict verdict = Serving.in(own).map(s -> palate.of(s.dish().fares())).orElseGet(() -> Pour.in(own).orElseThrow().age().compareTo(Age.OLD) >= 0 ? Palate.Verdict.LOVED : Palate.Verdict.FINE);
		GUESTS.get(shift.player().getUUID()).remove(guest);
		own.shrink(1);
		leave(guest, verdict != Palate.Verdict.HATED);
		if (verdict == Palate.Verdict.HATED) {
			served(shift, guest, -1);
			return new Answer("With " + palate.hates().title() + "? No, thank you. I will eat at home.", null);
		}
		boolean loved = verdict == Palate.Verdict.LOVED;
		Society.befriend(shift.player(), guest.figure, loved ? 3 : 1, "You cooked for me in the tavern.");
		int tip = TIP + (guest.waited <= QUICK ? TIP : 0) + (loved ? OWN_TIP : TIP);
		served(shift, guest, tip);
		return new Answer((loved ? "Who made this? You? Come and cook for my wedding! " : "Not what I asked for, but not bad at all. ") + "Here, this is for you. (" + tip + " copper)", null);
	}

	@Override
	public int extra(Shift shift) {
		Assignment task = shift.task();
		int tips = task.notes().stream().filter(n -> n.startsWith("tip:")).mapToInt(n -> Integer.parseInt(n.substring(4))).sum();
		return Pay.forService(task.pay(), task.notes(HAPPY), task.count()) - task.pay() + tips;
	}

	/** It is over with the last guest. */
	@Override
	public boolean canHandIn(Shift shift) {
		return false;
	}

	@Override
	public String thanks(Shift shift) {
		int happy = shift.task().notes(HAPPY);
		return happy == shift.task().count() ? "Every guest went home happy." : happy + " of " + shift.task().count() + " guests went home happy.";
	}

	@Override
	public String progress(Shift shift) {
		return shift.task().done() + " of " + shift.task().count() + " guests served. They come once you are in the tavern";
	}

	@Override
	public List<BlockPos> goals(Shift shift) {
		return tavernOf(shift.town()).filter(t -> !t.contains(shift.player().getX(), shift.player().getY(), shift.player().getZ())).map(t -> List.of(t.at(0, 1, 0))).orElse(List.of());
	}

	@Override
	public void end(Shift shift) {
		dismiss(shift.player().getUUID());
	}

	/** Everybody goes home. */
	static void dismiss(UUID player) {
		List<Guest> guests = GUESTS.remove(player);
		if (guests != null) {
			guests.forEach(g -> release(g.body));
		}
		PAUSES.remove(player);
	}
}
