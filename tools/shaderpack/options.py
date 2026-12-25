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
choice("SHADOWS", 2, STEPS, ("Shadows", "Schatten"), ("How finely the edges of shadows are drawn", "Wie fein die Ränder der Schatten gezeichnet werden"))
number("shadowDistance", "128.0", "64.0 96.0 128.0 160.0 192.0 256.0 384.0 512.0", ("Shadow distance", "Schattenweite"),
       ("Behind it shadows follow from the light of the blocks", "Dahinter ergeben sich Schatten aus dem Licht der Blöcke"), BLOCKS, constant="float")
number("SHADOW_SOFTNESS", 100, "25 50 75 100 150 200 300", ("Shadow softness", "Weichheit der Schatten"), ("How far edges blur", "Wie weit die Ränder verlaufen"))
choice("LIGHT_SHAFTS", 1, [OFF, ("On", "An"), ("Fine", "Fein")], ("Sunbeams", "Sonnenstrahlen"),
       ("Light between leaves and in mist", "Licht zwischen Blättern und im Dunst"))
number("TORCH_BRIGHTNESS", 100, "50 75 100 125 150 200 300", ("Block light", "Blocklicht"),
       ("Torches, lava and everything else that shines", "Fackeln, Lava und alles andere, was leuchtet"))
number("TORCH_WARMTH", 100, "0 25 50 75 100 125 150", ("Block light warmth", "Wärme des Blocklichts"), ("From white to orange", "Von Weiß bis Orange"))
number("NIGHT_BRIGHTNESS", 100, "25 50 75 100 125 150 200 300", ("Moonlight", "Mondlicht"), ("How bright nights are", "Wie hell Nächte sind"))
number("CAVE_BRIGHTNESS", 100, "0 25 50 75 100 150 200 300 500", ("Dark caves", "Dunkle Höhlen"),
       ("How much can be seen where nothing shines", "Wie viel man dort sieht, wo nichts leuchtet"))
number("HELD_LIGHT", 100, "0 50 75 100 125 150", ("Light in the hand", "Licht in der Hand"),
       ("A torch in the hand lights up its surroundings", "Eine Fackel in der Hand erhellt die Umgebung"), none=OFF)
more()
number("shadowMapResolution", 2048, "1024 1536 2048 3072 4096 8192", ("Shadow detail", "Schattenauflösung"),
       ("Small things only throw a shadow in a large picture", "Kleine Dinge werfen nur in einem großen Bild einen Schatten"), PIXELS, constant="int")
number("sunPathRotation", "0.0", "-60.0 -50.0 -40.0 -30.0 -20.0 -10.0 0.0 10.0 20.0 30.0 40.0 50.0 60.0", ("Path of the sun", "Bahn der Sonne"),
       ("Tilted, there are shadows at noon as well", "Geneigt gibt es auch mittags Schatten"), "°", constant="float")
number("SUN_BRIGHTNESS", 100, AROUND, ("Sunlight", "Sonnenlicht"), ("How bright the sun is", "Wie hell die Sonne scheint"))
number("SKY_BRIGHTNESS", 100, AROUND, ("Light of the sky", "Himmelslicht"), ("How bright shadows are", "Wie hell es im Schatten ist"))
number("LEAF_GLOW", 100, "0 25 50 75 100 150 200", ("Glowing leaves", "Leuchtendes Laub"), ("The sun shines through leaves", "Die Sonne scheint durch Blätter"))
number("CORNER_SHADE", 100, "0 25 50 75 100", ("Shaded corners", "Schattige Ecken"),
       ("How dark it is where blocks meet", "Wie dunkel es ist, wo Blöcke aufeinandertreffen"))
number("SHAFT_STRENGTH", 100, AMOUNTS, ("Strength of sunbeams", "Stärke der Sonnenstrahlen"), ("How bright they are", "Wie hell sie sind"))
number("TORCH_FLICKER", 0, "0 25 50 75 100", ("Flickering light", "Flackerndes Licht"), ("Block light moves like fire", "Blocklicht bewegt sich wie Feuer"), none=OFF)

