# The options that cost quality change nothing while they are off

`Preset` lists them with the values of a new installation (`PresetTest.aNewInstallationLooksLikeMinecraft`). With these, every hook hands on what it got:

| Option | Hook | with the default |
| --- | --- | --- |
| `shaderResolution` 100 | `SmallWorld.begin` | returns before anything is bound, `target()` stays null, so everybody gets Minecraft's own target. The same without a shader pack |
| the same | `PostChainMixin` | an effect takes the size it is given instead of the one of the window. Minecraft always gives it the one of the window |
| `leafDistance` 33 | `Foliage` | no column is filled (`FoliageTest.nothingIsFilledByDefault`), so `Region` hands on the traits it read |
| `nearbyThings` 100 | `EntityMixin`, `BlockEntityRenderDispatcherMixin` | the distance is handed on untouched, and Minecraft's own test decides alone. Players are left out at every value |

With a shorter `leafDistance`, leaves in far columns count as blocks that hide what is behind them, for the search as well. Nothing behind them may be missing where they
do not hide it:

- Only models with a face on all six sides are filled, the rest keep their holes (`Traits.coversAllSides`). Water next to them still sees leaves, as in Minecraft.
- A close section reads its neighbours unfilled. Its faces next to a far column are therefore the ones Minecraft has, and the far column has its own face there,
  because it reads close neighbours unfilled, too.
- A far section leaves out faces next to a far neighbour. When that neighbour comes close, its holes would show the gap, so `Landscape.leavesChanged` also rebuilds the
  sections on all six sides. For the few frames between the first and the last of them a gap can show through a hole, as far away as the option says.
