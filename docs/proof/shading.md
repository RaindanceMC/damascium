# Shader packs

A pack has to look like it does with Iris. These are the reasons why the same picture takes fewer calls to the driver.

## 1. A uniform is uploaded only when its value changed

OpenGL keeps the uniforms of a program until somebody sets them again or links the program anew. Nobody but `LinkedProgram` knows the
program, and it is linked once. So the value in the driver is always the last one that was uploaded. `UniformValue.version` grows exactly when
a value becomes another one, and `LinkedProgram` uploads when its own number differs. Skipping the upload of an equal value changes nothing.

Values that belong to the picture (time, camera, weather) are the same for all programs of a picture. They are calculated once, at the
start of the picture, if any program uses them.

## 2. A texture is bound only when another one was there

Every texture of a pack has its own unit from 16 on (`TextureUnits`). Minecraft only knows the units 0 to 11, the terrain uses 14 and 15. So
nobody else changes these units, and `TextureUnits.bound` is what the driver has. A sampler is set once, when the program is linked. If
textures are deleted, their numbers can come back for others, so `forget` is called then.

## 3. Which texture of a buffer is read is known before the first picture

A buffer has two textures, a pass reads one and writes the other. Which one is which only depends on the passes before and on the
`flip` lines of the pack, both are known once the pack is loaded. So all framebuffers are made at the start. At the end of a picture
the buffers that keep their content are copied back into the first texture, so every picture starts with the same sides.
`BufferSidesTest` compares this with a simulation that follows Iris' rules step by step.

## 4. One draw per kind of thing

Minecraft collects the vertices of many entities in one mesh. A pack wants to know the entity of each vertex. `VertexMarks` notes the first
vertex of each run with the same entity, block entity, item and stage. The runs cover the mesh without gaps and in order, so
drawing them one after another draws the same triangles in the same order as the single draw call. For quads that were sorted, the
run of a quad is the one that its first index points into, because a quad never crosses the border of two runs.
`VertexMarksTest` checks both with random meshes.

Two runs next to each other can share a draw call if the program is the same and none of the uniforms that it reads differs: the only
thing that a run changes are `entityId`, `blockEntityId`, `currentRenderedItemId` and `renderStage`. `LinkedProgram.tellsApart` looks at
those that are left after linking.

## 5. Programs from the disk

The driver may hand out a linked program as a block of bytes and take it back. The name of the file is the SHA-256 of everything that
decides about the program: the driver, the attributes and all sources. If the driver refuses the bytes, the program is compiled.

## 6. Copies of the depth that nobody reads

`depthtex1`, `depthtex2` and `shadowtex1` are copies of the depth at a certain moment. The only way to look at them is a sampler of a
program. `LinkedProgram` knows the unit of every sampler that is left after linking, and all programs of a pack are linked before the first
picture. If none of them reads the unit, no pixel depends on the copy.

`shadowtex1` is `shadowtex0` without what is translucent. If nothing translucent of the terrain can be on the map, both are the same, and `shadowtex0` takes the place of the copy (`isShared`). `ComputeRenderer` knows that before it draws: no section with
translucent quads, half a section larger on each side, is in the volume of lemma 7. The two also have to be read in the same way (`isReadLike`), and no program that draws the map may look at `shadowtex1`, as it would see the map it is drawing. Entities and particles
come before the copy anyway. With Distant Horizons in the shadow there is always a copy.

## 7. Clearing through a framebuffer

`glClearTexImage` and `glClearNamedFramebuffer` leave the same values in every pixel, as long as neither a scissor nor a mask is set.
Both clears happen where Minecraft has just cleared its own picture, so the scissor is off and the masks are open.

The depth of far terrain is cleared the same way. The values are the same as before, but NVIDIA's cards only keep a coarse copy of a depth that was cleared as part of a framebuffer, and with it they leave out what is hidden
before its shader runs. At the coast, with Complementary and Distant Horizons, a frame takes 28.4 instead of 31.9 ms.