page("SKY", "Sky", "Himmel")
number("AURORA", 100, "0 25 50 75 100 125 150 200 300", ("Northern lights", "Nordlichter"), ("How bright they are", "Wie hell sie leuchten"), none=OFF)
number("AURORA_NIGHTS", 50, "5 10 20 30 40 50 60 70 80 90 100", ("How often", "Häufigkeit"),
       ("In how many nights there are northern lights", "In wie vielen Nächten es Nordlichter gibt"), (" % of nights", " % der Nächte"))
choice("AURORA_COLORS", 0, [("Turquoise and violet", "Türkis und Violett"), ("Green and red", "Grün und Rot"), ("Blue and pink", "Blau und Rosa"),
                            ("Different each night", "Jede Nacht anders")], ("Colors of the lights", "Farben der Nordlichter"),
       ("From their lower edge to the top", "Vom unteren Rand bis nach oben"))
number("STARS", 100, "0 25 50 75 100 150 200 300", ("Stars", "Sterne"), ("How many there are", "Wie viele es gibt"), none=OFF)
number("MILKY_WAY", 100, "0 25 50 75 100 150 200 300", ("Milky Way", "Milchstraße"), ("A band of light across the night", "Ein Band aus Licht quer durch die Nacht"), none=OFF)
number("SHOOTING_STARS", 4, "0 1 2 4 8 15 30", ("Shooting stars", "Sternschnuppen"), ("How often one falls", "Wie oft eine fällt"), (" per minute", " je Minute"), none=OFF)
choice("RAINBOW", 1, [OFF, ("After rain", "Nach Regen"), ("Always", "Immer")], ("Rainbow", "Regenbogen"),
       ("Opposite the sun when it is not too high", "Gegenüber der Sonne, wenn sie nicht zu hoch steht"))
number("WARMTH", 100, "0 25 50 75 100 125 150 200", ("Warm evenings", "Warme Abende"),
       ("How golden the sun gets when it is low", "Wie golden die Sonne wird, wenn sie tief steht"))
number("HAZE", 100, "0 25 50 75 100 150 200 300 500", ("Haze", "Dunst"),
       ("How soon distant land fades into the sky", "Wie schnell fernes Land im Himmel verschwindet"), none=OFF)
more()
choice("AURORA_PLACE", 0, [("Everywhere", "Überall"), ("Where it snows", "Wo es schneit")], ("Place of the lights", "Ort der Nordlichter"),
       ("Where northern lights can be seen", "Wo Nordlichter zu sehen sind"))
number("AURORA_SPEED", 100, "0 25 50 75 100 150 200 300 500", ("Speed of the lights", "Tempo der Nordlichter"), ("How fast they move", "Wie schnell sie sich bewegen"))
number("AURORA_LIGHT", 100, "0 50 100 150 200 300", ("Light on the land", "Schein auf dem Land"),
       ("Northern lights color the ground", "Nordlichter färben den Boden"), none=OFF)
number("STAR_BRIGHTNESS", 100, "25 50 75 100 150 200 300", ("Brightness of stars", "Helligkeit der Sterne"), ("How bright they are", "Wie hell sie sind"))
number("STAR_TWINKLE", 50, "0 25 50 75 100", ("Twinkling", "Funkeln"), ("Stars flicker", "Sterne flimmern"), none=OFF)
number("RAINBOW_STRENGTH", 100, "25 50 75 100 150 200 300", ("Strength of the rainbow", "Stärke des Regenbogens"), ("How strong its colors are", "Wie kräftig seine Farben sind"))
choice("SUN_SHAPE", 0, [("Round", "Rund"), ("Square", "Eckig")], ("Sun and moon", "Sonne und Mond"), ("Their shape", "Ihre Form"))
number("SUN_SIZE", 100, "50 75 100 125 150 200 300 400", ("Size of the sun", "Größe der Sonne"), ("As seen from the ground", "Vom Boden aus gesehen"))
number("MOON_SIZE", 100, "50 75 100 125 150 200 300 400", ("Size of the moon", "Größe des Mondes"), ("As seen from the ground", "Vom Boden aus gesehen"))
number("SUN_GLOW", 100, "0 25 50 75 100 150 200 300", ("Glow around the sun", "Schein um die Sonne"), ("How bright the sky is next to it", "Wie hell der Himmel neben ihr ist"))
number("BLUE_SKY", 100, "0 25 50 75 100 125 150 200", ("Blue of the sky", "Himmelsblau"), ("From grey to deep blue", "Von Grau bis Tiefblau"))

