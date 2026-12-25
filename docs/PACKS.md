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

## Distant land

*Distant land* of Damascium is drawn with the programs that a pack has for Distant Horizons: `dh_terrain`, `dh_water` and `dh_shadow`, with the same uniforms and materials. A pack does not need to know who draws.
