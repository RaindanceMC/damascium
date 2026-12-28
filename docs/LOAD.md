# What each setting costs

If you point at a setting, bars show how good the picture gets with that value and how much work it is. The work is measured. `tools/duel.sh prices damascium -Dduel.show=true -Dduel.prices=true` stands still in a jungle with 12 chunks at 1920 × 1080 on a
Quadro T1000 and gives every value three turns, with `PACK=` once more for the two settings that only shader packs have. The best of the three counts, because whatever else a computer does only ever adds to it. `tools/prices.py --doc` makes the table below.

The bars say how much longer a picture takes than with the cheapest value of the same setting:

| Longer by | Bars |
|---|---:|
| less than 2 % | 1 |
| 2 % or more | 2 |
| 8 % or more | 3 |
| 20 % or more | 4 |
| 50 % or more | 5 |

What is switched off has none. For things like item frames there are many in the picture: 100 frames, 40 paintings, 40 armor stands, 40 enchanting tables, 6 beacons, 80 animals.

Some have bars that are not measured this way:

- **Render distance.** Each step from 2 to 128 chunks costs more than the last, so nearly all of them would have five bars. They get one more each time the distance doubles: from 8, 16, 32 and 64 chunks on.
- **Simulation distance.** It changes nothing about the picture. The server has to run that many chunks, and what they cost depends on what lives there, so the bars follow the number of chunks.
- **Mob distance and the frame rate limit.** The work grows with the number itself.
- **Mipmaps, where the fog begins, the height of beacon beams.** One bar, as they only choose what is drawn and not how much.

## The living world

`tools/duel.sh prices damascium -Dduel.show=true -Dduel.prices=living` builds a small world that has something for every effect, and stands where most of it can be seen. `tools/prices.py --living` makes the table. Nothing happens in every frame except drawing, the rest is done in the 20 ticks of each second, so the table also says what a tick takes. The effects never get more than 500 µs of a tick on average. If they need more, fewer particles appear, whatever the settings say.

What only happens now and then has one bar without being measured: splashes when something falls into water, bow waves, pieces of blocks and mobs, doors, items on the ground.

What is off can take a bit longer than what is on: the drops of `gustyRain` are drawn faster than the rain of Minecraft, and the rest is what two measurements of the same picture differ by. `portalMotes` is from a later run than the others. The column shows the middle picture, which can jump by some percent where pictures have two usual lengths, as they do in rain. So look at the mean in the log as well before you believe a difference.

| Setting | Value | Picture in ms | More | Tick in µs | Bars |
|---|---|---:|---:|---:|---:|
| living | NONE | 0.424 | 0.0 % | 0 | 1 |
| living | SOME | 0.429 | 1.2 % | 142 | 1 |
| living | ALL | 0.434 | 2.4 % | 236 | 2 |
| fallingLeaves | 0 | 0.397 | 3.4 % | 0 | 2 |
| fallingLeaves | 100 | 0.384 | 0.0 % | 52 | 1 |
| fireflies | 0 | 0.417 | 0.0 % | 0 | 1 |
| fireflies | 100 | 0.417 | 0.0 % | 27 | 1 |
| pollen | false | 0.436 | 0.0 % | 0 | 1 |
| pollen | true | 0.438 | 0.5 % | 26 | 1 |
| driftingSand | false | 0.364 | 0.3 % | 0 | 1 |
| driftingSand | true | 0.363 | 0.0 % | 82 | 1 |
| fireSparks | false | 0.392 | 0.0 % | 0 | 1 |
| fireSparks | true | 0.396 | 1.0 % | 30 | 1 |
| gustyRain | false | 0.472 | 7.0 % | 0 | 2 |
| gustyRain | true | 0.441 | 0.0 % | 258 | 1 |
| roofDrops | false | 0.471 | 0.0 % | 0 | 1 |
| roofDrops | true | 0.474 | 0.6 % | 55 | 1 |
| fineSplashes | false | 0.473 | 0.0 % | 0 | 1 |
| fineSplashes | true | 0.474 | 0.2 % | 65 | 1 |
| waterfallMist | false | 0.389 | 0.0 % | 0 | 1 |
| waterfallMist | true | 0.391 | 0.5 % | 58 | 1 |
| swayingLanterns | false | 0.373 | 0.0 % | 0 | 1 |
| swayingLanterns | true | 0.374 | 0.3 % | 24 | 1 |
| moths | false | 0.418 | 0.2 % | 0 | 1 |
| moths | true | 0.417 | 0.0 % | 19 | 1 |
| caveDust | false | 0.438 | 2.1 % | 0 | 2 |
| caveDust | true | 0.429 | 0.0 % | 22 | 1 |
| lavaBubbles | false | 0.425 | 0.2 % | 0 | 1 |
| lavaBubbles | true | 0.424 | 0.0 % | 25 | 1 |
| oreGlints | false | 0.435 | 0.2 % | 0 | 1 |
| oreGlints | true | 0.434 | 0.0 % | 22 | 1 |
| portalMotes | false | 0.492 | 0.0 % | 0 | 1 |
| portalMotes | true | 0.495 | 0.6 % | 32 | 1 |

