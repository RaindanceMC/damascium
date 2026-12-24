/**
 * New land, block for block the same as Minecraft's, in a fraction of the time.
 *
 * <p>{@link de.raindancer118.damascium.ground.Filling} places stone and water, {@link de.raindancer118.damascium.ground.Columns} the biomes and {@link de.raindancer118.damascium.ground.Cover} the surface.
 * All of them live from the same idea: neighbouring places ask the noise nearly the same question, so {@link de.raindancer118.damascium.ground.Octaves} and {@link de.raindancer118.damascium.ground.Bounds} answer it for many at once.
 * The theorems are in {@code docs/proof/ground.md}. Datapacks with functions of their own fall back to Minecraft's way wherever a theorem does not cover them.
 */
package de.raindancer118.damascium.ground;
