"""Everything players can choose in our shader pack, in one place: python3 tools/shaderpack/options.py

Writes lib/options.glsl, both languages, and the pages and profiles at the end of shaders.properties. The shaders only have to use the names.
"""

from pathlib import Path

PACK = Path(__file__).parents[2] / "fabric/src/main/resources/damascium/shaderpack/shaders"
MARK = "# From here on written by tools/shaderpack/options.py\n"
PERCENT = " %"
BLOCKS = (" blocks", " Blöcke")
PIXELS = (" pixels", " Pixel")

defines, texts, sliders, pages, open_pages = [], [], [], [], []
placed = {}


def text(key, english, german):
    texts.append((key, english, german))


def place(name):
    pages[-1][1].append(name)


def describe(name, names, tips):
    text(f"option.{name}", *names)
    text(f"option.{name}.comment", *tips)
    place(name)


def number(name, standard, values, names, tips, unit=PERCENT, none=None, constant=None):
    """A slider. None is what it is called at 0."""
    if constant:
        defines.append(f"const {constant} {name} = {standard}; // [{values}]")
    else:
        defines.append(f"#define {name} {standard} // [{values}]")
    describe(name, names, tips)
    sliders.append(name)
    text(f"suffix.{name}", *((unit, unit) if isinstance(unit, str) else unit))
    if none:
        text(f"value.{name}.0", *none)


def choice(name, standard, values, names, tips):
    """One of several, which count from 0."""
    defines.append(f"#define {name} {standard} // [{' '.join(str(i) for i in range(len(values)))}]")
    describe(name, names, tips)
    for i, value in enumerate(values):
        text(f"value.{name}.{i}", *value)


def switch(name, is_on, names, tips):
    defines.append(f"{'' if is_on else '//'}#define {name}")
    describe(name, names, tips)


# Programs before the last one that share the work of the finest rays
PARTS = ["_" + letter for letter in "abcdefg"]
REACHES = (32, 48, 64, 96, 128, 192)


RAYS = "RAY_LIGHT > 0 || RAY_MIRRORS > 0 || SUN_RAYS > 1"


def image(name, sampler, form, clear, *size):
    pixels = {
        "R8UI": "RED_INTEGER R8UI UNSIGNED_BYTE",
        "R16UI": "RED_INTEGER R16UI UNSIGNED_SHORT",
        "R32UI": "RED_INTEGER R32UI UNSIGNED_INT",
        "RGBA32UI": "RGBA_INTEGER RGBA32UI UNSIGNED_INT",
        "RGBA16UI": "RGBA_INTEGER RGBA16UI UNSIGNED_SHORT",
        "LIGHT": "RGB R11F_G11F_B10F FLOAT",
        "RGBA16F": "RGBA RGBA16F HALF_FLOAT",
    }[form]
    return f"image.{name} = {sampler} {pixels} {clear} {str(isinstance(size[0], float)).lower()} {' '.join(map(str, size))}"


