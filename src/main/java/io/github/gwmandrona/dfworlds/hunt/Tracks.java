package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.guild.Secret;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Footprints. Whoever chose a quarry in their journal and crouches sees the way to the nearest one, as far as they can read the ground. */
public final class Tracks {
	private static final double RANGE = 64, SKILLED = 96, NEAR = 24, CLOSE = 10, SHOWN = 9, STRIDE = 1.1, SIDE = 0.22;
	private static final int UP = 4;
	private static final DustParticleOptions PRINT = new DustParticleOptions(0x3A2A1C, 0.9F);

	private Tracks() {}

	/** How far somebody can read tracks. */
	static double range(ServerPlayer player) { return (RANGE + SKILLED * PlayerSkills.of(player).bonus(Skill.HUNTER) / 0.35) * (Secrets.has(player, Secret.LONG_TRAIL) ? 1.5 : 1); }

	/** Called twice a second. */
	static void follow(ServerPlayer player) {
		if (!player.isCrouching() || player.isScoping() || player.isSpectator() || !CreatureModule.isDfLevel(player.level())) return;
		String id = HuntersBook.quarry(player);
		Species species = id.isEmpty() ? null : HuntersBook.of(player).species(id);
		if (species == null) return;
		Mob beast = nearest(player, species);
		player.sendOverlayMessage(Component.literal(beast == null ? "No tracks of " + (species.clan() == Clan.LONE ? species.title() : species.many()) + " here. " + home(player, species) : words(player, species, beast)));
		if (beast != null && beast.distanceTo(player) > CLOSE) draw(player, beast);
	}

	static Mob nearest(ServerPlayer player, Species species) {
		double range = range(player);
		return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range, range / 2, range), beast -> beast.isAlive() && Quarries.of(beast) instanceof Species found && found.id().equals(species.id()))
			.stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
	}

	private static String words(ServerPlayer player, Species species, Mob beast) {
		double distance = beast.distanceTo(player);
		String age = distance < NEAR ? "Fresh tracks" : distance < RANGE ? "Tracks" : "Old tracks";
		String name = species.clan() == Clan.LONE ? species.title() : Names.withArticle(species.title());
		if (distance <= CLOSE) return "It is right here.";
		return age + " of " + name + ", leading " + Compass.toward((int) (beast.getX() - player.getX()), (int) (beast.getZ() - player.getZ())) + ".";
	}

	/** Where to go for one, if none is near. */
	static String home(ServerPlayer player, Species species) {
		if (species.clan() == Clan.LONE) {
			StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
			HistoricalFigure figure = story == null ? null : figure(story, species);
			Optional<String> lair = figure == null ? Optional.empty() : story.history().homeOf(figure).map(site -> Names.title(site.name()) + story.place(site.id()).map(p -> ", " + Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse(""));
			if (lair.isPresent()) return "It lives in " + lair.get() + ".";
		}
		return "Look for " + species.home() + ".";
	}

	/** Who in history this is, or null. */
	static HistoricalFigure figure(StoryLevel story, Species species) {
		try {
			return species.id().startsWith("lone:") ? story.world().figure(Integer.parseInt(species.id().substring(5))) : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static void draw(ServerPlayer player, Mob beast) {
		ServerLevel level = player.level();
		Vec3 way = beast.position().subtract(player.position()).multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x);

		for (int step = 1; step * STRIDE <= SHOWN; step++) {
			Vec3 at = player.position().add(way.scale(step * STRIDE)).add(side.scale(step % 2 == 0 ? SIDE : -SIDE));
			double ground = ground(level, BlockPos.containing(at.x, player.getY(), at.z));
			if (Double.isNaN(ground)) break;
			for (int toe = 0; toe < 3; toe++) level.sendParticles(player, PRINT, true, false, at.x + way.x * 0.12 * toe, ground + 0.03, at.z + way.z * 0.12 * toe, 1, 0.02, 0, 0.02, 0);
		}
	}

	private static double ground(ServerLevel level, BlockPos near) {
		for (BlockPos pos = near.above(UP); pos.getY() > near.getY() - UP; pos = pos.below()) {
			var shape = level.getBlockState(pos).getCollisionShape(level, pos);
			if (!shape.isEmpty() && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) return pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
		}
		return Double.NaN;
	}
}
