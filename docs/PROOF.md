# Why nothing visible is ever left out

Damascium draws only a fraction of the faces Minecraft would. This is the argument that the picture is still the same one. The code follows it: each assumption is either enforced where it says so, or counted on the real graphics card.

## What is claimed

`F` is the set of opaque faces of all built sections within the render distance, measured from the section of the last search. `full(V)` is the picture (colour and depth of every pixel) of
drawing all of `F` for view `V`, layer by layer, in list order, with depth test `<=`. Faces are seen from the front only: a face belongs to `full(V)` if the camera lies in front of its plane.

A frame *shows* `full(V)` if

1. the depth of every pixel is the same in every bit, and
2. its colour is that of the face that is nearest there. If several are equally near, it is one of them, and among faces that lie
   on top of each other the same one as in `full(V)`.

The second part matters where faces cross or meet: on the line where the two halves of a flower intersect, both are equally near. Which one
a pixel on that line shows depends on what is drawn last, in Minecraft as well.

**Theorem 1.** Every tested frame shows `full(V)`.

**Theorem 2.** Every repeated frame shows `full(V)`.

Not claimed: anything about sections that are not built yet. How soon they are is a matter of speed, see the duel.

## Assumptions about the graphics card

- **A1** `+ - *` on 32 bit floats are off by at most one unit in the last place, `/` by 2.5 (GLSL 4.60, 4.7.1). With `u = 2^-24`,
  one operation has a relative error of at most `2u`, a division `5u`.
- **A2** Corners are snapped to a grid of `2^-b` pixels, `b = GL_SUBPIXEL_BITS`. A pixel is covered only if its centre lies in
  the snapped triangle.
- **A3** The depth of a covered pixel lies between the depths of the three corners, up to `4u`.
- **A4** The same shader with the same inputs gives the same result (`invariant`). For the terrain this covers all outputs of the vertex shader: the place in the texture decides where a face has holes.
- **A5** Only for lemma 4: `+ *` and `fma` on 32 bit floats are rounded to the nearest, as IEEE 754 says. GLSL promises no more than A1. Without A5 the corners of
  mobs are off by a few units in the last place instead of equal, about a hundred thousandth of a pixel.

*The eye.* Walking, getting hurt and mods move the picture on top of where the camera is, up to 0.1 blocks in Minecraft. What counts for every argument below is the point all lines of sight run
through: the one that `P V` sends to `x = y = w = 0`. `CameraPrecision.eye` solves these three equations, and "the camera" means that point.

No proof can establish these, they describe hardware. The exact count below checks what follows from them.

## Lemma 1: the box test never hides a visible face

`look(box)` in `depth.glsl` answers `HIDDEN` or `OUTSIDE` only if no pixel of any face inside of the box can pass the depth
test against the depth buffer the pyramid was made from.

*The box contains the face.* Boxes are rounded outwards to 1/32 block (`Quads.low`, `Quads.high`, `QuadsTest.boxesEncloseTheQuad`).
Corners are multiples of 1/2048, so both are exact in floats.

*Flat boxes.* If the box has no extent along an axis, each corner appears twice among the eight. `look` then computes only the four
different ones, with at most as many additions as below. Smallest `w` and the rectangle stay the same.

*Rounding of clip coordinates.* `p` is a point relative to the camera, `c_i = sum_j M_ij p_j` one of its clip coordinates, `M = P V`.
Let `N_j` be the largest of `sum_k |P_ik| |V_kj|` over the rows x, y and w (`Magnitude`), and
`m = sum_j N_j (|p_j| + 32) + N_4`. The 32 covers that a corner is the sum of a section's origin and an offset of less than 24.

| | operations per term | error |
|---|---|---|
| vertex shader: corner | 2 | `4u m` |
| vertex shader: `P V`, on the processor or by a shader pack | 4 | `4u m` or `8u m` |
| vertex shader: times `p` | 4 | `8u m` |
| test: corner | 3 | `6u m` |
| test: `P V` on the processor, rounded to nearest | 4 | `4u m` |
| test: times `p`, then up to three edges added | 4 + 4 | `16u m` |

Together at most `46u m`. The code uses `K = 64u = 2^-18`, which leaves room for the terms of second order. So the two shaders disagree by at
most `e w` with `e = K m / w`, where `w` is the smallest of the eight corners. Boxes with `w < 0.1` or `e > 0.01` count as visible.

*Pixels.* For `|x/w| <= 1` the quotient is off by at most `2e/(1-e) < 2.03e`, in pixels `1.02 e S` for a screen of `S`.
The code takes `1.25 e S + 2^-b`, which includes the snapping (A2) and the rounding of the last steps. Beyond the edge of the
screen the same margin keeps every point that is really inside. All `w > 0`, so the picture of the box is the hull of its corners and
contains the picture of the face. If no pixel centre lies in the widened rectangle, the face covers none.

*Depth.* A perspective projection has `z = a w + b` with the same `a`, `b < 0` for every point (`P` times any movement keeps that).
The vertex shader computes `z` this way from `w`, and the test uses `a + b/w`, which grows with `w`. So the box is nowhere nearer than at its smallest `w`,
and `w (1 - e)` is a lower bound for what the vertex shader had. What remains, in units of the depth buffer:

| | error |
|---|---|
| `z = a w + b` | `2u` |
| `z / w` | `2.5u` |
| to 0..1 | `2u` |
| depth buffer of 24 bits, and reading it | `2u` |
| between the corners (A3) | `4u` |
| test: `a + b/w`, to 0..1 | `5u` |
| test: adding the margin | `2u` |

Together `19.5u`. The code uses `SLACK = 24u`. If the projection does not have this form, `ComputeRenderer` turns the test off.

*Pyramid.* Each texel holds at least the farthest depth of all pixels it covers (`pyramid.csh`: maxima only, pixels outside of the
screen never matter). The texels read cover the whole widened rectangle. So `HIDDEN` means: at every pixel the face could cover,
something is already nearer than the face. ∎

## Lemma 2: faces on top of each other keep their order

Where one face covers another in the same place (the coloured overlay on a side of grass), the one drawn last is seen.

- They have the same box and the same section, so the test does the same arithmetic and gives the same answer (A4). By induction
  over the frames, both are drawn before the test, or both after it, or neither.
- The overlay may be smaller, like the edges of connected textures. Then its box lies inside of the other one: its rectangle and its margins are at most as large, its
  nearest depth is not nearer, and the texels it reads are covered by those that the other one reads, on the same level of the pyramid or a coarser one. So whenever the
  overlay is visible, the face below is, and the overlay is never drawn before the test while the face below comes after it.
- In different layers, the layers decide, in every step the same way.
- In the same layer they are in the same block of 32 (`QuadPacker`, `QuadPackerTest.overlaysOfOneBlockStayTogether`). `pick.csh` writes a block in ascending
  order, and the draws of a layer read the list in ascending order. ∎

## Lemma 3: the search reaches every section with a visible face

`Reach` walks from the middle section `M` and its 26 neighbours from section to section. Let the camera be in any of these 27, and let a face be visible.

- The straight line from the camera to a visible point of the face meets no opaque block. It passes a chain of sections, each sharing a side with
  the next. (A line through an edge between sections has neighbours that do not, and a visible point is visible from more than one line.)
- Along a line each coordinate only grows or only shrinks. In a section two or more to the east of `M` the line has moved east, wherever in the 27 it
  started, so it does not leave to the west. `onwards` forbids exactly these directions, for all six sides.
- A line is too flat or too steep to cross some sections straight. Measured in sections from `M`, let the camera be at `(p, q)` with `-1 <= p, q < 2`, and let the
  line enter a section `(a, b)` at `x = a` and leave it at `x = a + 1`, moving east, with `b >= 2`. With `A = a - p >= 0` and `B = b - q > 0` its slope is at least `B / A`,
  or it would enter below the section, and at most `(B + 1) / (A + 1)`, or it would leave above. Both hold only if `B <= A`. But `B - A = b - a + p - q > b - a - 3`, so there is no
  such line if `b >= a + 3`. Below the camera, with `b <= -2`, the distance is `B = q - b - 1`, so `B - A >= |b| - a - 3`, and `B = A` leaves only lines through two edges. The same holds for each
  pair of axes and both ways along them. So a section is crossed straight only if it is at most two further away on every other axis than along the way. `straight` forbids the rest.
- Nothing leaves through the side where it entered.
- Inside of each section on the way, the line connects the side where it enters with the one where it leaves, through blocks that are not opaque.
  `SectionSight` fills all connected such blocks, so these sides see each other. Sections that are not built are looked through the same way, and until then
  they count as open, like those that are not loaded.
- A section is walked through again whenever another entrance turns up. So the search ends only when every way allowed by these rules was followed,
  and by induction over the chain each of its sections is reached.
- From above or below the world the line can enter the outermost layer anywhere, so there every section is a start.

*Faces that lean out.* Some flowers stand beside the middle of their block, and models may be larger than it. So a line can end on a face without passing the section the face belongs to. It then ends in one of
the 26 sections around that one, as no face reaches half a section far. Whether a section has such faces shows in its box (`LEANS_OUT`). `addLeaning` adds each of them that has a found section among those 26, or one the
search did not cover.

*The narrow search.* The same walk is done once more from `M` alone. With the camera inside of `M` a line has moved east in every section one or more to the east, and `0 <= p, q <= 1` gives `B - A >= b - a - 1`,
so `straight` allows a section to be crossed only if it is at most as far away on every other axis as along the way. While the eye is in `M`, the faces of the sections found this way are enough (`Result.near`).

*Until the next search is done* the last one is used. The wide one holds as long as the camera is in one of its 27 sections, which `holdsFor` checks with half a block to spare for the eye. After a jump, or if a section that was
in the picture already lets more light through than before, the frame waits for the new search. Sections that are finished need none, they are listed in the same frame. ∎

`ReachTest.everyStraightLineIsFollowed` sends 600,000 random lines per search through random worlds. It exists because writing down this lemma showed that an earlier search missed sections.

## Theorem 1: tested frames

The frame draws a set `L` (what the last frame found, without faces that were removed or left the reach, so `L` is part of `F`), builds the pyramid, tests every face of `F` and draws
`T \ L`, where `T` are those that pass. Which faces are in `L` does not matter:

1. Every face of `F` is tested, or belongs to a section that is not in reach (Lemma 3), outside of the view or `HIDDEN` as a whole (Lemma 1 with the box of the
   section), or faces away from the camera and covers no pixel, not even rounded (Lemma 51). No entry gets lost: at most 4 runs of sides per layer face
   the camera, so there are at most `quads/32 + 2 * 4 * 3 * sections` blocks, and that is the size of the list.
2. A face that is neither in `L` nor in `T` cannot win any pixel against what `L` left in the depth buffer. Drawing more only brings
   depth nearer, so it cannot win against the final depth either.
3. So everything that is nearest in some pixel is drawn, and by Lemma 2 faces on top of each other in the right order. Holes of textures change nothing: a pixel
   without texture writes no depth and hides nothing.

Nothing outside of `F` is drawn, so no pixel is nearer than in `full(V)`, and by 3. none is farther. ∎

With Distant Horizons the last layer waits until after the test. By 2. it only needs `T`, so what `L` knew of it is not drawn again.

## Theorem 2: repeated frames

A frame is repeated only if view, camera, size of the screen, list of sections, faces **of all sections that touch the view and every texture with holes** are the same
as in the tested frame before. Faces outside of the view cover no pixel, so the same faces are nearest in every pixel. That frame found `T`, and each of them is in it: its box holds a point that is nearest in a pixel, so it lies in front of
the farthest depth there and passes the test, no matter whether it was in `L`. So the repeated frame draws `T` and nothing else, in the order any tested frame starts with (Lemma 2), and tests nothing. ∎

`T` holds no face of a section outside of the view, so its quads may be replaced meanwhile without anybody drawing them.

*Sections that got their first faces* are listed at once if they touch the view (`ViewFrustum.touches`, with the planes of this very frame and a box half a section larger on each side, farther than any
face reaches). Those outside may wait: until they are listed nothing of them is drawn, and nothing would be seen. `Engine.draw` asks again for every new view before anything is drawn.

`T` may hold more than that: in the first picture of a new view the test only knows what `L` hides, and whatever is hidden by faces that were not in `L` passes. After a jump that is nearly everything. So the same view is tested a second time (`ENOUGH_TESTS`). Then `L` is `T`, all of its faces have left their depth,
and only what is in front of that stays.

Enforced by `tests` and `isChanged` in `ComputeRenderer`: `isChanged` is set by `list`, by `store`, `free` and `show` for sections in view, and by `SpriteContentsMixin` when an animated texture with holes
gets its next picture. Light and colours are read anew in every frame and do not decide what is nearest.

## Lemma 4: body parts get the vertices Minecraft would have written

Minecraft multiplies every corner of every cube with the pose of the body part and writes 36 bytes. `PartBatch` hands the pose to the graphics card, which does the same
(`VertexPulling`). Both results are equal to the last bit:

