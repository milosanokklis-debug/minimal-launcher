"""Turns a picture into ASCII art for a drawing in app/src/main/assets/art. Needs Pillow: pip install pillow

usage: picture_to_ascii.py <picture> <columns> [--invert]

Prints the art. The bright parts of the picture become letters and the dark parts stay empty, so the subject has to be
bright on a dark background; --invert is for a dark subject on a bright one. At most 69 columns fit the smallest phone.
"""

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont, ImageOps

FONT = Path(__file__).parent.parent / "app/src/main/res/font/jetbrains_mono.ttf"
LETTERS = " .'`,:;~-_=+*\"\\/|()<>oxsvcXOe08%#@&"
# The size in pixels of the place of one letter, about as high for its width as on the phone.
WIDTH, HEIGHT = 5, 9
# Darker places than this, of 255, stay empty.
EMPTY = 14


def pixels_of(image):
    return list(image.tobytes())


def letter_shapes():
    """The pixels of each letter, blurred, so that a letter also suits a line that is a bit beside its own."""
    font = ImageFont.truetype(str(FONT), 4 * HEIGHT * 7 // 8)
    shapes = {}
    for letter in LETTERS:
        image = Image.new("L", (4 * WIDTH, 4 * HEIGHT))
        ImageDraw.Draw(image).text((2 * WIDTH, 2 * HEIGHT), letter, font=font, fill=255, anchor="mm")
        shapes[letter] = pixels_of(image.filter(ImageFilter.GaussianBlur(2)).resize((WIDTH, HEIGHT)))
    brightest = max(sum(shape) for shape in shapes.values()) / (WIDTH * HEIGHT)
    return {letter: [value * 255 / brightest for value in shape] for letter, shape in shapes.items()}


def best_letter(place, shapes):
    mean = sum(place) / len(place)
    if mean < EMPTY:
        return " "

    def difference(letter):
        shape = shapes[letter]
        by_pixel = sum((a - b) ** 2 for a, b in zip(shape, place))
        return by_pixel + 0.6 * len(place) * (sum(shape) / len(shape) - mean) ** 2

    return min(shapes, key=difference)


def to_ascii(picture, columns, invert=False):
    """The lines of [picture], a Pillow image, as [columns] letters, without empty places around them."""
    flat = Image.new("RGBA", picture.size, "white" if invert else "black")
    flat.alpha_composite(picture.convert("RGBA"))
    gray = ImageOps.autocontrast(ImageOps.invert(flat.convert("L")) if invert else flat.convert("L"), cutoff=1)
    rows = max(1, round(columns * gray.height / gray.width * WIDTH / HEIGHT))
    gray = gray.resize((columns * WIDTH, rows * HEIGHT))
    shapes = letter_shapes()
    lines = []
    for y in range(0, gray.height, HEIGHT):
        places = (pixels_of(gray.crop((x, y, x + WIDTH, y + HEIGHT))) for x in range(0, gray.width, WIDTH))
        lines.append("".join(best_letter(place, shapes) for place in places).rstrip())
    while lines and not lines[0]:
        lines.pop(0)
    while lines and not lines[-1]:
        lines.pop()
    margin = min((len(line) - len(line.lstrip()) for line in lines if line), default=0)
    return [line[margin:] for line in lines]


def main(arguments):
    names = [argument for argument in arguments if argument != "--invert"]
    if len(names) != 2 or not names[1].isdigit() or names[1] == "0":
        sys.exit(__doc__)
    print("\n".join(to_ascii(Image.open(names[0]), int(names[1]), invert="--invert" in arguments)))


if __name__ == "__main__":
    main(sys.argv[1:])