## 8. Clears and copies that nobody sees

Iris clears both textures of a buffer before each picture, or copies the second into the first after it if the pack wants to keep the
content. What such a clear or copy leaves in a texture matters only if a program reads the texture, or draws only a part of it, before
some program has drawn all of it. `BufferLeftovers` goes through the programs in the order of the picture and marks these textures as seen.

* A buffer that is cleared: only the seen textures are cleared.
* A buffer that is kept and ends in its second texture: after the copy both textures hold the newest picture. If the second one is not
  seen, only the first one counts, so it is enough that the second one takes the place of the first. Then the two swap names instead of
  being copied. The copy itself counts as a reader of the second one, because a pack can swap the textures without drawing. There
  are two sets of framebuffers for that, one for the even and one for the odd pictures.

A program draws all of a texture for certain if its vertex shader puts the four corners of the screen where they belong, outside of
any branch and only once, its fragment shader has no `discard` and writes all outputs, nothing blends, the viewport is the whole screen
and the buffers have the size of the screen. Everything that is drawn into the world counts as a part only.

`BufferLeftoversTest` runs random packs both ways, with numbers instead of pixels, and compares everything that any program reads.

## 9. A cube in one go

`ModelPart.Cube.compile` calls `addVertex` for each corner. In the format of entities that is: end the vertex before, count, take 36
bytes at the end of the buffer, fill them. Nothing reads the buffer or the counter in between, and the bytes that `reserve` hands out
lie one behind the other. So taking the bytes of all corners at once and filling them in the same order leaves the same mesh. The
positions and normals come from the same calls with the same numbers. The entity cannot change within a cube, so one mark is enough.
The 36th byte of a vertex belongs to no attribute, Minecraft leaves in it what was there, here it is 0.
Other formats, modes and consumers take Minecraft's way. `CubeWriterTest` compares all other bytes for random cubes and poses.

## 10. Built for the shadow, repeated for the picture

`Shadow` draws an entity with the same call as `LevelRenderer.renderEntity`: the same renderer, place, yaw, partial tick and light, an empty pose stack and the same buffers. Between the two calls lie the sky and the
terrain, no tick. So a renderer that reads nothing else writes the same bytes twice. `EntityReplay` copies them during the first call and hands them out during the second.

**What it copies.** Every `getBuffer` of the entity in its order, and behind each of them the vertices that went into this builder until the entity asked for the same builder again, or was done. The second time the same
`getBuffer` calls run in the same order, and each is followed by its vertices. Within one entity `DrawOrder` (lemma 5) only looks at these calls: it gives out a builder a second time only if no other type was asked for in between. The order of
things is therefore the one that the entity would have caused itself. Along with the vertices go the marks, counted from the first copied one, and the next vertex of somebody else marks anew.

**When it does not repeat.**

* The numbers differ, compared bit by bit, or the pose is not empty, or the buffers are others, as for glowing outlines.
* The renderer could read something else. Minecraft's own do not, but for the enderman, which shivers by chance. So `EntityReplay` only knows renderers of Minecraft that no other mod has changed, and the same goes for
  their models, their layers, `ModelPart` and `EntityRenderDispatcher`. Mixins of Damascium and Fabric API do not count, those of the latter only call what others add, like layers, and these are looked at.
* Contraptions of Create read the contraption, the light and the partial tick. Its trains also write down where their couplings are and forget it before each drawing, so they stay out.
* Something was drawn right away in between, a builder was finished, its last vertex is not complete, or it takes lines (whose vertices are doubled later on).
* `Frame.isShadow` was asked, as for the beam of a beacon that only the picture has.

**What is assumed.** An item or a piece of armor of another mod, held or worn by one of Minecraft's mobs, and whoever waits for NeoForge's events around a mob, writes to the buffers that it gets, and does not look at the clock in between.
If it does, the picture shows it as it was a few milliseconds earlier. Letters that change all the time are drawn by lot, both passes now show the same lot.

`EntityReplayTest` lets random entities draw to the real buffers, once directly and once repeated, and compares the builders, their order, every byte and every mark.

