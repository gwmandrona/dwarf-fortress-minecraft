package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Form;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;

/** Puts nameless creatures of the night into the world. */
public final class NightSpawner {
	/** On bogeymen, who care for nobody but the one they came for. */
	public static final String BOGEYMAN_TAG = "dfworlds.bogeyman";

	private NightSpawner() {
	}

	/**
	 * A creature that attacks everyone, and is gone once all players are far away.
	 *
	 * @param prey whom it goes for first, or null
	 * @return null if Minecraft refuses
	 */
	public static Behemoth spawn(ServerLevel level, BlockPos pos, Form form, String name, LivingEntity prey, String... tags) {
		return spawn(level, pos, form, name, Role.BEAST, prey, tags);
	}

	/** One that serves a necromancer: it leaves the dead and their master alone, and stays where it is. */
	public static Behemoth spawnServant(ServerLevel level, BlockPos pos, Form form, String name, String... tags) {
		Behemoth servant = spawn(level, pos, form, name, Role.UNDEAD, null, tags);
		if (servant != null) servant.setPersistenceRequired();
		return servant;
	}

	/** A dead body that walks about. It is gone once all players are far away. */
	static Behemoth spawnDead(ServerLevel level, BlockPos pos, Form form, String name, String... tags) { return spawn(level, pos, form, name, Role.UNDEAD, null, tags); }

	private static Behemoth spawn(ServerLevel level, BlockPos pos, Form form, String name, Role role, LivingEntity prey, String... tags) {
		Behemoth creature = Behemoth.TYPE.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (creature == null) return null;
		creature.setAttached(CreatureData.ROLE, role);
		creature.setForm(form);
		creature.setCustomName(Component.literal(NamedCreatures.capitalized(name)));
		for (String tag : tags) creature.addTag(tag);
		if (!level.addFreshEntity(creature)) return null;
		if (prey != null) creature.setTarget(prey);
		return creature;
	}

	/** Dry ground in this direction that is running and about as high as where they are. */
	public static Optional<BlockPos> ground(ServerLevel level, BlockPos from, double angle, double distance) {
		BlockPos at = from.offset((int) Math.round(Math.cos(angle) * distance), 0, (int) Math.round(Math.sin(angle) * distance));
		if (!level.isLoaded(at) || !level.isPositionEntityTicking(at)) return Optional.empty();
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
		return Math.abs(ground.getY() - from.getY()) > 10 || !level.getFluidState(ground.below()).isEmpty() ? Optional.empty() : Optional.of(ground);
	}
}
