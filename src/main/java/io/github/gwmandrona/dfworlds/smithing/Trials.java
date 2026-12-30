package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.civic.Purse;
import java.util.Random;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** The command that shows what a player knows about metals, and those for trying things out. */
public final class Trials {
	private Trials() {
	}

	public static void print(ServerPlayer player) {
		Assay notes = Melting.notes(player);
		Ring ring = Melting.ring(player.level());
		for (Addition addition : Addition.values()) {
			player.sendSystemMessage(Component.literal(addition.title() + ": " + (notes.knowsTrait(addition) ? ring.trait(addition).title() : "?")));
		}
		player.sendSystemMessage(Component.literal(notes.made().isEmpty() ? "You made no alloys yet." : "Made: " + String.join(", ", notes.made()) + "."));
	}

	/** Everything about the metals of this world. */
	public static void learn(ServerPlayer player) {
		Assay notes = Melting.notes(player);
		Ring ring = Melting.ring(player.level());
		for (Addition a : Addition.values()) {
			notes.learnTrait(a);
			for (Addition b : Addition.values()) {
				if (a != b) {
					notes.measure(a, b, ring.distance(a, b));
				}
			}
		}
		Melting.keep(player, notes);
		print(player);
	}

	/** A weapon or armor of some alloy, and bars of it. */
	public static void sample(ServerPlayer player) {
		Random random = new Random(player.getRandom().nextLong());
		Alloy alloy = Arsenal.alloy(Melting.ring(player.level()), Metal.STEEL, random);
		Purse.give(player, Cast.bars(alloy, 8));
		Purse.give(player, Cast.of(alloy).stamp(new ItemStack(Metals.item(Metal.STEEL.title() + "_" + Cast.FORMS.get(random.nextInt(Cast.FORMS.size()))))));
	}
}
