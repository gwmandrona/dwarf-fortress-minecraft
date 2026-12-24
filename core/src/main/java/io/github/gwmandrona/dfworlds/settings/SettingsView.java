package io.github.gwmandrona.dfworlds.settings;

import java.util.List;

/**
 * What the settings page shows.
 *
 * @param mayChange false for guests in someone else's world
 * @param chosen    for each {@link Setting}, an index into its choices
 * @param season    the length of a season in minutes, which can be one that the page does not offer
 */
public record SettingsView(boolean mayChange, List<Integer> chosen, int season) {
	public int chosen(Setting setting) { return chosen.get(setting.ordinal()); }

	public Setting.Choice choice(Setting setting) { return setting.choices().get(chosen(setting)); }

	public String label(Setting setting) { return setting == Setting.SEASON ? Setting.duration(season) : choice(setting).label(); }

	/** The choice that all dangers share, or {@link Setting#MIXED}. */
	public int allDangers() { return Setting.common(Setting.withStrength().stream().map(this::chosen).toList()); }
}
