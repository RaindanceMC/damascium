package de.raindancer118.damascium.horizon;

/** What is left of a block far away. See docs/proof/horizon.md, 1. */
enum Substance {
	/** Air, and what is too thin to hide anything. */
	NOTHING,
	/** Lies flat on the block below and gives it another look from above. */
	COVER,
	SOLID,
	/** Lets through some of what is behind it, like water. */
	CLEAR
}
