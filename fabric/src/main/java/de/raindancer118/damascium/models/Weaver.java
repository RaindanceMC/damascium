package de.raindancer118.damascium.models;

import java.lang.invoke.MethodHandles;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.CodeSizeEvaluator;

/**
 * Turns the expressions of a model into a class. Java compiles that like any other, so a mob with hundreds of expressions takes about as
 * long as if somebody had written its animation by hand.
 *
 * <p>What several expressions have in common is worked out once and then waits in a local variable. As Java does not like long methods, the
 * expressions are spread over several. What more than one of them needs goes through an array, the scratch. Which terms those are is only
 * known at the end, so everything is written twice: first only to count, then for real.
 */
final class Weaver implements Opcodes {
	/** Those the processor has instructions for. */
	private static final Set<String> BUILT_IN = Set.of("min", "max", "abs", "floor", "ceil", "sqrt");
	private static final String MOTION = Type.getInternalName(Motion.class);
	private static final String FUNCTIONS = Type.getInternalName(Functions.class);
	private static final String MOMENT = Type.getInternalName(EntityMoment.class);

	private final Program program;
	private final Wiring wiring;
	private final PartCode partCode;
	/** The last term of each place, without what nobody asks for in a later frame. */
	private final Map<Place, Term> results;
	/** Whose value from before is needed. */
	private final Set<Place> loaded = new HashSet<>();
	/** Terms that are needed in another method than the one that works them out, and where they wait. */
	private final Map<Term, Integer> scratch = new HashMap<>();
	/** The steps of the program that begin another method. */
	private final List<Integer> cuts = new ArrayList<>();
	/** Whether the instructions are only counted, which fills {@link #scratch} and {@link #cuts}. */
	private boolean isTrial;

	/** The method at hand. */
	private StepCode step;
	/** Terms that are in a local variable of that method. */
	private final Map<Term, Integer> locals = new HashMap<>();
	/** Those of {@link #locals} that are only there within a branch, the innermost branch first. */
	private final ArrayDeque<Term> branchLocals = new ArrayDeque<>();
	private int branchDepth;
	/** Terms, by their number, that were worked out in any method, whatever branches were taken. */
	private final BitSet known = new BitSet();

	Weaver(Program program, Wiring wiring) {
		this.program = program;
		this.wiring = wiring;
		partCode = new PartCode(wiring);
		results = new HashMap<>(program.results);
		results.keySet().removeIf(place -> place.kind() == Place.Kind.MEMORY && wiring.memory().get(place.name()) == null
				|| place.kind() == Place.Kind.SHARED && wiring.shared().get(place.name()) == null);
		results.values().forEach(this::count);
		program.loaded.stream().filter(place -> program.terms.load(place).uses > 0).forEach(loaded::add);
	}

	private void count(Term term) {
		if (term.uses++ == 0) {
			for (var part : term.of) {
				count(part);
			}
		}
	}

