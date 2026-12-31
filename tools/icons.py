"""Drawing small pictures, and writing files. Used by make_hunt.py, make_runes.py and make_guilds.py."""
import json
import random

from PIL import Image, ImageDraw


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t") + "\n")


def tone(color, by):
    return tuple(max(0, min(255, round(c + (255 - c) * by if by > 0 else c * (1 + by)))) for c in color)


class Icon:
    """Layers of flat shapes. Each gets a dark edge, light from the upper left and a little grain."""

    def __init__(self, name):
        self.image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.dice = random.Random(name)

    def shape(self, color, *polygons, grain=0.06, edge=-0.6):
        mask = Image.new("1", (16, 16), 0)
        pen = ImageDraw.Draw(mask)
        for points in polygons:
            if len(points) == 1:
                x, y, r, s = points[0]
                pen.ellipse((x - r, y - s, x + r, y + s), fill=1)
            elif isinstance(points[0], int):
                pen.line(points[1:], fill=1, width=points[0])
            else:
                pen.polygon(points, fill=1)
        inside = {(x, y) for x in range(16) for y in range(16) if mask.getpixel((x, y))}
        rim = {(x, y) for x, y in inside if any((x + a, y + b) not in inside for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))}
        for x, y in inside:
            if (x, y) in rim:
                by = edge + (0.18 if (x - 1, y) not in inside or (x, y - 1) not in inside else 0)
            elif (x - 1, y) in rim and (x, y - 1) in rim or (x - 1, y - 1) in rim and (x, y - 1) in rim:
                by = 0.45
            elif (x + 1, y) in rim or (x, y + 1) in rim:
                by = -0.28
            else:
                by = 0.06
            self.image.putpixel((x, y), tone(color, by + self.dice.uniform(-grain, grain)) + (255,))
        return self

    def line(self, color, *points):
        ImageDraw.Draw(self.image).line(points, fill=color + (255,))
        return self

    def dots(self, color, *points):
        for point in points:
            self.image.putpixel(point, color + (255,))
        return self
