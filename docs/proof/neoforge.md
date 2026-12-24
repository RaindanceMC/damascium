# Why the picture with NeoForge, Create and Distant Horizons is theirs

The engine is the same on both mod loaders. NeoForge changes how Minecraft builds a section in a few places. For each of them: what the rule is, and why the engine keeps it. "NeoForge's way" is
`SectionCompiler.compile` with its patches.

## Models

NeoForge asks a model for its data at a place (`getModelData`), then for its layers (`getRenderTypes`), and then for the quads of every layer.

**N1.** For a model for which `Additions.layer` finds a layer, asking `getQuads(state, side, random)` once gives the same quads in the same layer as NeoForge's way.
`SimpleBakedModel` keeps its lists and ignores place, data and layer, and its layers depend on nothing but the state. `MultiPartBakedModel` and `WeightedBakedModel` only pass questions on: they pick models by state
or by the random number, which gets the same seed before every question. If all models they could pick are of these three classes and have the same single layer, the layer filter lets everything
through. The classes are compared exactly, a subclass may do anything.

**N2.** All other models are drawn by NeoForge's own `ModelBlockRenderer`, with the data of the place and once per layer. Nothing is left to show, except that the data is the same: block entities may only be asked on the
render thread, so `View` takes a snapshot there, with the same call as NeoForge.

## Hidden sides

`Block.shouldRenderFace` has one more question in it: a neighbour may hide a side with `hidesNeighborFace`.

**N3.** `FaceOcclusion` gives the same answer. The method of the interface always says no. Blocks whose class overrides it are marked, and next to them the engine asks `Block.shouldRenderFace` itself. Between two full blocks it does not
have to: there the side is hidden either way.

**N4.** `HiddenLiquids` leaves out only liquids without a visible side. NeoForge asks the neighbour with `shouldHideAdjacentFluidFace`, and the method of the interface says yes exactly for the same liquid, like Minecraft. Blocks that override
it, and liquids whose extension draws them (`renderFluid`), do not take part and are always drawn.

## Light

**N5.** NeoForge repairs MC-43968 in smooth light: whether a corner is dark depends on the blocks beside the side instead of those one further out, and at two of four corners another block counts. `Additions.FIXED_CORNERS` switches `BlockMesher`
to that rule. It is a constant, so nobody pays for the question.

**N6.** Quads may bring their own light and transparency, or refuse smooth light. The first two are looked for once per quad (`Additions.isSpecial`), and such quads take the long way, where both are applied like in
`IVertexConsumerExtension`. The third is asked per quad.

**N7.** Blocks whose light depends on the place (`hasDynamicLightEmission`) never use the numbers kept per state.

## What does not belong to a block

`AddSectionGeometryEvent` runs for every section that is built, also for those of nothing but air. `RenderLevelStageEvent` is sent after each layer with the state of that layer set, and block entities out of view by their own box
are left out like Minecraft does it. Other mods that hook into the same methods of `LevelRenderer` run before the engine ends them, and `allChanged` always reaches its end.

## Flywheel

With Flywheel some block entities have two pictures: one of Minecraft's renderer and one of Flywheel's instances. Flywheel decides in `SectionCompiler.handleBlockEntity`, which the engine does not call. `FlywheelVisuals`
asks the same method of Flywheel at the same moment, so every block entity is drawn by exactly the one who would draw it in Minecraft.

Flywheel draws with its own shaders into Minecraft's target, which a pack overwrites at the end. With Iris both of its backends step back once `isShaderPackInUse` says yes, and Minecraft's renderers draw everything. `FlywheelMixin`
gives the same answer for the packs drawn here. Flywheel asks whenever the world is loaded again, and turning a pack on or off, also after an error, does that with the new answer already in place.

## Distant Horizons

It draws its own picture before the terrain, and later fades Minecraft's picture into its own by the depth of every pixel, once after the opaque terrain and once after the water. The engine draws into Minecraft's own target with
Minecraft's projection and fog, and the fog that Distant Horizons switches off stays off because it is read from the same place.

**N8 (NeoForge).** Distant Horizons waits at the start of `renderSectionLayer`: before the first layer, at `cutout` and at `tripwire`. Its hooks run before the engine takes over. At each of these moments the target holds what it
would hold in Minecraft. The first one comes before anything is drawn. At the start of `cutout`, solid and mipped terrain have to be there, but no plants yet: they would be faded twice. So with Distant Horizons `ComputeRenderer` keeps the last
opaque layer back until its own turn (`TerrainRenderer.FIRST_DEFERRED`). It draws the same two lists, of which nothing changes in between. The visibility test before it knows less depth then, and less depth can only make more quads visible. At the start
of `tripwire` everything else has been drawn in both cases.

**N9 (Fabric).** There it waits for three events of Fabric API: after `setupRender`, after the entities and after the water. The first one is sent at the end of `setupRender`, so that method has to reach its end. The engine does its work
at the start and lets the rest run. The rest only searches for Minecraft's own sections, and there are none: `ViewArea.repositionCamera` is left out, and the search is skipped the way Minecraft skips it for a captured frustum. At the
other two moments all opaque layers, or everything, have been drawn, as in Minecraft.

## Shader packs

**N10.** Packs want all particles where Minecraft draws them. NeoForge draws the solid ones before the water already, so with a pack this call is left out and the later one draws all of them. Without a pack NeoForge's order stays.

## Biomes

Mods change rain and temperature of a biome on NeoForge without touching the field, so `Additions.climate` asks the getter. NeoForge redirects every access to four such fields while the game starts and stops it if one of them is not
private. The build does not open them, so using one of them outside of `platform` does not compile.

## What checks this

`-Ddamascium.minecraftsWay=true` sends every block through NeoForge's own code. `tools/duel.sh` with `-Dduel.meshes=true` writes a fingerprint of every mesh, and both ways have to give the same ones.

`TargetsTest` in `neoforge/` looks up every place the mixins wait for in NeoForge's classes, so a hook that only exists on Fabric fails the build instead of the start of the game.
