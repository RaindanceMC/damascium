/**
 * Draws the world with a shader pack.
 *
 * <p>{@link de.raindancer118.damascium.shading.Shading} holds the chosen pack, {@link de.raindancer118.damascium.shading.PendingPack} gets
 * the next one ready in the background, and a {@link de.raindancer118.damascium.shading.Pipeline} has everything
 * that one dimension needs. {@link de.raindancer118.damascium.shading.Frame} is where Minecraft hands over during a picture:
 * <ol>
 * <li>{@link de.raindancer118.damascium.shading.Shadow} draws the map of what the sun sees,
 * <li>the world goes into the {@link de.raindancer118.damascium.shading.Buffers} of the pack, terrain through
 * {@link de.raindancer118.damascium.shading.TerrainPasses}, everything else through {@link de.raindancer118.damascium.shading.Draws},
 * <li>each {@link de.raindancer118.damascium.shading.ScreenPasses} works on the whole screen, and the last one writes the picture.
 * </ol>
 * {@link de.raindancer118.damascium.shading.BufferLeftovers}, {@link de.raindancer118.damascium.shading.UnusedMipmaps} and
 * {@link de.raindancer118.damascium.shading.BufferSides} find out which copies and clears nobody would notice. The theorems are in
 * {@code docs/proof/shading.md}.
 *
 * <p>This package is under the LGPL-3.0, see {@code licenses}.
 */
package de.raindancer118.damascium.shading;
