package io.github.gwmandrona.dfworlds.smithing;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/** What is in a crucible: bars of a hard metal, up to two soft ones, and what became of them. */
final class CrucibleBlockEntity extends BlockEntity {
	/** The places in it. The two additions come after the hard metal. */
	static final int BASE = 0, MADE = 3;
	static final int MOST = 16, WORK = 200;
	private static final double CRACK = 2.5;
	private static final float HURT = 3, LEFT_ALIVE = 4;
	private static final int SHOW_TICKS = 4;

	private final ItemStack[] things = new ItemStack[MADE + 1];
	/** Ticks since it was started, or -1. */
	private int work = -1;
	private UUID smith = new UUID(0, 0);
	private String word = "";
	private final Set<ServerPlayer> watchers = new HashSet<>();

	CrucibleBlockEntity(BlockPos pos, BlockState state) {
		super(Metals.CRUCIBLE_ENTITY, pos, state);
		Arrays.fill(things, ItemStack.EMPTY);
	}

	ItemStack at(int place) {
		return things[place];
	}

	boolean isMelting() {
		return work >= 0;
	}

	float progress() {
		return Math.max(0, work) / (float) WORK;
	}

	String word() {
		return word;
	}

	void watch(ServerPlayer player) {
		watchers.add(player);
	}

	void leave(ServerPlayer player) {
		watchers.remove(player);
	}

	/** Null as long as there is no hard metal in it. */
	Metal metal() {
		return things[BASE].isEmpty() ? null : Cast.metalOf(things[BASE]);
	}

	/** The first or the second one, or null. */
	Addition addition(int number) {
		return Melting.additionOf(things[1 + number]);
	}

	/** Bars of each addition that it takes for what is in it. */
	int needed() {
		return Math.max(1, Math.ceilDiv(things[BASE].getCount(), Ring.PER_ADDITION));
	}

	boolean isHot() {
		BlockState below = level.getBlockState(worldPosition.below());
		return below.is(Melting.HOT) && below.getValueOrElse(BlockStateProperties.LIT, true);
	}

	void say(String words) {
		word = words;
		setChanged();
		if (level instanceof ServerLevel) {
			CrucibleBlock.Contents contents = isMelting() ? CrucibleBlock.Contents.MOLTEN : Arrays.stream(things).allMatch(ItemStack::isEmpty) ? CrucibleBlock.Contents.EMPTY : CrucibleBlock.Contents.BARS;
			if (getBlockState().getValue(CrucibleBlock.CONTENTS) != contents) {
				level.setBlockAndUpdate(worldPosition, getBlockState().setValue(CrucibleBlock.CONTENTS, contents));
			}
			show();
		}
	}

	private void show() {
		watchers.removeIf(player -> player.hasDisconnected() || player.isRemoved() || !Melting.isNear(player, this));
		watchers.forEach(player -> Melting.show(player, this, false));
	}

	/** Puts in as much of it as makes sense. @return why not, or null */
	String put(ItemStack stack) {
		if (isMelting()) {
			return "Not while it melts.";
		}
		if (Cast.of(stack) != null) {
			return "This is an alloy already. Nothing more goes into it.";
		}
		Addition soft = Melting.additionOf(stack);
		if (soft != null) {
			for (int place = 1; place < MADE; place++) {
				if (things[place].isEmpty() && place > 1 && things[place - 1].getCount() < needed()) {
					break;
				}
				if (things[place].isEmpty() || Melting.additionOf(things[place]) == soft && things[place].getCount() < needed()) {
					move(stack, place, needed());
					return null;
				}
			}
			return things[MADE - 1].isEmpty() ? "First finish the " + addition(0).title() + "." : "That is enough of it. Take something out first.";
		}
		Metal metal = Cast.metalOf(stack);
		if (metal == null) {
			return "This does not belong in a crucible.";
		}
		if (!metal.takesAdditions()) {
			return "Adamantine lets nothing into it.";
		}
		if (metal() != null && metal() != metal) {
			return "Take out the " + metal().title() + " first.";
		}
		if (things[BASE].getCount() >= MOST) {
			return "It is full.";
		}
		move(stack, BASE, MOST);
		return null;
	}

	private void move(ItemStack stack, int place, int most) {
		int more = Math.min(stack.getCount(), most - things[place].getCount());
		if (things[place].isEmpty()) {
			things[place] = stack.split(more);
		} else {
			things[place].grow(more);
			stack.shrink(more);
		}
		say("");
	}

