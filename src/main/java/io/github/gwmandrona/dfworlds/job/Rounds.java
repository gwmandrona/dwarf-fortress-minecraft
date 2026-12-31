package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;

/** Walk through the town. At some of the places something is wrong, and not everything can be solved with a sword. */
final class Rounds implements Work {
	/** Leads the number of a place that was looked at. */
	private static final String SEEN = "at:";
	/** Trouble that is over. */
	private static final String SOLVED = "ok:";
	/** Trouble there still is: the thief's body, the two who quarrel, or whoever lost a purse. */
	private static final String THIEF = "thief:", QUARREL = "quarrel:", PURSE = "purse:";
	private static final String CALM = "job.calm", RETURN = "job.purse";
	private static final double NEAR = 7;
	private static final int GANG_NONE = -1;
	private static final Set<TownPlan.Use> PUBLIC = EnumSet.of(TownPlan.Use.HALL, TownPlan.Use.TEMPLE, TownPlan.Use.TAVERN, TownPlan.Use.LIBRARY, TownPlan.Use.TOMB, TownPlan.Use.MARKET,
		TownPlan.Use.TOWER, TownPlan.Use.GATE, TownPlan.Use.TRADE, TownPlan.Use.GUILD);

	@Override
	public Assignment begin(ServerPlayer player, Town town, Assignment task) {
		List<StoryLevel.PlacedPlot> plots = new ArrayList<>(town.story().plotsOf(town.id()));
		Collections.shuffle(plots, new Random(player.getRandom().nextLong()));
		plots.sort((a, b) -> Boolean.compare(PUBLIC.contains(b.plot().use()), PUBLIC.contains(a.plot().use())));
		List<BlockPos> spots = plots.stream().limit(task.count()).map(p -> p.at(0, 1, 0)).toList();
		return spots.isEmpty() ? null : task.at(spots).of(spots.size());
	}

	private static boolean hasTrouble(Assignment task) {
		return task.note(THIEF) != null || task.note(QUARREL) != null || task.note(PURSE) != null;
	}

	@Override
	public boolean isReady(Assignment task) {
		return task.notes(SEEN) >= task.count() && !hasTrouble(task);
	}

	@Override
	public void tick(Shift shift) {
		Assignment task = shift.task();
		if (isReady(task)) {
			return;
		}
		watch(shift);
		task = JobData.of(shift.level()).worker(shift.player().getUUID()).post(shift.post().job()).flatMap(Post::task).orElse(task);
		ServerPlayer player = shift.player();
		for (int i = 0; i < task.spots().size(); i++) {
			BlockPos spot = task.spots().get(i);
			if (task.notes().contains(SEEN + i) || Wayside.distance(spot, player.getX(), player.getZ()) > NEAR || Math.abs(player.getY() - spot.getY()) > 8) {
				continue;
			}
			Shift now = shift.save(task.with(SEEN + i).done(task.done() + 1));
			// One in the middle of the round, and another one before the end if it is a special order.
			int seen = now.task().notes(SEEN);
			boolean trouble = !hasTrouble(now.task()) && (seen == Math.max(1, task.count() / 2) || task.special() && seen == task.count());
			if (!trouble || !happen(now, spot)) {
				now.hint("All quiet at " + placeName(now, i) + ". " + seen + " of " + task.count());
				finish(now);
			}
			return;
		}
	}

	private void finish(Shift shift) {
		if (isReady(shift.task())) {
			shift.tell("That was the last place. Go and report.");
		}
	}

	private static String placeName(Shift shift, int spot) {
		BlockPos pos = shift.task().spots().get(spot);
		return shift.story().plotsOf(shift.town().id()).stream().filter(p -> p.at(0, 1, 0).equals(pos)).findFirst().map(p -> switch (p.plot().use()) {
			case HOME, TENT, FIRE, DEN -> "the house";
			case HALL -> "the hall";
			case TRADE -> "the trading hall";
			case GUILD -> "the " + p.plot().name().toLowerCase(java.util.Locale.ROOT);
			default -> "the " + p.plot().use().name().toLowerCase(java.util.Locale.ROOT);
		}).orElse("the corner");
	}

