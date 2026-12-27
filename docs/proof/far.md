# Far terrain: the same picture from less than a third of the memory

Code in `engine/Far*.java`, shaders in `assets/damascium/shaders/far*`. With a shader pack, Distant Horizons no longer draws its terrain itself. It builds the same faces as before, `FarTerrain` stores and draws them: the opaque ones as described here, water and the shadow map in full.

Distant Horizons hands over 64 bytes per face and draws every face of every section in view: on a hill two million, of which the depth of the picture leaves a tenth. `FarTerrain` treats them like the terrain nearby (`docs/PROOF.md`, theorem 1):
it draws what the last picture has shown, tests everything else against the depth of that, and draws what turns out to be visible, too.

## 1. Every byte that the pack reads

`FarQuads` writes 20 bytes per face. A face is one of the *plain* ones if one corner, the size along two axes, the light, the material and two colors give back all four of its corners with every bit that `DistantInputs` reads: place, light, the small
push to the side, color, material and side. For each side `FarQuads.CORNERS` says which corner lies where and how it is pushed. Only the translucent faces of our own far terrain are not pushed: neighbours would overlap by 0.02 of a block, and a pixel that falls into that gets the color of the water twice. Their corners are whole numbers of blocks from which the place of the camera is taken last, so two that share a corner get the same one to the last bit, and the graphics card leaves no gap and draws nothing twice between them.

That is not assumed: `FarQuads.pack` works all four corners out again from what it is about to write and compares them with what came in. A face with any difference is stored *whole* instead, as four entries with 16 bytes of corner each. So whatever
Distant Horizons builds comes out of the shader as it went in. `FarQuadsTest` packs random faces of both kinds, unpacks them like the shader does, and compares every byte. The last two bytes of a corner are for textures, which no pack can ask for. They only
survive in whole faces. ∎

From 1.21.11 on the 20 bytes lie in two buffers: 16 with the place, and 4 with the second color or the texture. `FarPackTest` sends random faces of Distant Horizons through the shader of those versions, in each of the ways that it can be
drawn, and compares the picture with that of the 64 bytes per face that came in.

The faces of Damascium's own distant land are rectangles from the beginning, so `FarFaces` writes the 20 bytes itself, with a texture and the edges instead of the second color. `FarFacesTest` sends the same faces both ways and compares what comes out.

## 2. Another order

Faces that are next to each other in memory are tested together, so they should be next to each other in the world as well. `FarQuads.pack` sorts the opaque ones of a section by their side and then along a curve through the section. Nothing is added or lost,
it is a permutation (`FarQuadsTest`). For opaque faces the order only decides which one of two in exactly the same place is seen, like between sections of the near terrain (`docs/PROOF.md`, theorem 1, *ties*). What blends (water, where alpha is less than 255) keeps its order.

## 3. What is drawn

In one picture let `S` be the sections Distant Horizons lists, and `D` the bits of the entries that the last picture found.

1. Every entry of `D` that lies in a section of `S` is drawn. `farpack.glsl` asks `FAR_LISTED` in `FarPlace.about` for that, so nothing of a section shows up that has made way for a finer one.
2. `far.csh` goes over the blocks of 32 entries of `S`. A block goes on unless its box is out of view, hidden or turned away. `FarSight` has left out those of which it is certain that they would not go on.
3. `pick.csh` does the same with each entry of these blocks. What could be seen gets its bit for the next picture. If it is not in `D`, it is drawn now.

**Theorem.** *Every face of `S` that is visible in any pixel is drawn, and nothing is drawn that is not in `S`.*

Let a face `q` of `S` be visible. If it is in `D`, step 1 draws it. If not, it is enough that steps 2 and 3 let it pass. Its box is that of its four corners, grown by 1/64 of a block, which is more than the push of 0.01 and its rounding. The box of its block
holds the boxes of all entries in it. Both grow by how far our own faces reach over their edges (`horizon.md`, 4), and by what the pack may move a corner (`docs/PROOF.md`, lemma 8). The depth they are tested against is that of faces in `S`, all of which belong to the picture. So lemma 1 there says that neither is hidden, and
lemmas 41 and 51 that neither is turned away. The rest of a whole face and gaps have no picture, `pick.csh` leaves them out.