page("CLOUDY", "Clouds", "Wolken")
choice("CLOUDS", 2, STEPS, ("Clouds", "Wolken"), ("How finely clouds are drawn", "Wie fein Wolken gezeichnet werden"))
choice("CLOUD_STYLE", 0, [("Blocks", "Blöcke"), ("Soft", "Weich")], ("Kind of clouds", "Wolkenart"), ("How clouds look", "Wie Wolken aussehen"))
number("CLOUD_AMOUNT", 100, "40 60 80 100 120 140 160", ("Cloud cover", "Bewölkung"), ("How much of the sky they cover", "Wie viel vom Himmel sie bedecken"))
number("CLOUD_HEIGHT", 192, "96 128 160 192 224 256 320 384 512", ("Cloud height", "Wolkenhöhe"), ("Where they begin", "Wo sie beginnen"), BLOCKS)
number("CLOUD_SPEED", 100, "0 25 50 75 100 150 200 300 500 1000", ("Speed of clouds", "Wolkentempo"), ("How fast they pass", "Wie schnell sie ziehen"))
switch("CLOUD_SHADOWS", True, ("Cloud shadows", "Wolkenschatten"), ("They pass over the land", "Sie ziehen über das Land"))
more()
number("CLOUD_THICKNESS", 100, "50 75 100 150 200 300", ("Thickness", "Dicke"), ("From flat to towering", "Von flach bis aufgetürmt"))
number("CLOUD_WIDTH", 100, "50 75 100 125 150 200 300", ("Width", "Breite"), ("How large single clouds are", "Wie groß einzelne Wolken sind"))
number("CLOUD_OPACITY", 95, "20 30 40 50 60 70 80 90 95 100", ("Opacity", "Deckkraft"), ("How little sky shines through", "Wie wenig Himmel durchscheint"))
number("CLOUD_BRIGHTNESS", 100, "50 75 90 100 110 125 150 200", ("Brightness", "Helligkeit"), ("From grey to bright white", "Von Grau bis strahlend Weiß"))
number("CLOUD_SHADE", 100, "25 50 75 100 125", ("Strength of cloud shadows", "Stärke der Wolkenschatten"), ("How dark it gets below them", "Wie dunkel es unter ihnen wird"))

page("WATER", "Water", "Wasser")
number("WAVES", 100, "0 25 50 75 100 125 150 200 300", ("Waves", "Wellen"), ("How high they are", "Wie hoch sie sind"), none=OFF)
number("WAVE_SPEED", 100, "25 50 75 100 125 150 200 300", ("Wave speed", "Wellentempo"), ("How fast they roll", "Wie schnell sie rollen"))
choice("REFLECTIONS", 2, [OFF, ("Sky", "Himmel"), ("Land", "Landschaft"), ("Fine", "Fein")], ("Reflections", "Spiegelungen"), ("What water mirrors", "Was sich im Wasser spiegelt"))
number("WATER_CLARITY", 100, "25 50 75 100 150 200 300 500", ("Water clarity", "Wasserklarheit"), ("How deep one can look", "Wie tief man blicken kann"))
number("FOAM", 100, "0 25 50 75 100 150 200", ("Foam", "Schaum"), ("Along the shore and where waves break", "Am Ufer und wo Wellen brechen"), none=OFF)
number("CAUSTICS", 100, "0 25 50 75 100 150 200", ("Light on the ground", "Licht am Grund"),
       ("Waves gather sunlight on the ground of the sea", "Wellen bündeln Sonnenlicht auf dem Meeresgrund"), none=OFF)
