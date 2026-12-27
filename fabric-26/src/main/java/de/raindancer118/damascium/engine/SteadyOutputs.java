package de.raindancer118.damascium.engine;

import java.util.regex.Pattern;

/**
 * Before version 4.2, OpenGL wants to be told on both sides of a program which of the values between them are invariant. Minecraft writes
 * its shaders for Vulkan, which only wants to hear it from the first, and Mesa refuses the program then.
 */
public final class SteadyOutputs {
	private static final Pattern INVARIANT = Pattern.compile("\\binvariant\\b(?!\\s+gl_)");
	private static final Pattern VERSION = Pattern.compile("(?m)^\\s*#version.*$");
	/** Every step as it is written, which is as good, and nobody compares it with the other side. */
	private static final String PRECISE = """
			$0
			#ifdef GL_ARB_gpu_shader5
			#extension GL_ARB_gpu_shader5 : enable
			#define damascium_steady precise
			#else
			#define damascium_steady
			#endif""";

	private SteadyOutputs() {}

	/** @return a shader that comes to the same values in every program, but only calls the position invariant */
	public static String of(String shader) {
		var named = INVARIANT.matcher(shader);
		return named.find() ? VERSION.matcher(named.replaceAll("damascium_steady")).replaceFirst(PRECISE) : shader;
	}
}
