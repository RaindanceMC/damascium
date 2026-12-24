# Models from resource packs

Packs can bring their own models and animations for mobs, in the format of OptiFine's `cem_model.txt` and `cem_animation.txt`. Written from that documentation and from the packs
themselves. With `entity_model_features` installed, all of it stays out of the way (`Choice`).

**Without such a pack nothing is different.** `ShapeFiles.read` finds no file, so `PackModels.active` is false (`PackModelsTest.withoutAPackNothingIsTouched`). Then `EntityModelSetMixin` hands on
the very part that Minecraft baked, every other hook ends at a test of that field or of `PackModels.noted` and `PackModels.changesAround`, which nobody sets, and `PackModels.headsMove` is false, so
`StaticBlockEntities` records heads as before. The switch `entityModels` leads to the same place.

**Models of a pack are drawn like Minecraft's.** `RigBuilder` makes them of `ModelPart` and `ModelPart.Cube`, no classes of its own. Each side has four corners and a normal along an axis, which
is all that lemma 4 asks for. A box is the one Minecraft would have made from the same numbers (`GeometryTest.boxesAreMinecrafts`, also with turned axes, mirrored and with a texture
for each side). Parts of Minecraft's model stay where Minecraft looks for them, so armor, items in hands and saddles follow. Pieces that nothing moves are written into Minecraft's part right away.
What the pack moves before a mob is drawn is moved before any part is read, and heads that never stand still are not recorded (lemma 11).

**The class for an animation does what its expressions say.** `Terms` works out what does not depend on anything and never makes the same term twice, both with the functions that would
have been called later. `Weaver` writes the rest down in order. A value is only kept for later if it is worked out whether or not a branch is taken, and what a line writes over is read before the
first line. `FreshTest.classesDoWhatTheExpressionsSay` compares every value of all models of Fresh Animations with `Walk`, which goes through the terms one by one, as long as the pack is in `run/lab/packs`.

Where it is not to the bit what the documentation says: `sin` and `cos` are right to eight digits, and a result that is no number or infinite becomes 0.

**What is missing.** `sprites`, `attachments`, emissive textures, the neck and tail of the dragon beyond their first piece, animations of things that are no living beings (boats, carts, blocks other than heads get the
shape but stay as Minecraft moves them), `is_in_hand`, `is_in_item_frame`, `is_in_ground` and `is_on_head`, which are always false, and texture files that differ from one mob to another.