## Night eyes, camera, low health and crosshair

`tools/duel.sh prices damascium -Dduel.show=true -Dduel.prices=comfort -Dduel.rounds=12` stands still in the jungle, for `lowHealth` with two and a half hearts. The machine was busy with other things, so the best of twelve rounds counts, and differences of a few percent are chance.

`lowHealth` comes from a run with three rounds, as its twelve did not agree: the best of them says nothing, their middle 20 %. It is about 0.1 ms in each picture, and only below six hearts. `cameraLean` was measured while turning and could not be told apart from nothing, so it has one bar like `softLanding`, which only moves for half a second. Before `idleBreath` moved in tiny steps it took 29 % longer, because each picture was a new view and everything that hides had to be found again.

| Setting | Value | Picture in ms | More | Bars |
|---|---|---:|---:|---:|
| nightEyes | 0 | 0.576 | 0.0 % | 1 |
| nightEyes | 60 | 0.576 | 0.0 % | 1 |
| idleBreath | 0 | 0.615 | 0.0 % | 1 |
| idleBreath | 100 | 0.633 | 2.9 % | 2 |
| lowHealth | 0 | 1.054 | 0.0 % | 1 |
| lowHealth | 50 | 1.201 | 13.9 % | 3 |
| lowHealth | 100 | 1.228 | 16.5 % | 3 |
| crosshair | 1 | 0.587 | 0.0 % | 1 |
| crosshair | 5 | 0.596 | 1.5 % | 1 |

## Light, air and wind without a shader pack

`tools/duel.sh prices damascium -Dduel.prices=atmosphere` at a coast, 8 chunks, 1080p. Each effect was turned on by itself. They share most of their work: all of them together take 0.98 ms, not the sum of the single ones.

| Setting | Value | Picture in ms | More |
|---|---|---:|---:|
| Atmosphere | Minecraft | 0.792 | 0 % |
| Atmosphere | Soft | 1.557 | 97 % |
| Atmosphere | Full | 1.770 | 124 % |
| Sunlight | 100 | 1.076 | 36 % |
| Cloud shadows | 100 | 1.082 | 37 % |
| Haze in the sun | 100 | 1.126 | 43 % |
| Reflections on water | 100 | 1.079 | 37 % |
| Wind in plants | 100 | 1.126 | 43 % |
| Bloom | 100 | 1.044 | 33 % |
| Vivid colors | 100 | 0.889 | 13 % |
| Moving light | everything | 0.799 | 0.5 % |
| Northern lights | everywhere | 1.112 | 40 % |
| Glowing sea | 100 | 1.092 | 38 % |

