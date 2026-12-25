# Light, air and wind without a shader pack: why nothing vanishes and nobody sees more

All of it is off in a new installation. What is off is not in the programs (`Mood.parts` is 0, `Mood.defines` is empty), so the picture is the one of [quality.md](quality.md) to the bit.

## 1. Wind

**Lemma 1 (no corner goes farther than the culling allows).** The culling draws a section or a face only if its box can be seen. A corner that the wind moves has to stay in a box
that was made wider by `Swaying.reach`, and a face may only turn by `Swaying.tilt`.

*Plants.* `bent` is a gust of at most 0.7 + 0.3 = 1 times the sum of two vectors. The first has the direction (0.8, 0.6) and at most the length 0.35 + 0.65 = 1, the second has the
direction (−0.6, 0.8) and at most the length 0.25. They stand at a right angle, so the sum is no longer than √(1 + 0.25²) < 1.031 = `MOST_BENT`. Only the upper corners of a plant
move, those of the upper half of a tall one by 1.5 times as much.

*Leaves.* `trembling` is half a gust times three sines, the second of them times 0.6: at most 0.5 · √(1 + 0.36 + 1) < 0.769 = `MOST_TREMBLING`.

*Turning.* Two corners one block apart see waves that differ by at most the steepness of the sines times that block. The sum for the leaves stays below 0.63 (`STEEPEST_TREMBLING`),
and a face whose corners move by at most c along its normal over one block turns by at most c per part along it, which is lemma 41 of [PROOF.md](../PROOF.md) with this number.

`SwayingTest` tries the bounds at random places and times, and that they are not generous by more than a tenth. ∎

**Lemma 2 (no seams).** The waves begin again after 1024 blocks because every factor in them is a whole number of turns per 1024 blocks. Neighbouring sections work with the same place in
the world modulo 1024, so a corner that belongs to two of them moves the same way in both (`SwayingTest.theLandHasNoSeam`). ∎

What you can hit and walk through stays where it is. Plants move by less than a quarter of a block, and beyond 96 blocks nothing moves.

## 2. Sun, shadows of clouds and haze

They multiply the light of a pixel or mix it with the color of the air. None of them changes depth, the alpha test or which faces are drawn, so nothing appears behind anything else. The haze only
adds to what the fog of Minecraft has already covered, and the light in caves is that of the light map: where the sky does not reach, `ofSky` is 0 and the factor is 1.

## 3. Water

The mirror mixes the color of water with the sky or the northern lights by at most 1, after the ground below was drawn. It never makes water clearer than Minecraft has it, so nobody sees more of what lies
below. The glowing sea shows where something swims, up to 24 places (`Wakes`). It only counts what the client may see anyway: whoever is invisible leaves no trace and carries no light (`Wakes.isStirring`, `Lamps.isSeen`).

## 4. Light in the hand

`Lamps` raises the block light of a pixel as if a torch stood there, for the player who holds one and for others whom the client draws with one in their hands. It is weaker than a torch that was placed. The light of
the world does not change, so mobs still spawn where it is dark.

## 5. Bloom and vivid colors

Bloom adds the light of bright places around them: out² = 1 − (1 − in²)(1 − light) with 0 ≤ light ≤ 1. So in ≤ out ≤ 1: nothing gets darker, and two pixels that differ without it still differ in the same direction.
Vivid colors keep dark pixels as they are (both shares are 0 below 0.05 and 0.12), so nobody sees more in the dark.
