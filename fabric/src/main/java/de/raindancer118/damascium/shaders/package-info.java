/**
 * Reads shader packs and translates them into core profile GLSL.
 *
 * <p>{@link de.raindancer118.damascium.shaders.ShaderPack} opens a pack, {@link de.raindancer118.damascium.shaders.Preprocessor} resolves
 * its includes and options, and {@link de.raindancer118.damascium.shaders.Translator} rewrites one stage of a program. Nothing in here
 * knows Minecraft or OpenGL, so all of it can be tested without a game.
 *
 * <p>This package is under the LGPL-3.0, see {@code licenses}.
 */
package de.raindancer118.damascium.shaders;
