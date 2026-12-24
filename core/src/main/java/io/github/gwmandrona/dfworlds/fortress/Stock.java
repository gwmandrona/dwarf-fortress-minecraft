package io.github.gwmandrona.dfworlds.fortress;

/** What lies in a fortress's storerooms, by Minecraft item id without the namespace. {@link Work#ALE} is one too. */
public interface Stock {
	int count(String item);

	/** Takes this many out. Call it only if there are enough. */
	void take(String item, int count);

	/** Puts in as many as fit, and gives how many did. */
	int put(String item, int count);
}
