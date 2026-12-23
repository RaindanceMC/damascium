# Shader packs

A pack has to look like it does with Iris. These are the reasons why the same picture takes fewer calls to the driver.

## 1. A uniform is uploaded only when its value changed

OpenGL keeps the uniforms of a program until somebody sets them again or links the program anew. Nobody but `Linked` knows the
program, and it is linked once. So the value in the driver is always the last one that was uploaded. `Value.version` grows exactly when
a value becomes another one, and `Linked` uploads when its own number differs. Skipping the upload of an equal value changes nothing.

Values that belong to the picture (time, camera, weather) are the same for all programs of a picture. They are calculated once, at the
start of the picture, if any program uses them.

## 2. A texture is bound only when another one was there

Every texture of a pack has its own unit from 16 on (`Units`). Minecraft only knows the units 0 to 11, the terrain uses 14 and 15. So
nobody else changes these units, and `Units.bound` is what the driver has. A sampler is set once, when the program is linked. If
textures are deleted, their numbers can come back for others, so `forget` is called then.

## 3. Which texture of a buffer is read is known before the first picture

A buffer has two textures, a pass reads one and writes the other. Which one is which only depends on the passes before and on the
`flip` lines of the pack, both are known once the pack is loaded. So all framebuffers are made at the start. At the end of a picture
the buffers that keep their content are copied back into the first texture, so every picture starts with the same sides.
`SidesTest` compares this with a simulation that follows Iris' rules step by step.

## 4. One draw per kind of thing

Minecraft collects the vertices of many entities in one mesh. A pack wants to know the entity of each vertex. `Marks` notes the first
vertex of each run with the same entity, block entity, item and stage. The runs cover the mesh without gaps and in order, so
drawing them one after another draws the same triangles in the same order as the single draw call. For quads that were sorted, the
run of a quad is the one that its first index points into, because a quad never crosses the border of two runs.
`MarksTest` checks both with random meshes.

Two runs next to each other can share a draw call if the program is the same and none of the uniforms that it reads differs: the only
thing that a run changes are `entityId`, `blockEntityId`, `currentRenderedItemId` and `renderStage`. `Linked.tellsApart` looks at
those that are left after linking.

## 5. Programs from the disk

The driver may hand out a linked program as a block of bytes and take it back. The name of the file is the SHA-256 of everything that
decides about the program: the driver, the attributes and all sources. If the driver refuses the bytes, the program is compiled.

## 6. Copies of the depth that nobody reads

`depthtex1`, `depthtex2` and `shadowtex1` are copies of the depth at a certain moment. The only way to look at them is a sampler of a
program. `Linked` knows the unit of every sampler that is left after linking, and all programs of a pack are linked before the first
picture. If none of them reads the unit, no pixel depends on the copy.

## 7. Clearing through a framebuffer

`glClearTexImage` and `glClearNamedFramebuffer` leave the same values in every pixel, as long as neither a scissor nor a mask is set.
Both clears happen where Minecraft has just cleared its own picture, so the scissor is off and the masks are open.

## 8. Clears and copies that nobody sees

Iris clears both textures of a buffer before each picture, or copies the second into the first after it if the pack wants to keep the
content. What such a clear or copy leaves in a texture matters only if a program reads the texture, or draws only a part of it, before
some program has drawn all of it. `Leftovers` goes through the programs in the order of the picture and marks these textures as seen.

* A buffer that is cleared: only the seen textures are cleared.
* A buffer that is kept and ends in its second texture: after the copy both textures hold the newest picture. If the second one is not
  seen, only the first one counts, so it is enough that the second one takes the place of the first. Then the two swap names instead of
  being copied. The copy itself counts as a reader of the second one, because a pack can swap the textures without drawing. There
  are two sets of framebuffers for that, one for the even and one for the odd pictures.

A program draws all of a texture for certain if its vertex shader puts the four corners of the screen where they belong, outside of
any branch and only once, its fragment shader has no `discard` and writes all outputs, nothing blends, the viewport is the whole screen
and the buffers have the size of the screen. Everything that is drawn into the world counts as a part only.

`LeftoversTest` runs random packs both ways, with numbers instead of pixels, and compares everything that any program reads.

## 9. A cube in one go