## 11. The colors of the monitor

A pack paints numbers of sRGB. A monitor that is set to another color space takes the same numbers for other light. `ColorSpace` rewrites the finished picture, so that the eye gets the light that the pack meant. Without the setting nothing runs.

Let `S` and `M` be the matrices whose columns are the light of full red, green and blue of sRGB and of the monitor, as X, Y and Z, both scaled so that `(1, 1, 1)` gives the same daylight white. `ColorSpace` turns the numbers `n` into light `l = s(n)` with the curve
of sRGB, into `m = M⁻¹ S l`, and into numbers `c⁻¹(m)` with the curve `c` of the monitor.

* **The light is the same.** The monitor shows `M c(c⁻¹(M⁻¹ S l)) = S l`.
* **Nothing is cut off.** Each row of `M⁻¹ S` sums to 1, because `M⁻¹ S (1, 1, 1) = M⁻¹ white = (1, 1, 1)`. And no entry is negative: a column holds the shares of red, green and blue of the monitor in one primary of sRGB, and these are negative only if it lies outside of the
  triangle of the monitor. Those of P3, Rec. 2020 and Adobe RGB hold the one of sRGB, the last one shares red and blue with it. So every value of `m` is a mean of values between 0 and 1, and is one itself.
* **Grey stays grey**, since `l = (g, g, g)` gives `m = (g, g, g)`. ∎

What remains is rounding to the 256 steps of the window. `ColorSpaceTest` checks sums, signs and the same light, and the matrices of the standards.

## 12. No sky where the terrain will be

A pack paints the sky first, over the whole picture and often with one of its longest shaders. The terrain then covers most of it. If the terrain draws its depth first anyway (`docs/PROOF.md`, lemma 10), it can do so before the sky, and `SkyBehindTerrain` leaves out
the pixels that already have a depth in front of the far end: `GL_EXT_depth_bounds_test` lets only those through that still hold exactly 1. `gl_FragCoord.z` stays what it was, so the rest of the sky is the same.

Let `Q` be the pixels with a depth below 1 after this first pass and `S` the color buffers that the programs of the sky draw into, always with the first one. *The picture after the opaque terrain is the same as without `SkyBehindTerrain`*, because of these conditions:

* **All of it is covered.** The depth of a pixel in `Q` is that of an opaque face, whose layer draws the pixel again with the same depth (lemma 10). Each program of these layers draws into all of `S`, writes all of its outputs and does not blend
  there. So whatever the sky would have left in `S` is gone, and outside of `S` it left nothing.
* **Nobody looked.** Between the first depth and the last color no program reads a buffer of `S` or the depth: not the sky, not the terrain, not the opaque terrain and the boxes of Distant
  Horizons, except for what 18 adds. Its water comes behind all of that and may look at anything. There is no `prepare` program.
* **The shadow can come first.** It is usually drawn behind the horizon, with `SkyBehindTerrain` before it. The programs of the shadow and those that follow it do not read `S` or the depth, so the horizon makes no difference to them. Those of the sky sample
  no shadow map, use no image and have no storage buffers of the pack, so the shadow makes none to the horizon. Neither draws into what the other one does.
* **The depth is that of the usual place.** Everything the depth programs read is the same before the sky as behind it: they have no uniform for the fog, which changes in between, no storage buffers of the pack, no use for an image even if one is
  declared, and sample only what `TextureUnits.isSteady` names. These are the textures of the blocks, the light, the noise and the shadow maps, which are finished by then. Drivers list the shadow maps even where only the lost colors needed them. All values
  that belong to the picture are calculated once (1). `Engine` compares the matrices and the place of the camera with those that the colors are drawn with.
* **Nothing gets in between.** What writes a depth before the terrain could hide it and be seen together with the sky behind. Neither Minecraft nor a pack does that. `SkyBehindTerrain` looks at every draw up to the terrain, those of other mods
  included, and stays off for good if one of them writes a depth or reads something of the above. It only starts after a whole picture without any. ∎

