# For authors of shader packs

Damascium reads packs as Iris does: the same files, options, uniforms and buffers. A pack that runs with Iris should run here without a change. If it does not, please open an issue.

On top of that there are a few things that only Damascium knows. They make a pack faster, and others ignore them. Whether Damascium is there tells `IS_DAMASCIUM`, both in shaders and in `shaders.properties`:

```properties
#ifdef IS_DAMASCIUM
damascium.shift = shiftX shiftY
#endif
```

## How far the picture is shifted

Smooth edges over time need a picture that lies a bit beside its place, each time a bit differently. Most packs do that at the end of each vertex shader:

```glsl
gl_Position.xy += vec2(shiftX, shiftY) * gl_Position.w;
```

Damascium leaves out every face that covers no pixel. If it does not know where the pixels are, it has to keep all that could cover one, which are a lot of faces far away. So calculate the shift in `shaders.properties` and tell the names of both uniforms:

```properties
uniform.float.shiftX = (frac(0.5 + fmod(frameCounter, 16) * 0.7548776662) * 2 - 1) / viewWidth
uniform.float.shiftY = (frac(0.5 + fmod(frameCounter, 16) * 0.5698402910) * 2 - 1) / viewHeight
damascium.shift = shiftX shiftY
```

Leaves, plants and water may still move in any way. Damascium watches where the corners go.

## A picture with fewer pixels than the window

Players choose *Shader resolution*. Usually Damascium enlarges the finished picture. A pack that mixes several pictures anyway can do it better, because it knows where each pixel was:

```properties
damascium.enlarged = colortex3 colortex10
```

These buffers then have the size of the window, or the part of it that `size.buffer` says, and so has what `final` draws into. All others stay small. `uniform float resolutionScale` is the length of a side compared to the window, for example 0.67. It is 0 if nobody sets it, so elsewhere.

## Shadows for several pictures

```properties
damascium.shadowPictures = 2
```

The map of the shadows then serves up to that many pictures in a row, but never for more than 30 ms, two blocks of way or a visible turn of the sun. `shadowModelView` always is the one that fits the map.

## The blocks around the player

Colored light and rays need to know which block is where. Packs write that into an image while they draw the shadow map, every block in every picture. Damascium can do it instead, and only writes what has changed:

```properties
image.voxels = blocksAround RED_INTEGER R16UI UNSIGNED_SHORT false false 128 128 128
image.wakes = none RED_INTEGER R8UI UNSIGNED_BYTE false false 16 16 16
damascium.voxels = voxels wakes
```

The first image has a place for each block, the second one for each 8 x 8 x 8 blocks, with a 1 where something is new. Clear it once you have seen it. Both begin anew behind their end: a block is at its position modulo the size, so nothing moves when the player does.

What stands there:

| Number | Block |
|---|---|
| 0 | air, or something small |
| 1 | a full one that lets no light through |
| 2 | fills a part of its place |
| 3 | full and clear |
| 4 | water |
| 5 | leaves |
| 100 to 4095 | its number in `block.properties` if it glows, and its light divided by two in the three bits above |
| from 32768 on | glows without a number there: its color, 5 bits each for red, green and blue |

Water, leaves and glass are what has the numbers 5, 3 and 6 in `block.properties`. Glass may have hundreds in front of its 6, a color for example.

For rays there may be up to three more names: the color of each block (`R32UI`), the number of its look (`R16UI`), and the looks themselves (`RGBA16UI`, two sides). `lib/worldmirror.glsl` of our own pack shows how to read them.

## Sliders that show at once

While the settings of a pack are open, each of its options with numbers on that page is a uniform, so the picture follows the slider. Nothing has to be done for it, and `realtime.properties` is not needed. Afterwards the number is a constant again, because that is faster.

An option has to stay a constant if the size of an array depends on it, a `case`, a `layout` or a setting like `const float sunPathRotation`, or if it stands anywhere in `shaders.properties` apart from the menu. A step that turns the outcome of an `#if` around needs other programs too. The old picture then stays until they are ready.

## What has fallen into the water

```glsl
uniform mat4 damasciumRings0;
uniform mat4 damasciumRings1;
```

Each column stands for something that has just fallen in, a seed as well as a horse: how far away that was along x and z from the camera, how many seconds ago, and how hard, from 0.4 to 1.5. If the last number is 0, there is nothing. There are eight at most, each for six seconds. Whoever is invisible is left out, so that no pack gives anybody away.

## Text

Names above heads and text displays come with `gbuffers_text`, and with `gbuffers_text_see_through` where they show through walls. That second one draws first, without a depth: a dark area and faint letters. A pack that gives light afterwards can leave the light of the wall as it is and only change the color. Without them it is `gbuffers_entities_translucent` for both. The letters on signs belong to `gbuffers_block_translucent`.

## Capes

With *Capes bend like cloth* a cape has folds. Every corner of one of its faces gets the same normal, because many packs take that of one corner for a whole triangle. A pack whose `gbuffers_entities` blends the normal between the corners, without `flat`, can ask for one per corner. The folds are soft then:

```properties
damascium.smoothNormals = true
```

## Distant land

*Distant land* of Damascium is drawn with the programs that a pack has for Distant Horizons: `dh_terrain`, `dh_water` and `dh_shadow`, with the same uniforms and materials. A pack does not need to know who draws. In clear air `fogStart` and `fogEnd` are out of sight then, as with Distant Horizons: the fog is up to the pack.

`gl_Color` in `dh_water` is the color of the biome times the mean of the texture of water, as with Distant Horizons. A pack that leaves out the texture nearby, or has a gray of its own for it, gets water that is too dark that way. This takes the texture out:

```properties
damascium.plainWater = true
```

Unlike Distant Horizons, this also draws grass and flowers. They use `dh_terrain` with `DH_BLOCK_LEAVES`, because light shines through leaves in most packs. If leaves have a color of their own in a pack, it can ask for another `dhMaterialId`, best one that nothing else has. `gl_MultiTexCoord0.y` is 0 at the tips of the blades then, and 1 at the ground:

```properties
damascium.farPlants = 16
```

A pack without `dh_terrain` draws it with `gbuffers_terrain`, `gbuffers_water` and `shadow`, as if the render distance were that large. `DISTANT_HORIZONS` is not defined for it. `far` is where distant land ends then, and `depthtex0` and `depthtex1` have it in them, so fog and reflections work as they do nearby. `mc_Entity` and the other attributes are those of the block, but the texture is one plain color and `gl_Color` has the rest. A pack without any program for blocks, because it only changes the finished picture, gets them in `colortex0` as Minecraft draws them, near and far. All of that does not work for packs that write into images or buffers of their own while they draw blocks. They get distant land without shaders. If only `shadow` does that, distant land throws no shadow.

## Where the colors of our own sky come from

`textures/sky.bin` of the pack inside the mod holds the light of the sky, 24 × 24 × 24 values, over three things: the distance from the sun
(0° to 180°, denser near it), the height above the horizon (−10° to 90°, denser at the horizon) and the height of the sun (−90° to 90°,
denser around sunrise and sunset). What is stored is the square root of the light, so that dark skies have small steps as well.

The values are fitted to pictures: fifteen times of the day, three directions each, with clouds and northern lights off. A smooth surface
through all of their pixels undoes our own tone curve, and the pack puts the curve back on. The goal was the look people know from
Complementary Reimagined. Nothing of its code or files is in here, only what a camera sees.