Grass up to a few chunks only instead of everywhere saved 1.4 % at that place, so it always has one bar.

## Shapes of blocks

`tools/duel.sh prices damascium -Dduel.show=true -Dduel.prices=looks` stands in the jungle, 8 chunks, 1080p, this time on an RTX 2000 Ada. *Bushy leaves* take 0.41 → 0.61 ms there, and hardly any place has more leaves. Crops, petals, wool and redstone signs only cost something where such blocks are, and in the jungle there are none: their times did not move.

## The times

| Setting | Value | Picture in ms | More | Bars |
|---|---|---:|---:|---:|
| renderDistance | 2 | 0.437 | 0.0 % |  |
| renderDistance | 4 | 0.530 | 21.3 % |  |
| renderDistance | 8 | 0.640 | 46.5 % |  |
| renderDistance | 12 | 0.798 | 82.6 % |  |
| renderDistance | 16 | 0.956 | 118.8 % |  |
| simulationDistance | 5 | 0.801 | 0.8 % |  |
| simulationDistance | 8 | 0.795 | 0.0 % |  |
| simulationDistance | 12 | 0.812 | 2.1 % |  |
| simulationDistance | 16 | 0.797 | 0.3 % |  |
| renderer | true | 0.794 | 0.0 % | 1 |
| renderer | false | 2.733 | 244.2 % | 5 |
| clouds | OFF | 0.791 | 0.0 % | 1 |
| clouds | FAST | 0.792 | 0.1 % | 1 |
| clouds | FANCY | 0.797 | 0.8 % | 1 |
| graphics | fast | 0.620 | 0.0 % | 1 |
| graphics | fancy | 0.799 | 28.9 % | 4 |
| graphics | fabulous | 2.035 | 228.2 % | 5 |
| leaves | 1 | 0.622 | 0.0 % | 1 |
| leaves | 2 | 0.801 | 28.8 % | 4 |
| smoothLight | false | 0.804 | 0.0 % | 1 |
| smoothLight | true | 0.810 | 0.7 % | 1 |
| biomeBlend | 0 | 0.787 | 0.3 % | 1 |
| biomeBlend | 2 | 0.791 | 0.8 % | 1 |
| biomeBlend | 4 | 0.787 | 0.3 % | 1 |
| biomeBlend | 7 | 0.785 | 0.0 % | 1 |
| leafDistance | 0 | 0.619 | 0.0 % | 1 |
| leafDistance | 4 | 0.697 | 12.6 % | 3 |
| leafDistance | 8 | 0.734 | 18.6 % | 3 |
| leafDistance | 33 | 0.806 | 30.2 % | 4 |
| biomeColors | false | 0.797 | 0.1 % | 1 |
| biomeColors | true | 0.796 | 0.0 % | 1 |
| sky | false | 0.766 | 0.0 % | 1 |
| sky | true | 0.794 | 3.7 % | 2 |
| fog | false | 0.792 | 0.0 % | 1 |
| fog | true | 0.794 | 0.3 % | 1 |
| vignette | false | 0.804 | 1.6 % | 1 |
| vignette | true | 0.791 | 0.0 % | 1 |
| skyColors | false | 0.793 | 0.0 % | 1 |
| skyColors | true | 0.794 | 0.1 % | 1 |
| animations | false | 0.788 | 0.0 % | 1 |
| animations | true | 0.792 | 0.5 % | 1 |
| movingWater | false | 0.798 | 0.0 % | 1 |
| movingWater | true | 0.804 | 0.8 % | 1 |
| movingLava | false | 0.796 | 0.3 % | 1 |
| movingLava | true | 0.794 | 0.0 % | 1 |
| movingFire | false | 0.793 | 0.0 % | 1 |
| movingFire | true | 0.793 | 0.0 % | 1 |
| movingPortals | false | 0.793 | 0.0 % | 1 |
| movingPortals | true | 0.796 | 0.4 % | 1 |
| movingSculk | false | 0.792 | 0.3 % | 1 |
| movingSculk | true | 0.790 | 0.0 % | 1 |
| movingBlocks | false | 0.794 | 0.0 % | 1 |
| movingBlocks | true | 0.796 | 0.3 % | 1 |
| moon | false | 0.686 | 0.0 % | 1 |
| moon | true | 0.709 | 3.4 % | 2 |
| stars | false | 0.705 | 0.3 % | 1 |
| stars | true | 0.703 | 0.0 % | 1 |
| sun | false | 0.678 | 0.0 % | 1 |
| sun | true | 0.694 | 2.4 % | 2 |
| rain | false | 0.805 | 0.0 % | 1 |
| rain | true | 0.949 | 17.9 % | 3 |
| rainReach | 1 | 0.849 | 0.0 % | 1 |
| rainReach | 2 | 0.948 | 11.7 % | 3 |
| rainSplashes | false | 0.940 | 0.0 % | 1 |
| rainSplashes | true | 0.947 | 0.7 % | 1 |
| batching | true | 2.047 | 0.0 % | 1 |
| batching | false | 3.557 | 73.8 % | 5 |
| itemFrames | false | 1.401 | 0.0 % | 1 |
| itemFrames | true | 2.034 | 45.2 % | 4 |
| paintings | false | 1.916 | 0.0 % | 1 |
| paintings | true | 1.955 | 2.0 % | 2 |
| armorStands | false | 1.742 | 0.0 % | 1 |
| armorStands | true | 2.019 | 15.9 % | 3 |
| beaconBeams | false | 1.894 | 0.0 % | 1 |
| beaconBeams | true | 1.952 | 3.1 % | 2 |
| enchantingBooks | false | 1.987 | 0.0 % | 1 |
| enchantingBooks | true | 2.073 | 4.3 % | 2 |
| entityShadows | false | 1.697 | 0.0 % | 1 |
| entityShadows | true | 2.011 | 18.5 % | 3 |
| nearbyThings | 25 | 1.658 | 0.0 % | 1 |
| nearbyThings | 50 | 2.059 | 24.2 % | 4 |
| nearbyThings | 75 | 2.104 | 26.9 % | 4 |
| nearbyThings | 100 | 2.083 | 25.6 % | 4 |
| entityDistance | 0.5 | 2.156 | 8.3 % |  |
| entityDistance | 1.0 | 1.991 | 0.0 % |  |
| entityDistance | 2.0 | 2.052 | 3.1 % |  |
| entityDistance | 5.0 | 2.197 | 10.3 % |  |
| hiddenMobs | false | 2.050 | 13.2 % | 3 |
| hiddenMobs | true | 1.811 | 0.0 % | 1 |
| particles | MINIMAL | 2.094 | 0.0 % | 1 |
| particles | DECREASED | 2.132 | 1.8 % | 1 |
| particles | ALL | 2.155 | 2.9 % | 2 |
| anyParticles | false | 1.745 | 0.0 % | 1 |
| anyParticles | true | 1.913 | 9.6 % | 3 |
| brokenBlocks | false | 1.922 | 0.9 % | 1 |
| brokenBlocks | true | 1.905 | 0.0 % | 1 |
| shaderResolution | 50 | 7.656 | 0.0 % | 1 |
| shaderResolution | 65 | 9.575 | 25.1 % | 4 |
| shaderResolution | 80 | 11.938 | 55.9 % | 5 |
| shaderResolution | 100 | 15.118 | 97.5 % | 5 |
| shadowDistance | 0 | 12.635 | 0.0 % | 1 |
| shadowDistance | 2 | 13.269 | 5.0 % | 2 |
| shadowDistance | 4 | 13.638 | 7.9 % | 2 |
| shadowDistance | 8 | 14.500 | 14.8 % | 3 |
| shadowDistance | 33 | 15.235 | 20.6 % | 4 |
