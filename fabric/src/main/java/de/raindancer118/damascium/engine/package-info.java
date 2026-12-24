/**
 * The terrain, from blocks to pixels.
 *
 * <p>A section of 16 x 16 x 16 blocks takes this way:
 * <ol>
 * <li>{@link de.raindancer118.damascium.engine.Reach} walks from the camera through open sides and finds the sections that can be seen
 * at all.
 * <li>{@link de.raindancer118.damascium.engine.Landscape} hands those that changed to the
 * {@link de.raindancer118.damascium.engine.Workers}. Each of them copies the blocks into a
 * {@link de.raindancer118.damascium.engine.Region} and lets a {@link de.raindancer118.damascium.engine.Mesher} turn them into a
 * {@link de.raindancer118.damascium.engine.Mesh}.
 * <li>{@link de.raindancer118.damascium.engine.TerrainRenderer} keeps the meshes of all sections in one buffer, whose ranges an
 * {@link de.raindancer118.damascium.engine.Arena} hands out.
 * <li>{@link de.raindancer118.damascium.engine.ComputeRenderer} lets compute shaders pick the quads that are in view and not hidden behind
 * others, and draws them with a handful of calls. {@link de.raindancer118.damascium.engine.LegacyRenderer} does without compute shaders,
 * for OpenGL 3.3 and Macs.
 * </ol>
 *
 * <p>{@link de.raindancer118.damascium.engine.Engine} ties all of it to one level. The shaders are in
 * {@code assets/damascium/shaders}. {@link de.raindancer118.damascium.engine.PackPainter} draws the same buffers with a shader pack.
 *
 * <p>The rest of the package is what surrounds the terrain in a frame: clouds, rain, moving textures, and how far the processor may run
 * ahead of the graphics card ({@link de.raindancer118.damascium.engine.FramePacing},
 * {@link de.raindancer118.damascium.engine.FrameStart}).
 */
package de.raindancer118.damascium.engine;
