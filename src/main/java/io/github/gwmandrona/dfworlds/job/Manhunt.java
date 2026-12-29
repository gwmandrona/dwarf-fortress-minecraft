package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Find an outlaw somewhere in the wild. Once beaten, they can be tied up and led back on foot. */
final class Manhunt implements Work {
	private static final String OUTLAW = "outlaw:", BOUND = "bound", DEAD = "dead", HOME = "home";
	private static final int NEAREST = 200, FURTHER = 160;
	private static final double SEEN = 52, LEASH = 4, LOST = 28, HANDOVER = 24;
	private static final double HEALTH = 45;
	private static final int GANG = -1;

	@Override
	public Assignment plan(Town town, HistoricalFigure boss, Assignment task, Random random) {
		List<HistoricalFigure> people = town.adults();
		Outlaw outlaw = Outlaw.of(random);
		String crime = outlaw.name() + " " + outlaw.crime().formatted(Names.title(people.get(random.nextInt(people.size())).name()));
		return task.about(-1, -1, outlaw.name(), task.title().formatted(outlaw.name()), task.text().formatted(crime));
	}

	@Override
	public Assignment begin(ServerPlayer player, Town town, Assignment task) {
		Random random = new Random(player.getRandom().nextLong());
		return task.at(List.of(Wayside.far(town.story(), town.place().centerX(), town.place().centerZ(), random.nextDouble() * Math.PI * 2, 2,
			town.place().plan().radius() + NEAREST + random.nextInt(FURTHER), random)));
	}

	private static boolean isDead(Assignment task) {
		return task.notes().contains(DEAD);
	}

	private static boolean isBound(Assignment task) {
		return task.notes().contains(BOUND);
	}

	@Override
	public boolean isReady(Assignment task) {
		return isDead(task) || task.notes().contains(HOME);
	}

	@Override
	public boolean canHandIn(Shift shift) {
		return isReady(shift.task()) || prisoner(shift) != null;
	}

	/** Only if they are here. */
	private static Entity prisoner(Shift shift) {
		Entity outlaw = isBound(shift.task()) ? shift.entity(shift.task().note(OUTLAW)) : null;
		return outlaw != null && outlaw.distanceTo(shift.player()) <= HANDOVER ? outlaw : null;
	}

	@Override
	public Shift handIn(Shift shift) {
		Entity prisoner = isDead(shift.task()) ? null : prisoner(shift);
		if (prisoner == null) {
			return shift;
		}
		prisoner.discard();
		return shift.save(shift.task().with(HOME));
	}

	@Override
	public int extra(Shift shift) {
		return shift.task().notes().contains(HOME) ? shift.task().pay() / 2 : 0;
	}

	@Override
	public String thanks(Shift shift) {
		return shift.task().notes().contains(HOME) ? "Alive! " + shift.task().name() + " will answer for it before everyone. That is worth more to us." : "So it is over with " + shift.task().name() + ". I would have liked to ask why.";
	}

	@Override
	public void tick(Shift shift) {
		Assignment task = shift.task();
		if (isReady(task) || task.spots().isEmpty()) {
			return;
		}
		ServerPlayer player = shift.player();
		BlockPos spot = task.spots().getFirst();
		if (task.note(OUTLAW) == null) {
			if (Wayside.distance(spot, player.getX(), player.getZ()) <= SEEN) {
				appear(shift, spot);
			}
			return;
		}
		if (!(shift.entity(task.note(OUTLAW)) instanceof Mob outlaw)) {
			if (Wayside.distance(spot, player.getX(), player.getZ()) < LOST && shift.level().isPositionEntityTicking(spot) && shift.level().getGameTime() % 400 < 20) {
				// Out of the world without dying, so they start over from here.
				shift.save(task.noted(List.of()));
			}
			return;
		}
		if (isBound(task)) {
			lead(player, outlaw);
		}
		if (Wayside.distance(spot, outlaw.getX(), outlaw.getZ()) > 16) {
			// So that they can be found again if the two are parted.
			shift.save(task.at(List.of(outlaw.blockPosition())));
		}
	}

	private static void appear(Shift shift, BlockPos spot) {
		BlockPos ground = Wayside.ground(shift.level(), spot, 8).orElse(null);
		if (ground == null) {
			return;
		}
		Assignment task = shift.task();
		Mob outlaw = null;
		while (outlaw == null || outlaw.getMainHandItem().is(net.minecraft.world.item.Items.CROSSBOW)) {
			if (outlaw != null) {
				outlaw.discard();
			}
			outlaw = NamedCreatures.spawnBandit(shift.level(), ground, null, GANG, shift.town().race());
			if (outlaw == null) {
				return;
			}
		}
		outlaw.setCustomName(Component.literal(task.name()));
		outlaw.addTag(io.github.gwmandrona.dfworlds.creature.Surrender.OUTLAW_TAG);
		if (outlaw.getAttribute(Attributes.MAX_HEALTH) != null) {
			outlaw.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
			outlaw.setHealth(outlaw.getMaxHealth());
		}
		for (int friend = 1; friend < task.count(); friend++) {
			Wayside.ground(shift.level(), ground, 6).ifPresent(at -> NamedCreatures.spawnBandit(shift.level(), at, null, GANG, shift.town().race()));
		}
		shift.save(task.with(OUTLAW + outlaw.getStringUUID()));
		shift.tell("A thin line of smoke, " + Compass.nearby(ground.getX() - shift.player().getBlockX(), ground.getZ() - shift.player().getBlockZ()) + ". " + task.name() + " is here"
			+ (task.count() > 1 ? ", and not alone." : "."));
	}

	private static void lead(ServerPlayer player, Mob outlaw) {
		double distance = outlaw.distanceTo(player);
		if (distance > LOST) {
			// Whoever holds the rope sets the pace.
			outlaw.teleportTo(player.getX(), player.getY(), player.getZ());
		} else if (distance > LEASH) {
			outlaw.getNavigation().moveTo(player, 1.15);
		}
	}

	/** The player reaches for someone who gave up. True if this was the one they are after. */
	static boolean bind(Shift shift, LivingEntity someone) {
		Assignment task = shift.task();
		if (!someone.getStringUUID().equals(task.note(OUTLAW)) || !Surrender.hasSurrendered(someone)) {
			return false;
		}
		if (!isBound(task)) {
			shift.save(task.with(BOUND));
			shift.tell("You tie the hands of " + task.name() + ". Now walk them back to " + shift.town().name() + ".");
		}
		return true;
	}

	@Override
	public void died(Shift shift, LivingEntity victim, boolean byPlayer) {
		if (victim.getStringUUID().equals(shift.task().note(OUTLAW)) && !isReady(shift.task())) {
			shift.save(shift.task().with(DEAD));
			shift.tell(shift.task().name() + " is dead. Go back to " + shift.town().name() + " for your pay.");
		}
	}

	@Override
	public String progress(Shift shift) {
		return isDead(shift.task()) ? shift.task().name() + " is dead" : isBound(shift.task()) ? "bring " + shift.task().name() + " back alive" : "last seen where your compass points. Beat them, and use an empty hand once they give up, to bring them back alive";
	}

	@Override
	public List<BlockPos> goals(Shift shift) {
		return isBound(shift.task()) && prisoner(shift) != null ? List.of(new BlockPos(shift.town().place().centerX(), shift.town().place().gateY(), shift.town().place().centerZ())) : shift.task().spots();
	}

	@Override
	public void end(Shift shift) {
		Entity outlaw = shift.entity(shift.task().note(OUTLAW));
		if (outlaw != null && !isReady(shift.task())) {
			outlaw.discard();
		}
	}
}