	/** False if nothing could go wrong here. */
	private static boolean happen(Shift shift, BlockPos spot) {
		List<? extends Villager> people = shift.bodies().stream().filter(v -> v.distanceTo(shift.player()) < 80 && !v.isSleeping()).toList();
		int dice = shift.player().getRandom().nextInt(3);
		if (dice == 0 && people.size() >= 2) {
			return quarrel(shift, people);
		}
		if (dice == 1 && !people.isEmpty()) {
			return purse(shift, people);
		}
		return thief(shift, spot);
	}

	static boolean thief(Shift shift, BlockPos spot) {
		BlockPos at = Wayside.ground(shift.level(), shift.town().place().plan().underground() ? shift.player().blockPosition() : spot, 9).orElse(null);
		if (at == null || Math.abs(at.getY() - spot.getY()) > 6) {
			at = shift.player().blockPosition();
		}
		Mob thief = NamedCreatures.spawnBandit(shift.level(), at, null, GANG_NONE, shift.town().race());
		if (thief == null) {
			return false;
		}
		thief.setCustomName(Component.literal("Thief"));
		shift.save(shift.task().with(THIEF + thief.getStringUUID()));
		shift.tell("Somebody climbs out of a window with a sack over their shoulder. Stop them!");
		return true;
	}

	static boolean quarrel(Shift shift, List<? extends Villager> people) {
		Villager one = people.get(shift.player().getRandom().nextInt(people.size()));
		Villager other = people.stream().filter(v -> v != one).min((a, b) -> Double.compare(a.distanceToSqr(one), b.distanceToSqr(one))).orElseThrow();
		int a = Inhabitants.figureId(one), b = Inhabitants.figureId(other);
		shift.save(shift.task().with(QUARREL + a + ":" + b));
		shift.tell("Somebody is shouting. " + shift.nameOf(a) + " is about to go for " + shift.nameOf(b) + "'s throat. Talk to " + shift.nameOf(a) + ", "
			+ Compass.nearby(one.getBlockX() - shift.player().getBlockX(), one.getBlockZ() - shift.player().getBlockZ()) + ".");
		return true;
	}

	static boolean purse(Shift shift, List<? extends Villager> people) {
		Villager owner = people.get(shift.player().getRandom().nextInt(people.size()));
		int who = Inhabitants.figureId(owner);
		shift.save(shift.task().with(PURSE + who));
		shift.tell("A purse lies in the gutter, and the name of " + shift.nameOf(who) + " is stitched into it. Give it back, "
			+ Compass.nearby(owner.getBlockX() - shift.player().getBlockX(), owner.getBlockZ() - shift.player().getBlockZ()) + ".");
		return true;
	}

	/** Trouble can end without the player. */
	private void watch(Shift shift) {
		Assignment task = shift.task();
		String thief = task.note(THIEF);
		if (thief != null) {
			Entity body = shift.entity(thief);
			if (body instanceof LivingEntity living && Surrender.hasSurrendered(living)) {
				body.discard();
				solve(shift, THIEF, "The thief gives up, and the watch takes them away.");
			} else if (body == null && shift.distance() <= shift.town().place().plan().radius() && shift.level().getGameTime() % 600 < 20) {
				solve(shift, THIEF, "The thief is gone. At least they dropped the sack.");
			}
			return;
		}
		String talk = task.note(QUARREL) == null ? task.note(PURSE) : task.note(QUARREL).split(":")[0];
		if (talk != null && shift.town().adults().stream().noneMatch(p -> String.valueOf(p.id()).equals(talk))) {
			solve(shift, task.note(QUARREL) == null ? PURSE : QUARREL, "They are not here any more, so that is over.");
		}
	}

	private void solve(Shift shift, String kind, String words) {
		List<String> notes = shift.task().notes().stream().map(n -> n.startsWith(kind) ? SOLVED + n : n).toList();
		shift.tell(words);
		finish(shift.save(shift.task().noted(notes)));
	}