`ModelPart.Cube.compile` calls `addVertex` for each corner. In the format of entities that is: end the vertex before, count, take 36
bytes at the end of the buffer, fill them. Nothing reads the buffer or the counter in between, and the bytes that `reserve` hands out
lie one behind the other. So taking the bytes of all corners at once and filling them in the same order leaves the same mesh. The
positions and normals come from the same calls with the same numbers. The entity cannot change within a cube, so one mark is enough.
The 36th byte of a vertex belongs to no attribute, Minecraft leaves in it what was there, here it is 0.
Other formats, modes and consumers take Minecraft's way. `CubeWriterTest` compares all other bytes for random cubes and poses.

## 10. Built for the shadow, repeated for the picture

`Shadow` draws an entity with the same call as `LevelRenderer.renderEntity`: the same renderer, place, yaw, partial tick and light, an empty pose stack and the same buffers. Between the two calls lie the sky and the
terrain, no tick. So a renderer that reads nothing else writes the same bytes twice. `Twice` copies them during the first call and hands them out during the second.

**What it copies.** Every `getBuffer` of the entity in its order, and behind each of them the vertices that went into this builder until the entity asked for the same builder again, or was done. The second time the same
`getBuffer` calls run in the same order, and each is followed by its vertices. Within one entity `Order` (lemma 5) only looks at these calls: it gives out a builder a second time only if no other type was asked for in between. The order of
things is therefore the one that the entity would have caused itself. Along with the vertices go the marks, counted from the first copied one, and the next vertex of somebody else marks anew.

**When it does not repeat.**

* The numbers differ, compared bit by bit, or the pose is not empty, or the buffers are others, as for glowing outlines.
* The renderer could read something else. Minecraft's own do not, but for the enderman, which shivers by chance. So `Twice` only knows renderers of Minecraft that no other mod has changed, and the same goes for
  their models, their layers, `ModelPart` and `EntityRenderDispatcher`. Mixins of Damascium and Fabric API do not count, those of the latter only call what others add, like layers, and these are looked at.
* Contraptions of Create read the contraption, the light and the partial tick. Its trains also write down where their couplings are and forget it before each drawing, so they stay out.
* Something was drawn right away in between, a builder was finished, its last vertex is not complete, or it takes lines (whose vertices are doubled later on).
* `Frame.isShadow` was asked, as for the beam of a beacon that only the picture has.

**What is assumed.** An item or a piece of armor of another mod, held or worn by one of Minecraft's mobs, and whoever waits for NeoForge's events around a mob, writes to the buffers that it gets, and does not look at the clock in between.
If it does, the picture shows it as it was a few milliseconds earlier. Letters that change all the time are drawn by lot, both passes now show the same lot.

`TwiceTest` lets random entities draw to the real buffers, once directly and once repeated, and compares the builders, their order, every byte and every mark.

## 11. The colors of the monitor

A pack paints numbers of sRGB. A monitor that is set to another color space takes the same numbers for other light. `ColorSpace` rewrites the finished picture, so that the eye gets the light that the pack meant. Without the setting nothing runs.

Let `S` and `M` be the matrices whose columns are the light of full red, green and blue of sRGB and of the monitor, as X, Y and Z, both scaled so that `(1, 1, 1)` gives the same daylight white. `ColorSpace` turns the numbers `n` into light `l = s(n)` with the curve
of sRGB, into `m = M⁻¹ S l`, and into numbers `c⁻¹(m)` with the curve `c` of the monitor.

* **The light is the same.** The monitor shows `M c(c⁻¹(M⁻¹ S l)) = S l`.
* **Nothing is cut off.** Each row of `M⁻¹ S` sums to 1, because `M⁻¹ S (1, 1, 1) = M⁻¹ white = (1, 1, 1)`. And no entry is negative: a column holds the shares of red, green and blue of the monitor in one primary of sRGB, and these are negative only if it lies outside of the
  triangle of the monitor. Those of P3, Rec. 2020 and Adobe RGB hold the one of sRGB, the last one shares red and blue with it. So every value of `m` is a mean of values between 0 and 1, and is one itself.
* **Grey stays grey**, since `l = (g, g, g)` gives `m = (g, g, g)`. ∎

What remains is rounding to the 256 steps of the window. `ColorSpaceTest` checks sums, signs and the same light, and the matrices of the standards.