number("WATER_TEXTURE", 0, "0 25 50 75 100 150 200", ("Water texture", "Wassertextur"),
       ("Shows what the resource pack draws on water", "Zeigt, was das Ressourcenpaket auf Wasser zeichnet"), none=OFF)
more()
number("SWELL", 100, AMOUNTS, ("Swell", "Dünung"), ("The long waves", "Die langen Wellen"), none=OFF)
number("CHOP", 100, AMOUNTS, ("Middle waves", "Mittlere Wellen"), ("Those in between", "Die dazwischen"), none=OFF)
number("RIPPLES", 100, AMOUNTS, ("Ripples", "Kräuselung"), ("The short waves close by", "Die kurzen Wellen in der Nähe"), none=OFF)
number("WAVE_LENGTH", 100, "50 75 100 125 150 200 300", ("Length of waves", "Wellenlänge"), ("From crest to crest", "Von Kamm zu Kamm"))
number("FAR_WAVES", 100, AMOUNTS, ("Waves far away", "Ferne Wellen"), ("How much of them is left in the distance", "Wie viel in der Ferne davon bleibt"))
number("MIRROR_STRENGTH", 100, "25 50 75 100 125 150", ("Strength of reflections", "Stärke der Spiegelungen"), ("How much water mirrors", "Wie stark Wasser spiegelt"))
number("GLINT", 100, AMOUNTS, ("Glitter of the sun", "Sonnenglitzern"), ("The bright path below the sun", "Die helle Bahn unter der Sonne"), none=OFF)
number("REFRACTION", 100, AMOUNTS, ("Refraction", "Lichtbrechung"), ("Waves bend what lies below them", "Wellen verzerren, was unter ihnen liegt"), none=OFF)
number("CLOUD_SHADE_WATER", 50, "0 25 50 75 100", ("Cloud shadows on water", "Wolkenschatten auf Wasser"), ("How dark they are there", "Wie dunkel sie dort sind"), none=OFF)
number("BIOME_WATER", 55, "0 25 55 75 100", ("Color of the biome", "Farbe des Bioms"), ("How much of it water takes on", "Wie viel davon das Wasser annimmt"))
number("WATER_RED", 100, AMOUNTS, ("Red in water", "Rot im Wasser"), ("Part of its own color", "Anteil an seiner eigenen Farbe"))
number("WATER_GREEN", 100, AMOUNTS, ("Green in water", "Grün im Wasser"), ("Part of its own color", "Anteil an seiner eigenen Farbe"))
number("WATER_BLUE", 100, AMOUNTS, ("Blue in water", "Blau im Wasser"), ("Part of its own color", "Anteil an seiner eigenen Farbe"))
number("DIVING_CLARITY", 100, "25 50 75 100 150 200 300 500", ("Sight under water", "Sicht unter Wasser"), ("How far divers can look", "Wie weit Taucher sehen"))

page("WIND", "Wind and plants", "Wind und Pflanzen")
switch("WAVING_PLANTS", True, ("Waving plants", "Wehende Pflanzen"), ("Grass, leaves and vines move in the wind", "Gras, Blätter und Ranken bewegen sich im Wind"))
number("WIND_STRENGTH", 100, "25 50 75 100 125 150 200 300", ("Strength of the wind", "Windstärke"), ("How far they bend", "Wie weit sie sich biegen"))
number("WIND_SPEED", 100, "25 50 75 100 125 150 200 300", ("Speed of the wind", "Windtempo"), ("How fast they move", "Wie schnell sie sich bewegen"))

