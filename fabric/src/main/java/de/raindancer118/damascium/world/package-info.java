/**
 * What happens in a tick: collisions, light, villagers, random ticks, loading and saving chunks. Used by servers and in singleplayer.
 *
 * <p>Each class answers one question that Minecraft asks very often, with the same answer. The theorems are in {@code docs/proof/world.md}.
 * {@link de.raindancer118.damascium.ForeignMixins} finds out whether another mod has changed what a shortcut relies on, then Minecraft's
 * own code runs.
 */
package de.raindancer118.damascium.world;