1. **Place.** JOML computes `m00*x + (m10*y + (m20*z + m30))` in single precision, or the same with fused steps if somebody switched that on. The shader computes the same steps in the
   same order. `precise` forbids the compiler to regroup or fuse them, and by A5 each step is rounded like on the processor. The
   corner itself is divided by 16 on the processor, as Minecraft does it.
2. **Normal.** The normal of a cube's side is an axis or its opposite. So the transformed one is a column of the normal matrix or its opposite, normalized if the pose asks for it. Minecraft
   packs it by cutting `127*n` towards zero, which is symmetric: the opposite side gets exactly the negative. Three packed columns are enough, and the processor makes them with Minecraft's own code.
3. **Colour, light, overlay** are the same integers. Unpacking them is defined like the conversion of vertex attributes: `c/255` and `max(c/127, -1)`.
4. **Texture.** `u0 + (u1-u0)*u` like `TextureAtlasSprite.getU`, with the difference taken on the processor. Without an atlas `u0 = 0` and `u1-u0 = 1`, which changes nothing.

Enforced: slanted sides, other kinds of cubes, shaders with inputs or uniforms Minecraft does not have, and types whose quads are sorted keep Minecraft's way (`Cubes.read`, `PartShaders.isSupported`).
So does everything as soon as another mod changes how `ModelPart` or its cubes are written. `ForeignMixins` reads that from the finished classes: a method counts as changed if a handler of a foreign mixin is called in it or in a piece of it that the compiler
or MixinExtras has moved into a method of its own. It looks once all of them are done (`IExtension.export`), as plugins would still miss half of what MixinExtras does. ∎

The shader may still round `ProjMat * ModelViewMat * Position` differently than its original, as any two shaders of Minecraft may. That decides what is in front where a layer of vertices lies on a
layer of parts, and it can move a corner by one step of the grid the graphics card rounds corners to, usually 1/256 of a pixel. A pixel whose centre is that close to an edge may then show the other side of the edge:
1 of 2,073,600 in the stage with 240 animals (`-Dduel.twin=batch`).

## Lemma 5: the order that may change does not matter

Minecraft draws in the order of the calls. `DrawOrder` puts a draw into the first batch of its type that does not come before the last batch of the same thing (one entity or block entity), and,
if it blends, not before the last batch that blends. If a solid one needs a new batch, it gets it right behind the last one of the same thing. So these orders stay as they are: everything within one thing, and everything that blends among itself.
What may change places is a solid draw `A` with any draw `B` of another thing. For a pixel both cover:

- `B` solid: the nearer one wins in either order (`LEQUAL`, both write depth). Only at exactly the same depth the last one wins. For that two things have to share a plane, or stand inside of
  each other: right on the line where their surfaces cross, a pixel may go to the other one. Which one gets it is chance in Minecraft too. (30 mobs squeezed together: 1 of 2,073,600 pixels.)
- `B` blends and `A` is nearer: drawn first or last, `A` ends up on top and nothing of `B` stays.
- `B` blends and `A` is behind it: with `A` first, `B` blends over it, as it should. With `B` first, Minecraft either loses `A` (if `B` writes depth) or paints over `B` (if not).
  The picture can differ here, and then it is Minecraft's that shows the wrong thing.
- `B` has no depth test, like the faint part of a name tag that is to be seen through walls. It keeps its place among everything that blends. With `A` first, `B` lies over it wherever `A` stands, which is what such a type is for.
  With `B` first, Minecraft paints over it, even if `A` is behind the tag.

Whoever goes through entities or block entities calls `Batching.next` before each of them. Without it the picture stays right, but everything counts as one thing and keeps its whole order: a room with 64 signs
then needs 128 draws instead of 2.

Within a batch all parts come before all vertices. `PartBuffer` therefore refuses a part once the same thing wrote vertices there, and in batches that blend once anybody did. ∎

`DrawOrderTest` checks the rule on random sequences. `-Dduel.twin=batch` draws the same frozen scene both ways and counts the pixels that differ, next to those that change by themselves. For the lemmas 7 and 8, `-Dduel.twin=pack` reads the terrain
the way of shader packs, `shadows` compares with a map of everything, and `sway` moves all corners and compares with a picture without culling.

## Lemma 6: sharp skins do not blend

Players, and whatever else wears `entity_translucent`, are drawn with blending, as skins may have glass in them. Hardly any has. `CutoutConsumer` draws a body part as solid if

- the shader is Minecraft's `rendertype_entity_translucent(_cull)`, whose colour is `texel * vertex colour * ColorModulator`, thrown away below an alpha of 0.1, then mixed with overlay, light and fog, none of
  which touches the alpha,
- the alpha of the part's colour and of the modulator is 1, and
- every texel of the texture has an alpha of 0 or 255 (`CutoutTextures` looks at each upload, anything drawn into the texture later spoils it), read without smoothing or smaller versions.

So each pixel is thrown away, or has alpha 1. Then blending gives `1 * new + 0 * old`, which is the new colour: the same as without blending. Depth is written and tested the same way in both cases. So the draw
is solid in the sense of lemma 5, and everything there holds for it. ∎

`CutoutConsumer` only asks once until everything is drawn: what counts is the texture, the shader and the modulator at that moment, and all parts share it. Not covered: somebody who draws first, makes the modulator see-through
afterwards and only then lets Minecraft draw what has gathered.

## Lemma 7: what throws a shadow into the picture

The map of a shader pack's light is only ever read for places `P` in view. What darkens `P` stands at `Q = P + t L` with `t >= 0`, `L` pointing to the light.

*Planes.* A plane of the view with inner side `n . x + w >= 0` holds for `P`. If `n . L >= 0`, it holds for `Q`, too. If not, `ShadowVolume` drops it. For a kept plane `a` and a dropped one `b`,
`(-b . L) a + (a . L) b` is a sum of both with factors that are not negative, so it holds for `P`, and as it is parallel to `L` also for `Q`. A section outside of one of these planes throws no shadow into the
picture. `ShadowVolumeTest` tries 50,000 random places.

*Sections.* The map keeps what is nearest to the light. That is the first opaque face the light meets on its way down from the sky, and up to there it only passes blocks that are not opaque. So the section of this face is
connected to the uppermost layer of the world through sides that see each other, though not on a straight line. With a pack, `Reach` therefore starts from that layer as well and follows every direction (`around`), not only those of
lemma 3. A cave without any opening is never in there, and does not have to be. Lemma 38 narrows this down for most packs.

*Sides.* Take a full block without holes: light can only enter it through a side it falls on. That side is drawn, or it is hidden by the next block. If that is a full one too, the light has passed that one before, so the first
of them in its way has its side drawn. So a side the light does not fall on is never the first face of such blocks, and the solid layer leaves these out. That takes for granted that the first of them is on the map. Where it may not be, all sides are drawn (lemma 38). Every section notes which sides
have faces of anything else (`MeshSink.noteLeak`), or whether a full block is hidden by another kind or lacks a side (`leak`), and then draws them all.

*Not covered:* packs that read the map for other places or want to know what is in it, to follow light through blocks. They say so (`everyShadow`), and then nothing is left out. ∎

## Lemma 8: shader packs may move corners

A pack's vertex shader may put a corner elsewhere: leaves in the wind, or the whole picture by part of a pixel. If no corner moves further than `l + p w` blocks along any axis, `w` being its distance after the move, then
the box of a face, grown by `l + 1.02 p (W + 2 l)` with `W` the farthest `w` of the box, holds the moved face: `w <= W + sqrt(3) (l + p w)`, and for `p < 0.01` that gives `w <= 1.02 (W + 2 l)`. Lemma 1 goes on from there.

The assumption is counted: every drawn corner compares `gl_Position` with where it was (`damascium_outputs`) and reports if it went further than any before. `l` is always at least half as much again as the farthest, so it has
grown before anything gets there, unless something goes half as far again within the two or three frames that a report takes. `p` is the size of two pixels. A corner that moves too far while it is hidden can be missing for as long as
nothing else of its kind is drawn.

*Each layer has its own `l`* (`CornerMovement`), which starts at a quarter of a block. Stone stands still in nearly all packs, leaves sway by some hundredths of a block, and a quarter of a block of room around each face makes far ones look
as if they covered pixels. So after a hundred answers in a row in which the layer was drawn and nobody went further than before, `l` is half as much again as the farthest, and at least 1/64 block. Whoever goes further than `l` brings the quarter
back for the next hundred answers. For the two or three frames until then, faces that move further than anything of their layer ever did can lack what lies more than `l` beside their old place.

*Packs may say how far they shift the picture* (`damascium.shift`, two uniforms). Then `ViewProjection` here and in lemma 1 is that of the shifted picture, `T P V` with `T` the shift by `(x w, y w)`: what the pack does to `gl_Position`. The box is tested against exactly the pixels it will hit, and `p` only has to hold the
rounding, for which an eighth of a pixel is plenty. The corners compare with the same matrix, so a pack that does something else is noticed and gets a larger `l`.

*For all other packs the shift is found out.* Before the first draw of a picture, three corners that belong to nothing go through the pack's own program, 4, 40 and 400 blocks in front of the camera (`CornerFeedback.probe`). Each gives the difference `s`
between its place on the screen and the one from `P V`. If they agree to 2^-14, a sixteenth of a pixel for 1920 columns, their middle is taken for the shift `(s w, t w)` of the whole picture, and otherwise there is none and `p` stays at two pixels, as for packs that bend the world. From then on

- every corner takes `s w` away from what the pack made of it, and compares the rest with `p` = an eighth of a pixel. So it is `l + p w` at most from its place in the picture that nobody shifts, or reports, which is all that this lemma asks for;
- the box, grown for that `p`, is projected with `P V` and moved by `s`. A corner at `c` on the screen without the shift is at `c + s` with it, so the moved box holds it. Adding `s` rounds once more, by less than 2^-22, and the quarter on top of the error in the margin of lemma 1 holds that many times over;
- whoever is compared with the planes of `P V` instead (`inView`, `FarSight`) still grows for two pixels, as if nothing was known;
- which side of a face one sees does not change: the shift is a linear map of `(x, y, w)` with the determinant 1.

The probes only ever make `p` smaller, and the corners check them. A program that shifts by something else than the one that was asked has corners that are too far away from their place, and they report as before.

*Packs with a geometry shader* for the terrain make their triangles after that, and nobody sees where. For them `l` is a million blocks and every face may be turned in any way (`TerrainPasses.reshapes`), so nothing is left out.

Theorem 2 does not hold for packs, as leaves move while nothing changes. So no frame is repeated with them. Lemma 41 says which sides may still be left out. ∎

## Lemma 9: entities and particles nobody can see

`Reach` contains every section in which a point is visible (lemma 3, the argument does not need a face there). So something whose box touches no section in reach is hidden by opaque blocks (`Landscape.mayShow`). Sections that are not
loaded, and places above or below the world, count as reached.

- *Entities* are inside of the box that Minecraft itself uses to leave out those out of view. Names and outlines show through walls, so whoever has one is always drawn. Leashes and beams have questions of their own
  after this one, which stay.
- *Particles* of Minecraft's kind (`SingleQuadParticle.render`) are a square of twice their size, turned in any way around its middle: no corner is further away than `sqrt(2)` times the size. The test against the picture takes
  the very matrix the picture is drawn with. ∎

## Lemma 10: depth first, then every pixel once

With shader packs the terrain may draw only its depth first, then the culling, then the colors of everything in the list of this frame (`ComputeRenderer.drawOpaque`, `PackPainter.Step`).

