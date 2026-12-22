package de.raindancer118.damascium.shaders;

import java.util.List;

/**
 * Something the player can change in a pack.
 *
 * @param toggle only "true" and "false" are possible
 * @param constant written as "const float name = value;" instead of a #define
 * @param comment what the author wrote behind it, or an empty text
 */
public record Option(String name, boolean toggle, boolean constant, String standard, List<String> values, String comment) {
}
