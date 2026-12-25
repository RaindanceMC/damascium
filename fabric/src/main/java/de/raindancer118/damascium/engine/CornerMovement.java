package de.raindancer118.damascium.engine;

/**
 * How far a shader pack moves the corners of one layer: leaves always do, stone hardly ever does. It starts out with a guess that is large
 * enough for most leaves and grows before anything goes further. Once nobody has gone further for a while, what was seen decides, until
 * something surprises it. See docs/PROOF.md, lemma 8.
 */
final class CornerMovement {
	/** Allow for so many times what was seen. */
	private static final float SPARE = 1.5F;
	private static final float AT_FIRST = 0.25F;
	/** Farther than any corner in reach is away. */
	private static final float ANYWHERE = 1E6F;
	/** Whoever goes less far stands still. */
	private static final float STILL = 1F / 512;
	/** What is allowed for if all of them stand still. */
	private static final float LEAST = 1F / 64;
	/** So many answers in a row have to say nothing new. */
	static final int CALM = 100;

	private float allowed = AT_FIRST;
	private float farthest = STILL;
	private int calm;

	/** Forgets what was seen. */
	void restart(boolean goesAnywhere) {
		allowed = goesAnywhere ? ANYWHERE : AT_FIRST;
		farthest = goesAnywhere ? ANYWHERE : STILL;
		calm = 0;
	}

	/** @return how many blocks a corner may move */
	float allowed() {
		return allowed;
	}

	/** @return how far one has to move to report it, which is farther than any other before */
	float reported() {
		return farthest;
	}

	/**
	 * Takes an answer.
	 * @param moved how many blocks the farthest corner has moved, 0 if none had anything to report
	 * @param wasShown whether anything of this layer was drawn at all
	 */
	void take(float moved, boolean wasShown) {
		if (moved > farthest) {
			farthest = moved;
			if (moved > allowed) {
				allowed = AT_FIRST;
				calm = 0;
			}
			allowed = Math.max(allowed, SPARE * farthest);
		} else if (wasShown && calm < CALM && ++calm == CALM) {
			allowed = Math.max(LEAST, SPARE * farthest);
		}
	}
}
