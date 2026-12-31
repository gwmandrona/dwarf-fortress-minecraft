package io.github.gwmandrona.dfworlds.guild;

import java.util.Arrays;
import java.util.List;

/** What a guild teaches its own and nobody else. Each guild knows three of the five of its craft. Never change the order. */
public enum Secret {
	STEADY_FLAME(Craft.ALCHEMISTS, "The steady flame", "Too much heat spoils your brew at worst. It never bursts."),
	SECOND_DRAW(Craft.ALCHEMISTS, "The second draw", "One brew in three yields a second one."),
	KEEN_NOSE(Craft.ALCHEMISTS, "The keen nose", "One brew in three teaches you something new about your world's substances."),
	LONG_VIRTUE(Craft.ALCHEMISTS, "The long virtue", "Brews that help you last half as long again."),
	TEMPERED_BLOOD(Craft.ALCHEMISTS, "Tempered blood", "Harmful brews and poisons do half the damage to you."),

	TRUE_EYE(Craft.SMITHS, "The true eye", "One work in three turns out a grade better, though never a masterpiece."),
	HIDDEN_FOLD(Craft.SMITHS, "The hidden fold", "Weapons, tools and armor from your hands carry the mark of the guild, a trait of its own."),
	NOTHING_WASTED(Craft.SMITHS, "Nothing wasted", "One work in four leaves a bar over."),
	RICH_VEIN(Craft.SMITHS, "The rich vein", "One ore in five gives you an extra piece."),
	FORGE_SKIN(Craft.SMITHS, "Forge skin", "Fire and lava do half the damage to you."),

	CLEAN_CUT(Craft.HUNTERS, "The clean cut", "One body in three gives you an extra part with the last cut."),
	STILL_WALK(Craft.HUNTERS, "The still walk", "While you sneak, beasts and monsters notice you from half as far."),
	LONG_TRAIL(Craft.HUNTERS, "The long trail", "You find tracks from half as far again."),
	FIRST_BLOW(Craft.HUNTERS, "The first blow", "Your first blow against an unhurt beast does half as much damage again."),
	BEAST_LORE(Craft.HUNTERS, "Beast lore", "Every beast that you bring down teaches you something about its kind."),

	SOFT_STEPS(Craft.THIEVES, "Soft steps", "While you sneak, witnesses must be half as close."),
	QUICK_FINGERS(Craft.THIEVES, "Quick fingers", "Picks seldom break, and pockets open more easily."),
	SHARP_EYE(Craft.THIEVES, "The sharp eye", "One lock in three hides a second piece."),
	SMOKE(Craft.THIEVES, "Smoke", "Once a day, whoever sees you steal sees only smoke. Nobody can say who it was."),
	SILVER_TONGUE(Craft.THIEVES, "Silver tongue", "Fences pay you a fifth more, and towns forget you twice as fast.");

	private final Craft craft;
	private final String title, effect;

	Secret(Craft craft, String title, String effect) {
		this.craft = craft;
		this.title = title;
		this.effect = effect;
	}

	public Craft craft() { return craft; }
	public String title() { return title; }
	public String effect() { return effect; }

	public static List<Secret> of(Craft craft) { return Arrays.stream(values()).filter(s -> s.craft == craft).toList(); }
}
