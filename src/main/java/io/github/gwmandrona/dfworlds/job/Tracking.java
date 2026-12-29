package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Compass;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;

/**
 * Follow a trail to a great beast. Only its beginning is on the compass. From there on, every sign says roughly where the
 * next one is, and can be seen from a few steps away.
 */
final class Tracking implements Work {
	private static final String BEAST = "beast:";
	private static final int FIRST = 60, STEP = 55, STEP_MORE = 25;
	private static final double SEEN = 40, FOUND = 7, WAKES = 30;
	private static final List<String> NAMES = List.of("Old Greymuzzle", "Three-Toes", "the Widowmaker", "Bonecracker", "the Shepherd's Bane", "Stillwater", "the Pale One", "Ironjaw", "Nightmane", "Hollow Eye");
	private static final List<String> SIGNS = List.of("Tracks in the soft ground, twice the size they should be.", "A tuft of fur on a thorn bush.", "Bones, and not old ones.", "Claw marks on a trunk, higher than you can reach.", "Blood on the grass. Not its own.", "The ground is trampled. It slept here.");

	@Override
	public Assignment plan(Town town, HistoricalFigure boss, Assignment task, Random random) {
		String name = NAMES.get(random.nextInt(NAMES.size()));
		return task.about(-1, -1, name, task.title(), task.text() + " People call it " + name + ".");
	}

	@Override
	public Assignment begin(ServerPlayer player, Town town, Assignment task) {
		Random random = new Random(player.getRandom().nextLong());
		double angle = random.nextDouble() * Math.PI * 2;
		List<BlockPos> trail = new ArrayList<>();
		BlockPos at = Wayside.far(town.story(), town.place().centerX(), town.place().centerZ(), angle, 1, town.place().plan().radius() + FIRST, random);
		trail.add(at);
		// The last spot is where it lies.
		for (int sign = 0; sign < task.count(); sign++) {
			angle += (random.nextDouble() - 0.5) * 1.6;
			at = Wayside.far(town.story(), at.getX(), at.getZ(), angle, 0.8, STEP + random.nextInt(STEP_MORE), random);
			trail.add(at);
		}
		return task.at(trail);
	}

	/** The signs, and then the beast itself. */
	@Override
	public boolean isReady(Assignment task) {
		return task.done() > task.count();
	}

	@Override
	public void tick(Shift shift) {
		Assignment task = shift.task();
		if (isReady(task) || task.done() >= task.spots().size()) {
			return;
		}
		ServerPlayer player = shift.player();
		BlockPos next = task.spots().get(task.done());
		double distance = Wayside.distance(next, player.getX(), player.getZ());
		if (task.done() < task.count()) {
			if (distance > SEEN) {
				return;
			}
			Wayside.ground(shift.level(), next, 0).ifPresent(ground -> shift.level().sendParticles(player, ParticleTypes.WAX_OFF, true, false,
				ground.getX() + 0.5, ground.getY() + 0.4, ground.getZ() + 0.5, 6, 0.5, 0.3, 0.5, 0));
			if (distance <= FOUND) {
				BlockPos after = task.spots().get(task.done() + 1);
				shift.save(task.done(task.done() + 1));
				shift.tell(SIGNS.get(Math.floorMod(next.getX() + task.done(), SIGNS.size())) + " The trail leads "
					+ Compass.toward(after.getX() - next.getX(), after.getZ() - next.getZ()) + (task.done() + 1 == task.count() ? ", and it is fresh." : "."));
			}
			return;
		}
		Entity beast = shift.entity(task.note(BEAST));
		if (task.note(BEAST) == null) {
			if (distance <= WAKES) {
				Wayside.ground(shift.level(), next, 6).ifPresent(ground -> wake(shift, ground));
			}
		} else if (beast instanceof Mob mob && mob.distanceTo(player) < WAKES && !player.hasInfiniteMaterials() && !player.isSpectator()) {
			mob.setTarget(player);
		} else if (beast == null && distance < SEEN && shift.level().isPositionEntityTicking(next) && shift.level().getGameTime() % 200 < 20) {
			// It wandered off out of sight, or something else ended it. It comes back to where it sleeps.
			shift.save(task.noted(List.of()));
		}
	}

	private static void wake(Shift shift, BlockPos ground) {
		ServerLevel level = shift.level();
		Mob beast = spawn(level, ground, shift.task());
		if (beast != null) {
			shift.save(shift.task().with(BEAST + beast.getStringUUID()));
			shift.tell("There it is. " + capital(shift.task().name()) + "!");
		}
	}

	private static Mob spawn(ServerLevel level, BlockPos ground, Assignment task) {
		boolean bear = task.what().equals("bear");
		EntityType<? extends Mob> type = bear ? EntityTypes.POLAR_BEAR : EntityTypes.WOLF;
		Mob beast = type.create(level, null, ground, EntitySpawnReason.EVENT, false, false);
		if (beast == null) {
			return null;
		}
		beast.setBaby(false);
		set(beast, Attributes.MAX_HEALTH, (bear ? 70 : 45) * (task.special() ? 1.5 : 1));
		set(beast, Attributes.ATTACK_DAMAGE, bear ? 8 : 6);
		set(beast, Attributes.SCALE, bear ? 1.3 : 1.7);
		set(beast, Attributes.FOLLOW_RANGE, 40);
		beast.setHealth(beast.getMaxHealth());
		beast.setCustomName(Component.literal(capital(task.name())));
		beast.setPersistenceRequired();
		return level.addFreshEntity(beast) ? beast : null;
	}

	private static void set(Mob mob, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	private static String capital(String name) {
		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}

	@Override
	public void died(Shift shift, LivingEntity victim, boolean byPlayer) {
		if (victim.getStringUUID().equals(shift.task().note(BEAST)) && !isReady(shift.task())) {
			shift.save(shift.task().done(shift.task().count() + 1));
			shift.tell(capital(shift.task().name()) + " is dead. They will want to hear it in " + shift.town().name() + ".");
		}
	}

	@Override
	public String thanks(Shift shift) {
		return capital(shift.task().name()) + ", dead at last. Do you know how many of us went out after it?";
	}

	@Override
	public String progress(Shift shift) {
		Assignment task = shift.task();
		if (isReady(task)) {
			return "it is dead";
		}
		if (task.done() == 0) {
			return "find where the trail begins";
		}
		BlockPos last = task.spots().get(task.done() - 1), next = task.spots().get(Math.min(task.done(), task.spots().size() - 1));
		return "the trail leads " + Compass.toward(next.getX() - last.getX(), next.getZ() - last.getZ()) + " from the last sign you found";
	}

	/** After the first sign, the last one that was found. The rest is the hunter's work. */
	@Override
	public List<BlockPos> goals(Shift shift) {
		return shift.task().spots().isEmpty() ? List.of() : List.of(shift.task().spots().get(Math.clamp(shift.task().done() - 1, 0, shift.task().spots().size() - 1)));
	}

	@Override
	public void end(Shift shift) {
		Entity beast = shift.entity(shift.task().note(BEAST));
		if (beast != null && !isReady(shift.task())) {
			beast.discard();
		}
	}
}