Everything of this but the last point is known once the pack is linked. `-Dduel.proof=true` paints all of `S` in `Q` with a color that no program writes, right before the terrain gets its own, and counts how much of it is left behind it. It has to be 0.

## 13. Numbers that stand still

Some uniforms stay the same for minutes: whether it rains, whether the eyes are under water, the size of the window. `ConstantUniforms` makes the programs that work on the whole screen once more with these numbers written down, `const float rainStrength = 0.0;`
instead of `uniform float rainStrength;`. The driver then leaves out what they switch off.

*Both programs compute the same.* A uniform cannot be written to and has one value during a draw, just like a constant. With the same value every expression has the same value too, so every branch goes the same way.

* **The same value.** `Shader.withConstants` writes each number with as many digits as it takes to read back exactly the same one. Whole numbers and booleans become what `LinkedProgram` hands over for them. What is not finite stays a uniform.
* **Never the wrong one.** `ConstantUniforms.next` compares all of these numbers bit by bit with the written ones, once per picture and before the first program runs. If a single one differs, the usual programs draw this very picture. They stay until the numbers
  are the written ones again, or others have stood still for five seconds and got programs of their own. A uniform that belongs to the picture has one value for all of it (1).
* **Nothing else changes.** Textures, images and all other uniforms are those of the usual program. If the driver refuses one with constants, the usual one goes on.
* **Only for the whole screen.** Compilers may round differently once they know a number, in the last bit of a color. For things in the world that could be the last bit of a depth, and two programs that draw the same surface would
  no longer meet. So these keep their uniforms. ∎

`StableValuesTest` checks with random numbers that the written ones only count while they are the current ones, `ShaderTest` that they are exact, and `RealPackTest` compiles them.

## 14. A pack gets ready beside the game

`PendingPack` reads and translates a pack on other threads while the game goes on, lets the driver have the programs in small portions, and only `Pipeline.create` happens in one go on the thread that draws. `Preparation` does the first two for packs that nobody has
chosen yet and only keeps what the driver makes of them.

*The picture is the same as if everything had happened at once.* The constructor of `Pipeline` calls no OpenGL and changes nothing outside of the pipeline. What comes out depends on

1. the files of the pack and its options, both read once at the beginning,
2. the macros and whether Distant Horizons draws, asked on the thread that draws before it starts,
3. the shaders of the game with their vertex formats, and whether the terrain takes part,
4. the numbers of the blocks, which come from the registries and the tags.

If the first or the second changes, `reload` or `update` lets go of the pack on its way and begins again. The same goes for the third, because `forget` is called before the game loads its shaders. The registries are closed before the first picture. Tags may change with every
world, so `PackIds.refresh` reads them again before each picture and orders new meshes if a number differs. So whatever is on the screen was made from what holds at that moment. ∎

*Nothing unfinished is drawn.* `isLoading` is true from the moment the old pack is let go until `create` has returned, and as long as it is, no world is drawn at all. A program that the driver refuses ends the pack before `create`. ∎

*A program from the preparation is the right one.* It lies under the hash of everything that decides about it (5). If anything has changed since, the name is another one, and the program is compiled as if nobody had prepared anything. ∎

*It gets in nobody's way.* `Preparation.advance` is only called without a world, without a server of our own and while no connection is being made. What the driver has begun by then it finishes, and those are sixteen programs at most.

## 15. Far water has one side

Iris asks Distant Horizons for both sides of far water. Distant Horizons 3.4 turns the culling of back faces on again right after asking its listeners, but only where Iris is installed
(`GlDhTerrainShaderProgram.render`). So the picture that a pack is made for has never had them. Without Iris they stayed, and the pack worked out light and reflections for them as well. `DistantHorizons` leaves
the culling as Distant Horizons sets it before the listeners, which is the same state that Iris ends up with, for terrain, water and the shadow.

## 16. Smaller sizes that nobody looks at

