package de.raindancer118.damascium.effects;

/** How one kind of particle behaves. There is one object for the kind, what belongs to a single particle is in the {@link Swarm}. */
interface Mote {
	/**
	 * One tick. The swarm has kept where the particle was and has made it older before.
	 *
	 * @return false if it is gone
	 */
	boolean tick(Swarm swarm, int i);
}
