/**
 * The window next to the settings: a small landscape that the real renderer draws, so every setting shows its effect at once.
 *
 * <p>{@link de.raindancer118.damascium.preview.Scene} makes up the land, {@link de.raindancer118.damascium.preview.SceneLevel} presents it
 * as a level and {@link de.raindancer118.damascium.preview.Preview} swaps it in for the time of
 * one picture. Whatever remembers something from frame to frame has to ask {@link de.raindancer118.damascium.preview.Preview#isDrawing}
 * first, or it mixes up the two worlds.
 */
package de.raindancer118.damascium.preview;