page("PICTURE", "Picture", "Bild")
number("BRIGHTNESS", 100, "50 60 70 80 90 100 110 120 130 140 160 200", ("Brightness", "Helligkeit"), ("Of the whole picture", "Des ganzen Bildes"))
number("CONTRAST", 100, "0 25 50 75 90 100 110 125 150", ("Contrast", "Kontrast"), ("Between dark and bright", "Zwischen Dunkel und Hell"))
number("SATURATION", 100, "0 25 50 60 70 80 90 100 110 120 130 140 160 200", ("Colors", "Farben"), ("From pale to strong", "Von blass bis kräftig"))
number("BLOOM", 100, "0 25 50 75 100 150 200 300", ("Glow", "Leuchten"), ("Bright things light up what is next to them", "Helles strahlt auf seine Umgebung ab"), none=OFF)
number("SHARPNESS", 50, "0 25 50 75 100 150", ("Sharpness", "Schärfe"), ("Brings out fine detail", "Hebt feine Einzelheiten hervor"), none=OFF)
switch("SMOOTHING", True, ("Smooth edges", "Kantenglättung"), ("Puts several pictures together", "Setzt mehrere Bilder zusammen"))
number("VIGNETTE", 0, "0 25 50 75 100 150 200", ("Dark corners", "Dunkle Bildecken"), ("The picture gets darker towards its corners", "Das Bild wird zu den Ecken hin dunkler"), none=OFF)
more()
number("VIBRANCE", 100, "0 25 50 75 100 125 150 200", ("Pale colors", "Blasse Farben"), ("Makes only those stronger that are pale", "Macht nur die kräftiger, die blass sind"))
number("NIGHT_VISION", 100, "0 25 50 75 100 125 150", ("Pale nights", "Blasse Nächte"), ("In the dark colors fade, as they do for eyes", "Im Dunkeln verblassen Farben wie für das Auge"), none=OFF)
number("RED", 100, AROUND, ("Red", "Rot"), ("Part in the whole picture", "Anteil im ganzen Bild"))
number("GREEN", 100, AROUND, ("Green", "Grün"), ("Part in the whole picture", "Anteil im ganzen Bild"))
number("BLUE", 100, AROUND, ("Blue", "Blau"), ("Part in the whole picture", "Anteil im ganzen Bild"))
number("GRAIN", 0, "0 25 50 75 100 150 200", ("Film grain", "Filmkorn"), ("Fine noise as on film", "Feines Rauschen wie auf Film"), none=OFF)
number("COLOR_FRINGES", 0, "0 25 50 75 100 150 200", ("Color fringes", "Farbsäume"), ("As at the edge of a lens", "Wie am Rand einer Linse"), none=OFF)

text("profile", "Quality", "Qualität")
text("profile.comment", "How much the graphics card has to do", "Wie viel die Grafikkarte zu tun bekommt")
PROFILES = {
    "LOW": (("Fast", "Schnell"), "SHADOWS=1 CLOUDS=1 LIGHT_SHAFTS=0 REFLECTIONS=1 CAUSTICS=0 shadowMapResolution=1024 shadowDistance=96.0"),
    "MEDIUM": (("Balanced", "Ausgewogen"), "SHADOWS=2 CLOUDS=2 LIGHT_SHAFTS=1 REFLECTIONS=2 CAUSTICS=100 shadowMapResolution=2048 shadowDistance=128.0"),
    "HIGH": (("Beautiful", "Schön"), "SHADOWS=3 CLOUDS=3 LIGHT_SHAFTS=2 REFLECTIONS=3 CAUSTICS=100 shadowMapResolution=4096 shadowDistance=192.0"),
}


def main():
    for name, (names, _) in PROFILES.items():
        text(f"profile.{name}", *names)
    head = "// What players can choose, written by tools/shaderpack/options.py\n"
    (PACK / "lib/options.glsl").write_text(head + "\n".join(defines) + "\n")
    for column, language in ((1, "en_us"), (2, "de_de")):
        (PACK / f"lang/{language}.lang").write_text("".join(f"{line[0]}={line[column]}\n" for line in texts))
    properties = PACK / "shaders.properties"
    lines = [f"profile.{name} = {settings}" for name, (_, settings) in PROFILES.items()]
    lines += ["", "screen = <profile> <empty> " + " ".join(f"[{name}]" for name, _ in pages if not name.endswith("_MORE"))]
    lines += [f"screen.{name} = {' '.join(items)}" for name, items in pages]
    lines += ["sliders = " + " ".join(sliders)]
    properties.write_text(properties.read_text().split(MARK)[0] + MARK + "\n".join(lines) + "\n")
    print(len(defines), "options on", len(pages), "pages")


if __name__ == "__main__":
    main()