def volumes():
    """The images that lib/voxels.glsl, lib/rays.glsl and lib/raypixels.glsl describe. Without the options that need them there are none."""
    lines = [f"#if COLORED_LIGHT > 0 || LIGHT_FOG > 0 || {RAYS}"]
    for i, reach in enumerate(REACHES):
        wide, high = reach * 2, min(reach * 2, 256)
        around = (wide, high, wide)
        lines += [
            f"#{'elif' if i else 'if'} LIGHT_REACH == {reach}",
            image("wakes", "none", "R8UI", "false", wide // 8, high // 8, wide // 8),
            image("glow", "glowing", "LIGHT", "false", *around),
            f"bufferObject.0 = {4128 + wide * high * wide // 512 * 12}",
            f"#if {RAYS}",
            image("stops", "stopping", "R32UI", "false", wide // 2, high // 4, wide // 4),
            image("distantStops", "distant", "R32UI", "false", wide // 8, high // 16, wide // 16),
            image("lamps", "lampsAround", "RGBA32UI", "false", wide // 8, high // 8, wide // 8),
            image("faces", "facesLit", "LIGHT", "false", wide * 2, high, wide * 3),
            "#endif",
            "#ifdef IS_DAMASCIUM",
            image("voxels", "blocksAround", "R16UI", "false", *around),
            f"#if {RAYS}",
            image("paints", "painted", "R32UI", "false", *around),
            image("states", "looksAround", "R16UI", "false", *around),
            "#endif",
            "#else",
            image("voxels", "blocksAround", "R16UI", "true", *around),
            f"#if {RAYS}",
            image("paints", "painted", "R32UI", "true", *around),
            "#endif",
            "#endif",
        ]
    lines += [
        "#endif",
        "#ifndef IS_DAMASCIUM",
        "shadow.enabled = true",
        "shadow.culling = reversed",
        "shadowTranslucent = true",
        f"#elif {RAYS}",
        image("palette", "looks", "RGBA16UI", "false", 192, 256),
        "damascium.voxels = voxels wakes paints states palette",
        "customTexture.atlas = minecraft:textures/atlas/blocks.png",
        "#else",
        "damascium.voxels = voxels wakes",
        "#endif",
        "indirect.prepare2_b = 0 0",
        "#else",
    ]
    lines += [f"program.{name}.enabled = false" for name in ("prepare2", "prepare2_a", "prepare2_b")]
    lines += ["#endif", f"#if !({RAYS})", "program.prepare3.enabled = false", "#endif", "#if RAY_LIGHT == 0"]
    lines += [f"program.deferred{letter}.enabled = false" for letter in PARTS]
    lines += [f"program.deferred1{letter}.enabled = false" for letter in ("_a", "_b", "_c", "_d", "_e")]
    for i, part in enumerate((0.5, 1.0)):
        lines += [f"#el{'if RAY_LIGHT == 1' if i == 0 else 'se'}"]
        lines += [
            image("raysNow", "rayedNow", "RGBA16F", "false", part, part),
            image("raysNext", "rayedNext", "RGBA16F", "false", part, part),
            image("raysOld", "oldRays", "RGBA16F", "false", part, part),
            image("rayPlaces", "oldPlaces", "R32UI", "false", part, part),
        ]
    lines += ["#endif", "#if RAY_LIGHT > 3", image("raysMore", "none", "RGBA16F", "false", 1.0, 1.0), "#elif RAY_LIGHT > 0"]
    lines += [f"program.deferred{letter}.enabled = false" for letter in PARTS]
    return lines + ["#endif", ""]


def page(name, english, german):
    """What follows is on this page, until the next one begins."""
    text(f"screen.{name}", english, german)
    pages.append((name, []))


def more(english="Advanced", german="Erweitert"):
    """A page within the last one, for what few people look for."""
    name = pages[-1][0]
    inner = f"{name}_MORE"
    place(f"[{inner}]")
    page(inner, english, german)


OFF = ("Off", "Aus")
STEPS = [OFF, ("Low", "Niedrig"), ("Medium", "Mittel"), ("High", "Hoch")]
AMOUNTS = "0 25 50 75 100 125 150 200 300"
AROUND = "50 60 70 80 90 100 110 120 130 140 150 175 200"

page("LIGHT", "Light and shadow", "Licht und Schatten")
choice(
    "SHADOWS",
    2,
    STEPS,
    ("Shadows", "Schatten"),
    ("How finely the edges of shadows are drawn", "Wie fein die Ränder der Schatten gezeichnet werden"),
)
number(
    "shadowDistance",
    "128.0",
    "64.0 96.0 128.0 160.0 192.0 256.0 384.0 512.0",
    ("Shadow distance", "Schattenweite"),
    ("Behind it shadows follow from the light of the blocks", "Dahinter ergeben sich Schatten aus dem Licht der Blöcke"),
    BLOCKS,
    constant="float",
)
number(
    "SHADOW_SOFTNESS",
    100,
    "25 50 75 100 150 200 300",
    ("Shadow softness", "Weichheit der Schatten"),
    ("How far edges blur", "Wie weit die Ränder verlaufen"),
)
choice(
    "LIGHT_SHAFTS",
    1,
    [OFF, ("On", "An"), ("Fine", "Fein")],
    ("Sunbeams", "Sonnenstrahlen"),
    ("Light between leaves and in mist", "Licht zwischen Blättern und im Dunst"),
)
number(
    "TORCH_BRIGHTNESS",
    100,
    "50 75 100 125 150 200 300",
    ("Block light", "Blocklicht"),
    ("Torches, lava and everything else that shines", "Fackeln, Lava und alles andere, was leuchtet"),
)
number(
    "TORCH_WARMTH",
    100,
    "0 25 50 75 100 125 150",
    ("Block light warmth", "Wärme des Blocklichts"),
    ("From white to orange", "Von Weiß bis Orange"),
)
number(
    "NIGHT_BRIGHTNESS", 100, "25 50 75 100 125 150 200 300", ("Moonlight", "Mondlicht"), ("How bright nights are", "Wie hell Nächte sind")
)
number(
    "CAVE_BRIGHTNESS",
    100,
    "0 25 50 75 100 150 200 300 500",
    ("Dark caves", "Dunkle Höhlen"),
    ("How much can be seen where nothing shines", "Wie viel man dort sieht, wo nichts leuchtet"),
)
number(
    "HELD_LIGHT",
    100,
    "0 50 75 100 125 150",
    ("Light in the hand", "Licht in der Hand"),
    ("A torch in the hand lights up its surroundings", "Eine Fackel in der Hand erhellt die Umgebung"),
    none=OFF,
)
more()
choice(
    "AMBIENT_OCCLUSION",
    1,
    [OFF, ("On", "An"), ("Fine", "Fein")],
    ("Soft corners", "Weiche Ecken"),
    ("Darkens every nook, plants as well", "Verdunkelt jeden Winkel, auch bei Pflanzen"),
)
number(
    "shadowMapResolution",
    2048,
    "1024 1536 2048 3072 4096 8192",
    ("Shadow detail", "Schattenauflösung"),
    ("Small things only throw a shadow in a large picture", "Kleine Dinge werfen nur in einem großen Bild einen Schatten"),
    PIXELS,
    constant="int",
)
number(
    "sunPathRotation",
    "0.0",
    "-60.0 -50.0 -40.0 -30.0 -20.0 -10.0 0.0 10.0 20.0 30.0 40.0 50.0 60.0",
    ("Path of the sun", "Bahn der Sonne"),
    ("Tilted, there are shadows at noon as well", "Geneigt gibt es auch mittags Schatten"),
    "°",
    constant="float",
)
number(
    "SHADOW_PICTURES",
    2,
    "1 2 3 4",
    ("Reuse of shadows", "Wiederverwendung der Schatten"),
    (
        "In how many pictures in a row they stay the same, if there are enough of them",
        "In wie vielen Bildern hintereinander sie gleich bleiben, wenn es genug davon gibt",
    ),
    (" pictures", " Bilder"),
)
number("SUN_BRIGHTNESS", 100, AROUND, ("Sunlight", "Sonnenlicht"), ("How bright the sun is", "Wie hell die Sonne scheint"))
number("SKY_BRIGHTNESS", 100, AROUND, ("Light of the sky", "Himmelslicht"), ("How bright shadows are", "Wie hell es im Schatten ist"))
number(
    "LEAF_GLOW",
    100,
    "0 25 50 75 100 150 200",
    ("Glowing leaves", "Leuchtendes Laub"),
    ("The sun shines through leaves", "Die Sonne scheint durch Blätter"),
)
number(
    "BLADE_SHADE",
    100,
    "0 25 50 75 100 125 150 200",
    ("Shade between blades", "Schatten im Gras"),
    ("Grass and flowers get darker towards the ground", "Gras und Blumen werden zum Boden hin dunkler"),
)
number(
    "CORNER_SHADE",
    100,
    "0 25 50 75 100",
    ("Shaded corners", "Schattige Ecken"),
    ("How dark it is where blocks meet", "Wie dunkel es ist, wo Blöcke aufeinandertreffen"),
)
number("SHAFT_STRENGTH", 100, AMOUNTS, ("Strength of sunbeams", "Stärke der Sonnenstrahlen"), ("How bright they are", "Wie hell sie sind"))
number(
    "TORCH_FLICKER",
    0,
    "0 25 50 75 100",
    ("Flickering light", "Flackerndes Licht"),
    ("Block light moves like fire", "Blocklicht bewegt sich wie Feuer"),
    none=OFF,
)

switch(
    "PIXEL_SHADOWS",
    False,
    ("Shadows in pixels", "Schatten in Pixeln"),
    ("They follow the pixels of the textures", "Sie folgen den Pixeln der Texturen"),
)

page("RAYS", "Colored light and rays", "Buntes Licht und Strahlen")
choice(
    "COLORED_LIGHT",
    1,
    [OFF, ("On", "An")],
    ("Colored block light", "Buntes Blocklicht"),
    (
        "Soul fire shines blue, redstone red, and stained glass colors what falls through",
        "Seelenfeuer leuchtet blau, Redstone rot, und Buntglas färbt, was hindurchfällt",
    ),
)
number(
    "LIGHT_REACH",
    64,
    " ".join(map(str, REACHES)),
    ("Reach of colored light", "Reichweite bunten Lichts"),
    (
        "Further away all lights have the color of torches. Costs graphics memory",
        "Weiter weg haben alle Lichter die Farbe von Fackeln. Kostet Grafikspeicher",
    ),
    BLOCKS,
)
number(
    "LIGHT_SATURATION",
    100,
    "0 25 50 75 100 125 150 200",
    ("Strength of its colors", "Farbkraft"),
    ("From white to strong", "Von Weiß bis kräftig"),
)
number("LIGHT_STRENGTH", 100, "50 75 100 125 150 200", ("Brightness", "Helligkeit"), ("Of colored light", "Des bunten Lichts"))
choice(
    "RAY_LIGHT",
    0,
    STEPS + [("Extreme", "Extrem"), ("All there is", "Alles, was geht")],
    ("Ray traced light", "Licht aus Strahlen"),
    (
        "Light finds its way around corners and takes the color of what throws it back. Works on every graphics card, but costs a lot",
        "Licht findet seinen Weg um Ecken und nimmt die Farbe dessen an, was es zurückwirft. Geht auf jeder Grafikkarte, kostet aber viel",
    ),
)
choice(
    "RAY_LAMPS",
    1,
    [OFF, ("On", "An")],
    ("Shadows of torches", "Schatten von Fackeln"),
    ("Lights throw shadows. Only together with ray traced light", "Lichter werfen Schatten. Nur zusammen mit Licht aus Strahlen"),
)
choice(
    "SUN_RAYS",
    0,
    [OFF, ("On", "An"), ("With colored glass", "Mit buntem Glas"), ("Finest", "Feinste")],
    ("Half shadows", "Halbschatten"),
    (
        "Shadows are sharp where they begin and get softer further away. Colored glass throws colored light",
        "Schatten sind am Anfang scharf und werden mit der Entfernung weicher. Buntglas wirft buntes Licht",
    ),
)
number(
    "LIGHT_FOG",
    0,
    "0 25 50 75 100 150 200 300",
    ("Glowing air", "Leuchtende Luft"),
    ("Lights have a colored glow around them", "Lichter haben einen farbigen Schein um sich"),
    none=OFF,
)
choice(
    "RAY_MIRRORS",
    0,
    [OFF, ("Water and glass", "Wasser und Glas"), ("Polished blocks as well", "Auch polierte Blöcke"), ("Finest", "Feinste")],
    ("Ray traced reflections", "Spiegelungen aus Strahlen"),
    ("Also shows what is not on the screen", "Zeigt auch, was nicht auf dem Bildschirm ist"),
)

page("SURFACES", "Surfaces", "Oberflächen")
choice(
    "RESOURCE_MAPS",
    0,
    [OFF, ("labPBR", "labPBR")],
    ("Maps of resource packs", "Karten der Ressourcenpakete"),
    (
        "Slopes, shine and glow, if your resource pack brings them along",
        "Neigung, Glanz und Leuchten, wenn dein Ressourcenpaket sie mitbringt",
    ),
)
number(
    "RELIEF",
    50,
    "0 25 50 75 100 150 200",
    ("Relief", "Relief"),
    ("Bright parts of a texture stand out", "Helle Stellen einer Textur stehen hervor"),
    none=OFF,
)
number(
    "SHINE",
    100,
    "0 25 50 75 100 150 200",
    ("Shine", "Glanz"),
    ("Metal, ice and polished stone catch the light", "Metall, Eis und polierter Stein fangen das Licht"),
    none=OFF,
)
choice(
    "BLOCK_REFLECTIONS",
    2,
    [OFF, ("Sky", "Himmel"), ("Land", "Landschaft")],
    ("Reflections", "Spiegelungen"),
    ("What shiny blocks mirror", "Was sich in glänzenden Blöcken spiegelt"),
)
number(
    "PUDDLES",
    100,
    "0 25 50 75 100 150 200",
    ("Puddles", "Pfützen"),
    ("They grow while it rains and dry up slowly", "Sie wachsen im Regen und trocknen langsam"),
    none=OFF,
)
number(
    "WET_GROUND",
    100,
    "0 50 100 150",
    ("Wet ground", "Nasser Boden"),
    ("Rain makes everything darker", "Regen macht alles dunkler"),
    none=OFF,
)
choice(
    "SEASON",
    0,
    [("As in the game", "Wie im Spiel"), ("Spring", "Frühling"), ("Autumn", "Herbst"), ("Winter", "Winter"), ("Changing", "Wechselnd")],
    ("Season", "Jahreszeit"),
    ("Colors leaves and grass", "Färbt Laub und Gras"),
)
more()
number(
    "MAP_STRENGTH",
    100,
    "25 50 75 100 125 150",
    ("Slopes in the maps", "Neigungen der Karten"),
    ("How rough surfaces with a map look", "Wie rau Oberflächen mit Karte wirken"),
)
number(
    "PARALLAX",
    0,
    "0 25 50 75 100 150 200",
    ("Depth in the maps", "Tiefe der Karten"),
    ("Joints between stones become real gaps", "Fugen zwischen Steinen werden zu echten Lücken"),
    none=OFF,
)
number(
    "PARALLAX_DISTANCE",
    24,
    "8 16 24 32 48 64",
    ("Distance of the depth", "Weite der Tiefe"),
    ("Further away maps are flat", "Weiter weg sind Karten flach"),
    BLOCKS,
)
number(
    "RELIEF_DISTANCE",
    32,
    "8 16 24 32 48 64 96",
    ("Distance of the relief", "Weite des Reliefs"),
    ("Further away it is flat", "Weiter weg ist es flach"),
    BLOCKS,
)
number(
    "RIPPLES_OF_RAIN",
    100,
    "0 50 100 150 200",
    ("Rings in puddles", "Ringe in Pfützen"),
    ("Drops fall into them", "Tropfen fallen hinein"),
    none=OFF,
)
number(
    "SEASON_DAYS",
    8,
    "1 2 4 8 16 30 90",
    ("Length of a season", "Länge einer Jahreszeit"),
    ("If they change", "Wenn sie wechseln"),
    (" days", " Tage"),
)
number(
    "SEASON_STRENGTH",
    100,
    "25 50 75 100",
    ("Strength of the season", "Stärke der Jahreszeit"),
    ("How much it colors", "Wie stark sie färbt"),
)
number(
    "GLOW_OF_BLOCKS", 100, AMOUNTS, ("Glowing blocks", "Leuchtende Blöcke"), ("How bright they are themselves", "Wie hell sie selbst sind")
)
switch(
    "GLOWING_ORES",
    False,
    ("Glowing ores", "Leuchtende Erze"),
    ("Their colored spots shine a little", "Ihre farbigen Stellen leuchten ein wenig"),
)
choice(
    "OUTLINES",
    0,
    [OFF, ("Dark", "Dunkel"), ("Bright", "Hell")],
    ("Outlines", "Umrisse"),
    ("Lines around everything, as if drawn", "Linien um alles, wie gezeichnet"),
)
number(
    "OUTLINE_STRENGTH",
    100,
    "25 50 75 100 150 200",
    ("Strength of outlines", "Stärke der Umrisse"),
    ("How clear the lines are", "Wie deutlich die Linien sind"),
)

page("SKY", "Sky", "Himmel")
number(
    "AURORA",
    100,
    "0 25 50 75 100 125 150 200 300",
    ("Northern lights", "Nordlichter"),
    ("How bright they are", "Wie hell sie leuchten"),
    none=OFF,
)
number(
    "AURORA_NIGHTS",
    50,
    "5 10 20 30 40 50 60 70 80 90 100",
    ("How often", "Häufigkeit"),
    ("In how many nights there are northern lights", "In wie vielen Nächten es Nordlichter gibt"),
    (" % of nights", " % der Nächte"),
)
choice(
    "AURORA_COLORS",
    0,
    [
        ("Turquoise and violet", "Türkis und Violett"),
        ("Green and red", "Grün und Rot"),
        ("Blue and pink", "Blau und Rosa"),
        ("Different each night", "Jede Nacht anders"),
    ],
    ("Colors of the lights", "Farben der Nordlichter"),
    ("From their lower edge to the top", "Vom unteren Rand bis nach oben"),
)
number("STARS", 100, "0 25 50 75 100 150 200 300", ("Stars", "Sterne"), ("How many there are", "Wie viele es gibt"), none=OFF)
number(
    "SHOOTING_STARS",
    4,
    "0 1 2 4 8 15 30",
    ("Shooting stars", "Sternschnuppen"),
    ("How often one falls", "Wie oft eine fällt"),
    (" per minute", " je Minute"),
    none=OFF,
)
choice(
    "RAINBOW",
    1,
    [OFF, ("After rain", "Nach Regen"), ("Always", "Immer")],
    ("Rainbow", "Regenbogen"),
    ("Opposite the sun when it is not too high", "Gegenüber der Sonne, wenn sie nicht zu hoch steht"),
)
number(
    "WARMTH",
    100,
    "0 25 50 75 100 125 150 200",
    ("Warm evenings", "Warme Abende"),
    ("How golden the sun gets when it is low", "Wie golden die Sonne wird, wenn sie tief steht"),
)
number(
    "HAZE",
    100,
    "0 25 50 75 100 150 200 300 500",
    ("Haze", "Dunst"),
    ("How soon distant land fades into the sky", "Wie schnell fernes Land im Himmel verschwindet"),
    none=OFF,
)
more()
choice(
    "AURORA_PLACE",
    0,
    [("Everywhere", "Überall"), ("Where it snows", "Wo es schneit")],
    ("Place of the lights", "Ort der Nordlichter"),
    ("Where northern lights can be seen", "Wo Nordlichter zu sehen sind"),
)
number(
    "AURORA_SPEED",
    100,
    "0 25 50 75 100 150 200 300 500",
    ("Speed of the lights", "Tempo der Nordlichter"),
    ("How fast they move", "Wie schnell sie sich bewegen"),
)
number(
    "AURORA_LIGHT",
    100,
    "0 50 100 150 200 300",
    ("Light on the land", "Schein auf dem Land"),
    ("Northern lights color the ground", "Nordlichter färben den Boden"),
    none=OFF,
)
number(
    "STAR_BRIGHTNESS",
    100,
    "25 50 75 100 150 200 300",
    ("Brightness of stars", "Helligkeit der Sterne"),
    ("How bright they are", "Wie hell sie sind"),
)
number("STAR_TWINKLE", 50, "0 25 50 75 100", ("Twinkling", "Funkeln"), ("Stars flicker", "Sterne flimmern"), none=OFF)
number(
    "RAINBOW_STRENGTH",
    100,
    "25 50 75 100 150 200 300",
    ("Strength of the rainbow", "Stärke des Regenbogens"),
    ("How strong its colors are", "Wie kräftig seine Farben sind"),
)
choice("SUN_SHAPE", 1, [("Round", "Rund"), ("Square", "Eckig")], ("Sun and moon", "Sonne und Mond"), ("Their shape", "Ihre Form"))
number(
    "SUN_SIZE",
    100,
    "50 75 100 125 150 200 300 400",
    ("Size of the sun", "Größe der Sonne"),
    ("As seen from the ground", "Vom Boden aus gesehen"),
)
number(
    "MOON_SIZE",
    100,
    "50 75 100 125 150 200 300 400",
    ("Size of the moon", "Größe des Mondes"),
    ("As seen from the ground", "Vom Boden aus gesehen"),
)
number(
    "SUN_GLOW",
    100,
    "0 25 50 75 100 150 200 300",
    ("Glow around the sun", "Schein um die Sonne"),
    ("How bright the sky is next to it", "Wie hell der Himmel neben ihr ist"),
)
number(
    "BLUE_SKY", 100, "0 25 50 75 100 125 150 200", ("Blue of the sky", "Himmelsblau"), ("From grey to deep blue", "Von Grau bis Tiefblau")
)

page("CLOUDY", "Clouds", "Wolken")
choice("CLOUDS", 2, STEPS, ("Clouds", "Wolken"), ("How finely clouds are drawn", "Wie fein Wolken gezeichnet werden"))
choice(
    "CLOUD_STYLE", 0, [("Blocks", "Blöcke"), ("Soft", "Weich")], ("Kind of clouds", "Wolkenart"), ("How clouds look", "Wie Wolken aussehen")
)
number(
    "CLOUD_AMOUNT",
    100,
    "40 60 80 100 120 140 160",
    ("Cloud cover", "Bewölkung"),
    ("How much of the sky they cover", "Wie viel vom Himmel sie bedecken"),
)
number(
    "CLOUD_HEIGHT",
    192,
    "96 128 160 192 224 256 320 384 512",
    ("Cloud height", "Wolkenhöhe"),
    ("Where they begin", "Wo sie beginnen"),
    BLOCKS,
)
number(
    "CLOUD_SPEED",
    100,
    "0 25 50 75 100 150 200 300 500 1000",
    ("Speed of clouds", "Wolkentempo"),
    ("How fast they pass", "Wie schnell sie ziehen"),
)
number(
    "HIGH_CLOUDS",
    0,
    "0 25 50 75 100 150 200",
    ("High clouds", "Hohe Wolken"),
    ("Thin veils far above the others", "Dünne Schleier weit über den anderen"),
    none=OFF,
)
switch("CLOUD_SHADOWS", True, ("Cloud shadows", "Wolkenschatten"), ("They pass over the land", "Sie ziehen über das Land"))
more()
number("CLOUD_THICKNESS", 100, "50 75 100 150 200 300", ("Thickness", "Dicke"), ("From flat to towering", "Von flach bis aufgetürmt"))
number(
    "CLOUD_WIDTH", 100, "50 75 100 125 150 200 300", ("Width", "Breite"), ("How large single clouds are", "Wie groß einzelne Wolken sind")
)
number(
    "CLOUD_OPACITY",
    95,
    "20 30 40 50 60 70 80 90 95 100",
    ("Opacity", "Deckkraft"),
    ("How little sky shines through", "Wie wenig Himmel durchscheint"),
)
number(
    "CLOUD_BRIGHTNESS",
    100,
    "50 75 90 100 110 125 150 200",
    ("Brightness", "Helligkeit"),
    ("From grey to bright white", "Von Grau bis strahlend Weiß"),
)
number(
    "CLOUD_SHADE",
    100,
    "25 50 75 100 125",
    ("Strength of cloud shadows", "Stärke der Wolkenschatten"),
    ("How dark it gets below them", "Wie dunkel es unter ihnen wird"),
)
for color, names in (("RED", ("Red", "Rot")), ("GREEN", ("Green", "Grün")), ("BLUE", ("Blue", "Blau"))):
    number(f"CLOUD_{color}", 100, AROUND, names, ("Part in the light of the clouds", "Anteil im Licht der Wolken"))

page("WATER", "Water", "Wasser")
number("WAVES", 100, "0 25 50 75 100 125 150 200 300", ("Waves", "Wellen"), ("How high they are", "Wie hoch sie sind"), none=OFF)
number("WAVE_SPEED", 100, "25 50 75 100 125 150 200 300", ("Wave speed", "Wellentempo"), ("How fast they roll", "Wie schnell sie rollen"))
choice(
    "REFLECTIONS",
    2,
    [OFF, ("Sky", "Himmel"), ("Land", "Landschaft"), ("Fine", "Fein")],
    ("Reflections", "Spiegelungen"),
    ("What water mirrors", "Was sich im Wasser spiegelt"),
)
number(
    "WATER_CLARITY",
    100,
    "25 50 75 100 150 200 300 500",
    ("Water clarity", "Wasserklarheit"),
    ("How deep one can look", "Wie tief man blicken kann"),
)
number(
    "FOAM",
    100,
    "0 25 50 75 100 150 200",
    ("Foam", "Schaum"),
    ("Along the shore and where waves break", "Am Ufer und wo Wellen brechen"),
    none=OFF,
)
number(
    "WATERFALLS",
    100,
    "0 25 50 75 100 150 200",
    ("Waterfalls", "Wasserfälle"),
    ("How clearly water is drawn that falls", "Wie deutlich fallendes Wasser gezeichnet ist"),
    none=OFF,
)
number(
    "CAUSTICS",
    100,
    "0 25 50 75 100 150 200",
    ("Light on the ground", "Licht am Grund"),
    ("Waves gather sunlight on the ground of the sea", "Wellen bündeln Sonnenlicht auf dem Meeresgrund"),
    none=OFF,
)
number(
    "WATER_TEXTURE",
    25,
    "0 10 25 50 75 100 150 200",
    ("Water texture", "Wassertextur"),
    ("Shows what the resource pack draws on water", "Zeigt, was das Ressourcenpaket auf Wasser zeichnet"),
    none=OFF,
)
number(
    "RINGS",
    100,
    AMOUNTS,
    ("Rings", "Ringe"),
    ("They run away from whatever falls into water", "Sie laufen von allem weg, was ins Wasser fällt"),
    none=OFF,
)
more()
number("SWELL", 100, AMOUNTS, ("Swell", "Dünung"), ("The long waves", "Die langen Wellen"), none=OFF)
number("CHOP", 100, AMOUNTS, ("Middle waves", "Mittlere Wellen"), ("Those in between", "Die dazwischen"), none=OFF)
number("RIPPLES", 100, AMOUNTS, ("Ripples", "Kräuselung"), ("The short waves close by", "Die kurzen Wellen in der Nähe"), none=OFF)
number("WAVE_LENGTH", 100, "50 75 100 125 150 200 300", ("Length of waves", "Wellenlänge"), ("From crest to crest", "Von Kamm zu Kamm"))
number(
    "FAR_WAVES",
    100,
    AMOUNTS,
    ("Waves far away", "Ferne Wellen"),
    ("How much of them is left in the distance", "Wie viel in der Ferne davon bleibt"),
)
number(
    "MIRROR_STRENGTH",
    100,
    "25 50 75 100 125 150",
    ("Strength of reflections", "Stärke der Spiegelungen"),
    ("How much water mirrors", "Wie stark Wasser spiegelt"),
)
number(
    "GLINT",
    100,
    AMOUNTS,
    ("Glitter of the sun", "Sonnenglitzern"),
    ("The bright path below the sun", "Die helle Bahn unter der Sonne"),
    none=OFF,
)
number(
    "REFRACTION",
    100,
    AMOUNTS,
    ("Refraction", "Lichtbrechung"),
    ("Waves bend what lies below them", "Wellen verzerren, was unter ihnen liegt"),
    none=OFF,
)
number(
    "CLOUD_SHADE_WATER",
    50,
    "0 25 50 75 100",
    ("Cloud shadows on water", "Wolkenschatten auf Wasser"),
    ("How dark they are there", "Wie dunkel sie dort sind"),
    none=OFF,
)
number(
    "BIOME_WATER",
    55,
    "0 25 55 75 100",
    ("Color of the biome", "Farbe des Bioms"),
    ("How much of it water takes on", "Wie viel davon das Wasser annimmt"),
)
number("WATER_RED", 100, AMOUNTS, ("Red in water", "Rot im Wasser"), ("Part of its own color", "Anteil an seiner eigenen Farbe"))
number("WATER_GREEN", 100, AMOUNTS, ("Green in water", "Grün im Wasser"), ("Part of its own color", "Anteil an seiner eigenen Farbe"))
number("WATER_BLUE", 100, AMOUNTS, ("Blue in water", "Blau im Wasser"), ("Part of its own color", "Anteil an seiner eigenen Farbe"))
number(
    "DIVING_CLARITY",
    100,
    "25 50 75 100 150 200 300 500",
    ("Sight under water", "Sicht unter Wasser"),
    ("How far divers can look", "Wie weit Taucher sehen"),
)

page("WEATHER", "Weather and air", "Wetter und Luft")
number(
    "RAIN_VISIBILITY",
    100,
    "25 50 75 100 150 200",
    ("Rain and snow", "Regen und Schnee"),
    ("How well drops and flakes can be seen", "Wie gut Tropfen und Flocken zu sehen sind"),
)
number(
    "RAIN_HAZE",
    100,
    "0 25 50 75 100 150 200",
    ("Haze in the rain", "Dunst im Regen"),
    ("How soon the land disappears", "Wie schnell das Land verschwindet"),
)
number(
    "LIGHTNING",
    100,
    "0 25 50 75 100 150 200 300",
    ("Lightning", "Blitze"),
    ("How bright the land gets around them", "Wie hell das Land um sie herum wird"),
    none=OFF,
)
number(
    "MORNING_MIST",
    100,
    "0 25 50 75 100 150 200 300",
    ("Morning mist", "Morgennebel"),
    ("Lies low in the early light", "Liegt tief im frühen Licht"),
    none=OFF,
)
number(
    "CAVE_MIST",
    50,
    "0 25 50 75 100 150 200",
    ("Mist in caves", "Nebel in Höhlen"),
    ("Far walls fade into the dark", "Ferne Wände verschwinden im Dunkeln"),
    none=OFF,
)
switch("BORDER_HAZE", True, ("Hidden border", "Verborgener Rand"), ("The world ends in the sky", "Die Welt endet im Himmel"))

page("ELSEWHERE", "Nether and End", "Nether und Ende")
number(
    "NETHER_BRIGHTNESS",
    100,
    "50 75 100 125 150 200 300",
    ("Light in the Nether", "Licht im Nether"),
    ("Without lava close by", "Ohne Lava in der Nähe"),
)
number(
    "NETHER_MIST",
    100,
    "0 25 50 75 100 150 200",
    ("Mist in the Nether", "Nebel im Nether"),
    ("How soon the land disappears", "Wie schnell das Land verschwindet"),
    none=OFF,
)
number(
    "NETHER_STORM",
    100,
    "0 25 50 75 100 150 200 300",
    ("Smoke in the Nether", "Rauch im Nether"),
    ("Glowing swathes drift through the air", "Glühende Schwaden ziehen durch die Luft"),
    none=OFF,
)
number(
    "END_BRIGHTNESS",
    100,
    "50 75 100 125 150 200 300",
    ("Light in the End", "Licht im Ende"),
    ("How bright its islands are", "Wie hell seine Inseln sind"),
)
number(
    "END_NEBULA",
    100,
    "0 25 50 75 100 150 200 300",
    ("Nebula of the End", "Nebel im Ende"),
    ("Violet light behind the stars", "Violettes Licht hinter den Sternen"),
    none=OFF,
)
number(
    "END_STARS",
    100,
    "0 25 50 75 100 150 200 300",
    ("Stars of the End", "Sterne im Ende"),
    ("How many there are", "Wie viele es gibt"),
    none=OFF,
)

page("WIND", "Wind and plants", "Wind und Pflanzen")
switch(
    "WAVING_PLANTS",
    True,
    ("Waving plants", "Wehende Pflanzen"),
    ("Grass, leaves and vines move in the wind", "Gras, Blätter und Ranken bewegen sich im Wind"),
)
number(
    "WIND_STRENGTH",
    100,
    "25 50 75 100 125 150 200 300",
    ("Strength of the wind", "Windstärke"),
    ("How far they bend", "Wie weit sie sich biegen"),
)
number(
    "WIND_SPEED",
    100,
    "25 50 75 100 125 150 200 300",
    ("Speed of the wind", "Windtempo"),
    ("How fast they move", "Wie schnell sie sich bewegen"),
)
switch("WAVING_WATER", True, ("Rising water", "Wogendes Wasser"), ("Its surface goes up and down", "Seine Oberfläche hebt und senkt sich"))
switch("WAVING_LAVA", True, ("Rising lava", "Wogende Lava"), ("Its surface goes up and down", "Ihre Oberfläche hebt und senkt sich"))

page("PICTURE", "Picture", "Bild")
number(
    "BRIGHTNESS",
    100,
    "50 60 70 80 90 100 110 120 130 140 160 200",
    ("Brightness", "Helligkeit"),
    ("Of the whole picture", "Des ganzen Bildes"),
)
number("CONTRAST", 100, "0 25 50 75 90 100 110 125 150", ("Contrast", "Kontrast"), ("Between dark and bright", "Zwischen Dunkel und Hell"))
number(
    "SATURATION",
    100,
    "0 25 50 60 70 80 90 100 110 120 130 140 160 200",
    ("Colors", "Farben"),
    ("From pale to strong", "Von blass bis kräftig"),
)
number(
    "BLOOM",
    100,
    "0 25 50 75 100 150 200 300",
    ("Glow", "Leuchten"),
    ("Bright things light up what is next to them", "Helles strahlt auf seine Umgebung ab"),
    none=OFF,
)
number(
    "SHARPNESS", 50, "0 25 50 75 100 150", ("Sharpness", "Schärfe"), ("Brings out fine detail", "Hebt feine Einzelheiten hervor"), none=OFF
)
switch("SMOOTHING", True, ("Smooth edges", "Kantenglättung"), ("Puts several pictures together", "Setzt mehrere Bilder zusammen"))
switch(
    "QUICK_EDGES",
    False,
    ("Blur edges", "Kanten verwischen"),
    ("Costs less than smooth edges, but thin things flicker", "Kostet weniger als Kantenglättung, aber Dünnes flimmert"),
)
number(
    "VIGNETTE",
    100,
    "0 25 50 75 100 150 200",
    ("Dark corners", "Dunkle Bildecken"),
    ("The picture gets darker towards its corners", "Das Bild wird zu den Ecken hin dunkler"),
    none=OFF,
)
more()
number(
    "VIBRANCE",
    100,
    "0 25 50 75 100 125 150 200",
    ("Pale colors", "Blasse Farben"),
    ("Makes only those stronger that are pale", "Macht nur die kräftiger, die blass sind"),
)
number(
    "NIGHT_VISION",
    100,
    "0 25 50 75 100 125 150",
    ("Pale nights", "Blasse Nächte"),
    ("In the dark colors fade, as they do for eyes", "Im Dunkeln verblassen Farben wie für das Auge"),
    none=OFF,
)
number(
    "MOTION_BLUR",
    0,
    "0 25 50 75 100 150 200",
    ("Motion blur", "Bewegungsunschärfe"),
    ("Fast turns blur the picture", "Schnelle Drehungen verwischen das Bild"),
    none=OFF,
)
number(
    "DEPTH_OF_FIELD",
    0,
    "0 25 50 75 100 150 200 300",
    ("Depth of field", "Tiefenunschärfe"),
    ("Sharp is only what the eye looks at", "Scharf ist nur, was das Auge ansieht"),
    none=OFF,
)
number(
    "FAR_BLUR",
    0,
    "0 25 50 75 100 150 200 300",
    ("Soft distance", "Weiche Ferne"),
    ("Land far away gets blurred", "Fernes Land wird unscharf"),
    none=OFF,
)
number(
    "LENS_FLARE",
    0,
    "0 25 50 75 100 150 200",
    ("Lens flare", "Blendenflecke"),
    ("Light of the sun between the glasses of a lens", "Sonnenlicht zwischen den Gläsern einer Linse"),
    none=OFF,
)
number(
    "ADAPTATION",
    0,
    "0 25 50 75 100",
    ("Adapting eyes", "Anpassung der Augen"),
    ("Caves get brighter after a moment", "Höhlen werden nach einem Moment heller"),
    none=OFF,
)
number(
    "DIVING_SWAY",
    50,
    "0 25 50 75 100 150 200",
    ("Swaying under water", "Schwanken unter Wasser"),
    ("The picture moves with the water", "Das Bild bewegt sich mit dem Wasser"),
    none=OFF,
)
number(
    "HEAT_HAZE",
    0,
    "0 50 100 150 200",
    ("Shimmering heat", "Hitzeflimmern"),
    ("The air of the Nether trembles", "Die Luft des Nethers zittert"),
    none=OFF,
)
number("RED", 100, AROUND, ("Red", "Rot"), ("Part in the whole picture", "Anteil im ganzen Bild"))
number("GREEN", 100, AROUND, ("Green", "Grün"), ("Part in the whole picture", "Anteil im ganzen Bild"))
number("BLUE", 100, AROUND, ("Blue", "Blau"), ("Part in the whole picture", "Anteil im ganzen Bild"))
number(
    "GRAIN", 0, "0 25 50 75 100 150 200", ("Film grain", "Filmkorn"), ("Fine noise as on film", "Feines Rauschen wie auf Film"), none=OFF
)
number(
    "COLOR_FRINGES",
    0,
    "0 25 50 75 100 150 200",
    ("Color fringes", "Farbsäume"),
    ("As at the edge of a lens", "Wie am Rand einer Linse"),
    none=OFF,
)

page("HELP", "Aids", "Hilfen")
choice(
    "SELECTION",
    0,
    [("Like the game", "Wie im Spiel"), ("White", "Weiß"), ("Rainbow", "Regenbogen"), ("Own color", "Eigene Farbe")],
    ("Outline of the block", "Umriss des Blocks"),
    ("Color of the lines around the block you look at", "Farbe der Linien um den Block, den du ansiehst"),
)
number(
    "SELECTION_WIDTH",
    100,
    "50 75 100 150 200 300 400",
    ("Width of the outline", "Breite des Umrisses"),
    ("From fine to thick", "Von fein bis dick"),
)
for color, start, names in (("RED", 200, ("Red", "Rot")), ("GREEN", 67, ("Green", "Grün")), ("BLUE", 43, ("Blue", "Blau"))):
    number(
        f"SELECTION_{color}",
        start,
        " ".join(str(n) for n in sorted({*range(0, 256, 15), start})),
        names,
        ("Part in your own color of the outline", "Anteil in deiner eigenen Farbe des Umrisses"),
        unit="",
    )
choice(
    "LIGHT_LEVELS",
    0,
    [OFF, ("Where monsters appear", "Wo Monster erscheinen"), ("All levels", "Alle Stufen")],
    ("Light on the ground", "Licht am Boden"),
    ("Red is always too dark, yellow only at night", "Rot ist immer zu dunkel, Gelb nur nachts"),
)

page("COLORS", "Colors of the light", "Farben des Lichts")
TIMES = {
    "DAWN": ("Morning and evening", "Morgen und Abend"),
    "NOON": ("Day", "Tag"),
    "NIGHT": ("Night", "Nacht"),
    "RAIN": ("Rain", "Regen"),
    "NETHER": ("Nether", "Nether"),
    "END": ("End", "Ende"),
}
for time in TIMES:
    place(f"[{time}_COLORS]")
for time, names in TIMES.items():
    page(f"{time}_COLORS", *names)
    for part, whole, tips in (
        ("LIGHT", ("Light", "Licht"), ("Straight from the sun or the moon", "Direkt von Sonne oder Mond")),
        ("AIR", ("Sky", "Himmel"), ("The sky and what it lights up", "Der Himmel und was er erhellt")),
    ):
        if part == "LIGHT" and time == "NETHER":
            continue
        for color, colors in (("RED", ("red", "Rot")), ("GREEN", ("green", "Grün")), ("BLUE", ("blue", "Blau"))):
            number(f"{time}_{part}_{color}", 100, AROUND, (f"{whole[0]}: {colors[0]}", f"{whole[1]}: {colors[1]}"), tips)

text("profile", "Quality", "Qualität")
text("profile.comment", "How much the graphics card has to do", "Wie viel die Grafikkarte zu tun bekommt")
PROFILES = {
    "LOW": (
        ("Fast", "Schnell"),
        "SHADOWS=1 SHADOW_PICTURES=3 CLOUDS=1 COLORED_LIGHT=0 LIGHT_REACH=64 LIGHT_FOG=0 RAY_LIGHT=0 RAY_LAMPS=1 SUN_RAYS=0 RAY_MIRRORS=0 LIGHT_SHAFTS=0 REFLECTIONS=1 BLOCK_REFLECTIONS=0 AMBIENT_OCCLUSION=0 RELIEF=0 CAUSTICS=0 shadowMapResolution=1024 shadowDistance=96.0",
    ),
    "MEDIUM": (
        ("Balanced", "Ausgewogen"),
        "SHADOWS=2 SHADOW_PICTURES=2 CLOUDS=2 COLORED_LIGHT=1 LIGHT_REACH=64 LIGHT_FOG=0 RAY_LIGHT=0 RAY_LAMPS=1 SUN_RAYS=0 RAY_MIRRORS=0 LIGHT_SHAFTS=1 REFLECTIONS=2 BLOCK_REFLECTIONS=2 AMBIENT_OCCLUSION=1 RELIEF=50 CAUSTICS=100 shadowMapResolution=2048 shadowDistance=128.0",
    ),
    "HIGH": (
        ("Beautiful", "Schön"),
        "SHADOWS=3 SHADOW_PICTURES=1 CLOUDS=3 COLORED_LIGHT=1 LIGHT_REACH=96 LIGHT_FOG=0 RAY_LIGHT=0 RAY_LAMPS=1 SUN_RAYS=0 RAY_MIRRORS=0 LIGHT_SHAFTS=2 REFLECTIONS=3 BLOCK_REFLECTIONS=2 AMBIENT_OCCLUSION=2 RELIEF=50 CAUSTICS=100 shadowMapResolution=4096 shadowDistance=192.0",
    ),
    "ULTRA": (
        ("Rays", "Strahlen"),
        "SHADOWS=3 SHADOW_PICTURES=1 CLOUDS=3 COLORED_LIGHT=1 LIGHT_REACH=96 LIGHT_FOG=50 RAY_LIGHT=2 RAY_LAMPS=1 SUN_RAYS=2 RAY_MIRRORS=2 LIGHT_SHAFTS=2 REFLECTIONS=3 BLOCK_REFLECTIONS=2 AMBIENT_OCCLUSION=2 RELIEF=50 CAUSTICS=100 shadowMapResolution=4096 shadowDistance=192.0",
    ),
    "WHOLE_GPU": (
        ("I bought the whole GPU, I'm gonna use the whole GPU", "Ich hab die ganze GPU bezahlt, ich nutz die ganze GPU"),
        "SHADOWS=3 SHADOW_PICTURES=1 CLOUDS=3 COLORED_LIGHT=1 LIGHT_REACH=192 LIGHT_FOG=100 RAY_LIGHT=5 RAY_LAMPS=1 SUN_RAYS=3 RAY_MIRRORS=3 LIGHT_SHAFTS=2 REFLECTIONS=3 BLOCK_REFLECTIONS=2 AMBIENT_OCCLUSION=2 RELIEF=50 CAUSTICS=100 shadowMapResolution=8192 shadowDistance=256.0",
    ),
}


def main():
    for name, (names, _) in PROFILES.items():
        text(f"profile.{name}", *names)
    head = "// What players can choose, written by tools/shaderpack/options.py\n"
    (PACK / "lib/options.glsl").write_text(head + "\n".join(defines) + "\n")
    for column, language in ((1, "en_us"), (2, "de_de")):
        (PACK / f"lang/{language}.lang").write_text("".join(f"{line[0]}={line[column]}\n" for line in texts))
    properties = PACK / "shaders.properties"
    lines = volumes() + [f"profile.{name} = {settings}" for name, (_, settings) in PROFILES.items()]
    lines += ["", "screen = <profile> <empty> " + " ".join(f"[{name}]" for name, _ in pages if not name.endswith(("_MORE", "_COLORS")))]
    lines += [f"screen.{name} = {' '.join(items)}" for name, items in pages]
    lines += ["sliders = " + " ".join(sliders)]
    properties.write_text(properties.read_text().split(MARK)[0] + MARK + "\n".join(lines) + "\n")
    print(len(defines), "options on", len(pages), "pages")


if __name__ == "__main__":
    main()
