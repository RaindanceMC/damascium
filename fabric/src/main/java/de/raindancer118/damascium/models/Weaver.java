package de.raindancer118.damascium.models;

import java.lang.invoke.MethodHandles;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.CodeSizeEvaluator;

/**
 * Turns the expressions of a model into a class. Java compiles that like any other, so a mob with hundreds of expressions takes about as
 * long as if
 * somebody had written its animation by hand. What several expressions have in common is worked out once.
 */
final class Weaver implements Opcodes {
	/** Java never compiles methods above 8000 bytes, and stops looking into the functions they call long before. */
	private static final int LARGEST = Integer.getInteger("damascium.models.method", 2500);
	/** Those the processor has instructions for */
	private static final Set<String> BUILT_IN = Set.of("min", "max", "abs", "floor", "ceil", "sqrt");
	private static final String PART = Type.getInternalName(ModelPart.class);
	private static final String MOTION = Type.getInternalName(Motion.class);
	private static final String FUNCTIONS = Type.getInternalName(Functions.class);
	private static final String STEP = "([L" + PART + ";[F[D[D[D[D)V";
	private static final int PARTS = 0;
	private static final int LEFT = 1;
	private static final int MEMORY = 2;
	private static final int SHARED = 3;
	private static final int AROUND = 4;
	private static final int ROOM = 5;
	private static final int FIRST_LOCAL = 6;
	private static final Map<Channel, String> FIELDS = fields();

	/** Where the finished model has its parts, and entities their variables */
	record Wiring(List<Bone> bones, Slots memory, Slots shared) {
		/** The name that a part's value is remembered under */
		static String name(String model, Place place) {
			return model + "#" + place.bone() + "#" + place.channel();
		}
	}

	private final Program program;
	private final Wiring wiring;
	private final String name;
	private final Map<Place, Term> results;
	private final Set<Place> loaded = new HashSet<>();
	/** Terms that are needed in another method than the one that works them out, and where they wait. */
	private final Map<Term, Integer> rooms = new HashMap<>();
	private final List<Integer> cuts = new ArrayList<>();
	private MethodVisitor code;
	private final Map<Term, Integer> locals = new HashMap<>();
	private final ArrayDeque<Term> inBranch = new ArrayDeque<>();
	private final BitSet known = new BitSet();
	private int nextLocal;
	private int depth;
	private boolean isTrial;

	/** What nobody asks for in a later frame is left out. */
	Weaver(String name, Program program, Wiring wiring) {
		this.name = name;
		this.program = program;
		this.wiring = wiring;
		results = new HashMap<>(program.results);
		results.keySet().removeIf(place -> place.kind() == Place.Kind.MEMORY && wiring.memory.get(place.name()) == null
				|| place.kind() == Place.Kind.SHARED && wiring.shared.get(place.name()) == null);
		results.values().forEach(this::count);
		program.loaded.stream().filter(place -> program.terms.load(place).uses > 0).forEach(loaded::add);
	}

	/** Names of Minecraft's fields differ between loaders, but values do not. */
	private static Map<Channel, String> fields() {
		var before = new ModelPart(List.of(), Map.of());
		var after = new ModelPart(List.of(), Map.of());
		after.x = 100;
		after.y = 101;
		after.z = 102;
		after.xRot = 103;
		after.yRot = 104;
		after.zRot = 105;
		after.xScale = 106;
		after.yScale = 107;
		after.zScale = 108;
		after.visible = false;
		after.skipDraw = true;
		var fields = new EnumMap<Channel, String>(Channel.class);
		try {
			for (var field : ModelPart.class.getFields()) {
				if (field.getType() == float.class && field.getFloat(after) >= 100) {
					fields.put(Channel.values()[(int) field.getFloat(after) - 100], field.getName());
				} else if (field.getType() == boolean.class && field.getBoolean(after) != field.getBoolean(before)) {
					fields.put(field.getBoolean(after) ? Channel.VISIBLE_BOXES : Channel.VISIBLE, field.getName());
				}
			}
		} catch (IllegalAccessException impossible) {
			throw new IllegalStateException(impossible);
		}
		return fields;
	}

	private void count(Term term) {
		if (term.uses++ == 0) {
			for (var part : term.of) {
				count(part);
			}
		}
	}