	ItemStack takeOut(int place) {
		if (place < 0 || place >= things.length || isMelting()) {
			return ItemStack.EMPTY;
		}
		ItemStack out = things[place];
		things[place] = ItemStack.EMPTY;
		// What is left moves up.
		if (place == 1) {
			things[1] = things[2];
			things[2] = ItemStack.EMPTY;
		}
		say("");
		return out;
	}

	void melt(ServerPlayer player) {
		if (isMelting()) {
			return;
		}
		Addition first = addition(0), second = addition(1);
		int needed = needed();
		if (!things[MADE].isEmpty()) {
			say("Take out what is done first.");
		} else if (metal() == null) {
			say("It takes a hard metal first: bronze, silver, iron, steel or platinum.");
		} else if (first == null) {
			say("It takes a soft metal that goes into the " + metal().title() + ".");
		} else if (things[1].getCount() < needed || second != null && things[2].getCount() < needed) {
			Addition scarce = things[1].getCount() < needed ? first : second;
			say(things[BASE].getCount() + " bars take " + needed + " of " + scarce.title() + ".");
		} else if (!isHot()) {
			say("It is cold. Set it on lava, magma, fire or a burning furnace.");
		} else {
			work = 0;
			smith = player.getUUID();
			level.playSound(null, worldPosition, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1, 0.8F);
			say("");
		}
	}

	void tick(ServerLevel level) {
		if (!isMelting()) {
			return;
		}
		if (!isHot()) {
			if (word.isEmpty()) {
				say("It grows cold. Nothing goes on without heat.");
			}
			return;
		}
		if (!word.isEmpty()) {
			say("");
		}
		if (++work >= WORK) {
			finish(level);
		} else if (work % SHOW_TICKS == 0) {
			show();
		}
		setChanged();
	}

	private void finish(ServerLevel level) {
		int bars = things[BASE].getCount(), needed = needed();
		Alloy alloy = Melting.ring(level).melt(metal(), addition(0), addition(1));
		things[BASE] = ItemStack.EMPTY;
		things[1].shrink(needed);
		things[2].shrink(needed);
		if (things[1].isEmpty()) {
			things[1] = things[2];
			things[2] = ItemStack.EMPTY;
		}
		things[MADE] = Cast.bars(alloy, bars);
		work = -1;
		if (alloy.isSpoiled()) {
			crack(level);
			say("A crack like thunder! " + title(alloy.first()) + " and " + alloy.second().title() + " drove each other out. Only the " + alloy.base().title() + " is left.");
		} else {
			level.sendParticles(alloy.isTrue() ? ParticleTypes.END_ROD : ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 12, 0.2, 0.2, 0.2, 0.02);
			level.playSound(null, worldPosition, alloy.isTrue() ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
			say("Done: " + alloy.name() + "." + (alloy.isTrue() ? " These two belong together!" : ""));
		}
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(smith);
		if (player != null) {
			Melting.learn(player, alloy);
		}
	}

	private static String title(Addition addition) {
		return addition.title().substring(0, 1).toUpperCase(java.util.Locale.ROOT) + addition.title().substring(1);
	}

	/** Loud, and it burns whoever leans over it. Nobody dies of it. */
	private void crack(ServerLevel level) {
		level.sendParticles(ParticleTypes.LAVA, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0);
		level.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.6F, 1.6F);
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(CRACK))) {
			float hurt = Math.min(HURT, near.getHealth() - LEFT_ALIVE);
			if (hurt > 0) {
				near.hurtServer(level, level.damageSources().inFire(), hurt);
			}
		}
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		for (ItemStack stack : things) {
			Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		Arrays.fill(things, ItemStack.EMPTY);
		List<ItemStack> all = input.read("things", ItemStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
		for (int i = 0; i < Math.min(all.size(), things.length); i++) {
			things[i] = all.get(i);
		}
		work = metal() == null || addition(0) == null ? -1 : input.getIntOr("work", -1);
		smith = input.read("smith", UUIDUtil.CODEC).orElse(smith);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.store("things", ItemStack.OPTIONAL_CODEC.listOf(), List.of(things));
		output.putInt("work", work);
		output.store("smith", UUIDUtil.CODEC, smith);
	}
}