- Both programs have the same vertex shader and are compiled with `invariant(all)`, so every corner lands on the same bits. The program for the depth is the one for the colors without its outputs: it throws away the same pixels.
- So the depth buffer holds the nearest depth `d` of every pixel before any color is drawn. The second pass only lets through what has the depth `d` itself, and changes no depth.
- Whatever has the depth `d` somewhere is visible, so the list of this frame contains it (lemma 1 for this frame's culling, with the margin of lemma 8). Several faces with exactly the depth `d` are drawn in the same order as before, the
  last one wins (lemma 2). ∎

- "The same pixels" needs the same numbers in both runs. The program stores nothing (`Translator.isRepeatable`), uniforms stay, and a texture only gives another answer if somebody drew into it in between. That is what `Pictures.changedBy` collects: the depth itself, and
  the color buffers of every program that draws between the two passes, which are the layers of the terrain and what is solid far away. A pack that reads one of them where it throws pixels away draws everything at once as before. If the depth comes before the sky,
  `SkyBehindTerrain.isSafe` has made sure that the sky draws into nothing that is read here either.

Which way is faster is measured (`Trial`), both draw the same picture.

From 1.21.11 on `PackPainter.Opaque` does it. There the list of this frame may also be everything in view (lemma 14), which holds whatever is visible all the more. With OpenGL from 26.2 on it always is.

## Lemma 11: blocks that stand still

`StaticBlockEntities` draws a closed chest, a sign and the like once around the origin and repeats that. For each of these renderers of Minecraft, `BlockEntityLooks` notes everything its code reads: the state of the block, both texts of a sign, the light, for
double chests and beds the light of the other half. Lids, wobbling pots and skulls that move have no look and are drawn as usual, so are glowing texts (their outline depends on the distance) and letters that change all the time.
Same look, same reads, same vertices. Textures, models and letters only change where `StaticBlockEntities.invalidate` is called. A renderer that another mod changed is never repeated. Its model may be another one as well. So nothing is repeated any more from the moment on
somebody makes a part that is no plain `ModelPart` (`ModdedParts`), nor at all if a foreign mixin has a say in `render` or `translateAndRotate`, nor for heads of a kind Minecraft does not have.

*Until the next moment one look is enough.* What `BlockEntityLooks` notes is written by the render thread only, and between two frames it does that in four ways: in a tick, in a task that waited for it (all that the server sends), as light, which marks its section
as changed, or while a screen is open, where keys work at once. `StaticBlockEntities.beginFrame` counts all four, the last one as a change in every frame. As long as none of them came, every look is the same as before, so the block is
played from its tape without asking for it (`StaticBlockEntities.repeatUnchanged`). For that a look must be good for a whole tick: a lid counts as closed if it is at the start and at the end of the tick, as in between it goes straight from one to the other. Whether the block is near
enough is asked in every frame. If another mod changed the class that decides what is drawn, there is no short way.

*The place* is added afterwards instead of at the start of the matrices. Both are sums of the same numbers in another order, rounded to 24 bits: within 64 blocks that is less than 2^-16 blocks, a hundredth of a pixel from one block away. ∎

A pixel whose centre is that close to an edge may show the other side of it. The storage room (`-Dduel.twin=batch`) has both cases: 256 chests, signs, boxes and pots are not turned, all of their numbers fit into 24 bits, and not
a single pixel differs. 64 banners are scaled by 2/3 and wave, and 42 of 2,073,600 pixels differ, all on the edges of their cloths, 31 of them side by side on one upper edge.

With a shader pack the tape holds finished vertices instead of parts, and it is played twice, for the shadow map and for the picture. What a pack asks for besides the vertices is which block they belong to. That
does not come from the tape: whoever plays it back marks the vertices with the block at hand, like the first one that Minecraft writes. So a drawing that belongs to more than one thing never gets on tape
(`VertexMarks.stamp` has moved then), and switching packs throws all tapes away. `StaticBlockEntitiesTest` compares every byte and every mark with what Minecraft's renderer writes.

## Lemma 12: one finished picture may wait

The driver takes in up to three frames before it stops the game. Every frame that waits there is older by the time it can be seen. So `FramePacing` starts frame `n` only when the card is done with frame `n-2`: one frame in work, one waiting.
Let the processor need `c` per frame and the card `g`. For the first `s` = 150 µs the game looks all the time, after that in naps, and then it notices the end by up to `w` too late (a nap of 50 µs, about 110 µs with Linux).

- *While `c >= g` nothing is ever waited for.* Frame `n-2` was handed over at least `c` before frame `n-1` was, and the card needs only `g <= c` for it.
- *While `g - s <= c < g`,* the wait of `g - c` ends within `s`, so nothing is noticed late.
- *While `c < g - s`,* frame `n-1` was handed over completely before the card finishes `n-2`, so it goes on at once and is busy for `g`. Frame `n` is handed over `w + c` later. With `w <= s` that is before `g` is over.
- So the card never stands still because of it, and frames come as fast as with any longer queue.
- From the last look at mouse and keyboard to the finished picture it takes at most `2g`, with three frames waiting `4g`. Looking comes after the wait (`RenderSystem.flipFrame` asks for events once more after the swap).
- A single frame with `c` far above the others was hidden by up to two more waiting frames before. That one shows, all others are newer. ∎

*When `c` jumps around `g`,* as beside a large Create factory, the second point fails: `c < g` on average, but a frame with `c > g` finds the card with nothing to do, and one waiting frame is too little to make up for it.
`Lateness` counts these. A frame that finds the card idle adds 16, every other one takes 1 away, and above 32 a second frame may wait for the next 0.1 s, then for 0.2 s if it comes back within a second, and for up to 1.6 s. So one late frame
changes nothing, three within a few frames do, and a hiccup is over after a tenth of a second, however long the frames are. Until then the picture is at most `3g` old, still less than the driver's own `4g`. While `c >= g` the count is high too, but then nothing waits anyway.
`FramePacingTest` plays it with `c` between 6 and 14 ms and `g` = 11 ms: one waiting frame costs 5 % of all frames, the rule less than 1 %.

Lemma 50 says how the game knows about a finished frame.

## Lemma 13: columns at the edge of the view

*Claim.* Every column that Minecraft builds is built, at most two seconds after it could be.

Minecraft builds a column when its four direct neighbours are loaded (`hasAllNeighbors`), and what is missing diagonally counts as air.
`BorderColumns.isBuildable` asks for the same four. The server sends every chunk with `l² + max(0, k - 1)² < d²`, where `k` and `l` are the larger
and the smaller of the two distances to the player's chunk, each less one. In view are those with `l² + k² < d²`. One step along an axis
raises only `k` by one, or `l` by one while `l < k`, and both keep the sum below `d²`. So the direct neighbours of a column in view always
come. A diagonal step raises both, and `(l + 1)² + k²` may reach `d²`: at view distance 8 this happens to 16 of 257 columns.

With all eight neighbours a column opens at once. If only diagonal ones are missing, it opens after two seconds. Should one
arrive later, Minecraft marks all sections around it as changed, and they are built again. In flight nearly all arrive within the two seconds, so hardly any column is built twice. `BorderColumnsTest` goes through all view distances.

## Lemma 14: frames that only look at sections

Where little is hidden, the test of every face costs more than it saves. While the view moves, `TerrainRenderer.drawInView` may instead draw all faces of
every section in reach that a line of sight can meet (Lemma 25) and whose box is in view, without the sides that face away. `SectionsInView` works that out from the same boxes and planes.

- A face that is visible belongs to a section in reach (Lemma 3). Its box holds the face, so it is not outside of any plane of the view by more than the
  rounding, which is far below the margin of 0.03 blocks: with coordinates up to 2^10 blocks around the camera six products and sums err by less than 2^-10.
- If nothing leans out of the section, its cube holds the box, so a cube outside of a plane needs no second look (`CubeFrustum`). Of a cube with half the length `h` the corner furthest along a normal `n` is `h (|n.x| + |n.y| + |n.z|)`
  further than its middle, which is one number for all cubes.
- A side is left out only if the whole box of the section lies behind it, seen from the eye. Then the back of all its faces is all there is to see, and they cover no pixel.
- So every visible face is drawn, with Lemma 25 for the sections left out. Nothing outside of `F` is, and the depth test does the rest: the same is nearest as in `full(V)`.
- Faces on top of each other have the same side, so they are in the same run. Runs are drawn in ascending order (Lemma 2).
- What the last tested frame found stays as it is meanwhile. Removed faces lose their bits as always, and which faces are in `L` does not matter to the next tested frame (Theorem 1).
  Only a tested frame may be repeated (`tests` in `ComputeRenderer`), so Theorem 2 stays true. ∎

All of this is about Minecraft's own picture. Somebody who lets the level be drawn into another one, for a panorama or a mirror, gets every section in view this way at once (`DrawTarget`): the depth and the last tested frame
belong to the main picture and say nothing about any other.

Which way is faster is measured (`Trial`), only in the main picture. `SectionsInViewTest` compares the choice with every single face of random sections, `CubeFrustumTest` the cubes with the boxes in them.

## Lemma 15: the way into the window

At the end of a frame Minecraft draws its finished picture into the window: two triangles over everything, no blending, no depth test, a texture read without
filtering. `WindowCopy` lets the card copy it instead (`glBlitNamedFramebuffer`), but only if both have the same size.

- With the same size the centre of pixel `(i, j)` of the window reads exactly texel `(i, j)`. So Minecraft's way writes `picture(i, j)` there, and so does the copy.
- Minecraft leaves out the alpha of the window, the copy does not. Nobody sees it: Minecraft never asks for a window one can look through.
- State that Minecraft's way leaves behind is set the same way, and the next frame binds its own framebuffer first.
- Minecraft clears the window before each frame. Both ways write every pixel of it at the end and nothing reads it in between, so the clearing is left out. ∎

`-Dduel.twin=window` reads both back from the window and compares them.

## Lemma 16: two faces in one

Minecraft gives the two planes of a flower and the surface of water a second face each, with the same four corners in opposite order, so that they can be seen from both sides.
The camera is in front of at most one of them. `MeshSink` stores such a pair as one quad (`QuadPairs`), and `facing` in `terrain.vsh` turns it towards the camera.

*Which pairs.* `A` and `B` follow each other directly in the same group, `A_j` and `B_j` are their corners.

- Flowers, in the layers with holes: `B_j` lies where `A_(3-j)` lies, everything else about it (light, colour, place in the texture) is that of `A_j`.
- Water, in the translucent layer: `B_j = A_((4-j) mod 4)`, all of it.
- In both cases the corners lie in one plane exactly (a determinant of integers is 0), no edge is longer than 8 blocks, and all colours are fully opaque and not black.

So `B` can be worked out from `A` bit by bit, and the shader hands on exactly the corners `B` would have had, in the same order.
At the coast, 8 chunks far, this leaves 61,340 of 85,324 translucent triangles.

*The mark* is alpha 0 at all four corners with colours that are not black. No other quad looks like that: `MeshSink` turns the colours of quads that really are transparent everywhere black, which changes
nothing, since the alpha test drops every pixel of theirs, and blending weighs their colour with 0.

*The right one.* `n = (A_1 - A_0) x (A_2 - A_0)` is computed in integers, below 2^30 and therefore exact. With the eye at `e` the camera is in front of `A` if `n (e - A_0) > 0`, and in front of `B` if it is less, for `B` has the
opposite normal. The product in floats has a relative error of less than `16u` of `|n| |e - A_0|`, so the sign is wrong only if the camera is closer to the plane than 2^-20 of its distance to the face. All four
corners compute the same thing from the same numbers, so they agree (A4). A wrong sign shows the card a back, which it leaves out. The face it should have been is then less than 2^-9 pixels thin.

*The order.* Nothing lies between `A` and `B` in the list. Sorting goes by the middle between corners 0 and 2, which both have in common, and keeps the order of what is equally far. So all
other faces keep their order relative to both. ∎

*With a shader pack* each quad has marks of its own, and water has waves, so that parts of both faces can be seen at once. Pairs stay two then, and in Minecraft's order.

`QuadPairsTest` checks what may be joined, `-Dduel.twin=pairs` compares pictures with and without.

## Lemma 17: an edge too faint to see

Minecraft darkens the edges of the picture with a texture over the whole of it: every colour `d` becomes `d (1 - t f)`, where `0 <= t <= 1` comes from the texture and `f` is its strength. In full daylight `f`
fades towards 0 but stays above it, so all pixels are blended for nothing. `Vignette` leaves that out once `f < 0.499 / 255` for all three colours.

- Colours are stored in steps of 1/255. A card that rounds `t f` to such a step before blending gets 0, and `d` stays what it is.
- A card that keeps the fraction changes `d` by `d t f < 0.499 / 255`, less than half a step, and rounds back to `d`.
- The alpha of the picture becomes 1 there. Neither the interface nor the window reads it. ∎

`VignetteTest` goes through all 256 colours, `-Dduel.twin=vignette` compares pictures.

## Lemma 18: all moving textures at once

Fire, water, magma and about fifty others get new pictures while the game runs. In every tick Minecraft sends each size of each of them on its own, 210 rectangles with seven commands each. `AnimatedTextures` collects the
rectangles and lets the card write all of them with a single command (`moving.csh`). After the tick every texel of the atlas holds the same four bytes.

- *The same rectangles.* `SpriteContents.upload` runs as before, only its last step is another one: the pixels go into memory of ours right away, so nobody can change them in between.
- *Every pixel once.* A rectangle is cut into tiles of 8x8, narrower at its right and lower edge. Texel `(a, b)` of it belongs to tile `(a / 8, b / 8)` and no other, and group `i` of the shader writes exactly the texels of tile `i`.
- *The same bytes.* The shader turns a byte `c` into `c / 255` and the card stores `255 f`, rounded to a whole number. The atlas is `RGBA8`, which is what cards make of Minecraft's `RGBA`. A1 allows `f` an error of a few `u`, so `255 f` is off by less than 2^-14 and rounds to `c`.
- *The order does not matter.* The textures of an atlas do not overlap, not in the smaller sizes either, since the stitcher places all of them at multiples of the last size. Should the same place be written twice in one tick, what is
  collected so far is sent before.
- *Before and after.* The shader waits until everything drawn earlier has read the atlas (`SHADER_IMAGE_ACCESS`), and everything drawn later waits for the shader (`TEXTURE_FETCH`). The filter of the atlas is set to what the last upload would have left. ∎

*Pictures in between.* 23 of them blend from one picture into the next with `(int) (d a + (1 - d) b)` for each colour. `a` and `b` are bytes, so all products `d a` and `(1 - d) b` of a tick fit into two tables of 256
doubles. The sum of two entries is the sum of the same two rounded products, and therefore the same double.

`AnimatedTexturesTest` compares both with Minecraft's rules. The first time an atlas is written, `AnimatedTextures` reads the first 128 tiles back; if a single byte is wrong there, that atlas stays with single uploads. `-Dduel.check=true` compares the whole atlas after every tick.

## Lemma 19: a copy that serves again

A worker reads copies of a section and of the 26 around it. Neighbours share most of them, so `SectionCopies` keeps the last 4096 as long as there is work left. What a worker gets always equals the section at the moment the job starts.

- A section keeps its blocks in a `PalettedContainer`, and three of its methods write there: `set`, `getAndSet` and `read`, all others go through these or keep every block. `PalettedContainerMixin` counts the calls.
- Sections of the client are written and copied by the same thread, so no write falls between reading the count and copying.
- A copy is only handed out again if it was made from the same container and the count has not moved since. Then nothing was written, and the copy still equals the section. 2^32 writes between two looks would be needed to fool it. ∎

A copy takes the numbers of the section along instead of copying them, by theorem 1 in `docs/proof/sharing.md`: whoever writes into the section makes new ones first.

Mods may write past these methods. They have to ask for a new picture of the section then, as Minecraft would not notice either, and that throws the copy away. `SectionCopiesTest` writes in all ways and compares.

## Lemma 20: banners

A banner looks different in every frame, but only its cloth moves. Pole and bar follow from what lemma 11 calls the look (state, patterns, colour, light). The cloth and all patterns on it share one pose, which follows from the state,
the place and the time. `BannerCloth` works it out with the steps of `BannerRenderer`, in the same order and with the same types, and writes it into the tape before that is played.

*Which parts are the cloth* is not assumed. When a banner goes on tape, `BannerCloth` works out the pose for that very moment and looks for it: a part belongs to the cloth if all fifteen numbers of its pose are the same to the last bit. If
none does, or if a pattern has another pose, the banner is drawn as usual. So this only repeats what it has understood.

*Patterns count as solid.* They blend, and Minecraft sorts their quads by distance. But each of them lies on a face of the bare cloth, which has the same corners, is opaque, writes depth and is drawn first. Let `D` be the depth in the
picture when a pattern is drawn, and `d` that of the pattern. `D <= d` everywhere on it because of the bare cloth, and the test lets it pass only if `d <= D`. So it is painted exactly where its cloth is nearest, and nowhere else:

- the patterns of two banners never meet in a pixel, unless their cloths have the same depth there, which is the chance of lemma 5. So sorting changes nothing, and their quads may come in the order of the calls,
- on one cloth the order of the calls is the order of the patterns, as in Minecraft, whose sorting leaves quads with the same distance in their order,
- whatever is solid and nearer covers the pattern later or keeps it from being painted, so both orders give the same,
- something else that blends finds the pattern where it finds the cloth, so it is blended over both or hidden behind both. Minecraft loses the pattern if that thing was drawn first and wrote depth.

So `DrawOrder` may treat a pattern like something solid that follows its own cloth. ∎

Minecraft has a buffer of its own for all patterns, drawn after the last block entity. Patterns from the tape do not go there but behind their cloth, unless another mod gave the cloth such a buffer as well: then the pattern
would come first, so the banner is drawn as usual (`BatchingTest.patternsAreDrawnWithTheirCloth`).

`BannerClothTest` compares the pose with what Minecraft's renderer writes for all states and over all of the 100 ticks after which it repeats.

## Lemma 21: what blends comes from far to near

Whatever is see-through has to be painted after everything behind it. Within a section `TranslucentOrder` sorts by distance, with the same rule as Minecraft. Between sections the steps count that lie between a section and the one
of the camera, `|x| + |y| + |z|`, and `Reach` returns them in that order.

Let a line from the camera meet section `A` and later section `B`. Along the line each coordinate only grows or only shrinks, away from the camera. So none of `|x|`, `|y|` and `|z|` gets smaller from `A` to `B`, and as the sections
differ, one gets larger. So `B` has more steps than `A` and is painted first. Two sections that no line meets both share no pixel, so their order does not matter. ∎

The order in which the search finds them is not enough. It starts with all 27 sections around the camera at once and comes back to some through another entrance, so a pane could be painted before the water behind it.
`ReachTest.everyStraightLineIsFollowed` checks the order along its lines as well.

## Lemma 22: depth that runs the other way

Minecraft 26 keeps 1 for what is right in front of the camera and 0 for the farthest, as 32 bit floats, and draws with `>=`. `look` and `pyramid.csh` get `D = -d` for a depth `d`. Larger is farther again, and changing the sign is exact, so lemma 1
holds with these changes.

*Depth.* `z = a w + b` with the same `a <= 0`, `b > 0` for every point, and the vertex shader computes it this way. So `D = -a - b/w` grows with `w`, as before. `ComputeRenderer` passes `-a` and `-b`: what `CameraPrecision.depthOf` finds for the projection with the row of `z`
turned around. Vulkan's depths go from 0 to 1 already, so two steps fall away. All of these are at most 1, so again in units of the depth buffer:

| | error |
|---|---|
| `z = a w + b` | `3u` |
| `z / w` | `5u` |
| between the corners (A3) | `4u` |
| test: `a + b/w` | `7u` |
| test: adding the margin | `2u` |

Together `21u`, and `SLACK = 24u` stays.

*Pyramid.* It starts with -1, nothing is nearer than that. Where nothing was drawn, `D = 0`, farther than every box in front of the far plane.

*Clip coordinates.* A corner is the sum of its place in the section, which is exact, the way to the block of the camera, and the offset inside of it. The first sum is exact as well, both are multiples of 1/2048 below 2^11. So there are no more operations than in the
table of lemma 1. ∎

Such depths are much finer far away, and the margin does not use that: 200 blocks away it is worth one block, as on 1.21.1. A margin that shrinks with the depth would have to assume more about how a card finds the depth between corners than A3 does.

*Theorems 1 and 2* stay as they are. The first set `L` is drawn in a pass of its own, with everything Minecraft draws before the terrain, and the test comes between this pass and the one with the rest. Whoever draws without
asking for that pass gets all faces in view (lemma 14). So does the wireframe of the debug options, as a face that covers no pixel still has edges.

## Lemma 23: changes that may not wait

By default Minecraft builds a changed section in the background, and so does Damascium. With the option *Chunk Builder* it builds some of them in the very frame: those the player changed, or also all whose centre is less than
the square root of 768 blocks from the block of the camera. Who sets that wants to see a block vanish as early as possible, so it has to hold here as well.

Let `S` be a section that Minecraft builds at once in some frame. Then `S` is dirty, in view and found by Minecraft's search. `buildAtOnce` runs in the same frame, after the camera has moved and before anything is drawn, and looks at every
section that qualifies:

- *changed by the player:* Minecraft says so in the same call that makes `S` dirty. The slot stays in `changedByPlayer` until `S` was built, so nothing is forgotten while `S` is out of view,
- *near:* the centre of `S` is at most `sqrt(768) < 28` blocks away on each axis. The camera is in its own section and that section's borders are at most 16 blocks away, so the centre of a section three further
  is at least `2 * 16 + 8 = 40` blocks away. So two sections to each side are enough.

`S` is in reach (lemma 3) and in the same frustum, so it is built, by the render thread and whoever helps it, and the frame waits for the result. The blocks are read in the frame itself, so they are the ones Minecraft would have read.

An older job of a worker may still be under way for `S`. It has read older blocks and must not come back later: `abandon` changes `Section.build` before the blocks are read, and `accept` only takes a result with the present number. ∎

The one exception are sections that were never shown. They wait for their neighbours as in lemma 13, because a border that is built without them would be wrong.

## Lemma 25: lines of sight of a single view

The narrow search of Lemma 3 holds for every place of the eye in `M` and every direction. A frame that only looks at sections (Lemma 14) knows both, so `ViewReach` walks once more, with fewer ways to go. Let a point be visible in this view.

- *It stays in the view.* The four planes of the view that run through the eye enclose a convex set. The eye and the point are in it, so the whole line between them is, and each section it passes touches the set. `look` goes on only
  from sections that do. The near plane does not count, as the line begins in front of it.
- *It leads away.* The line leaves a section to the east only if the eastern side is east of the eye, and so on (`onwards`).
- *It is steep enough.* Let the middle of a section be `a` away from the eye along the axis of the crossing and `b` along another one, both without sign. Coming in on one side and leaving through the opposite one, the line is
  `a - 8` and then `a + 8` away along the first axis, so along the other one it moves from at least `b - 8` to at most `b + 8`. Both numbers grow in the same ratio: `(b - 8) / (a - 8) <= (b + 8) / (a + 8)`, which is `b <= a`
  (`straight`). For `b < 8` that is true anyway, as `a >= 8`.
- *Once is enough.* Each step leads one section further away from `M`, counted along the axes. `Result.way` lists the sections in this order. So when it is a section's turn, all of its entrances are known.
- Every section it may leave out would be found by the walk of Lemma 3 as well, so `way` holds all there are. Numbers are off by less than 2^-10 blocks here, and each comparison leaves 0.03 or more.

Sections with faces that lean out are never left out. If the eye is not in `M` or outside of the world, there is no glance and all of the reach is taken. ∎

*When it is worth it.* Looking takes time on the processor and saves some on the card. If the card is done with all frames before (`FramePacing.isCardWaiting`), it is the processor everybody waits for, and there is no glance either. That is the same case as above, so the picture stays the same. While a world is being built,
the reach changes with nearly every frame and the glance would have to be repeated each time, just when the processor has the most to do. It also rests for some frames after it took several times as long as usual (`Backoff`), as in the first seconds, before Java has translated it.

`ViewReachTest` sends 600,000 lines through random worlds and views, also right along the borders of sections.

## Lemma 26: there is only one sorted order

Minecraft sorts the quads of some types before it draws them: it takes the point halfway between the first and the third corner of quad `i`, gives it the distance `d(i)`, and sorts the numbers `0 ... n - 1` with a merge sort that
compares `d(j)` with `d(i)` by `Float.compare` and leaves equal ones in their order.

`Float.compare` is a total order of all floats: `-0` is less than `0`, and `NaN` is equal to itself and more than anything else. So "`i` comes first if `d(i)` is more than `d(j)`, or if they are equal and `i < j`" is a total order of the numbers
in which no two are equal. Only one arrangement of `n` numbers follows such an order, and Minecraft's stable sort finds it. So does any other sort by that order, down to the last index. ∎

`DepthSort` writes this order into one integer. Let `b` be the bits of a distance, where all `NaN` have the same. As signed integers, the bits of positive floats are in the order of the floats, those of negative ones in the reverse order and below. Turning all but
the sign of the negative ones around puts them right, and turning all bits of the result around reverses the order. The upper half of the integer is the rank and the lower half is `i`, which decides between equal ranks.
A long list goes through a radix sort by the rank alone, which leaves equal ones in the order of `i`.

The distances have the same bits as Minecraft's: the same additions, divisions and `distanceSquared` in the same order, which Java computes the same everywhere. This is for the two distances Minecraft has, from the camera and along
the line of sight. For any other, for vertices that do not begin with their position, and as soon as another mod works on `MeshData`, `SortState` or `VertexSorting`, Minecraft sorts.

`BackToFrontTest` compares the indices with Minecraft's, byte by byte: random distances, many equal ones, `NaN`, `-0` and infinity, short and long lists.

## Lemma 27: a layer with nothing in it

Minecraft draws the outlines of glowing things into a picture of their own and lays that over the whole screen at the end of every frame, also when nothing glows. `Outlines` leaves this out while the layer is empty.

- *What an empty layer does.* It was cleared to `(0, 0, 0, 0)`. Minecraft blends it as `s a + d (1 - a)`, and with `s = 0` and `a = 0` that is `d`: every colour stays what it is. The alpha is not written at all. So the picture is the
  same without it. The shader only reads the layer, and it always is Minecraft's own: it is loaded once at the start, from Minecraft's files and not from those of resource packs.
- *When it is empty.* Right after Minecraft has cleared it, and as long as nobody touches it. Whoever draws into it has to bind its framebuffer, which Minecraft and what is built on it do through `GlStateManager`, or to ask `LevelRenderer` for
  it first. Either makes `Outlines` forget that it is empty until the next time it is cleared. Entities that glow, the effect that draws their outlines, and mods with outlines of their own all go that way. Binding it only to look at it
  counts as well, which costs nothing but the time Minecraft always takes.
- State that Minecraft's way leaves behind is set the same way. ∎

`OutlinesTest` goes through what may happen to the layer, `-Dduel.twin=outlines` compares pictures.

## Lemma 28: no cracks between sections

Two faces that share an edge leave no pixel between them as long as both corners of the edge get exactly the same numbers. Inside of a section they do. Where two sections meet, the same corner is written once as 16 from the origin of
one and once as 0 from that of the other. Minecraft first subtracts the camera from the origin, rounds, and then adds the corner. The results may differ in the last bit, and now and then a pixel falls into that crack and shows a cave or the sky.

- *The same place.* `terrain.vsh` and `pack.glsl` add the corner to `origin - CameraBlock` first. Corners are multiples of 2^-11, and up to 2^12 blocks from the camera the sum has at most 24 bits, so it is exact and does not depend on the section.
  `CameraOffset` is subtracted once at the end, from the same number. `terrain.vsh` counts in steps of 2^-11 as integers until then, and no compiler moves anything across the conversion to floats. In `pack.glsl` `precise` forbids to regroup.
  From there on every section goes through the same operations with the same numbers. On 26.x `core/terrain.vsh` counts the same way, only that Minecraft's `CameraOffset` has the other sign there and is added.
- *Nothing else changes.* It is one rounding less than before, so the bound of Lemma 1 holds. ∎

Calculated in single precision for 1.2 million edges between two sections, 1920 by 1080 pixels and 1/256 pixel as the grid of A2: with the old order 0.16 % of them had a corner in two places, and 62 pixels lay between the two. Now both are 0.

## Lemma 29: graphics cards without storage buffers

Every Mac and many older cards stop before OpenGL 4.3: no compute shaders, no storage buffers, no indirect draws. `LegacyRenderer` draws the terrain there with what OpenGL 3.3 has, and only in the way of Lemma 14.

- *The same draws.* `SectionsInView` writes the same runs in the same order, as pairs of a length and a first vertex instead of whole commands. `glMultiDrawElementsBaseVertex` draws them one after the other like the indirect call does.
- *The same corners.* They come from the same buffer. `gl_VertexID` counts from the first vertex of the run, so `gl_VertexID / 4` is the number of the quad in the buffer, for every way to draw.
- *The same section.* Without a number per draw, the origin has to follow from the quad. `Arena` only hands out whole blocks of 32 quads and grows by whole blocks, so no block belongs to two sections. `store` writes the origin of
  the section for each block it takes, in all layers, and block `quad / 32` is the one the quad is in.
- *The same picture.* Everything after that is the same text in the shader. `unpackUnorm4x8` is written out as the division by 255 that defines it. ∎

`SectionsInViewTest` compares both kinds of lists, `ArenaTest` looks at the blocks, and the startup test draws with a driver that hides everything after OpenGL 3.3 and compares the picture.

## Lemma 30: memory that goes back

The corners, boxes and marks of all quads each lie in one buffer that the driver fills page by page (`GL_ARB_sparse_buffer`). It grows by eight megabytes, or a 32nd if that is more, and once everything around the
player is built, `Arena.enough` gives back what lies behind the last range in use, except for an eighth of such a step. If more than an eighth of the rest is empty as well, `Arena.vacate` gives back parts of 16,384 quads between the ranges until it is about a 16th. For four bytes that is one page, and a whole number of them for everything larger.
The far terrain does the same once something is gone and nothing new has come for a second, because the driver may hold up a picture for it. Its largest tiles stay for a long way, and what goes lies between them, so there the last meshes move to the gaps before them as well, a megabyte per picture
(`FarTerrain.fillGaps`). Reading a page that is gone gives any value and does nothing else, so no such value may reach the picture.

- *Only free quads go.* `enough` ends behind the last range in use, `vacate` only takes parts that lie within a free range, and `Arena` never hands out a range twice.
- *Whoever moves in has memory.* `Arena.take` looks for a range that has all of its memory first. If there is none, `QuadMemory.take` gets back every part that the new range touches before anybody writes to it. If the card is full by then, the range is free again and the section stays away, as in lemma 33. If other programs have filled it, the driver refuses the page. Then the whole buffer is copied to an ordinary one (`Buffer.replace`), which may lie in the memory of the computer. Whatever the copy reads from pages without memory belongs to free quads.
- *Free quads do not show.* Every draw and every test takes its quads from the ranges of sections that are stored now, with one exception: the list of the last frame. Freeing a section clears its bits in `visible`,
  which never shrinks, and the programs for a list with gone quads look at the bit. All four corners of such a quad then land on the same point, which covers no pixel, whatever a shader pack read for them before.
- *Later commands do not reach back.* OpenGL runs commands in the order they were given, so a draw from before still finds the page.
- *It does not swing.* Behind the last range memory goes back only if more than a quarter of a step is free, and an eighth stays. So between going back and growing again there are always at least 16,384 new quads behind the last range, and placing a block
  makes neither of the two happen. Between the ranges, a 16th of all quads has to come or go before there is anything to do again.
- *Whoever moves shows the same.* The card copies the quads before the next picture, which only knows the new place. The old one is left like that of a mesh that goes (`docs/proof/far.md`, 3), and to the visibility test the mesh is new. It only ever moves towards the beginning, so this ends. ∎

`ArenaTest` checks the bounds with random sizes. There a quarter of the meshes survives each jump, and without moving any of them the rest would keep 1.6 times the memory it needs instead of 1.13. The pixel count flies through a world where sections come and go.

## Lemma 31: one list is enough

A tested frame draws the list of the frame before, works out its own and draws what is new in it. Both lists lie in the same buffer `list`, one after the other in time. Only the bits in `visible` and the draws in `frame` exist twice.

- *The old one is not needed any more.* `drawKnown` is the only one that reads it, before anything is tested. The tests ask the bits of the last frame whether a quad was drawn, never its list.
- *Nobody writes too early.* `pick` starts with `glMemoryBarrier` for storage buffers, which puts every access from before in front of every access after it, reading as well as writing. The depth it tests against comes from that very
  draw anyway.
- *Frames that repeat.* The buffer holds the list of the last tested frame, together with the draws in `last.frame`, until the next tested frame comes to its `pick`. Frames without a test do not touch it.
- *Its size.* A quad gets at most one place per frame, so four bytes for each opaque one that can be in view are enough (lemma 52). When that number grows or shrinks, the buffer follows right before `pick`, where its content is not needed. ∎

## Lemma 32: numbers for those that have something to draw

`Grid` has a place, a *slot*, for every section around the player, and most of them are air or stone that nobody sees. So everything that is only needed for drawing goes by a second number, the *id*. `SectionIds` gives it to a section when
its first quads arrive and takes it back when the last ones leave. The lists of `TerrainRenderer.list` name ids, and a frame reads through them where a section is and which quads it has. No list may ever show a section other than the one it means.

- *One id, one section.* `assign` takes a number nobody has, a new one or one from `free`. A number gets into `free` once per `release`, and there `Section.id` forgets it, so it cannot get there twice.
- *A list keeps its meaning.* It names the ids that sections had when it was made. Until the next list, an id that is given back waits in `released`, so the next section gets another one. What the list then finds there is either the section it means,
  perhaps with newer quads, or nothing: `forget` sets all counts to 0 for the processor as for the graphics card, and no count, no draw.
- *The next list names none of them.* A slot is in it only if `Grid.content` says that it has quads. Every way to lose the last quads sets that to 0 before the next list: an empty mesh in `accept`, another position in `Grid.center`,
  and a graphics card without any room left in `Engine.store`. So a slot in the list always has a section with an id, and what waited in `released` is free. ∎

`SectionIdsTest` gives ids to sections and takes them back at random and compares what every list finds with what it meant.

## Lemma 33: 128 chunks

Everything above holds for any render distance as long as no number runs out of room. `D` is at most 128 chunks, 2048 blocks.

- *Places stay exact.* `(origin - CameraBlock) * 2048 + place - 16384` is a whole number below `(2048 + 32) * 2048 + 2^16 < 2^23`. A `float` holds every whole number up to 2^24, so Lemma 28 needs nothing else.
- *Quads can be counted.* There are at most `2^28` of them. The first corner of the last one is number `2^30`, and 31 bits are enough for the draws. `cull.csh` puts blocks of 32 next to a layer into one number, with 27 bits for the block: it needs 23.
- *Pages fit together.* Shaders see at most 2 GB of a buffer. Farther than 45 chunks `CornerViews` therefore binds 4 or 8 parts of the same buffer, each `PAGE` corners long, and corner `i` is number `i % PAGE` of part `i / PAGE`. The parts follow each other without a
  gap, so that is the corner the whole buffer has there. A part that begins behind the end of the buffer is never read: no section has quads there. `PAGE` is a multiple of 128, so a quad and its block of 32 lie in one part.
- *A full card shows a smaller world, not a broken one.* `TerrainRenderer.store` says no before anything is written: when the arena has reached `capacityLimit`, or when `VideoMemory` finds less than a 16th of the card free. The section stays empty until the frame ends, and the next one
  starts over with a render distance for as many columns as did fit. An arena begins with a gigabyte at most, however large the last one was, so everything beyond has been asked for. The window next to the settings has a limit of its own.
- *Nobody relies on more than the driver gives.* Mesa makes no buffer beyond 4 GB at all. `Buffer.reservable` tries how large one can get, and `capacityLimit` ends there. ∎

`TerrainShaderTest` compiles the programs with pages, and the pixel count runs once with pages of 131,072 quads, so that every picture needs several.

## Lemma 34: what hangs in a frame

An item frame is two models that Minecraft writes quad by quad in every picture. `ItemFrames` keeps the vertices of each and repeats them.

What `ModelBlockRenderer.renderModel` writes for the frame follows from its pose, the model, the light and the overlay; the colour is white and there is no block state. What `ItemRenderer.renderStatic` writes for the item follows from

- the model that `getModel` finds for the stack, which is asked for in every picture, so a compass still turns. Only plain `SimpleBakedModel`s count: their quads are fields that nobody writes. Items with a renderer of their own (shields, heads, tridents) and models
  of other mods are drawn as usual;
- the kind of item, which picks the buffer, and whether the picture is drawn in "Fabulous!", which picks another one for what blends;
- whether it shines. A compass or a clock that does is left out, as its shine is worked out from the pose;
- the colours of the quads that ask for one. There are few different numbers among the quads of a model, and `ItemFrames` asks for each of them in every picture;
- light, overlay and pose.

`Tape` holds all of that. The upper three columns of the pose and its normal matrix are compared bit by bit, so turning the item in the frame or a mod that leans it makes a new tape. The fourth column is the place of the frame seen from the camera. The tape is written with
zero there, and the place is added when it is repeated. For a corner `v` Minecraft calculates `R v + t`, and so does `ItemFrames`, only that the sum is rounded once in between: as in Lemma 11 that is less than 2^-16 blocks within 64 blocks. The shine lies on corners
that went the same way, so both still have the same depth to the last bit. ∎

A frame that shows its name, a map in it and the events that other mods listen to are outside of both calls and stay what they are. If a foreign mixin has a say in one of the methods that the calls go through, nothing is repeated. `ItemFramesTest` compares every vertex.

## Lemma 35: rain without the air in between

Minecraft hangs a *curtain* into every column of blocks around the player: a standing rectangle with the picture of rain or snow on it. 97 of 100 pixels of that picture are empty, and 21 curtains stand behind each other. `Rain` lets Minecraft
write its curtains as always, reads them again, and draws of each only *streaks*: rectangles of the picture that together hold everything visible in it.

Let `T` be the picture with `W x H` texels, repeated without end and read without smoothing, and `alpha` at most 1 in the colours of the curtains. A texel is *visible* if its own alpha is at least 0.1, because Minecraft's shader throws everything below away.

- *Nothing is missing.* `TextureStreaks` puts every visible texel into a streak and moves each border `1/16` texel outwards, except at the edge of the picture. A curtain covers a range of the picture, cut at whole numbers into *tiles*. `RainColumns` makes one entry for every
  tile that the curtain touches, and the vertex shader cuts each streak to the range of the curtain. So a pixel of the curtain that shows a visible texel lies in a streak. What is left out besides lies in no view: a curtain is kept between the heights at which,
  for each of the six planes, at least one of its two upright edges is on the inner side, with 0.01 blocks to spare.
  Columns of blocks that are behind one of the planes with all of the curtain, whichever way it hangs, are left out before Minecraft writes them. In the column around the camera Minecraft divides 0 by 0 for the direction of its curtain, so that one has no
  place at all and nobody ever saw it.
- *Nothing is drawn twice.* Two streaks of one tile lie at least one texel apart, as those that touch, even with a corner, are joined until none do. `1/16` on both sides leaves a gap.
- *What a pixel gets is the same.* A streak lies in the plane of its curtain and has the picture, the light and the colour of it at every place. Minecraft's fog follows from the distances of the four corners, straight between them in each of the two triangles, so the
  fragment shader works out just that, from the same four distances. Pixels of a streak that show an empty texel are thrown away here as there.
- *The order stays.* Blending depends on it. Entries follow each other as the curtains did, and within a curtain no pixel is drawn twice.

All of this is meant up to rounding: Minecraft interpolates over the whole curtain, `Rain` over a part of it. `RainColumns` takes the whole numbers off the place in the picture first, which loses nothing, so the last bit counts for less than it does in Minecraft. ∎

How much that is can be counted. `-Dduel.show=true -Dduel.prices=rain -Dduel.rainproof=true` draws every picture both ways, in rain and in snow, and compares them pixel by pixel. At 1920 x 1080 about 800 of 400,000 pixels with rain differ, 0.2 %, where the border of
a drop falls on one side of the middle of a pixel or on the other. As a ruler it also moves the whole rain aside: by 1/256 of a pixel, and 0.45 % differ, by 1/64, and 1.5 % do. So both ways are less than half of 1/256 of a pixel apart, and the graphics card itself
places corners no finer than that.

Minecraft draws by itself if the shader or the picture is not what this needs: a shader pack, a resource pack with another `particle` or `fog.glsl`, a smoothed picture, a curtain that is no upright rectangle, or a picture that is too full. `TextureStreaksTest` and
`RainColumnsTest` compare both ways at random places, and `-Dduel.show=true -Dduel.prices=rain` measures what it brings.

From 1.21.11 on Minecraft writes and lights its curtains in another way. [O9 and O10](proof/older.md) say why the picture is still the same there.

## The count

`-Dduel.proof=true` keeps a copy of the picture from before the terrain, draws all sections in reach into it without any test (`-Dduel.proof=all`: all of `F`), and lets the graphics card count
the pixels that differ. The camera turns, jumps, flies and stands still. `missing` and `extra` have to be 0. `ties` are pixels with the same depth to
the last bit and another colour. The first of every 40 frames is taken apart: it names all faces that are nearest there, and they have to cross or meet.

The count itself is checked by breaking the margins on purpose: with the depth margin off by 64 steps of 2^-24 it reports 13 missing pixels per frame, with the rectangle one pixel too narrow 16,000.

## Limits

- Models have faces smaller than a block. If the eye is in the very plane in which a section begins, for example at x = 0.0 above a fence, such a face can lack a pixel that Minecraft shows of its back (lemma 51).
- Mesa's software renderer draws triangles in pairs, and what it makes of a face seen exactly from its edge depends on which faces share the draw: of the same faces it filled 22 pixels in one draw and 33 one triangle
  at a time, where a graphics card had 38 both times. With the camera at x = z = 0 the count finds such a pixel in 17 of 1,004 frames that go without a test, so the startup test stands beside the grid.
- With a shader pack that moves corners, and for terrain that Minecraft draws itself, Lemma 28 does not hold. There may be cracks between sections as in Minecraft.
- When the camera crosses into another section, the edge of the render distance follows one search later. Sections there are at the far end of the fog, which hides them completely.
- The order of what blends follows one search later as well, and within a section as soon as a worker sorted it. Minecraft does both in the background too.
- More than 65535 faces of one side in one layer of one section do not fit and are left out. A section of full blocks has at most 4096.
- All corners lie in one buffer. If they need more than the card allows (`CornerViews.most`: at least 128 MB as a storage buffer, and where that is below 1 GB as many as a buffer texture may have), nothing is left out: Damascium says so in the
  log and Minecraft draws the terrain from then on.
- Translucent faces are tested per section (Lemma 1) and otherwise all drawn.

## Lemma 36: no picture before its time

With a shader pack the card needs `g` = 14 ms and the processor `c` = 1.5 ms. By lemma 12 a frame is begun `g` before the card gets to it, and then lies there for `g - c`. It might as well be begun later, and know more of what the player does.

A picture has marks: before each layer of the terrain and before each program that a pack runs over the whole screen. Let `r(k)` be how long the card works from mark `k` to the end. `GpuTimestamps` measures it every 32nd frame, `FrameStart` keeps the smaller of the
last values and follows larger ones slowly. Then `FramePacing` begins frame `n` once the card gets to mark `k` of frame `n-1`, the last one with `r(k) >= 5/4 c + 0.5 ms`. Here `c` is the longest that the processor needed for any of the last frames, apart from
single hiccups. Without such a mark lemma 12 stays in charge.

- *The card never stands still because of it.* Frame `n` is handed over at most `w + c` after the card got to the mark, where `w` is how late the game notices, see lemma 37. That is less than `r(k)`, so the card is still busy with frame `n-1`, and goes on with `n` at once.
- From the last look at mouse and keyboard to the finished picture it takes `r(k) + g`. With enough marks that is little more than `c + g`, instead of `2g`, and `4g` as the driver has it.
- *If `r` or `c` change,* a frame can come too late. The card then waits for less than `c`, and `Lateness` counts it like any other: three within a few frames bring back the longer queue.
- *A wrong mark does no harm.* If a frame has fewer marks than the ones before, it is not marked at all, and lemma 12 decides about the next one. If its marks are others, the next one begins too early, or too late as above.
- Each mark is a fence, and only one per frame. Frames below 4 ms have none. ∎

`FrameStartTest` plays it with the times of a real pack: the same number of frames as before, to the last digit, with a delay of 1.2 instead of 2 frames. With ticks, and with chunks that take the processor 4 ms more in one of a hundred frames, it costs less than 0.2 %.

Whoever chooses a number at *Frames prepared ahead* gets exactly that many instead (`FrameLimit`). The game waits before it looks at mouse and keyboard there as well.

## Lemma 37: asleep while the card works

The game waits for a number that the card writes. Asking for it every 50 µs wakes the processor about 90 times in each frame with a shader pack, and that takes 0.5 ms of its time.

`GpuWait` knows how long the last waits took: `E` follows shorter ones at once and longer ones slowly. After waiting for `t` it sleeps for `(E - t) / 4`, but at least 50 µs and at most 1 ms.

- *Late by a quarter of the surprise.* Let the number be there after `A`, in the middle of a nap that began at `t <= A`. If the nap is longer than 50 µs, it ends at `t + (E - t) / 4 = 3/4 t + E/4 <= 3/4 A + E/4`, so it is late by at most `(E - A) / 4`. Otherwise by at most 50 µs. How late the system wakes it comes on top, about 60 µs on Linux.
- Lemma 36 leaves 0.5 ms and a quarter of `c`. That is used up only if a wait is 1.6 ms shorter than all of the last ones.
- *A few naps.* As long as `E - t` is above 0.2 ms, each nap takes a quarter of it or a whole millisecond. For 8 ms these are 4 naps of 1 ms and 11 shorter ones, and then one or two of 50 µs. ∎

Waits below 0.3 ms are not worth a nap, the game asks all the time there for the first 0.15 ms.

## Lemma 38: the straight way of the light

Lemma 7 finds the sections for the map of a pack's light through everything that has any connection to the sky. That is most of the caves. But the light comes straight from one direction `L`, and only places in sight are ever looked up on the map. So `ShadowSearch` asks
for less: a section `S` has to be on the map if some line with the direction `L` goes from something in sight up to `S`, and on from there up to the sky.

*What the map says.* Take a place `P` in sight and the line `P + t L`. The map keeps the face on it that is nearest to the light. Call its section `S`. All of the following holds for `S`, so nothing that decides what the map says there is missing.

- *Down to `P`.* The line goes from `S` to `P` through a chain of sections, each sharing a side with the next. What is in them does not matter: whatever is between `S` and `P` would only be on the map if `S` was not. (`isAbove`)
- *Up to the sky.* Nothing on the line is nearer to the light than the face in `S`, so from there on it meets no face that is on the map. If everything on this part is on the map, the line only passes blocks that are not opaque, and within a section it connects two sides that see each
  other, as in lemma 3. `S` itself is exempt, as the face may be on its side, or right behind it. (`isLit`)

Both parts only move along `L`, so they leave a section only through sides that `L` points out of, or on the way down into (`towards`, `back`). And every section `N` on them meets `S` moved along `L`: for two boxes of 16 blocks, `d` sections apart along an axis,
this means `16 (d - 1) <= t L <= 16 (d + 1)` on each axis with one common `t` (`isOnTheWay`). `ShadowSearch` follows all ways that these rules allow, and goes through a section again when it turns up at another entrance. A section that no light gets into cannot be on the way to
another one, so those found to be dark end the search early.

*Where the map ends.* A mountain in the way of the light may not be on the map: because the terrain ends there, because it is further away than the pack wants to have shadows, or because it is closer to the light than the map begins. Then the light comes in through the ground. Nothing has a face in
there, so the first one the map gets may be any, a ceiling as well, and the section around it need not see the sky at all. With all of these on the map a cave deep down stays dark. (Iris has only those on it that
were in sight at some time, as it has nothing built for its map. Whoever teleports into such a cave with Iris stands in the sun there, minutes later too.)

- *How far* (`isMissing`). `cull.csh` keeps what begins less than `R` blocks away from the camera along each axis, `R` being the pack's distance and the 1.125 blocks that Sodium adds to each section. The camera is somewhere in its own section, so a section `d` further
  begins between `16 (d - 1)` and `16 d` blocks away: up to `d = ceil(R / 16) - 1` it is on the map for certain. While the camera is already next door and the next search not done, `R` is 16 blocks more, so that still holds. `S` itself can be up to `ceil(R / 16) + 1` away then. If `N` is too far away
  along an axis and `S` just as far, both are on the map or none.
- *How close* (`closest`). Something at `Q` is on the map if `(Q - C) . L` is not more than what the map covers towards the light (`shadowDepth`), `C` being the camera, which may be next door. But many packs squeeze the map along the light,
  and then much more is on it. So this only counts while a corner comes close to where the map begins: every corner on the map looks for that (`damascium_cut`), and what would be cut off is on the map or it would not matter.
- If the line comes from a section that may be missing or from outside, into one that is not only air, it may be inside of a block there. From there down to `P` every section counts, whatever its sides see (`comesThroughGround`), and with all its sides (`whole`), as lemma 7 leaves out those the light does
  not fall on only because something else is in front. If it comes into air, the face it meets next is one the light falls on, and the rules above go on from there.

*Around `P`.* Packs smooth the edges of shadows, so they also read what is next to `P`. All places up to 16 blocks away from a section in sight count as in sight (`widen`). Beyond the end of the terrain there may be that of Distant Horizons, so a line that leaves through an open side counts as well.

*Far away.* For sections more than twelve columns away it is enough that light only ever goes on: `flood` goes once from the sky and the ends of the map through all sections, only against `L`. That finds more than the ways above, never less, so whatever it does not find is dark for the
close ones as well.

*The light moves.* All of this is done for every direction up to three degrees away from `L`: two such vectors of length 1 differ by less than 0.055 along each axis (`SPREAD`), so `t L` becomes anything from `t (L - 0.055)` to `t (L + 0.055)`. After about two and a half
degrees, that is ten seconds, the next search begins on another thread, and those that are new get built before the light reaches them. If it jumps, the picture waits for the search, as after a jump of the camera. Near the horizon sun and moon take turns, and they stand across from each other, so
there both count.

*Faces that lean out* of their section can be in any of the sections around it, so they count as soon as one of those does. *Mobs* throw shadows as well: `Landscape.mayShow` leaves out those in sections that were looked at and are not needed. Sections without any face are not looked at, so whoever is
in there is drawn.

*A block in empty air* gives a section its first face. Nobody has looked at that one, so until the next search is done it is on the map with all of its sides.

So with a pack the sections in reach are those of lemma 3, and these. For the packs that want to have everything on the map (`everyShadow`) it stays as in lemma 7, and so it does if the light has an angle of view, as `L` is not the same everywhere then. ∎

`ShadowSearchTest.everyRayMeetsTheSameFace` sends lines up from places in sight through random worlds, with the light up to three degrees off and the camera anywhere next door. With `-Dduel.proof=shadow` the game builds everything, also what nobody needs, and counts the pixels of the
map in which anything that was left out would be nearer to the light.

## Lemma 39: in front of the fog

Fog begins at a distance `F` from the camera, with Minecraft's own numbers at nine tenths of the render distance. Up to there `fogged` hands back the color it got. So whatever is closer can be drawn by a program that has never heard of fog (`CLEAR`): it neither works out a distance nor hands it
on to the pixels, nor an alpha that is 1 anyway. On the Quadro the terrain takes 3 to 5 % less where all of it
lies in front of the fog. In a frame that is 1 to 2 % while looking around at a coast or a cliff.

*Which sections* (`SectionsInView.find`). All corners of the faces of a section are in its box, and so is every point between them. The point of a box that is farthest from the camera is a corner, so its distance `D` is the root of the three squares of the longer way along each axis. The shader works out one
distance per corner, either the length or, with fog shaped like a cylinder, the longer one of the way along the ground and the way up, which is never more than the length. What a pixel gets lies between those of its three corners. So with `D < F - 0.05` every pixel has a distance of at most `F`, the 0.05 being
far more than what is lost by rounding to 24 bits below 2048 blocks (a few 2^-13). Beyond that no fog begins, except where there is none, and then `F` is larger than anything by far.

*When there is a list* (`ComputeRenderer.drawList`), the processor does not know what is on it. All of it is clear if the box around all sections in reach is (`Extent`): in caves, with the fog switched off, and with Distant Horizons, which brings its own.

*Alpha.* It is the product of three: what is stored with the corner, the light, and `ColorModulator`. The texture of the light has full alpha everywhere (`LightTexture` writes `0xFF000000 | ...`). The other two are looked at: a quad of the opaque layers counts as sheer if one of its corners has less than full
alpha (`Quads.isSheer`, `MeshSink.store`). From the first one on, and as long as the modulator has less, nothing counts as clear (`TerrainRenderer.fogFreeDistance`). Minecraft has no such block, a mod may have. Quads that only get moved into place (`MeshSink.quad` with whole numbers) have the alpha that `color` gives them, which is 255.

*When the fog moves.* What is clear is decided together with what is in view. If the fog is closer when a layer gets drawn, all of it is drawn with the program for everything.

*The order.* Clear sections come first now. Faces on top of each other belong to the same run, as in lemma 14, and runs stay whole. Layers that blend keep their order. ∎

`-Dduel.proof` draws everything with the program that knows of the fog, and compares every pixel.

## Lemma 40: voxels around the player

Some packs write down in their shadow pass which block is where, to let colored light flow from block to block. They need everything around the player for that, also what throws no shadow into the picture. With `shadow.culling = reversed` a pack says that this
goes up to `const float voxelDistance` blocks away, call it `V`, and that shadows are all that matters beyond.

- *Up to `V`* a section is on the map as in lemma 7, with all of its sides. `Reach.closeTo` takes what has any connection to the sky or the camera, up to `ceil((V + 1.125) / 16) + 1` sections away. The camera is in the section of the search or next door, so every section that begins less than `V`
  blocks away from it is among them. `cull.csh` draws these without asking for the volume of lemma 6 (`Close`).
- *Beyond `V`* lemmas 6 and 38 hold. They only leave out what is the first face on no line of light to a place in sight, and more on the map does not change that: what has been added is really there, so whatever is behind it lies in the dark in truth as well.
- *Caves without any opening* are still left out, as in lemma 7. No light gets out of them, colored or not. ∎

`ReachTest.closeToTheCameraEverythingIsOnTheMap` compares random worlds with both extremes, everything and nothing but shadows.

## Lemma 41: sides that a pack turns

Faces in a plane `x = c` that look towards `+x` show nothing to an eye with `e.x < c`, so `cull.csh` leaves out their whole side of a section. But a pack that moves corners by different amounts turns the faces a little: leaves in the wind, waves on the water. From far away and close to the
plane, the eye then sees some of their fronts after all.

*Which sides may go.* Let `Q_0`, `Q_1`, `Q_2` be the moved corners of a triangle and `m = (Q_1 - Q_0) x (Q_2 - Q_0)`, which points towards `+x` if nothing moves. The eye is in front if `m (e - Q_0) > 0`. Let `T` be so large that `m_x > 0`, `|m_y| <= T m_x` and `|m_z| <= T m_x`. Then

`m (e - Q_0) / m_x <= e.x - Q_0.x + T (|e.y - Q_0.y| + |e.z - Q_0.z|)`.

`Q_0` lies in the box of the section after it has grown as in lemma 8. With `low.x` where that begins, and `F_y`, `F_z` the farthest it is away from the eye along the other two axes, the right side is at most `e.x - low.x + T (F_y + F_z)`. So the side can go if `low.x >= e.x + T (F_y + F_z)`. The other five sides are the
same with the axes and signs changed. With `T = 0` this is the rule without a pack, but for what rounding adds (lemma 51).

*T is counted, too* (`FaceTilt`). While a pack draws, each corner that it moves by more than 1/512 of a block asks for its quad (`damascium_write` in `feedback.glsl`). In the next frame all corners of that one write down where they were and where the pack put them. Each layer has 64 places, a sixteenth of all quads may ask at a time, and who gets a place is as good as random. So everyone gets a turn, whatever else moves.
It matters that only those ask that move: most of a landscape is stone and soil, and far away one layer holds all of it, with a few leaves among them that hardly any random sample would find. Whoever does not ask has `T <= 1/256` for each block of its size, which is always added. Faces with
a corner out of the plane, like the surface of lava that flows down, are on no side (`Quads.side`) and do not count. `T` is the largest that any of them had, and half as much again. If a face was turned around altogether, no side of its layer is left out. Nor is one before 256 faces have written and all sixteen kinds of quads had a turn, or 48 answers have come with the layer in the picture, and both begin again
when a face turns farther than `T`. As in lemma 8, one that turns far more than all before it can be missing until it was counted, which takes a few frames.

*Where the pack put a corner* follows from `gl_Position` without its `z`: `x`, `y` and `w` are three independent sums of the place, so they can be solved for it. With `z` the error would grow with the square of the distance, because it hardly changes far away.

*The light* counts as an eye infinitely far away in direction `L`. Then `m L / m_x <= L.x + T (|L.y| + |L.z|)`, and a side of the solid layer stays off the map only if that is negative (`ShadowVolume.sides`). ∎

`FaceTiltTest` turns random faces, looks at them from random places, and never finds a front on a side that may go.

## Lemma 42: terrain in front of the fog (Minecraft 26.4)

`core/terrain.fsh` works out two kinds of fog for every pixel: the haze of the air, `h = (d_s - s) / (e - s)` limited to 0..1, and the end of the view, `r`, the same with the distance `d_c` and the start `S`. If `h > 0.9`, `r > 0` or the section still fades in (`v < 1`), it reads what is behind and mixes
three times. Otherwise all it does is `mix(color, FogColor, h)`. Almost all pixels take the second way, but only find out after most of the work.

*Claim.* `terrain.vsh` gives a corner the alpha 2 instead of 1 if its section has faded in, `s < e`, `d_s <= s + 0.9 (e - s) - 1` and `d_c <= S - 1`. A pixel that gets more than 1.97 of it has `r = 0`, `h < 0.9` and `v = 1`, so its color is `mix(color, FogColor, max((d_s - s) / (e - s), 0))`.

*Proof.* Let `w_i >= 0` with sum 1 be the shares the three corners have in the pixel, the same for everything that is handed over. Those with alpha 2 have at least 0.97 of them, so the others have `w <= 0.03`. Two corners of a quad are less than 24 blocks apart, and neither distance changes by more than the
place does, because `|p|` and `max(|p_xz|, |p_y|)` are norms that are never larger than the length. So the pixel has `d_c <= S - 1 + 0.03 * 24 < S - 0.28`, which means `r = 0`, and in the same way `d_s < s + 0.9 (e - s) - 0.28`, which means `h < 0.9` and `smoothstep(0.9, 1, h) = 0`. Whether a section fades
is the same for its four corners, so none of them does. This leaves the second way with `max(h, r) = h`. As `h < 0.9`, only the lower limit matters, and `s < e` makes `d_s <= s` the same as `h <= 0`. ∎

Rounding changes nothing about this: distances up to 4096 blocks are exact to 0.001, the slack is 0.28. In one way ours is closer to the formula: a 1 that is handed over sometimes arrives as 0.99999994, and Minecraft then mixes in what is behind with a weight of 0.00000006.

`ShaderEditsTest` compares both ways for random quads, fogs and pixels. In the game, a shader that worked out both for every pixel found 1,210 of 104 million pixels (five places, 24 directions each) that were off by 1/255 in a color,
and none that were off by more.

*Older versions.* 26.4 has the same three shaders as 26.4.1, so this holds there word for word. Up to 26.3 a pixel mixes in the fog of the section and then the larger of both kinds of fog, without a second way and without reading what is behind, and nothing hides the sky below the horizon. There is nothing to leave out, and
`ShaderEdits` recognizes this by the text and changes nothing.

## Lemma 43: nothing hides the sky above the horizon (Minecraft 26.4)

After the sky, Minecraft lays a triangle over the whole picture that hides what is below the horizon. Its alpha goes from 0 at `start` to 1 at `end`, usually -1 and -8 degrees. The angle of a pixel has the sign of `up`, the height of the direction it looks into, so everything with `up > 0` has alpha 0, and blending
with alpha 0 leaves the picture as it is.

`up` is `m v` with the second column `m` of the view and the direction `v`, which is handed over from the corners of the triangle, all with `w = 1`. So `up` is linear on the screen, and `z = -up / 1000000` as depth of the corners is as well: the pixels with `up > 0` lie in front of the near plane and are never drawn, all
others have `0 <= z < 1` and are. Where rounding puts the border does not matter, as the first degree below the horizon has alpha 0, too. If `start` is not below the horizon (under water, below the world), nothing is changed. ∎

## Lemma 44: light on NeoForge

NeoForge 21.11 and newer works out smooth light in its own way, unless `enhancedLighting` is off. For a side of a whole block `EnhancedLight` does it with the cells of `Region`, all other quads go to NeoForge's own class. Both give the same bits:

*Weights.* NeoForge lets the light change evenly between the four corners of the side, with weights like `(1 - x) z`. If each corner of the quad lies exactly on one of the side (`PackedQuad.isSide`), `x` and `z` are 0 or 1. So one weight is 1 and three are 0, and `a 1 + b 0 + c 0 + d 0 = a` without rounding, for the shade
and for both kinds of light.

*Corners.* Which corner that is, NeoForge reads from the position, we from the order all models follow. `isSide` checks that both say the same. A corner gets the average of the four blocks around it in the layer that the light comes from. The one across counts as the first of the two beside it if both let no light by. The four shades are added
in NeoForge's order, multiplied with 1/4 and then with the brightness of the side, and rounded once at the end.

*Light.* What lets no light by counts as the darkest of those that do, and as at least what it has itself. A block with light by itself is one of its own darkest or brighter, so taking the maximum changes nothing there. That leaves one rule for all four. If none lets light by, the least is 0. ∎

*Flat.* Without smooth light NeoForge weighs the brightness of three sides with the squares of the direction the quad really points to, `x² 0.6 + y² b + z² 0.8` with `b` for up or down. A whole side points along one axis, which it stores as ±127/127 = ±1 and twice 0, so only the brightness of that side is left. All other quads go to NeoForge.

*Direction of the model.* NeoForge stores with every quad it bakes where it points, and works that out from the corners. If a quad says so itself, that is the number it would have got anyway (`Normals`). With another one it goes through Minecraft's own builder.

*Colours of the model.* NeoForge multiplies each corner with a colour the model may bring. Such models go through Minecraft's own builder (`Additions.drawsItself`), and `Additions.color` multiplies there. Up to 26.3 NeoForge does that on the processor with the same function, so the bytes are the same. In 26.4.1 its shader multiplies without rounding in between, there the
result may be darker by less than 1/255. Transparency that a model or a mod's liquid asks for on top of its texture is the one thing the engine does not keep.

`MesherTest` runs in NeoForge's Minecraft with its light and once more without (`MinecraftsLightTest`), and compares every number of every corner with what the game's own builder makes: all states alone, any of them beside each other, and landscapes.

## Lemma 45: memory that goes back with Vulkan (Minecraft 26.2 and later)

`PagedBuffer` is lemma 30 for Vulkan: a buffer reserves addresses for `capacityLimit` quads (`VK_BUFFER_CREATE_SPARSE_RESIDENCY_BIT`) and gets memory for them in pieces of 1 to 16 MB. What `Arena` hands out and which quads are read is the same as
there. But Vulkan promises less about the order, so this has to hold as well:

- *Nobody writes before the memory is there.* `reach` ends with a wait for the semaphore that the change of memory signals. In the order of submission every later command comes after a wait, so all copies into the new range find it.
- *Frames on their way keep theirs.* `shrink` only notes what may go. Minecraft runs `queueForDestroy` when the graphics card is done with everything that was submitted until then, and no later command asks for these quads: they are free in `Arena`,
  and the bits of free quads stay in memory and are zero (lemma 30).
- *Nothing goes that is needed again.* Every `reach` and `shrink` counts up, and a note from before that does nothing. So either no quad behind the end was handed out again until the memory goes, or it stays.
- *Memory is freed when no address leads to it.* The change that takes it away is waited for like the others, and `vkFreeMemory` comes after the frame behind that wait.
- *A bit without a frame is zero.* Growing clears the bits of the new range in both sets, whatever they were before the memory went.
- *A refused buffer ends a frame, not the game.* With OpenGL Minecraft throws `GpuOutOfMemoryException`, with Vulkan only an `IllegalStateException` that names the result, `ComputeDevice.requireFull` knows both and throws everything else again. A mesh for which
  nothing can grow is left out, and what was there stays: the larger buffers have a copy of all that is in use. If anything else is refused, `ComputeRenderer.isOut` stays true and no draw comes from this engine any more, so nobody reads what was half
  written. The next frame has another engine, with fewer chunks each time, down to 8. If those do not fit either, Minecraft draws the terrain until the next start. What lies beyond the render distance and the living world are left out until the next world.

Cards without it copy into a larger buffer, as before. The list of quads exists once (lemma 31); the barrier at the end of a render pass stands in front of `pick`. ∎

`ComputeDeviceTest` lets pages come and go at random while frames are on their way, `QuadMemoryTest` compares both ways to grow, both with Mesa's software Vulkan.

## Lemma 46: quads as four numbers (Minecraft 1.21.11 and later)

Up to here a quad was four corners of 16 bytes. `QuadShapes.pack` makes 16 bytes of all 64, and `cornerOf` in `terrain.vsh` gets back exactly the numbers that `Quads.corner` wrote. So every lemma about quads holds as before, and not one pixel can differ.

- *Place and texture.* Let *b* be any block of the section. A corner lies at *p* = *b* · 2048 + *s* in 16 bits, and `pack` takes *s* = *p* − *b* · 2048 modulo 2¹⁶. Adding *b* · 2048 modulo 2¹⁶ gives *p* again, wherever the corner is. The numbers *s* of
  all corners and their places in the texture are the *shape*. That *b* is the block in the middle of the quad only makes shapes equal for equal blocks.
- *A shape has one number.* The table only grows, and nothing in it changes. It compares all sixteen numbers, not their hash. Whoever has a number got it after the shape was there, and `flush` sends all shapes before the frame that draws the first quad
  with them.
- *Colour.* If all corners have the same, the quad has its number in a second table of the same kind. Brightness stays per corner, eight bits each.
- *Two sides in one* (lemma 16) have a colour at the first corner, the brightness at the second and nothing at the others. These quads have a second number from 1 to 255. A usual quad with such a number would be lit at the first corner alone, and
  those are kept whole (see below).
- *Light* has eight numbers of eight bits. Mostly they are multiples of four, because light in Minecraft is a multiple of 16 and smooth light the mean of four of them. Then six bits each are enough. White quads may have any light: the first bit says
  that all 64 bits are light and that the colour is white. Stairs and slabs need that, Minecraft weighs their light.
- *Everything else* is kept whole: colour `WHOLE` says that the second number names a shape with light and colours. That goes for tints that differ between corners, coloured quads with light of their own, colours after the first 65,534 and shapes after
  the first 2¹⁹. So every quad fits. A white quad with light of any kind may have any last number, so the shader looks at the first bit before it looks for `WHOLE`.

The cases exclude each other and each gives back all numbers. ∎

Shapes that nothing uses any more stay until the world is built again. In Minecraft their number is bounded by its models times the places they are shifted to. Should mods have more than 2¹⁹ of them, the terrain is built again with an empty table,
and the next time at twice as many.

`QuadShapesTest` packs random and usual quads, pairs, corners far out of the section and more shapes than bits, and unpacks them in the same steps as the shader. `MesherTest` compares what Minecraft's own blocks become, and the proof in the game the pixels.

## Lemma 47: what nobody needs does not stay on the graphics card (Minecraft 26.4)

None of these three changes a value that is read, only where and when there is memory for it.

- *Small blocks.* Minecraft's allocator (VMA) takes memory from Vulkan in blocks of up to 256 MB and puts pictures and buffers into them. `AllocatorMixin` sets the largest block to 16 MB. Which block something lies in is no part of its content, and
  whatever needs more than half a block gets its own, before and after.
- *Late targets.* The picture for the outline of glowing mobs and the depth of the hand under an effect exist from the start. Each frame that uses one begins with clearing it (`executeOutline`, `render3dHud`), and nothing else reads them. So what stood in
  them before is never seen, and a `LateTarget` that comes into being with the first question gives the same frame.
- *The title picture.* Only screens without a world draw the landscape behind the menus (`Screen.extractBackground`), all through `TextureManager.getTexture`, which reads in what is not there. `setLevel` registers it anew, and that frees it. So
  every draw finds the picture that the packs have at that time, and `TitlePicture` only starts to read it earlier. It has to be on the card before the render pass begins, so `CubeMapMixin` asks for it first. When the packs change in between, what was read ahead is thrown away. ∎

`LateTargetTest` and `ComputeDeviceTest` count what the device gives out, `TitlePictureTest` draws the landscape right after it was registered.

## Lemma 48: a quad has the box of its shape (Minecraft 1.21.11 and later)

Up to here every quad had its box next to it, eight bytes for `pick` to read. Now `pick` reads the first number of the quad, its *head*, and looks up the box of the shape. The heads lie one behind the other, apart from the other three numbers.

A corner is *p* = *b* · 2048 + *s* (lemma 46), without the modulo if every *s* of the shape is at most 65,535 − 15 · 2048. 2048 are 32 steps of 1/32 block, so rounding down and up commutes with adding *b*: ⌊*p* / 64⌋ = ⌊*s* / 64⌋ + 32 *b*, and
the same with ⌈ ⌉. So the box is the one that `Quads.low` and `Quads.high` give for the quad itself, and `pick` finds what it found before. Two kinds of quads differ:

- *A shape with a larger number* (a quad of eight blocks or more) has a box around everything the numbers can say. So has a quad whose shape does not fit into the head. Then `pick` lists it whenever that box can be seen, which is always if the quad can be
  (lemma 1), and faces too many change no pixel (theorem 1).
- *Four corners in one place* cover no pixel. Such a shape has an empty box and is never listed. The quads that only fill a gap are of this kind.

`ShapeMemory.follow` sends the boxes together with the shapes, so they are there before the first list that names a quad with them. ∎

`QuadShapesTest` compares the boxes of all its quads with their own, in the same steps as the shader.

## Lemma 49: events once per picture

`RenderSystem.flipFrame` asks the window system for events, swaps the buffers, and asks again. Each time costs a trip to the window system, on X11 with a wait for its answer: 0.02 to 0.07 ms. Damascium leaves out the first one.

*The next picture sees the same events in the same order.* Let `E` be what has arrived by the first call and `F` what arrives until the second one.

- With both calls the handlers run for `E`, then the buffers are swapped, then the handlers run for `F`. With one they run for `E` and then for `F`, because the window system keeps the order. Both times all of them are done when `flipFrame` returns, and nothing of the next picture has begun before that.
- The picture that is being swapped is finished before `flipFrame` begins. No handler changes it: a new size only makes new buffers for the next one.
- Between the two calls Minecraft runs what other threads have recorded for the render thread (`replayQueue`), and resets the buffer of `Tesselator`. Neither looks at the mouse, the keyboard or the window. ∎

A swap that waits for the screen does not lose anything either. The window system keeps the events meanwhile, as it did for `F`.

## Lemma 50: a look at the clock of the card

OpenGL drivers with a thread of their own only note down what the game wants, and that thread does it later. A call with an answer (`glClientWaitSync`, `glGetQueryObject`), and on NVIDIA also `glClearNamedBufferSubData`, waits until the thread has caught up. With
little to draw that was 0.08 to 0.16 ms in each picture of 0.4 ms. So the game never asks. It has the card write into shared memory, which is only noted down, and looks there.

*When something was* (`GpuClock`). `stamp()` sets a place in that memory to 0 and asks the card for the time (`glQueryCounter`). At the end of frame `n` `write()` lets the card write those of frame `n-2` there (`glGetQueryBufferObject`).

- *Not 0 means that everything before the stamp is done.* The card takes the time only when all commands before it are, and writes the result after that. The time of a running card is never 0.
- *Two frames later nobody waits for it.* The card reads on while it still works on what it has read before, so the shadows of one picture begin next to the end of the one before. A time that is not there yet stops it: everything has to be finished first, and nothing of the next picture begins meanwhile.
  Writing them at the end of their own frame made pictures of 5.6 and 6.4 ms with a shader pack take 0.14 ms longer.
- *Data that the card has written before is there, too.* `CornerFeedback` puts a fence behind its copy, and the stamp behind the fence. OpenGL shows the game all of what was written into a coherent mapping once the fence is done, and it is, because the stamp is.
- *No place is used twice at a time.* There are 256. A frame needs at most 9, and one of 32 frames 33 more for its marks. A time is written two frames later and the driver takes in three, so after six frames everybody knows it, and until then at most 87 have come. Whoever asks for an older stamp is told that it is gone (`isKept`).
- *Without the extension* (OpenGL 3.3, Macs) the driver is asked like before.

*How far the card is* (`GpuCounter`). At the end of a frame it copies the number of that frame from a list of numbers. Nothing waits for a copy, on either side.

- The number says that the card has got to the end of the frame, not that every pixel is done. `FramePacing` only wants to know when to begin with the next one, and so nothing in the picture hangs on it. What needs to be certain has a stamp or a fence.
- Numbers begin again after 1024. Of two that are less than 512 frames apart it is still clear which one is later, and at most three wait.
- The mark of lemma 36 is a fence, for the lemma counts from when the card is done with what comes before. That one waits for the thread of the driver, but only when the game has nothing else to do than to wait for the card.
- If the card cannot do that, or never writes anything, `FramePacing` stays out of it, in the second case after 0.2 s. `CornerFeedback` asks for its fence after 16 frames without a stamp. ∎

`GpuClockTest` counts the places, `GpuCounterTest` the numbers.

## Lemma 51: backs that are rounded into fronts

A face that is seen from its edge is thinner than the grid of A2. Once its corners are rounded it may go around the other way, and the graphics card draws its back although nobody can see it. That is no mistake: its neighbours are rounded to the same corners, and together they have no gap.
Whoever leaves out such a face lets one pixel show what is behind the ground.

Let the eye be `h` behind the plane of a face with sides `a` and `b`, no corner farther away than `D`, `f` how many blocks a pixel covers at a distance of one, and `u` the grid of A2.

*How far back.* Take the triangle at one corner, with the sides `a` and `b`, and let `w_0`, `w_1`, `w_2 <= D` be the distances of its corners along the view. On the screen twice its area is `a b h / (f^2 w_0 w_1 w_2)`, with the sign of a back. The image of a side of length `a` between
the corners `0` and `1` is at most `a D / (f w_0 w_1)` long, because its ends and the eye span a triangle with twice the area `a D` or less. Rounding moves a corner by at most `u/2` along each axis, so one side by at most `u` against the other, and twice the area changes by at most

`sqrt(2) u (a D / (f w_0 w_1) + b D / (f w_0 w_2)) + 2 u^2`.

For a front that has to be more than the area. Times `f^2 w_0 w_1 w_2 / (a b)`, with every `w` at most `D`:

`h <= sqrt(2) u f D^2 (1/a + 1/b) + 2 u^2 f^2 D^3 / (a b)`.

The second part is less than a quarter of the first as long as `u f D < 1/3`, which holds up to 65,000 blocks at 1080 lines. So with `g = 1.25 sqrt(2) u f` (`CameraPrecision.grazing`) a face may only be left out if

`h > g D^2 (1/a + 1/b)`. ∎

*Far terrain.* `pick.csh` knows `a` and `b`, `far.csh` and `FarSight` take one block for both, the least there is. At 1080 lines that is 0.07 blocks for a face of 4 by 4 at a distance of 128, and 19 at 2048.

*Nearby* `cull.csh` and `SectionsInView` leave out whole sides of a section, with `4e-5 D^2` for faces of a block or more. That is enough for `f < 1/345`, from about 500 lines on. Smaller faces in models may still lose such a pixel if the eye is that close to the plane in which a section begins.

`GrazingTest` rounds two million faces and finds fronts up to where the lemma allows them. The pixel count found it first: in flight, one pixel in about a hundred pictures.

## Lemma 52: how long the list has to be

The list of lemma 31 only gets quads that `cull` hands on, those of sections in view and on sides that may face the eye. `QuadTiles` counts them from above before the picture is tested, and the list needs no more room than that.

*Cubes instead of sections.* All sections with quads are divided among cubes of 4 × 4 × 4 sections. For each cube there is the sum of its quads by layer and side, and a box that contains those of all its sections. A cube counts if its box touches the view, and then with every side that may face the eye from somewhere in the box.

*It is never too little.* Let a section hand on a side. Its box reaches in front of each of the six planes, and the box of the cube contains it. For a plane both test the corner that lies farthest in front of it, and that one is no farther back for the larger box. So the cube is in view as well. A side faces the eye if
the box reaches beyond the eye by less than `e`, which grows with the largest distance in the box (lemma 51), and so does what the wind and packs add (lemma 41). The larger box reaches at least as far, and its `e` is at least as large. Boxes are rounded outwards to whole blocks and a quarter of a block larger, far more than what `float` loses.

*The numbers are those of the picture.* A section counts from `describe` until `free`, which write the same numbers for the graphics card. New meshes are taken in before a picture is prepared and none between that and its test. `prepare` counts with the planes, the camera and the eye that `cull` gets for the same picture, and nothing is kept
from the picture before. So land that comes, a jump, a zoom or another size of the window are all part of the count. Another render distance makes a new `QuadTiles` with a new list. If the count is more than the list has room for, the list grows before `pick` writes into it, in the same picture. The box of a cube
only grows while there is anything in it, which only makes it count too often.

*Its cost.* At 32 chunks there are some hundred cubes. The list has room for a quarter more than was needed, and gets shorter only after five seconds in which half of it would have been enough. ∎

`QuadTilesTest` compares with what `SectionsInView` draws, whose arithmetic is that of `cull.csh`, from random places and with wind.
