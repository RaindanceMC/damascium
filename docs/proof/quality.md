# The options that cost quality change nothing while they are off

`Preset` lists them with the values of a new installation (`PresetTest.aNewInstallationLooksLikeMinecraft`). With these, every hook hands on what it got:

| Option | Hook | with the default |
| --- | --- | --- |
| `shaderResolution` 100 | `ScaledWorld.begin` | returns before anything is bound, `target()` stays null, so everybody gets Minecraft's own target. The same without a shader pack |
| the same | `PostChainMixin` | an effect takes the size it is given instead of the one of the window. Minecraft always gives it the one of the window |
| `leafDistance` 33 | `Foliage` | no column is filled (`FoliageTest.nothingIsFilledByDefault`), so `Region` hands on the traits it read |
| `nearbyThings` 100 | `EntityMixin`, `BlockEntityRenderDispatcherMixin` | the distance is handed on untouched, and Minecraft's own test decides alone. Players are left out at every value |
| `shadowDistance` 33 | `Shadow`, `Terrain.shadowReach` | the reach is that of the pack, everything else is drawn as before |
| `sky`, `sun`, `moon`, `stars`, `vignette`, `rain`, `rainSplashes` | conditions around Minecraft's own calls | the call happens with the same arguments |
| `fog`, `fogStart` 100 | `FogRendererMixin` | returns before anything is set |
| `skyColors`, `biomeColors` | `ClientLevelMixin`, `BiomeTint` | the color of the biomes is handed on |
| `itemFrames`, `paintings`, `armorStands`, `beaconBeams`, `beaconHeight` 0, `enchantingBooks`, `movingPistons`, `playerNames`, `itemFrameNames` | mixins of the renderers | Minecraft's own code decides alone |
| `anyParticles`, `breakingBlocks`, `brokenBlocks`, `hiddenParticles` empty | `ParticleEngineMixin` | nothing is canceled |
| `animations`, `movingWater` and the like | `TickerMixin` | every texture ticks |
| `leaves` 0, `rainReach` 0, `calmDebug` off | `ItemBlockRenderTypesMixin`, `LevelRendererMixin`, `DebugScreenOverlayMixin` | what the graphics say, and fresh lines in every picture |
| `christmasChests` 0 | `SheetsMixin` | Minecraft's own answer whether it is Christmas is handed on |
| `entityModels` on | `EntityModelSetMixin` and those next to it | without a pack that has models, `Shapes.active` is false and every model is the one Minecraft baked, see [models.md](models.md) |
| `zoom` on | `GameRendererMixin`, `MouseHandlerMixin` | without the key `Zoom.factor()` is 1, the field of view and the mouse are handed on |
| `lookedAt`, `gearState`, `effectTimes`, `pickedUp`, `tooltipPictures` off | `Readouts`, `ItemStackMixin` | nothing is drawn or remembered |
| photo mode | `CameraMixin`, `GameRendererMixin` | `PhotoCamera.active()` is null as long as its screen is not open. Among others it reaches no farther than Minecraft's view from behind and stops at the same walls |
| `skinDepth`, `bendingCapes`, `lyingItems` off | `PlayerRendererMixin`, `CapeLayerMixin`, `ItemEntityRendererMixin` | the outer layer, the cape and the item are drawn by Minecraft's own call with the same arguments |
| `cloudHeight` −72, `instantSneak` off, `adaptiveSync` off, `framesAhead` 0 | `DimensionSpecialEffectsMixin`, `CameraMixin`, `WindowMixin`, `FrameLimit` | the value of the world, the usual movement, the usual interval, `FramePacing` decides (`docs/PROOF.md`, lemmas 12 and 36) |

With a shorter `leafDistance`, leaves in far columns count as blocks that hide what is behind them, for the search as well. Nothing behind them may be missing where they
do not hide it:

- Only models with a face on all six sides are filled, the rest keep their holes (`BlockTraits.coversAllSides`). Water next to them still sees leaves, as in Minecraft.
- A close section reads its neighbours unfilled. Its faces next to a far column are therefore the ones Minecraft has, and the far column has its own face there,
  because it reads close neighbours unfilled, too.
- A far section leaves out faces next to a far neighbour. When that neighbour comes close, its holes would show the gap, so `Landscape.leavesChanged` also rebuilds the
  sections on all six sides. For the few frames between the first and the last of them a gap can show through a hole, as far away as the option says.

**What stays although it is switched off.** These options are for speed and calm, and must not show or hide anything that decides a fight or a life: the fog in water, lava, powder snow and the Nether, of blindness and darkness stays (`FogRendererMixin`
only touches the fog at the end of the view, which it recognizes by the numbers Minecraft calculates for it). So does the red edge that warns of the world border. Players are never farther away than they are. Rain that is not drawn falls, puts out fires
and can be heard. What a server hides from the debug screen (`reducedDebugInfo`) does not appear in the corner either.

**What our own shader pack trades.** Two of its savings change the picture, and both can be switched off:

- *Reuse of shadows* (`SHADOW_PICTURES`, `KeptShadow`) lets one map of the shadows serve several pictures. Shadows of the terrain stay exact, as `shadowModelView` keeps up with the camera. Those of creatures and of leaves in the wind are up to 30 ms
  behind, never more, however many pictures are chosen. The profile "Beautiful" and those above draw the map in every picture.
- *Shader resolution* below 100 % works out fewer pixels. The pack enlarges them with the pictures before, each of which lay a bit beside the others. Standing still, the edges end up as fine as with all pixels. While something moves they are softer.
  The setting is marked as one that costs quality and is off in a new installation.

Colored light (`COLORED_LIGHT`) only takes the hue from the volume. How bright a place is still comes from the light that Minecraft worked out, so nobody sees farther or less far with it.
