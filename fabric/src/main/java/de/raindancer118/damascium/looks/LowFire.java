package de.raindancer118.damascium.looks;

/** Fire that hides less of what is behind it. */
record LowFire(float height) implements Dress {
	@Override
	public boolean change(Quads quads, int variant) {
		var flames = quads.at(null);
		// Those below a ceiling hang down from it
		flames.replaceAll(flame -> Cards.lowest(flame) < 0.1F && Cards.highest(flame) > 1 ? Cards.lowered(flame, height) : flame);
		return true;
	}
}
