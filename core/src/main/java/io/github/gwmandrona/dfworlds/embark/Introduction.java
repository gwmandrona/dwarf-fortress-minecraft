package io.github.gwmandrona.dfworlds.embark;

import java.util.List;

/**
 * The journal's page for someone who has just arrived.
 *
 * @param past who they are and where they stand, a paragraph each, the most important first
 * @param steps what to try first, in a sensible order
 */
public record Introduction(List<String> past, List<Step> steps) {
	/** @param done true once the player has done it, by whatever way */
	public record Step(String title, String how, boolean done) {
	}
}
