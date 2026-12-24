package de.raindancer118.damascium.models;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Writes the instructions of {@link Weaver} that read and move the parts of a model.
 *
 * <p>Pieces of the pack are only moved by its own expressions, so they have what the entity remembers. With Minecraft's parts that is not
 * enough, see {@link Motion#beforeMoving}.
 */
final class PartCode implements Opcodes {
	private static final String PART = Type.getInternalName(ModelPart.class);
	private static final String MOTION = Type.getInternalName(Motion.class);
	private static final Map<Channel, String> FIELDS = fields();

	private final Wiring wiring;

	PartCode(Wiring wiring) {
		this.wiring = wiring;
	}

	/** Names of Minecraft's fields differ between loaders. So each one gets a value of its own, and that tells which one it is. */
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

	/**
	 * Puts a value of a part on the stack, as it is before the pack moves it.
	 * @param isMoved whether the pack does that at all
	 */
	void load(StepCode step, Place place, boolean isMoved) {
		if (place.bone().piece != null) {
			loadPiece(step, place, isMoved);
			return;
		}
		loadPart(step, place.bone());
		step.code.visitFieldInsn(GETFIELD, PART, FIELDS.get(place.channel()), place.isTruth() ? "Z" : "F");
		flip(step, place);
		if (isMoved) {
			loadBeforeMoving(step, place);
		} else if (!place.isTruth()) {
			step.code.visitInsn(F2D);
		}
	}

	private void loadPiece(StepCode step, Place place, boolean isMoved) {
		float first = place.bone().piece.first(place.channel());
		if (isMoved) {
			step.loadElement(StepCode.MEMORY, wiring.remembered(place), place.isTruth());
		} else if (place.isTruth()) {
			step.push(first != 0);
		} else {
			step.push(first);
		}
	}

	/** Calls {@link Motion#beforeMoving} with what is on the stack. */
	private void loadBeforeMoving(StepCode step, Place place) {
		if (place.isTruth()) {
			step.code.visitInsn(I2F);
		}
		loadFloat(step, wiring.written(place));
		step.loadElement(StepCode.MEMORY, wiring.remembered(place), false);
		loadFloat(step, wiring.first(place));
		step.call(MOTION, "beforeMoving", "(FFDF)D");
		if (place.isTruth()) {
			step.code.visitInsn(D2I);
		}
	}

	private static void loadFloat(StepCode step, int index) {
		step.code.visitVarInsn(ALOAD, StepCode.WRITTEN);
		step.push(index);
		step.code.visitInsn(FALOAD);
	}

	/** Minecraft asks whether to leave the boxes out, packs whether they are there. */
	private static void flip(StepCode step, Place place) {
		if (place.channel() == Channel.VISIBLE_BOXES) {
			step.code.visitInsn(ICONST_1);
			step.code.visitInsn(IXOR);
		}
	}

	private void loadPart(StepCode step, Bone bone) {
		step.code.visitVarInsn(ALOAD, StepCode.PARTS);
		step.push(wiring.bones().indexOf(bone));
		step.code.visitInsn(AALOAD);
	}

	/**
	 * Moves a part.
	 *
	 * @param local the variable with the value
	 * @param isLoaded whether an expression asks for the value in the next frame
	 */
	void store(StepCode step, Place place, int local, boolean isLoaded) {
		if (isLoaded) {
			step.storeElement(StepCode.MEMORY, wiring.remembered(place), local, place.isTruth());
		}
		boolean isNoted = isLoaded && place.bone().piece == null;
		if (place.isTruth()) {
			storeTruth(step, place, local, isNoted);
		} else {
			storeNumber(step, place, local, isNoted);
		}
	}

	private void storeTruth(StepCode step, Place place, int local, boolean isNoted) {
		loadPart(step, place.bone());
		step.code.visitVarInsn(ILOAD, local);
		flip(step, place);
		step.code.visitFieldInsn(PUTFIELD, PART, FIELDS.get(place.channel()), "Z");
		if (isNoted) {
			step.code.visitVarInsn(ALOAD, StepCode.WRITTEN);
			step.push(wiring.written(place));
			step.code.visitVarInsn(ILOAD, local);
			step.code.visitInsn(I2F);
			step.code.visitInsn(FASTORE);
		}
	}

	private void storeNumber(StepCode step, Place place, int local, boolean isNoted) {
		step.code.visitVarInsn(DLOAD, local);
		float offset = place.bone().offset(place.channel());
		if (offset != 0) {
			step.push(offset);
			step.code.visitInsn(DADD);
		}
		step.code.visitInsn(D2F);
		int rounded = step.storeFloat();
		loadPart(step, place.bone());
		step.code.visitVarInsn(FLOAD, rounded);
		step.code.visitFieldInsn(PUTFIELD, PART, FIELDS.get(place.channel()), "F");
		if (isNoted) {
			step.code.visitVarInsn(ALOAD, StepCode.WRITTEN);
			step.push(wiring.written(place));
			step.code.visitVarInsn(FLOAD, rounded);
			step.code.visitInsn(FASTORE);
		}
	}
}