With `const bool colortex0MipmapEnabled = true;` a program asks for all smaller sizes of a buffer before it runs. Often it does not need them any more, because the option they were meant for is off. The sizes from one request count until the next
one for the same texture. `UnusedMipmaps` leaves a request out if both hold:

* No program that reads this texture in between, in the order of the picture, looks at it through the filter at another size than the full one. A read of the full size for certain is `texelFetch` or `textureLod` with a plain `0` as the
  size, `textureGather` and `textureSize`. Everything else counts as a look at smaller sizes, also if the name of the buffer is handed to a function of the pack.
* No program of the pack at all could look at smaller sizes of this buffer without the filter: `texelFetch` with anything but a plain `0`, or a function of the pack.

When the picture ends, `Buffers.resetFilters` sets all filters back to the full size, so the first kind of reader sees no smaller size from an earlier picture. The second kind would, and then nothing is left out. With the size `0` the hardware reads the full
size with the filter for enlarging, or with the one for shrinking at its largest size, which are the same here. ∎

`UnusedMipmapsTest` runs random packs both ways with numbers instead of pixels and compares everything that any program reads. Complementary asks four times per picture and needs two of them.

## 17. Shadows of mobs end earlier

A pack can say how far away entities still throw a shadow: `const float entityShadowDistanceMul`, as a part of the distance of the terrain, which is `shadowDistance` times `shadowDistanceRenderMul`. Call it `r`. Complementary asks for an eighth
of 192 blocks. `Shadow.entityRange` is the box of `r` blocks around the camera along each axis, and an entity stays off the map if its own box does not touch that.

*Nothing inside of the distance is missing.* Whether a pack means a ball, a cylinder or a box of `r` blocks, each of them lies in this box. So whatever has a part in there touches the box and is on the map with everything it has. Without a limit for the
terrain, or with the factor 1, the box is endless. The same goes for entities that the game never leaves out (`noCulling`). ∎

Block entities keep the distance of the terrain, as the documentation of the constant only speaks of entities.

## 18. No colors for far terrain where the near one will be

With a pack, Distant Horizons draws its terrain before Minecraft's. Behind a hill nobody sees it, but the pack has worked out light and shadow for each of those pixels. The depth of the near terrain is often there already since before the sky (12). Then
`DistantInputs.opaqueTerrain` runs the program of the pack in one of two copies. In a pixel that the near terrain covers, all of its colors are written over with 0 right after the main() of the pack. The driver sees that and leaves out everything that was only
worked out for them.

Let `Q` be the pixels with a near depth below 1 and `F` the color buffers that `dh_terrain` draws into. *The picture after the opaque terrain is the same*, because:

* **The far depth is the same.** Both copies run the whole main() of the pack, so they throw away the same pixels, write the same depth and store the same things. Only colors differ. The far depth has a texture of its own, which the pack may read later.
* **The colors outside of `Q` are the same.** There it is the program of the pack. `iris_isBehindNear` gives the same answer for all four pixels that the graphics card works on together, and only says yes if all of them are in `Q`. So the pixels that
  tell each other how a value changes always run the same copy, and textures are read at the same size as before.
* **The colors in `Q` are lost anyway.** The near terrain draws into all of `F` there without blending (12, *all of it is covered*). `SkyBehindTerrain` checks it for `F` like for the sky: every opaque layer covers `F`, and no program reads a buffer of it
  before the near terrain is done. ∎

If the depth is not there yet, because all at once was faster, `iris_IsNearDrawn` is false and the far terrain gets all of its colors. The choice between the two ways (`Trial`) counts the time from before the sky to the end of the opaque terrain, so it
includes what is saved here.

`SkyBehindTerrainTest` draws random packs both ways. `-Dduel.proof=true` paints `F` in `Q` as well and counts what is left of it, and `-Dduel.twin=covered` compares pictures with and without.

## 19. What is the same for all corners is worked out for each pixel