	Motion weave() {
		for (var place : loaded) {
			if (results.containsKey(place)) {
				rooms.put(program.terms.load(place), rooms.size());
			}
		}
		isTrial = true;
		steps(null);
		isTrial = false;
		var type = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
			@Override
			protected String getCommonSuperClass(String one, String other) {
				return "java/lang/Object";
			}
		};
		var self = MOTION + "$" + name.replaceAll("\\W", "_");
		type.visit(V21, ACC_FINAL | ACC_SUPER, self, null, MOTION, null);
		var constructor = type.visitMethod(0, "<init>", "()V", null, null);
		constructor.visitCode();
		constructor.visitVarInsn(ALOAD, 0);
		constructor.visitMethodInsn(INVOKESPECIAL, MOTION, "<init>", "()V", false);
		constructor.visitInsn(RETURN);
		constructor.visitMaxs(0, 0);
		constructor.visitEnd();
		steps(type);
		var run = type.visitMethod(ACC_PUBLIC, "run", STEP, null, null);
		run.visitCode();
		for (int i = 0; i <= cuts.size(); i++) {
			for (int parameter = PARTS; parameter <= ROOM; parameter++) {
				run.visitVarInsn(ALOAD, parameter + 1);
			}
			run.visitMethodInsn(INVOKESTATIC, self, "step" + i, STEP, false);
		}
		run.visitInsn(RETURN);
		run.visitMaxs(0, 0);
		run.visitEnd();
		type.visitEnd();
		try {
			return (Motion) MethodHandles.lookup().defineHiddenClass(type.toByteArray(), true).lookupClass().getDeclaredConstructor()
					.newInstance();
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	/** @return how much room the class needs */
	int roomCount() {
		return rooms.size();
	}

	/**
	 * Goes through everything twice: first to see what fits into a method and what the methods have to hand to each other, then for real.
	 */
	private void steps(ClassWriter type) {
		known.clear();
		int method = 0;
		begin(type, method);
		// Minecraft's values, before anything is written over them
		for (var place : loaded) {
			if (results.containsKey(place)) {
				keep(program.terms.load(place));
			}
		}
		var last = new HashMap<Place, Integer>();
		for (int i = 0; i < program.steps.size(); i++) {
			last.put(program.steps.get(i).place(), i);
		}
		for (int i = 0; i < program.steps.size(); i++) {
			var step = program.steps.get(i);
			boolean isResult = last.get(step.place()) == i && results.containsKey(step.place());
			if (!isResult && step.term().uses < 2) {
				continue;
			}
			if (isTrial ? ((CodeSizeEvaluator) code).getMaxSize() > LARGEST : method < cuts.size() && cuts.get(method) == i) {
				if (isTrial) {
					cuts.add(i);
				}
				end();
				begin(type, ++method);
			}
			if (isResult) {
				write(step.place(), step.term());
			} else {
				keep(step.term());
			}
		}
		end();
	}

	private void begin(ClassWriter type, int method) {
		locals.clear();
		nextLocal = FIRST_LOCAL;
		code = isTrial ? new CodeSizeEvaluator(null) : type.visitMethod(ACC_PRIVATE | ACC_STATIC, "step" + method, STEP, null, null);
		code.visitCode();
	}

	private void end() {
		code.visitInsn(RETURN);
		code.visitMaxs(0, 0);
		code.visitEnd();
	}

	private void keep(Term term) {
		if (!term.isConstant()) {
			value(term);
			code.visitInsn(term.isTruth ? POP : POP2);
		}
	}

	private int local(boolean isTruth) {
		int local = nextLocal;
		nextLocal += isTruth ? 1 : 2;
		return local;
	}

	private void push(int number) {
		if (number <= 5) {
			code.visitInsn(ICONST_0 + number);
		} else if (number <= Byte.MAX_VALUE) {
			code.visitIntInsn(BIPUSH, number);
		} else {
			code.visitIntInsn(SIPUSH, number);
		}
	}

	private void push(double number) {
		if (number == 0 || number == 1) {
			code.visitInsn(number == 0 ? DCONST_0 : DCONST_1);
		} else {
			code.visitLdcInsn(number);
		}
	}

	private void loadFrom(int array, int slot, boolean isTruth) {
		code.visitVarInsn(ALOAD, array);
		push(slot);
		code.visitInsn(DALOAD);
		if (isTruth) {
			code.visitInsn(D2I);
		}
	}

	/** @param local with the value */
	private void storeTo(int array, int slot, int local, boolean isTruth) {
		code.visitVarInsn(ALOAD, array);
		push(slot);
		code.visitVarInsn(isTruth ? ILOAD : DLOAD, local);
		if (isTruth) {
			code.visitInsn(I2D);
		}
		code.visitInsn(DASTORE);
	}

	/** Puts it on the stack, a truth as 0 or 1. */
	private void value(Term term) {
		if (term.isConstant()) {
			if (term.isTruth) {
				push(term.is(1) ? 1 : 0);
			} else {
				push(term.value());
			}
			return;
		}
		var local = locals.get(term);
		if (local != null) {
			code.visitVarInsn(term.isTruth ? ILOAD : DLOAD, local);
			return;
		}
		if (known.get(term.id)) {
			if (isTrial) {
				rooms.putIfAbsent(term, rooms.size());
			}
			loadFrom(ROOM, rooms.get(term), term.isTruth);
			remember(term);
			return;
		}
		work(term);
		if (term.uses > 1) {
			int copy = remember(term);
			if (depth == 0) {
				known.set(term.id);
				var room = rooms.get(term);
				if (room != null) {
					storeTo(ROOM, room, copy, term.isTruth);
				}
			}
		} else if (depth == 0 && rooms.containsKey(term)) {
			known.set(term.id);
			storeTo(ROOM, rooms.get(term), remember(term), term.isTruth);
		}
	}

	private int remember(Term term) {
		int local = local(term.isTruth);
		code.visitInsn(term.isTruth ? DUP : DUP2);
		code.visitVarInsn(term.isTruth ? ISTORE : DSTORE, local);
		locals.put(term, local);
		if (depth > 0) {
			inBranch.push(term);
		}
		return local;
	}

	/** What is worked out from here on may not have been worked out later. */
	private int enter() {
		depth++;
		return inBranch.size();
	}

	private void leave(int before) {
		depth--;
		while (inBranch.size() > before) {
			locals.remove(inBranch.pop());
		}
	}

	private void work(Term term) {
		switch (term.kind) {
			case INPUT -> code.visitMethodInsn(INVOKESTATIC, Type.getInternalName(EntityMoment.class), (String) term.what,
					term.isTruth ? "()Z" : "()D", false);
			case LOAD -> load((Place) term.what);
			case CHOICE -> {
				var no = new Label();
				var done = new Label();
				jump(term.of[0], no, false);
				int before = enter();
				value(term.of[1]);
				leave(before);
				code.visitJumpInsn(GOTO, done);
				code.visitLabel(no);
				before = enter();
				value(term.of[2]);
				leave(before);
				code.visitLabel(done);
			}
			default -> call(term);
		}
	}

	private void call(Term term) {
		var what = (String) term.what;
		if (what.equals("!") || what.equals("&&") || what.equals("||") || Terms.COMPARISONS.contains(what)) {
			var no = new Label();
			var done = new Label();
			branch(term, no, false);
			code.visitInsn(ICONST_1);
			code.visitJumpInsn(GOTO, done);
			code.visitLabel(no);
			code.visitInsn(ICONST_0);
			code.visitLabel(done);
			return;
		}
		for (var part : term.of) {
			value(part);
		}
		switch (what) {
			case "+" -> code.visitInsn(DADD);
			case "-" -> code.visitInsn(DSUB);
			case "*" -> code.visitInsn(DMUL);
			case "/" -> code.visitInsn(DDIV);
			default -> code.visitMethodInsn(INVOKESTATIC, BUILT_IN.contains(what) ? "java/lang/Math" : FUNCTIONS, what,
					Type.getMethodDescriptor(Terms.FUNCTIONS.get(what)), false);
		}
	}

	/** Goes to the label if the term is like that. */
	private void jump(Term term, Label label, boolean when) {
		if (term.isConstant() || term.uses > 1 || term.kind != Term.Kind.CALL || Terms.FUNCTIONS.containsKey((String) term.what)) {
			value(term);
			code.visitJumpInsn(when ? IFNE : IFEQ, label);
		} else {
			branch(term, label, when);
		}
	}

	private void branch(Term term, Label label, boolean when) {
		var what = (String) term.what;
		switch (what) {
			case "!" -> jump(term.of[0], label, !when);
			case "&&", "||" -> {
				boolean decides = what.equals("||");
				// The first one may settle it
				var skip = new Label();
				jump(term.of[0], when == decides ? label : skip, decides);
				int before = enter();
				jump(term.of[1], label, when);
				leave(before);
				code.visitLabel(skip);
			}
			case "==", "!=" -> {
				for (var part : term.of) {
					value(part);
					code.visitInsn(D2F);
				}
				code.visitInsn(FCMPL);
				code.visitJumpInsn(what.equals("==") == when ? IFEQ : IFNE, label);
			}
			default -> {
				value(term.of[0]);
				value(term.of[1]);
				// A number that is none is neither smaller nor larger
				code.visitInsn(what.startsWith("<") ? DCMPG : DCMPL);
				code.visitJumpInsn(switch (what) {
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
			case MEMORY -> loadFrom(MEMORY, wiring.memory.get(place.name()), place.isTruth());
			case SHARED -> loadFrom(SHARED, wiring.shared.get(place.name()), place.isTruth());
			case AROUND -> loadFrom(AROUND, EntityOffsets.of(place.name()).ordinal(), place.isTruth());
			case PART -> loadPart(place);
		}
	}

	private void loadPart(Place place) {
		var bone = place.bone();
		boolean isWritten = results.containsKey(place);
		if (bone.piece != null) {
			// The pack's own parts are only moved here, so they have what the entity remembers or what they came with
			if (isWritten) {
				loadFrom(MEMORY, wiring.memory.get(Wiring.name(name, place)), place.isTruth());
			} else if (place.isTruth()) {
				push(bone.piece.first(place.channel()) != 0 ? 1 : 0);
			} else {
				push((double) bone.piece.first(place.channel()));
			}
			return;
		}
		part(bone);
		code.visitFieldInsn(GETFIELD, PART, FIELDS.get(place.channel()), place.isTruth() ? "Z" : "F");
		flip(place);
		if (isWritten) {
			if (place.isTruth()) {
				code.visitInsn(I2F);
			}
			code.visitVarInsn(ALOAD, LEFT);
			push(leftIndex(place));
			code.visitInsn(FALOAD);
			loadFrom(MEMORY, wiring.memory.get(Wiring.name(name, place)), false);
			code.visitVarInsn(ALOAD, LEFT);
			push(leftIndex(place) + wiring.bones.size() * Channel.values().length);
			code.visitInsn(FALOAD);
			code.visitMethodInsn(INVOKESTATIC, MOTION, "since", "(FFDF)D", false);
			if (place.isTruth()) {
				code.visitInsn(D2I);
			}
		} else if (!place.isTruth()) {
			code.visitInsn(F2D);
		}
	}

	/** Minecraft asks whether to leave the boxes out. */
	private void flip(Place place) {
		if (place.channel() == Channel.VISIBLE_BOXES) {
			code.visitInsn(ICONST_1);
			code.visitInsn(IXOR);
		}
	}

	private void part(Bone bone) {
		code.visitVarInsn(ALOAD, PARTS);
		push(wiring.bones.indexOf(bone));
		code.visitInsn(AALOAD);
	}

	private int leftIndex(Place place) {
		return wiring.bones.indexOf(place.bone()) * Channel.values().length + place.channel().ordinal();
	}

	private void write(Place place, Term term) {
		value(term);
		boolean isTruth = term.isTruth;
		if (!isTruth && (!term.isConstant() || Functions.sane(term.value()) != term.value())) {
			code.visitMethodInsn(INVOKESTATIC, FUNCTIONS, "sane", "(D)D", false);
		}
		int local = local(isTruth);
		code.visitVarInsn(isTruth ? ISTORE : DSTORE, local);
		switch (place.kind()) {
			case MEMORY -> storeTo(MEMORY, wiring.memory.get(place.name()), local, isTruth);
			case SHARED -> storeTo(SHARED, wiring.shared.get(place.name()), local, isTruth);
			case AROUND -> storeTo(AROUND, EntityOffsets.of(place.name()).ordinal(), local, isTruth);
			case PART -> writePart(place, local);
		}
	}

	private void writePart(Place place, int local) {
		var bone = place.bone();
		boolean isLoaded = loaded.contains(place);
		if (isLoaded) {
			storeTo(MEMORY, wiring.memory.get(Wiring.name(name, place)), local, place.isTruth());
		}
		var field = FIELDS.get(place.channel());
		if (place.isTruth()) {
			part(bone);
			code.visitVarInsn(ILOAD, local);
			flip(place);
			code.visitFieldInsn(PUTFIELD, PART, field, "Z");
			if (isLoaded && bone.piece == null) {
				leave(place, () -> {
					code.visitVarInsn(ILOAD, local);
					code.visitInsn(I2F);
				});
			}
			return;
		}
		code.visitVarInsn(DLOAD, local);
		if (bone.offset(place.channel()) != 0) {
			push((double) bone.offset(place.channel()));
			code.visitInsn(DADD);
		}
		code.visitInsn(D2F);
		int rounded = nextLocal++;
		code.visitVarInsn(FSTORE, rounded);
		part(bone);
		code.visitVarInsn(FLOAD, rounded);
		code.visitFieldInsn(PUTFIELD, PART, field, "F");
		if (isLoaded && bone.piece == null) {
			leave(place, () -> code.visitVarInsn(FLOAD, rounded));
		}
	}

	private void leave(Place place, Runnable value) {
		code.visitVarInsn(ALOAD, LEFT);
		push(leftIndex(place));
		value.run();
		code.visitInsn(FASTORE);
	}
}
