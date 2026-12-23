package io.github.gwmandrona.dfworlds.creature;

import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.phys.AABB;

/** The dead of a tomb. They stand still until someone touches their treasure or strikes one, then curse them and attack. */
public final class Mummies {
	private static final String TAG = "dfworlds.mummy";
	private static final double WAKE_RANGE = 12;
	private static final int WEAK_TICKS = 2400;
	private static final int UNLUCKY_TICKS = 24_000;

	private Mummies() {
	}

	static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player instanceof ServerPlayer robber && level.getBlockEntity(hit.getBlockPos()) instanceof Container) {
				disturb(robber, hit.getBlockPos());
			}
			return InteractionResult.PASS;
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer robber && blockEntity instanceof Container) {
				disturb(robber, pos);
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (isAsleep(victim) && source.getEntity() instanceof ServerPlayer robber) {
				disturb(robber, victim.blockPosition());
			}
		});
	}

	/** Spawns a sleeping mummy, or returns null if Minecraft refuses the spawn. */
	public static Husk spawn(ServerLevel level, BlockPos pos) {
		Husk mummy = EntityTypes.HUSK.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mummy == null) {
			return null;
		}
		mummy.setBaby(false);
		mummy.addTag(TAG);
		mummy.setCustomName(Component.literal("Mummy"));
		mummy.setPersistenceRequired();
		mummy.setNoAi(true);
		return level.addFreshEntity(mummy) ? mummy : null;
	}

	public static boolean isAsleep(LivingEntity entity) {
		return entity instanceof Husk husk && husk.isNoAi() && husk.entityTags().contains(TAG);
	}

	private static void disturb(ServerPlayer robber, BlockPos where) {
		if (robber.isCreative() || robber.isSpectator() || !CreatureModule.isDfLevel(robber.level())) {
			return;
		}
		List<Husk> sleepers = robber.level().getEntitiesOfClass(Husk.class, new AABB(where).inflate(WAKE_RANGE), Mummies::isAsleep);
		if (sleepers.isEmpty()) {
			return;
		}
		for (Husk mummy : sleepers) {
			mummy.setNoAi(false);
			mummy.setTarget(robber);
		}
		robber.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAK_TICKS));
		robber.addEffect(new MobEffectInstance(MobEffects.UNLUCK, UNLUCKY_TICKS));
		robber.sendSystemMessage(Component.literal("The dead of this tomb wake, and curse you."));
	}
}