Many packs find the direction of the sun in the vertex shader and hand it on as `flat`, so that every pixel has it for free. For a rectangle over the whole screen that is right. Terrain often has triangles as small as a pixel, and the graphics card
stores what is handed on for each of them. `SteadyValues` moves such a value into the fragment shader of terrain, near and far.

*It is the same value.* Let `v` be handed on. It moves only if all of this holds, otherwise it stays:

* **There is one definition.** In the whole vertex shader exactly one statement writes to `v` or a part of it, it reads `v = e;`, and it stands in main() outside of every other brace, condition and loop. So wherever main() ends, `v` is `e`. Where a function
  has `out` parameters, a `v` as a whole argument counts as written.
* **`e` knows nothing about the corner.** It is made only of uniforms that are no textures, constants, functions of GLSL without side effects, variables with one definition in the same sense that stands before, and functions of the pack made only of the same.
  Attributes, `gl_VertexID` and everything else with `gl_` stop it.
* **The names mean the same.** What comes along gets names of its own. A uniform keeps its name, and stops it if the fragment shader means something else by it. Uniforms are shared by all stages of a program.

`flat` hands on the value of one corner without changing it, and all corners have `e`. So before and after, the pixel sees `e` for the same uniforms. ∎

GLSL only promises that two shaders calculate the same bits if they say so, so `e` may differ in its last bit between the stages. For numbers around 1 that is 1/8388608, while a step of the picture is 1/255.

`SteadyValuesTest` checks what moves and what stays, `RealPackTest` compiles whole packs with it.

## 20. Other options, the same meshes

When an option of a pack changes, the whole pack is translated again. It gets its programs beside the game (14) while the old ones go on drawing. Between two pictures the new ones take over. Until now everything around the player had to be built again
after that, although most options only change colors. `Engine.keepsUp` keeps the meshes if it can.

*They are the ones that would be built.* A mesh is made of the blocks and their models, which no pack touches, and of what `TerrainPasses` answers about them: the number and the layer of each block state, whether it darkens the sides itself, where the
ambient occlusion belongs and how strong it is (`MeshStyle`). `Terrain.needsMeshesOf` compares all of these answers, for every block state there is. It also compares `everyShadow`, which decides which sections are built at all. If one of them differs, there is
a new engine as before. The way a mesh lies in memory is the same for all packs. ∎

*Nothing is left out by mistake.* How far the old programs moved the corners says nothing about the new ones. So `CornerFeedback` starts from the beginning, as with a new engine, and lemma 8 of [PROOF.md](../PROOF.md) holds from the first picture on.

*The picture goes on.* Many packs mix a picture with the last one, or work on their sky a bit at a time. `Pipeline.continueFrom` therefore hands everything over that the pack keeps from one picture to the next: buffers that it does not clear, images and
storage buffers, clocks and smoothed values, each if the new version asks for exactly the same one. The first new picture then finds what it would have found with the old programs. Whatever has another size or format begins empty, as it does when a pack is
chosen. ∎

## 21. Sliders without waiting

Who moves a slider of a pack wants to see what it does. On such a page a second version of the pack gets ready in which these options are uniforms (`LiveOptions`), and it takes over with the first change. After that a new value only has to be handed to the
graphics card.

*It is the program that the pack would have with the new value*, as far as it can be read:

* **The same branches.** The preprocessor decides each condition with a live option by its value of now, and writes down the condition and the answer. A new value is only taken if all of them would be answered the same way. Otherwise the pack is translated
  again (20).
* **The same places.** What is left of the option after that stands in expressions, where a uniform of the same type and value means the same. A `const` that is made of it loses this word, and so does each that is made of that one. The value is the same, it is
  only worked out for each pixel. Where GLSL wants a constant, behind `case` and `layout` and between brackets, the option is written down as always. The same goes for a constant that Damascium looks for by its name, such as `sunPathRotation`, and for an
  option that a .properties file mentions, or that belongs to a profile which turns programs off.

The driver may round differently when it does not know a number in advance. So this is only for as long as the page is open: afterwards the pack goes back to programs with all values written down, which are the ones that everything else in here is about.
