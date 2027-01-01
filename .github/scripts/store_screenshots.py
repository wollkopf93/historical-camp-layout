"""Builds the Play Store pictures in docs/play/metadata from the app screens of StoreScreenshots.kt.

Usage: python .github/scripts/store_screenshots.py <SCREENSHOT_DIR>
"""

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
FONTS = ROOT / "composeApp/src/commonMain/composeResources/font"
METADATA = ROOT / "docs/play/metadata"
GREEN, GOLD, CREAM = (44, 64, 32), (227, 169, 59), (243, 236, 218)
BEZEL = (17, 20, 17)
# Background: title and subtitle color.
INK = {GREEN: ((255, 248, 232), (205, 228, 184)), GOLD: ((32, 28, 16), (62, 50, 20)), CREAM: ((32, 36, 28), (76, 80, 66))}

SLIDES = [
    ("plan", GREEN, {
        "de": ("Dein Lager,\nmaßstabsgetreu geplant", "52 Vorlagen für Zelte und Sonnensegel,\nmit Abspannung und Maßen in Metern"),
        "en": ("Your camp,\nplanned to scale", "52 tent and sun sail presets,\nwith guy ropes and sizes in metres"),
    }),
    ("auto", GOLD, {
        "de": ("Baut dein Lager\nautomatisch auf", "Zelte und Platz angeben,\nVorschlag aussuchen, fertig"),
        "en": ("Sets up your camp\nfor you", "Enter your tents and site,\npick a suggestion, done"),
    }),
    ("site", CREAM, {
        "de": ("Passt auch auf\nschiefe Plätze", "Ecken ziehen, bis der Umriss stimmt.\nDie Auto-Aufstellung hält sich daran."),
        "en": ("Fits crooked\nsites, too", "Drag the corners to match your site.\nThe auto setup keeps to the outline."),
    }),
    ("check", GREEN, {
        "de": ("Sieh vorher,\nwo es eng wird", "Rot: Zelte stehen sich im Weg.\nOrange: Eingang oder Laufweg zu eng."),
        "en": ("See early where\nit gets tight", "Red: tents are in each other's way.\nOrange: entry or walkway too narrow."),
    }),
    ("people", GOLD, {
        "de": ("Wer kommt mit,\nwer schläft wo?", "Leute, Gäste und Kinder auf Zelte\nverteilen, für jede Nacht"),
        "en": ("Who comes along,\nand who sleeps where?", "Put people, guests and children\nin tents, night by night"),
    }),
    ("group", CREAM, {
        "de": ("Plant zusammen\nin eurer Gruppe", "Per Link einladen und gemeinsam planen,\nauf Handy und Computer"),
        "en": ("Plan together\nwith your group", "Invite with a link and plan together,\non phone and computer"),
    }),
    ("application", GREEN, {
        "de": ("Alles für die\nBewerbung beim Markt", "Bewerbungsblatt als PDF mit Zelten,\nPlatzbedarf, Kontakt und Skizze"),
        "en": ("All you need to\napply for a market", "Application sheet as PDF with tents,\nspace needed, contact and sketch"),
    }),
    ("camps", GOLD, {
        "de": ("Alle Lager der\nSaison im Blick", "Als Liste und Kalender, mit Ort,\nDatum, Notizen und eigenem Plan"),
        "en": ("Your whole season\nat a glance", "As list and calendar, with place,\ndates, notes and a plan for each"),
    }),
]
STORE_LANGUAGE = {"de": "de-DE", "en": "en-US"}


def font(name, size):
    return ImageFont.truetype(str(FONTS / f"{name}.ttf"), size)


def rounded(size, radius):
    """Mask with smooth corners."""
    mask = Image.new("L", (size[0] * 3, size[1] * 3))
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] * 3 - 1, size[1] * 3 - 1), radius * 3, fill=255)
    return mask.resize(size, Image.LANCZOS)


def phone(canvas, screen, x, y, border, radius):
    """Pastes the screen with its top left corner at x, y and a dark frame around it."""
    outer = (screen.width + 2 * border, screen.height + 2 * border)
    canvas.paste(BEZEL, (x - border, y - border), rounded(outer, radius + border))
    canvas.paste(screen, (x, y), rounded(screen.size, radius))


def slide(screen, background, title, subtitle):
    image = Image.new("RGB", (1080, 1920), background)
    draw = ImageDraw.Draw(image)
    title_color, subtitle_color = INK[background]
    for i, line in enumerate(title.split("\n")):
        draw.text((540, 178 + 84 * i), line, title_color, font("fraunces_semibold", 76), anchor="ms")
    for i, line in enumerate(subtitle.split("\n")):
        draw.text((540, 334 + 47 * i), line, subtitle_color, font("inter_regular", 35), anchor="ms")
    phone(image, screen, 153, 476, 16, 52)
    return image


def feature_graphic(screen, icon, subtitle):
    image = Image.new("RGB", (1024, 500), GREEN)
    icon = icon.convert("RGB").resize((136, 136), Image.LANCZOS)
    image.paste(icon, (62, 92), rounded(icon.size, 30))
    draw = ImageDraw.Draw(image)
    draw.text((62, 322), "Lagerplaner", INK[GREEN][0], font("fraunces_semibold", 74), anchor="ls")
    draw.text((62, 376), subtitle, INK[GREEN][1], font("inter_regular", 29), anchor="ls")
    # Runs off the lower edge.
    screen = screen.resize((337, round(screen.height * 337 / screen.width)), Image.LANCZOS)
    phone(image, screen, 597, 50, 6, 28)
    return image


def main(shots):
    icon = Image.open(ROOT / "docs/play/icon-512.png")
    for language, store in STORE_LANGUAGE.items():
        images = METADATA / store / "images"
        out = images / "phoneScreenshots"
        out.mkdir(parents=True, exist_ok=True)
        for old in out.glob("*.png"):
            old.unlink()
        for number, (name, background, captions) in enumerate(SLIDES, 1):
            screen = Image.open(shots / language / f"{name}.png").convert("RGB")
            slide(screen, background, *captions[language]).save(out / f"{number}_{name}.png")
        plan = Image.open(shots / language / "plan.png").convert("RGB")
        tagline = {"de": "Lager maßstabsgetreu planen", "en": "Historical Camp Layout"}[language]
        feature_graphic(plan, icon, tagline).save(images / "featureGraphic.png")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