	/** Makes the class, to be called once. */
	Motion weave() {
		for (var place : loaded) {
			if (results.containsKey(place)) {
				scratch.put(program.terms.load(place), scratch.size());
			}
		}
		isTrial = true;
		writeSteps(number -> new CodeSizeEvaluator(null));
		isTrial = false;
		var type = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
			@Override
			protected String getCommonSuperClass(String one, String other) {
				return "java/lang/Object";
			}
		};
		var self = MOTION + "$" + wiring.model().replaceAll("\\W", "_");
		type.visit(V21, ACC_FINAL | ACC_SUPER, self, null, MOTION, null);
		writeConstructor(type);
		writeSteps(number -> type.visitMethod(ACC_PRIVATE | ACC_STATIC, "step" + number, StepCode.PARAMETERS, null, null));
		writeRun(type, self);
		type.visitEnd();
		try {
			return (Motion) MethodHandles.lookup().defineHiddenClass(type.toByteArray(), true).lookupClass().getDeclaredConstructor()
					.newInstance();
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	/** @return how much scratch the class needs */
	int scratchSize() {
		return scratch.size();
	}

	private static void writeConstructor(ClassWriter type) {
		var constructor = type.visitMethod(0, "<init>", "()V", null, null);
		constructor.visitCode();
		constructor.visitVarInsn(ALOAD, 0);
		constructor.visitMethodInsn(INVOKESPECIAL, MOTION, "<init>", "()V", false);
		constructor.visitInsn(RETURN);
		constructor.visitMaxs(0, 0);
		constructor.visitEnd();
	}

	/** Hands all parameters to one method after another. */
	private void writeRun(ClassWriter type, String self) {
		var run = type.visitMethod(ACC_PUBLIC, "run", StepCode.PARAMETERS, null, null);
		run.visitCode();
		for (int i = 0; i <= cuts.size(); i++) {
			for (int parameter = 0; parameter < StepCode.PARAMETER_COUNT; parameter++) {
				// Before them is the object itself
				run.visitVarInsn(ALOAD, parameter + 1);
			}
			run.visitMethodInsn(INVOKESTATIC, self, "step" + i, StepCode.PARAMETERS, false);
		}
		run.visitInsn(RETURN);
		run.visitMaxs(0, 0);
		run.visitEnd();
	}

	/** @param methods gives the method with a number to write into */
	private void writeSteps(IntFunction<MethodVisitor> methods) {
		known.clear();
		int method = 0;
		begin(methods.apply(method));
		// Minecraft's values, before anything is written over them
		for (var place : loaded) {
			if (results.containsKey(place)) {
				prepare(program.terms.load(place));
			}
		}
		var last = new HashMap<Place, Integer>();
		for (int i = 0; i < program.steps.size(); i++) {
			last.put(program.steps.get(i).place(), i);
		}
		for (int i = 0; i < program.steps.size(); i++) {
			var place = program.steps.get(i).place();
			var term = program.steps.get(i).term();
			boolean isResult = last.get(place) == i && results.containsKey(place);
			if (!isResult && term.uses < 2) {
				continue;
			}
			if (beginsMethod(i, method)) {
				step.end();
				begin(methods.apply(++method));
			}
			if (isResult) {
				write(place, term);
			} else {
				prepare(term);
			}
		}
		step.end();
	}

	/** @param method the number of the one that has the step before */
	private boolean beginsMethod(int number, int method) {
		if (!isTrial) {
			return method < cuts.size() && cuts.get(method) == number;
		}
		if (step.isFull()) {
			cuts.add(number);
			return true;
		}
		return false;
	}

	private void begin(MethodVisitor method) {
		locals.clear();
		step = new StepCode(method);
	}

	/** Works a term out for those that need it later. */
	private void prepare(Term term) {
		if (!term.isConstant()) {
			value(term);
			step.pop(term.isTruth);
		}
	}

	/** Puts it on the stack. */
	private void value(Term term) {
		if (term.isConstant()) {
			if (term.isTruth) {
				step.push(term.is(1));
			} else {
				step.push(term.value());
			}
			return;
		}
		var local = locals.get(term);
		if (local != null) {
			step.loadLocal(local, term.isTruth);
			return;
		}
		if (known.get(term.id)) {
			if (isTrial) {
				scratch.putIfAbsent(term, scratch.size());
			}
			step.loadElement(StepCode.SCRATCH, scratch.get(term), term.isTruth);
			remember(term);
			return;
		}
		work(term);
		boolean isCertain = branchDepth == 0;
		if (term.uses > 1 || isCertain && scratch.containsKey(term)) {
			int copy = remember(term);
			if (isCertain) {
				known.set(term.id);
				var slot = scratch.get(term);
				if (slot != null) {
					step.storeElement(StepCode.SCRATCH, slot, copy, term.isTruth);
				}
			}
		}
	}

	/** Keeps what is on the stack in a local variable as well. */
	private int remember(Term term) {
		int local = step.copyLocal(term.isTruth);
		locals.put(term, local);
		if (branchDepth > 0) {
			branchLocals.push(term);
		}
		return local;
	}

	/** What is worked out in there may not have been worked out later. */
	private void inBranch(Runnable write) {
		int before = branchLocals.size();
		branchDepth++;
		write.run();
		branchDepth--;
		while (branchLocals.size() > before) {
			locals.remove(branchLocals.pop());
		}
	}

	private void work(Term term) {
		switch (term.kind) {
			case INPUT -> step.call(MOMENT, (String) term.what, term.isTruth ? "()Z" : "()D");
			case LOAD -> load((Place) term.what);
			case CHOICE -> choose(term);
			default -> call(term);
		}
	}

	private void choose(Term term) {
		var no = new Label();
		var done = new Label();
		jump(term.of[0], no, false);
		inBranch(() -> value(term.of[1]));
		step.code.visitJumpInsn(GOTO, done);
		step.code.visitLabel(no);
		inBranch(() -> value(term.of[2]));
		step.code.visitLabel(done);
	}

	private void call(Term term) {
		var what = (String) term.what;
		if (what.equals("!") || what.equals("&&") || what.equals("||") || Terms.COMPARISONS.contains(what)) {
			answer(term);
			return;
		}
		for (var part : term.of) {
			value(part);
		}
		switch (what) {
			case "+" -> step.code.visitInsn(DADD);
			case "-" -> step.code.visitInsn(DSUB);
			case "*" -> step.code.visitInsn(DMUL);
			case "/" -> step.code.visitInsn(DDIV);
			default -> step.call(BUILT_IN.contains(what) ? "java/lang/Math" : FUNCTIONS, what,
					Type.getMethodDescriptor(Terms.FUNCTIONS.get(what)));
		}
	}

	/** Java only knows jumps for these, so one of them puts 1 on the stack and the other one 0. */
	private void answer(Term term) {
		var no = new Label();
		var done = new Label();
		jumpDirectly(term, no, false);
		step.code.visitInsn(ICONST_1);
		step.code.visitJumpInsn(GOTO, done);
		step.code.visitLabel(no);
		step.code.visitInsn(ICONST_0);
		step.code.visitLabel(done);
	}

	/** Goes to the label if the term is like that. */
	private void jump(Term term, Label label, boolean when) {
		if (term.isConstant() || term.uses > 1 || term.kind != Term.Kind.CALL || Terms.FUNCTIONS.containsKey((String) term.what)) {
			value(term);
			step.code.visitJumpInsn(when ? IFNE : IFEQ, label);
		} else {
			jumpDirectly(term, label, when);
		}
	}

	/** Like {@link #jump}, for operators that nobody else needs the result of. */
	private void jumpDirectly(Term term, Label label, boolean when) {
		var what = (String) term.what;
		switch (what) {
			case "!" -> jump(term.of[0], label, !when);
			case "&&", "||" -> {
				boolean decides = what.equals("||");
				// The first one may settle it
				var skip = new Label();
				jump(term.of[0], when == decides ? label : skip, decides);
				inBranch(() -> jump(term.of[1], label, when));
				step.code.visitLabel(skip);
			}
			case "==", "!=" -> {
				for (var part : term.of) {
					value(part);
					step.code.visitInsn(D2F);
				}
				step.code.visitInsn(FCMPL);
				step.code.visitJumpInsn(what.equals("==") == when ? IFEQ : IFNE, label);
			}
			default -> {
				value(term.of[0]);
				value(term.of[1]);
				// A number that is none is neither smaller nor larger
				step.code.visitInsn(what.startsWith("<") ? DCMPG : DCMPL);
				step.code.visitJumpInsn(switch (what) {
					case "<" -> when ? IFLT : IFGE;
					case "<=" -> when ? IFLE : IFGT;
					case ">" -> when ? IFGT : IFLE;
					default -> when ? IFGE : IFLT;
				}, label);
			}
		}
	}

	private void load(Place place) {
		switch (place.kind()) {
			case MEMORY -> step.loadElement(StepCode.MEMORY, wiring.memory().get(place.name()), place.isTruth());
			case SHARED -> step.loadElement(StepCode.SHARED, wiring.shared().get(place.name()), place.isTruth());
			case AROUND -> step.loadElement(StepCode.AROUND, EntityOffsets.of(place.name()).ordinal(), place.isTruth());
			case PART -> partCode.load(step, place, results.containsKey(place));
		}
	}

	private void write(Place place, Term term) {
		value(term);
		boolean isTruth = term.isTruth;
		if (!isTruth && (!term.isConstant() || Functions.sane(term.value()) != term.value())) {
			step.call(FUNCTIONS, "sane", "(D)D");
		}
		int local = step.storeLocal(isTruth);
		switch (place.kind()) {
			case MEMORY -> step.storeElement(StepCode.MEMORY, wiring.memory().get(place.name()), local, isTruth);
			case SHARED -> step.storeElement(StepCode.SHARED, wiring.shared().get(place.name()), local, isTruth);
			case AROUND -> step.storeElement(StepCode.AROUND, EntityOffsets.of(place.name()).ordinal(), local, isTruth);
			case PART -> partCode.store(step, place, local, loaded.contains(place));
		}
	}
}