	@Override
	public void died(Shift shift, LivingEntity victim, boolean byPlayer) {
		if (victim.getStringUUID().equals(shift.task().note(THIEF))) {
			solve(shift, THIEF, "That one will not steal again.");
		}
	}

	@Override
	public Answer greet(Shift shift, HistoricalFigure speaker) {
		String quarrel = shift.task().note(QUARREL), purse = shift.task().note(PURSE);
		if (quarrel != null && quarrel.split(":")[0].equals(String.valueOf(speaker.id()))) {
			String other = shift.nameOf(Integer.parseInt(quarrel.split(":")[1]));
			return new Answer("Stay out of this! " + other + " has had it coming for years.", List.of(new TalkView.Reply(CALM + ":0", "Go home, both of you, and sleep on it."),
				new TalkView.Reply(CALM + ":1", "Tell me what " + other + " did."), new TalkView.Reply(CALM + ":2", "One more word, and you spend the night in a cell.")));
		}
		if (purse != null && purse.equals(String.valueOf(speaker.id()))) {
			return new Answer("I have no time. I lost my purse, with everything in it!", List.of(new TalkView.Reply(RETURN, "This one? I found it in the gutter.")));
		}
		return null;
	}

	@Override
	public Answer answer(Shift shift, HistoricalFigure speaker, String id) {
		if (greet(shift, speaker) == null) {
			return null;
		}
		if (id.equals(RETURN)) {
			Society.befriend(shift.player(), speaker.id(), 5, "You found my purse, and gave it back.");
			solve(shift, PURSE, "That is settled.");
			return new Answer("And nothing is missing! There are still honest people. I will tell everyone.", null);
		}
		if (!id.startsWith(CALM + ":")) {
			return null;
		}
		int other = Integer.parseInt(shift.task().note(QUARREL).split(":")[1]);
		// Whoever listens makes peace. Whoever threatens has quiet, and nothing more.
		boolean listened = id.endsWith(":1"), threatened = id.endsWith(":2");
		Society.befriend(shift.player(), speaker.id(), listened ? 4 : threatened ? -3 : 0, listened ? "You listened when I was angry." : threatened ? "You threatened me with a cell." : "");
		Society.changeBond(shift.level(), speaker.id(), other, listened ? 10 : threatened ? -5 : 3);
		solve(shift, QUARREL, "That is settled.");
		return new Answer(listened ? "It was about a goat. It sounds foolish when I say it out loud. Perhaps I should go and talk to " + shift.nameOf(other) + "."
			: threatened ? "Fine. I am going. But I will not forget this, and neither will " + shift.nameOf(other) + "." : "Sleep. Yes. I have not slept much lately. Good night, then.", null);
	}

	@Override
	public String thanks(Shift shift) {
		return shift.task().notes(SOLVED) > 0 ? "I heard what happened. You kept your head, and that is more than I can say of most." : "A quiet round is a good round.";
	}

	@Override
	public String progress(Shift shift) {
		return shift.task().notes(SEEN) + " of " + shift.task().count() + " places looked at" + (hasTrouble(shift.task()) ? ", and there is trouble to see to" : "");
	}

	@Override
	public List<BlockPos> goals(Shift shift) {
		Assignment task = shift.task();
		Entity thief = shift.entity(task.note(THIEF));
		if (thief != null) {
			return List.of(thief.blockPosition());
		}
		String quarrel = task.note(QUARREL), talk = quarrel == null ? task.note(PURSE) : quarrel.split(":")[0];
		if (talk != null) {
			return shift.bodies().stream().filter(v -> talk.equals(String.valueOf(Inhabitants.figureId(v)))).map(Entity::blockPosition).limit(1).toList();
		}
		return IntStream.range(0, task.spots().size()).filter(i -> !task.notes().contains(SEEN + i)).mapToObj(task.spots()::get).toList();
	}

	@Override
	public void end(Shift shift) {
		Entity thief = shift.entity(shift.task().note(THIEF));
		if (thief != null) {
			thief.discard();
		}
	}
}
