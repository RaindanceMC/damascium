package de.raindancer118.damascium.shaders;

/** What a #define stands for. Parameters are null for one without parentheses. */
final class Macro {
	final String name;
	final String[] parameters;
	final Token[] body;
	/** For every token of the body the parameter it stands for, or -1. */
	final int[] slots;
	/** Whether the last parameter takes all arguments that are left. */
	final boolean variadic;

	Macro(String name, String[] parameters, Token[] body) {
		this.name = name;
		this.parameters = parameters;
		this.body = body;
		variadic = parameters != null && parameters.length > 0 && parameters[parameters.length - 1].equals(Unit.OTHER_ARGUMENTS);
		slots = new int[parameters == null ? 0 : body.length];
		for (int i = 0; i < slots.length; i++) {
			slots[i] = body[i].isName() ? indexOf(body[i].text()) : -1;
		}
	}

	private int indexOf(String name) {
		for (int i = 0; i < parameters.length; i++) {
			if (parameters[i].equals(name)) {
				return i;
			}
		}
		return -1;
	}
}