**Corollary: whole runs.** *`FarSight` only leaves out blocks that `far.csh` would leave out.*

It knows the box `B` around up to 64 blocks in a row with the same sides, and grows it like the shader grows the box `b` of each block. Each part of that growth can only become larger from `b` to `B`: how far faces reach over their edges is at most 1/64 of the distance of the farthest corner, and so are the growth of plants and what the pack may move, which
depend on the farthest corner as well. So the grown `B` holds the grown `b`. If all of `B` is on the far side of a plane of the picture, so is `b`. If the eye is behind all planes that a side can have in `B`, it is behind those in `b`, and the tilt and the rounding that are allowed for grow with the distance, too. The processor rounds differently, so it asks for 0.07
and 0.01 of a block more than the shader, thousands of times what a float loses at that distance. `FarSightTest` asks both about random meshes. ∎

*The list has room for the picture.* Step 3 only lists entries of the blocks that `FarSight` has left, and goes over each of them once. So of a layer there are at most 32 times as many as it has blocks there. `FarTerrain.writeGroups` counts them before the list begins, and `QuadLists.expect` makes it longer than that by a
quarter, or keeps it as it is if that is enough. Most of a landscape is not in view, so this list is a third as long as one for all faces. ∎

*Packs with a geometry shader* for `dh_terrain` leave nothing out, as in lemma 8 there.

*Memory of sections that are gone.* `D` only names places in the buffer. When a section goes, `FarTerrain.remove` gives its blocks to section 0, which nobody lists, so step 1 leaves them out. Another one may only move in there after the next picture. That one goes over `S`, which the section no longer belongs to, so what it finds does not name these places
any more. Otherwise step 1 would draw what lies there now as if it was of the kind that was there before: water as ground, for one picture. ∎

*Depth first.* A pack may do a lot for a pixel, and far away faces cover each other many times over. So `FarTerrain` may go through all three steps with programs that only write the depth, and then draw the colors of all it has found. That is lemma 10 of `docs/PROOF.md`: what is left in front has exactly the depth that is there. Where two faces have the same
depth in a pixel, the later one wins, and which one that is can depend on the way. This only happens along the edge that both share. `Trial` measures both ways and takes the faster one. A second one does the same for the colors, which can also come pixel by pixel (5).

*The depth stays exact.* Packs read the depth of the far terrain where the near one covers it, too, for shadows that reach from there into the picture. So the depth of the near terrain never decides here what is left out.

*For the light.* A map of shadows is drawn from far away, and nothing is there before that could hide anything. `FarLight` leaves out the runs beside the map, and those with nothing but sides that are turned away from the light. It comes from one direction, so one number says that for every face of a side at once. The graphics card would leave out the same faces, but only after it has worked out their corners. The same goes for runs in sections that are all drawn from their blocks (`NearSections.containsAll`), where the shader finds that out for each corner. And as nearby, only what is in the picture or between that and the light can throw a shadow into it, by lemma 6 of [PROOF.md](../PROOF.md). The boxes are 16 blocks larger there on each side, more than a shadow is off on the map ([horizon.md](horizon.md), 10).

## 4. The same corners in both steps

All draws use the same program and the same arithmetic: whole blocks are subtracted as integers, then come two sums of floats, declared `precise`. So a face has the same depth in every pixel, no matter in which step it is drawn (`docs/PROOF.md`, lemma 28).
Distant Horizons subtracted the camera from the corner of a section as `double`, rounded that, and then added the place in the section. Both are at most one rounding away from the exact place, which is less than 1/2000 of a block at 4000 blocks. ∎

`-Dduel.proof=true` with Distant Horizons draws all of `S` once more without any test, and lets the graphics card count the pixels in which something would be nearer than what is there.

## 5. The colors of each pixel once

