package io.github.gwmandrona.dfworlds.injury;

/** Where a wound can be. The arms go by what they hold, so left-handed players read the right thing. */
public enum BodyPart {
	HEAD("head", 10),
	TORSO("body", 30),
	SWORD_ARM("sword arm", 15),
	SHIELD_ARM("shield arm", 15),
	LEFT_LEG("left leg", 15),
	RIGHT_LEG("right leg", 15);

	private final String title;
	/** How often a blow lands here. All of them together make 100. */
	final int weight;

	BodyPart(String title, int weight) {
		this.title = title;
		this.weight = weight;
	}

	public String title() {
		return title;
	}

	public boolean isLeg() {
		return this == LEFT_LEG || this == RIGHT_LEG;
	}
}
