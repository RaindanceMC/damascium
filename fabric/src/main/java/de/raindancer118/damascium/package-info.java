/**
 * Damascium: a renderer and a set of optimizations for Minecraft that leave the picture and the rules of the game as they are.
 *
 * <p>Where to look first:
 * <ul>
 * <li>{@link de.raindancer118.damascium.engine} draws the terrain, {@link de.raindancer118.damascium.batch} everything that moves in it.
 * <li>{@link de.raindancer118.damascium.shaders} reads shader packs, {@link de.raindancer118.damascium.shading} draws with them.
 * <li>{@link de.raindancer118.damascium.world}, {@link de.raindancer118.damascium.ground} and {@link de.raindancer118.damascium.sending}
 * make ticks, new land and packets cheaper, on servers as well.
 * <li>{@link de.raindancer118.damascium.start}, {@link de.raindancer118.damascium.memory} and {@link de.raindancer118.damascium.sharing}
 * shorten the start and save memory.
 * <li>{@link de.raindancer118.damascium.ui} and {@link de.raindancer118.damascium.preview} are the screens.
 * <li>{@link de.raindancer118.damascium.report} tells crash reports about it all.
 * </ul>
 * Minecraft calls into these packages from the mixins in {@code mixin}, whose packages have the same names. A mixin only decides whether to
 * hand over, the work happens here.
 *
 * <p>Every shortcut has a proof in {@code docs/PROOF.md} or {@code docs/proof}, and comments refer to its number.
 */
package de.raindancer118.damascium;
