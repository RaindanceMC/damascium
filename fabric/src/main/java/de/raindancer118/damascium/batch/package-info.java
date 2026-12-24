/**
 * Entities, block entities, items and text, drawn in few large batches instead of many small ones.
 *
 * <p>{@link de.raindancer118.damascium.batch.Batches} collects draws by render type and {@link de.raindancer118.damascium.batch.DrawOrder}
 * puts them into an order that gives the same picture.
 * {@link de.raindancer118.damascium.batch.PartBatch} keeps the cubes of models on the graphics card, so a mob costs one matrix per body
 * part. What stands still, like chests and item frames,
 * is recorded once by {@link de.raindancer118.damascium.batch.StaticBlockEntities} and {@link de.raindancer118.damascium.batch.ItemFrames}
 * and played back until it changes.
 */
package de.raindancer118.damascium.batch;
