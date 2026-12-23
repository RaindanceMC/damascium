package other;

import java.util.function.IntSupplier;

/** Another mod changes most of these, each in a way of its own. Untouched, all return 3. */
public class Toy {
	private int grown;

	private int size() {
		return 3;
	}

	private void grow() {
		grown++;
	}

	public int operation(int least) {
		return Math.max(size(), least);
	}

	public int operationWithLocal(int least) {
		return Math.max(size(), least);
	}

	public int operationInExpression(int least) {
		return Math.max(size(), least);
	}

	public int value(int least) {
		return Math.max(size(), least);
	}

	public int valueWithLocal(int least) {
		return Math.max(size(), least);
	}

	public int comparison(int least) {
		return size() > least ? 3 : 4;
	}

	public int condition(int least) {
		int before = grown;
		grow();
		return least + grown - before + 2;
	}

	public int wholeMethod(int least) {
		return Math.max(size(), least);
	}

	public int injectedWithLocal(int least) {
		return Math.max(size(), least);
	}

	public int redirected(int least) {
		return Math.max(size(), least);
	}

	public int redirectedWithLocal(int least) {
		return Math.max(size(), least);
	}

	public int argumentWithLocal(int least) {
		return Math.max(size(), least);
	}

	public int returned(int least) {
		return Math.max(size(), least);
	}

	public int constant(int least) {
		return Math.max(size() * 1, least);
	}

	public int piece(int least) {
		IntSupplier size = () -> Math.max(size(), least);
		return size.getAsInt();
	}

	public int betweenOurs(int least) {
		return Math.max(size(), least);
	}

	public int onlyOurs(int least) {
		return Math.max(size(), least);
	}

	public int overwritten(int least) {
		return Math.max(size(), least);
	}

	public int notFound(int least) {
		return Math.max(size(), least);
	}

	public int untouched(int least) {
		return Math.max(size(), least);
	}
}