Far away a face covers about one pixel. The graphics card always works on squares of 2×2 pixels, so for a face of one pixel the program of the pack runs four times, and three of the results are thrown away. That was the largest part of far terrain with a pack.

With *depth first* it is known which face is in front before any color is needed. So the programs for the depth also write that down, in one number per pixel: the entry, which of its two triangles, and whether it is a plant. Then one triangle that covers the picture goes over all pixels, and `PerPixel` has turned the program of the pack into one that works out a pixel from this number.

**Theorem.** *Each pixel gets the color that the triangle in front would have given it, up to the rounding of what is blended between its corners and of where they are in the picture.*

1. *The same triangle.* The number is written together with the depth, under the same test, so it belongs to the face whose depth is left (lemma 10).
2. *The same corners.* The vertex shader of the pack runs for the three corners, with the numbers they have in the index buffer. All it reads are uniforms and buffers, which are the same. What only the drawing needs is left out: whether the face is listed or near, because then it would not be in the picture, and what is reported about the corners, because the program for the depth has done that. Variables that keep something from one run to the next begin each run with their first value again, like for each corner of a draw. `damascium_readFace` depends on the number of the face alone, so it runs once instead of three times.
3. *The same place in the triangle.* Let the corners be `(xᵢ, yᵢ, wᵢ)` in clip space, and `p` the middle of the pixel from −1 to 1. OpenGL blends a value linearly along the triangle in space, so the pixel sees the place with the weights `bᵢ`, `b₀ + b₁ + b₂ = 1`, for which `Σ bᵢ (xᵢ, yᵢ) = p · Σ bᵢ wᵢ`. With `eᵢ = (xᵢ, yᵢ) − p wᵢ` that is `Σ bᵢ eᵢ = 0`. For any three vectors of a plane `e₀ (e₁ × e₂) + e₁ (e₂ × e₀) + e₂ (e₀ × e₁) = 0`, so the weights are these three products divided by their sum. That sum times `Σ bᵢ wᵢ` is `det(xᵢ, yᵢ, wᵢ)`, which is only 0 for a triangle that the picture shows from its edge, and that covers no pixel. No `wᵢ` has to be positive for any of this, so faces that reach behind the eye are no exception. The graphics card moves the corners to steps of 1/256 of a pixel before it blends, and this does not. So the pixel sees a place that is up to 1/256 of a pixel away, and usually none of the 255 steps of a color fits in there.
4. *The same numbers.* A value `v` becomes `v₀ + b₁ (v₁ − v₀) + b₂ (v₂ − v₀)`, a flat one that of the last corner. `gl_FragCoord` has the place of the pixel, the depth that is there, and `1 / Σ bᵢ wᵢ`.
5. *The same steps to the side.* The texture on a face asks how fast something changes, and many packs do so for a value that comes right from the corners, like `dFdx(texCoord)`. OpenGL takes the difference to the neighbour in the square of 2×2 pixels, as if the triangle went on there. `PerPixel` puts the middle of that pixel into step 3.
6. *The same program.* The rest of the fragment shader is taken over as it is, and the pictures that it reads are the same: of those that a pack draws into, only the ones are allowed that nobody changes before the colors (lemma 10). Blocks like `out Data { vec4 color; } result;` are taken apart into single variables before (`InterfaceBlocks`). Both stages find each other by the name of the block, as they do in OpenGL. Pixels that it throws away are not in the picture, because the program for the depth has thrown them away as well.

For a pack that only knows blocks nearby, step 2 takes the corners of one block of the face instead of those of all of it, see [horizon.md](horizon.md), 10.

A pack could still do something that depends on the square of pixels, on the triangle, or on what else is drawn. `PerPixel` refuses programs that ask for `dFdx` of anything else than in step 5, for anything of `gl_` that is not named here, or that store something, and those that let the graphics card pick how blurred a texture is, unless that texture has only one size. The same goes for a program with more than the eight storage buffers that every fragment shader may have. They are drawn as before. ∎

`PerPixelTest` has programs of all these kinds, and the compiler of Khronos reads what becomes of real packs. `-Dduel.proof=true` with a pack compares the colors as well.
