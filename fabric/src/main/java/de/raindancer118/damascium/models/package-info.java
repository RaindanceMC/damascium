/**
 * Models and animations that resource packs bring for mobs, in the format of OptiFine's {@code .jem} and {@code .jpm} files.
 *
 * <p>{@link de.raindancer118.damascium.models.ShapeFiles} finds the files, {@link de.raindancer118.damascium.models.Shape} reads one and
 * {@link de.raindancer118.damascium.models.Rig} builds it into Minecraft's own model, so armor, saddles and
 * {@link de.raindancer118.damascium.batch} go on working. The expressions of an animation go through
 * {@link de.raindancer118.damascium.models.Grammar} and {@link de.raindancer118.damascium.models.Terms}, and
 * {@link de.raindancer118.damascium.models.Weaver} turns them into a class, because a mob can have hundreds of them. What is supported and
 * what is not is in {@code docs/proof/models.md}.
 */
package de.raindancer118.damascium.models;
