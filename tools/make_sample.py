#!/usr/bin/env python3
"""Writes the mod's built-in sample world.

The world is made up, but the three files have the format of a real export: legends.xml as Dwarf Fortress writes it, and
legends_plus.xml and world_map.csv as DFHack's exportlegends does. The result is the same on every run.
"""
import math
import random
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "core/src/main/resources/dfworlds/sample"
PREFIX = "sample-00125-01-01"
SIZE = 33
YEAR = 125
rng = random.Random(1)

BIOMES = """MOUNTAIN GLACIER TUNDRA SWAMP_TEMPERATE_FRESHWATER SWAMP_TEMPERATE_SALTWATER MARSH_TEMPERATE_FRESHWATER
MARSH_TEMPERATE_SALTWATER SWAMP_TROPICAL_FRESHWATER SWAMP_TROPICAL_SALTWATER SWAMP_MANGROVE MARSH_TROPICAL_FRESHWATER
MARSH_TROPICAL_SALTWATER FOREST_TAIGA FOREST_TEMPERATE_CONIFER FOREST_TEMPERATE_BROADLEAF FOREST_TROPICAL_CONIFER
FOREST_TROPICAL_DRY_BROADLEAF FOREST_TROPICAL_MOIST_BROADLEAF GRASSLAND_TEMPERATE SAVANNA_TEMPERATE SHRUBLAND_TEMPERATE
GRASSLAND_TROPICAL SAVANNA_TROPICAL SHRUBLAND_TROPICAL DESERT_BADLAND DESERT_ROCK DESERT_SAND OCEAN_TROPICAL
OCEAN_TEMPERATE OCEAN_ARCTIC""".split()


# --- Terrain ---------------------------------------------------------------------------------------------------------

def make_noise(cells):
    grid = [[rng.random() for _ in range(cells + 2)] for _ in range(cells + 2)]

    def at(x, y):
        fx, fy = x / SIZE * cells, y / SIZE * cells
        ix, iy = int(fx), int(fy)
        u, v = fx - ix, fy - iy
        u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
        top = grid[iy][ix] * (1 - u) + grid[iy][ix + 1] * u
        low = grid[iy + 1][ix] * (1 - u) + grid[iy + 1][ix + 1] * u
        return top * (1 - v) + low * v
    return at


coarse, fine, wet, wild, evil = (make_noise(n) for n in (4, 9, 5, 4, 3))
XY = [(x, y) for y in range(SIZE) for x in range(SIZE)]


def ridge(x, y):
    """A mountain range that crosses the north of the continent."""
    return max(0.0, 1 - abs(y - (10 + 3 * math.sin(x / 4))) / 3.2) if 8 <= x <= 24 else 0.0


elevation = {}
for x, y in XY:
    edge = max(abs(x - 16), abs(y - 16)) / 16
    land = 1.25 - 1.35 * edge ** 2.2 + (coarse(x, y) - 0.5) * 0.7 + (fine(x, y) - 0.5) * 0.3
    height = 60 + land * 62
    if height >= 100:
        height = min(height, 138) + ridge(x, y) * 130
    elevation[x, y] = max(5, min(395, round(height)))


def is_ocean(p):
    return elevation[p] < 100


def neighbours(p):
    x, y = p
    return [q for q in ((x, y - 1), (x, y + 1), (x - 1, y), (x + 1, y)) if q in elevation]


biome = {}
for p in XY:
    x, y = p
    height, rain, warmth = elevation[p], wet(x, y), y / (SIZE - 1)
    if height < 100:
        name = "OCEAN_ARCTIC" if warmth < 0.12 else "OCEAN_TROPICAL" if warmth > 0.7 else "OCEAN_TEMPERATE"
    elif height >= 150:
        name = "MOUNTAIN"
    elif warmth < 0.14:
        name = "GLACIER"
    elif warmth < 0.24:
        name = "TUNDRA"
    elif warmth < 0.34:
        name = "FOREST_TAIGA"
    elif warmth < 0.68:
        name = ("DESERT_ROCK" if rain < 0.2 else "GRASSLAND_TEMPERATE" if rain < 0.42 else "SHRUBLAND_TEMPERATE" if rain < 0.5
                else "FOREST_TEMPERATE_BROADLEAF" if rain < 0.68 else "FOREST_TEMPERATE_CONIFER" if rain < 0.8
                else "MARSH_TEMPERATE_FRESHWATER")
    else:
        name = ("DESERT_SAND" if rain < 0.36 else "SAVANNA_TROPICAL" if rain < 0.55
                else "FOREST_TROPICAL_MOIST_BROADLEAF" if rain < 0.8 else "SWAMP_TROPICAL_FRESHWATER")
    biome[p] = name

evilness = {p: min(100, round(100 * max(0, evil(*p) * 1.25 - 0.12))) for p in XY}
savagery = {p: min(100, round(100 * wild(*p))) for p in XY}
# The goblins' corner of the world is always evil, and the elves' is always good.
for p in XY:
    if math.dist(p, (24, 23)) < 4.5:
        evilness[p] = max(evilness[p], 80)
    if math.dist(p, (9, 21)) < 4:
        evilness[p] = min(evilness[p], 20)

mountains = sorted((p for p in XY if biome[p] == "MOUNTAIN"), key=lambda p: -elevation[p])
peaks = []
for p in mountains:
    if all(math.dist(p, q) > 3 for q in peaks) and len(peaks) < 4:
        peaks.append(p)
volcano = peaks[1]
volcanism = {p: 100 if p == volcano else max(0, 60 - round(12 * math.dist(p, volcano))) for p in XY}


def flow_to_sea(start):
    """The cheapest way to the ocean, preferring to go downhill."""
    cost, came, open_set = {start: 0}, {}, {start}
    while open_set:
        p = min(open_set, key=lambda q: (cost[q], q))
        open_set.remove(p)
        if is_ocean(p):
            path = [p]
            while path[-1] in came:
                path.append(came[path[-1]])
            return path[::-1]
        for q in neighbours(p):
            step = cost[p] + 1 + max(0, elevation[q] - elevation[p]) * 2
            if step < cost.get(q, 1e9):
                cost[q], came[q] = step, p
                open_set.add(q)


rivers, wet_tiles = [], set()
for source in sorted((p for p in mountains if elevation[p] < 215), key=lambda p: (-p[1], p[0])):
    path = flow_to_sea(source)
    if len(path) < 6 or any(q in wet_tiles for p in path[:3] for q in [p, *neighbours(p)]):
        continue
    for i, p in enumerate(path):
        if p in wet_tiles:
            path = path[:i + 1]
            break
    rivers.append(path)
    wet_tiles.update(path[:-1])
    if len(rivers) == 4:
        break

river_dirs = {}
BITS = {(0, -1): (1, 2), (0, 1): (2, 1), (-1, 0): (4, 8), (1, 0): (8, 4)}
for path in rivers:
    for a, b in zip(path, path[1:]):
        out, back = BITS[b[0] - a[0], b[1] - a[1]]
        river_dirs[a] = river_dirs.get(a, 0) | out
        river_dirs[b] = river_dirs.get(b, 0) | back

lakes = [p for p in XY if biome[p] == "MARSH_TEMPERATE_FRESHWATER" and p not in wet_tiles][:2]


# --- Names -----------------------------------------------------------------------------------------------------------

SOUNDS = {
    "DWARF": "ur ist kod ol zon dak um rith bom ineth ked lol ïton ber ösh mor tun êrith deb asz".split(),
    "HUMAN": "am ro sla dem ot ushu ka ngo pe sto olsm bi nam eth ra tu".split(),
    "ELF": "ila cethe mi thile a fari ne lora sela imi rele theni ávo a eni".split(),
    "GOBLIN": "sno dang ngo xu stra bax osp ûk goz am ust smu zolak nguslu".split(),
    "KOBOLD": "jla gil kro bu fli dib tri lo".split(),
}
FIRST = "bronze silver golden iron oaken ashen frozen burning silent hollow bright grim ancient crimson pale stout".split()
SECOND = ("hammer anvil crown river tower shield flame wood dagger moon lantern gate oath fang hall mirror "
          "boulder petal spear barrel").split()


def own_name(race, parts=2):
    return "".join(rng.choice(SOUNDS[race]) for _ in range(parts))


used = set()


def english():
    while True:
        name = rng.choice(FIRST) + rng.choice(SECOND)
        if name not in used:
            used.add(name)
            return name


def group_name():
    return f"the {rng.choice(FIRST)} {rng.choice(SECOND)}s of {rng.choice(SECOND)}s"


# --- People and places -----------------------------------------------------------------------------------------------

figures, entities, sites, artifacts, events, collections, texts = [], [], [], [], [], [], []


def add_figure(race, name, birth, job="standard", death=-1, sex=None, caste=None, **more):
    sex = rng.randint(0, 1) if sex is None else sex
    figure = dict(id=len(figures), name=name, race=race, caste=caste or ("FEMALE", "MALE")[sex], sex=sex, birth=birth,
                  death=death, job=job, entity=[], site=[], hf=[], skill=[], sphere=[], vague=[], holds=[], flags=[])
    figure.update(more)
    figures.append(figure)
    return figure


def person(race, birth=None, job="standard", **more):
    birth = birth if birth is not None else YEAR - rng.randint(20, 60)
    return add_figure(race, f"{own_name(race)} {english()}", birth, job, **more)


def add_entity(kind, race, name, parent=None):
    entity = dict(id=len(entities), type=kind, race=race, name=name, parent=parent, children=[], positions=[],
                  assignments=[], members=[], worship=[])
    entities.append(entity)
    if parent is not None:
        parent["children"].append(entity["id"])
    return entity


def join(figure, entity, link="member"):
    figure["entity"].append((link, entity["id"]))
    entity["members"].append(figure["id"])


def add_event(year, game_type, plus_type=None, plus=(), **fields):
    event = dict(id=None, year=year, seconds=rng.randrange(0, 403200), type=game_type, fields=fields,
                 plus_type=plus_type, plus=dict(plus))
    events.append(event)
    return event


def appoint(entity, title, holder, year, female=None):
    names = dict(name=title) if female is None else dict(name_male=title, name_female=female)
    position = dict(id=len(entity["positions"]), **names)
    entity["positions"].append(position)
    entity["assignments"].append(dict(id=len(entity["assignments"]), histfig=holder["id"], position_id=position["id"]))
    if ("member", entity["id"]) not in holder["entity"]:
        join(holder, entity)
    holder["positions"] = holder.get("positions", []) + [(position["id"], entity["id"], year)]
    title = title if female is None or holder["sex"] == 1 else female
    add_event(year, "add hf entity link", "add_hf_entity_link",
              dict(civ=entity["id"], histfig=holder["id"], link_type="position", position=title),
              civ_id=entity["id"], hfid=holder["id"], link="position", position_id=position["id"])


taken = set()


def place(want, near, spread=99):
    """The best free tile near a point."""
    options = [p for p in XY if p not in taken and want(p) and math.dist(p, near) <= spread]
    best = min(options, key=lambda p: (math.dist(p, near), p))
    taken.add(best)
    return best


def is_land(p):
    return not is_ocean(p) and biome[p] != "MOUNTAIN" and p not in lakes


EXTENT = {"town": 12, "fortress": 5, "mountain halls": 4, "hillocks": 3, "hamlet": 4, "forest retreat": 6, "dark fortress": 10,
          "dark pits": 3, "tower": 2, "tomb": 1, "cave": 1, "lair": 1, "camp": 2, "monastery": 3}


def add_site(kind, tile, civ=None, year=None, government=True, ruined=None):
    size = EXTENT[kind]
    left, top = tile[0] * 16 + (16 - size) // 2, tile[1] * 16 + (16 - size) // 2
    site = dict(id=len(sites) + 1, type=kind, name=english(), tile=tile, civ=civ, owner=None, structures=[],
                rect=(left, top, left + size - 1, top + size - 1))
    sites.append(site)
    if civ is not None:
        owner = civ
        if government:
            owner = add_entity("sitegovernment", civ["race"], group_name(), civ)
        site["government"] = owner
        site["owner"] = None if ruined else owner
        add_event(year, "created site", civ_id=civ["id"], site_civ_id=owner["id"], site_id=site["id"])
    return site


def add_building(site, kind, name=None, entity=None, deity=None, residents=()):
    building = dict(id=len(site["structures"]), type=kind, name=name or f"the {rng.choice(FIRST)} {rng.choice(SECOND)}",
                    name2=own_name((site["civ"] or {}).get("race", "HUMAN"), 3), entity=entity, deity=deity,
                    residents=[f["id"] for f in residents])
    site["structures"].append(building)
    return building


def kill(victim, slayer, site, year, cause="struck", weapon=-1):
    victim["death"] = year
    return add_event(year, "hf died", "hist_figure_died",
                     dict(victim_hf=victim["id"], slayer_hf=slayer["id"], slayer_race=slayer["race"].lower(), slayer_caste=slayer["sex"],
                          site=site["id"], death_cause=cause),
                     hfid=victim["id"], slayer_hfid=slayer["id"], slayer_race=slayer["race"], slayer_caste=slayer["caste"],
                     slayer_item_id=weapon, slayer_shooter_item_id=-1, cause=cause, site_id=site["id"], subregion_id=-1, feature_layer_id=-1)


def settle(figure, site, link="home site building"):
    figure["site"].append((link, site["id"], 0 if site["structures"] else -1))
    add_event(max(1, figure["birth"] + 12), "change hf state", "change_hf_state",
              dict(hfid=figure["id"], state="settled", site=site["id"]),
              hfid=figure["id"], state="settled", reason="none", site_id=site["id"], subregion_id=-1, feature_layer_id=-1,
              coords=f"{site['tile'][0]},{site['tile'][1]}")


gods = {}
for race, title, spheres in (("DWARF", "deity", ("mountains", "metals")), ("DWARF", "deity", ("death", "blight")),
                             ("HUMAN", "deity", ("sun", "agriculture")), ("ELF", "force", ("nature", "trees"))):
    god = add_figure(race, own_name(race, 3), -1, "standard", sphere=list(spheres), flags=[title])
    gods.setdefault(race, []).append(god)

civs = {}
for race, kind in (("DWARF", "MOUNTAIN"), ("HUMAN", "PLAIN"), ("ELF", "FOREST"), ("GOBLIN", "EVIL"), ("KOBOLD", "CAVE")):
    civs[race] = add_entity("civilization", race, group_name())
    civs[race]["worship"] = [g["id"] for g in gods.get(race, [])]

halls = lambda p: is_land(p) and any(biome[q] == "MOUNTAIN" for q in neighbours(p))
plan = [
    ("DWARF", "fortress", halls, (14, 12), 3), ("DWARF", "mountain halls", halls, (20, 12), 9),
    ("DWARF", "hillocks", is_land, (15, 14), 14), ("DWARF", "hillocks", is_land, (11, 13), 20),
    ("HUMAN", "town", is_land, (16, 19), 2), ("HUMAN", "town", is_land, (18, 26), 25),
    ("HUMAN", "hamlet", is_land, (14, 20), 6), ("HUMAN", "hamlet", is_land, (17, 21), 8),
    ("HUMAN", "hamlet", is_land, (19, 24), 30), ("HUMAN", "monastery", is_land, (13, 24), 41),
    ("ELF", "forest retreat", is_land, (9, 21), 1), ("ELF", "forest retreat", is_land, (7, 18), 17),
    ("GOBLIN", "dark fortress", is_land, (24, 23), 2), ("GOBLIN", "dark pits", is_land, (25, 20), 12),
    ("GOBLIN", "dark pits", is_land, (23, 26), 33), ("KOBOLD", "cave", is_land, (22, 15), 1),
]
by_race = {}
for race, kind, want, near, year in plan:
    by_race.setdefault(race, []).append(add_site(kind, place(want, near), civs[race], year))
ruins = [add_site("fortress", place(halls, (9, 9)), civs["DWARF"], 5, ruined=True),
         add_site("hamlet", place(is_land, (21, 21)), civs["HUMAN"], 11, ruined=True),
         add_site("tower", place(is_land, (12, 17)), civs["HUMAN"], 28, ruined=True)]
tower = add_site("tower", place(is_land, (22, 28)), add_entity("outcast", "HUMAN", "the pale mirrors"), 70, government=False)
tomb = add_site("tomb", place(is_land, (15, 23)), civs["HUMAN"], 60, ruined=True)
lairs = [add_site("lair", place(is_land, near)) for near in ((18, 14), (10, 26), (26, 17))]
camp = add_site("camp", place(is_land, (20, 18)), add_entity("nomadicgroup", "HUMAN", "the crimson fangs"), 118, government=False)

fortress, town, town2, retreat, pits = by_race["DWARF"][0], by_race["HUMAN"][0], by_race["HUMAN"][1], by_race["ELF"][0], by_race["GOBLIN"][0]

faiths = []
for race, god, site in (("DWARF", gods["DWARF"][0], fortress), ("HUMAN", gods["HUMAN"][0], town)):
    faith = add_entity("religion", race, f"the order of {god['name']}", civs[race])
    faith["worship"] = [god["id"]]
    faiths.append(faith)
    priest = person(race, job="priest")
    settle(priest, site)
    appoint(faith, "high priest", priest, 110, "high priestess")
    add_building(site, "temple", entity=faith, deity=god, residents=[priest])

# Rulers, then ordinary people in every living settlement.
rulers = {}
for race, title, female in (("DWARF", "king", "queen"), ("HUMAN", "lord", "lady"), ("ELF", "druid", None)):
    old = person(race, birth=-30, death=88)
    appoint(civs[race], title, old, 1, female)
    heir = person(race, birth=50)
    old["hf"].append(("child", heir["id"], 100))
    heir["hf"].append(("father" if old["sex"] else "mother", old["id"], 100))
    civs[race]["assignments"].pop()
    civs[race]["positions"].pop()
    appoint(civs[race], title, heir, 88, female)
    settle(heir, by_race[race][0], "seat of power")
    rulers[race] = heir
demon = add_figure("DEMON_1", f"{own_name('GOBLIN')} the {rng.choice(FIRST)} fang", -1, "standard", caste="DEFAULT",
                   sphere=["torture", "darkness"])
appoint(civs["GOBLIN"], "master", demon, 2)
settle(demon, pits, "seat of power")
rulers["GOBLIN"] = demon

SKILLS = {"hammerman": "HAMMER", "swordsman": "SWORD", "bowman": "BOW", "axeman": "AXE", "blacksmith": "FORGE_WEAPON",
          "farmer": "PLANT", "trader": "APPRAISAL", "miner": "MINING", "tavern keeper": "CONVERSATION"}
JOBS = {"DWARF": ["hammerman", "blacksmith", "miner", "axeman"], "HUMAN": ["swordsman", "farmer", "trader", "tavern keeper"],
        "ELF": ["bowman", "standard", "trader"], "GOBLIN": ["swordsman", "axeman", "standard"], "KOBOLD": ["standard"]}
TITLES = {"DWARF": "mayor", "HUMAN": "mayor", "ELF": "acorn elder", "GOBLIN": "overseer", "KOBOLD": "chieftain"}
residents = {}
for race, homes in by_race.items():
    for site in homes:
        people = []
        for _ in range({"town": 9, "fortress": 8, "dark fortress": 7}.get(site["type"], 4)):
            job = rng.choice(JOBS[race])
            figure = person(race, job=job)
            join(figure, civs[race])
            join(figure, site["government"])
            if job in SKILLS:
                figure["skill"].append((SKILLS[job], rng.randrange(700, 22000, 100)))
            settle(figure, site)
            people.append(figure)
        appoint(site["government"], TITLES[race], people[0], YEAR - rng.randint(1, 15))
        a, b = people[1], people[2]
        a["hf"].append(("spouse", b["id"], 100))
        b["hf"].append(("spouse", a["id"], 100))
        people[0]["vague"].append(("jealous_relationship_grudge", people[3]["id"]))
        people[3]["vague"].append(("jealous_relationship_grudge", people[0]["id"]))
        a["vague"].append(("childhood_friend", people[0]["id"]))
        residents[site["id"]] = people
for site in (fortress, town, town2, by_race["DWARF"][1]):
    keeper = residents[site["id"]][1]
    add_building(site, "inn tavern", residents=[keeper])
    add_building(site, "market" if site["type"] == "town" else "guildhall")
    add_building(site, "keep" if site["type"] == "town" else "mead hall", residents=[residents[site["id"]][0]])
add_building(town2, "library")
add_building(town, "dungeon")
add_building(pits, "dark tower", residents=[demon])
add_building(tomb, "tomb")
add_building(tower, "tower")

necromancer = person("HUMAN", birth=31, job="necromancer")
necromancer["knowledge"] = "SECRET_1"
join(necromancer, tower["civ"])
settle(necromancer, tower)
bandit = person("HUMAN", birth=84, job="axeman")
bandit["skill"].append(("AXE", 14500))
appoint(camp["civ"], "boss", bandit, 118)
settle(bandit, camp)
beasts = []
for race, near, lair, spheres in (("DRAGON", "the ashen flame", lairs[0], ["fire", "wealth"]), ("HYDRA", "the seven fangs", lairs[1], []),
                                  ("GIANT", "the stout boulder", lairs[2], [])):
    beast = add_figure(race, f"{own_name('GOBLIN')} {near}", -1, "standard", sphere=spheres)
    beast["site"].append(("lair", lair["id"], -1))
    beasts.append(beast)


# --- History ---------------------------------------------------------------------------------------------------------

def collect(kind, start, end, members, name="", site=None, parent=None, **fields):
    record = dict(id=len(collections), type=kind, name=name, start=start, end=end, events=members, children=[],
                  site=site, parent=parent, fields=fields)
    collections.append(record)
    if parent is not None:
        parent["children"].append(record["id"])
    return record


def battle(war, year, site, attackers, defenders, conquered=False):
    dead = []
    for _ in range(3):
        victim = person(defenders["race"], birth=year - 30, job="standard")
        join(victim, defenders, "former member")
        slayer = person(attackers["race"], birth=year - 25, job="swordsman")
        join(slayer, attackers)
        dead.append(kill(victim, slayer, site, year))
    attack = add_event(year, "attacked site", attacker_civ_id=attackers["id"], defender_civ_id=defenders["id"],
                       site_civ_id=site["government"]["id"], site_id=site["id"], attacker_general_hfid=-1, defender_general_hfid=-1)
    outcome = [attack, *dead]
    fight = collect("battle", year, year, outcome, f"the {rng.choice(FIRST)} assault", site, war, war_eventcol=war["id"],
                    attacking_squad_race=attackers["race"], attacking_squad_number=rng.randint(40, 120), attacking_squad_deaths=rng.randint(5, 30),
                    defending_squad_race=defenders["race"], defending_squad_number=rng.randint(20, 60), defending_squad_deaths=rng.randint(10, 20),
                    outcome="attacker won" if conquered else "defender won")
    if conquered:
        razed = add_event(year, "destroyed site", attacker_civ_id=attackers["id"], defender_civ_id=defenders["id"],
                          site_civ_id=site["government"]["id"], site_id=site["id"])
        collect("site conquered", year, year, [razed], "", site, war, war_eventcol=war["id"], ordinal=1,
                attacking_enid=attackers["id"], defending_enid=defenders["id"])
    return fight


goblin_war = collect("war", 40, -1, [], "the war of ashen crowns", aggressor_ent_id=civs["GOBLIN"]["id"], defender_ent_id=civs["DWARF"]["id"])
battle(goblin_war, 41, ruins[0], civs["GOBLIN"], civs["DWARF"], True)
battle(goblin_war, 102, fortress, civs["GOBLIN"], civs["DWARF"])
human_war = collect("war", 55, 63, [], "the hollow conflict", aggressor_ent_id=civs["GOBLIN"]["id"], defender_ent_id=civs["HUMAN"]["id"])
battle(human_war, 57, ruins[1], civs["GOBLIN"], civs["HUMAN"], True)
peace = add_event(63, "peace accepted", "war_peace_accepted", dict(topic="peace", source=civs["HUMAN"]["id"], destination=civs["GOBLIN"]["id"]),
                  site_id=-1)
human_war["events"].append(peace)
elf_war = collect("war", 95, 99, [], "the clash of petals", aggressor_ent_id=civs["ELF"]["id"], defender_ent_id=civs["HUMAN"]["id"])
battle(elf_war, 96, town, civs["ELF"], civs["HUMAN"])

for beast, site, year in ((beasts[0], by_race["DWARF"][2], 111), (beasts[1], by_race["HUMAN"][2], 119), (beasts[2], by_race["HUMAN"][3], 122)):
    raid = add_event(year, "hf attacked site", attacker_hfid=beast["id"], defender_civ_id=site["civ"]["id"],
                     site_civ_id=site["government"]["id"], site_id=site["id"])
    victim = person(site["civ"]["race"], birth=year - 40, job="farmer")
    join(victim, site["government"], "former member")
    death = kill(victim, beast, site, year, "burned in dragon fire" if beast["race"] == "DRAGON" else "struck")
    collect("beast attack", year, year, [raid, death], "", site, defending_enid=site["civ"]["id"], ordinal=1)

add_event(28, "site died", civ_id=civs["HUMAN"]["id"], site_civ_id=ruins[2]["government"]["id"], site_id=ruins[2]["id"], abandoned=None)
add_event(69, "hf learns secret", "hf_learns_secret", dict(student=necromancer["id"], teacher=-1, artifact=-1, interaction="SECRET_1"),
          student_hfid=necromancer["id"], teacher_hfid=-1, artifact_id=-1, interaction="SECRET_1")


def add_artifact(kind, subtype, material, text, maker, made_at, year, site=None, holder=None, title=None):
    artifact = dict(id=len(artifacts), name=f"the {rng.choice(FIRST)} {rng.choice(SECOND)}", item=own_name("DWARF", 3), type=kind,
                    subtype=subtype, material=material, text=text, site=site, holder=holder, writing=None)
    if title:
        artifact["writing"] = len(texts)
        texts.append(dict(id=len(texts), title=title, author=maker["id"], form="chronicle"))
    artifacts.append(artifact)
    if holder:
        holder["holds"].append(artifact["id"])
    add_event(year, "artifact created", "artifact_created",
              dict(artifact_id=artifact["id"], creator_hfid=maker["id"], site=made_at["id"]),
              artifact_id=artifact["id"], unit_id=-1, hist_figure_id=maker["id"], site_id=made_at["id"])
    return artifact


smith = person("DWARF", birth=-10, job="weaponsmith", death=39)
smith["skill"].append(("FORGE_WEAPON", 26000))
join(smith, civs["DWARF"])
old_axe = add_artifact("weapon", "battle axe", "steel", "a steel battle axe. it menaces with spikes of iron", smith, ruins[0], 30, site=lairs[0])
stolen = add_event(41, "item stolen", "item_stolen", dict(histfig=beasts[0]["id"], item_type="weapon", item_subtype="battle axe", mat="steel", site=ruins[0]["id"]),
                   circumstance="historical event collection", circumstance_id=-1)
collect("theft", 41, 41, [stolen], "", ruins[0], ordinal=1, attacking_enid=civs["GOBLIN"]["id"], defending_enid=civs["DWARF"]["id"])
smiths = residents[fortress["id"]]
add_artifact("helm", "helm", "gold", "a gold helm. on it is an image of a mountain", smiths[2], fortress, 104, site=fortress)
add_artifact("weapon", "war hammer", "silver", "a silver war hammer", smiths[3], fortress, 109, holder=rulers["DWARF"])
add_artifact("crown", "", "gold", "a gold crown set with rubies & pearls", residents[town["id"]][2], town, 90, holder=rulers["HUMAN"])
add_artifact("ring", "", "platinum", "a platinum ring", residents[town["id"]][4], town, 115, holder=bandit)
add_artifact("book", "", "calfskin", "a calfskin codex", residents[town2["id"]][2], town2, 117, site=town2, title="The Fall of the Mountain Gate")
add_artifact("slab", "", "slate", "a slate slab", necromancer, tower, 74, holder=necromancer, title="The Secrets of Life and Death")
add_artifact("figurine", "", "oak", "an oak figurine of an elf", residents[retreat["id"]][1], retreat, 88, site=pits)
add_artifact("amulet", "", "bone", "a bone amulet", residents[town["id"]][5], town, 61, site=tomb)

# Books that exist only as written works.
texts[1]["refs"] = [("INTERACTION", None)]
texts[0]["refs"] = [("SITE", ruins[0]["id"])]


def write(form, title, author, made_at, year, *refs, styles=("melancholy",)):
    texts.append(dict(id=len(texts), title=title, author=author["id"], form=form, refs=list(refs), styles=list(styles)))
    # Without add_event, whose random time of day would change everything that comes after.
    events.append(dict(id=None, year=year, seconds=len(texts) * 9000, type="written content composed", plus_type="written_content_composed", plus={},
                       fields=dict(wc_id=texts[-1]["id"], hist_figure_id=author["id"], site_id=made_at["id"], subregion_id=-1)))


scholars, dwarf_scholars = residents[town2["id"]], residents[fortress["id"]]
write("chronicle", "The Ashen Years", dwarf_scholars[4], fortress, 112, ("ENTITY", civs["DWARF"]["id"]), styles=("serious", "mechanical"))
write("biography", "The Crown and Its Keeper", scholars[3], town2, 113, ("HISTORICAL_FIGURE", rulers["HUMAN"]["id"]), styles=("florid",))
write("autobiography", "My Days Among Books", scholars[4], town2, 121)
write("poem", "Flame Over the Hills", scholars[5], town2, 118, ("HISTORICAL_FIGURE", beasts[0]["id"]))
write("short story", "The Night They Came", scholars[6], town2, 116, ("SITE", ruins[1]["id"]), styles=("disjointed", "cruel"))
write("atlas", "Roads and Halls", scholars[3], town2, 120, *(("SITE", s["id"]) for s in (town, town2, fortress, retreat)), styles=())
write("guide", "On the Nature of Numbers", scholars[5], town2, 122, ("KNOWLEDGE_SCHOLAR_FLAG", None), styles=("mechanical",))
write("essay", "What the Crown Is Worth", dwarf_scholars[5], fortress, 119, ("ARTIFACT", 3), ("WRITTEN_CONTENT", 0), styles=("witty",))

# Deaths of the old rulers, which happened before anyone else was made.
for race in ("DWARF", "HUMAN", "ELF"):
    old = next(f for f in figures if f["race"] == race and f["birth"] == -30)
    add_event(88, "hf died", "hist_figure_died", dict(victim_hf=old["id"], death_cause="old_age", site=by_race[race][0]["id"]),
              hfid=old["id"], slayer_hfid=-1, slayer_race="", slayer_caste="", slayer_item_id=-1, slayer_shooter_item_id=-1,
              cause="old age", site_id=by_race[race][0]["id"], subregion_id=-1, feature_layer_id=-1)

events.sort(key=lambda e: (e["year"], e["seconds"]))
for number, event in enumerate(events):
    event["id"] = number


# --- Regions, roads and caverns --------------------------------------------------------------------------------------

def region_type(p):
    name = biome[p]
    for start, kind in (("OCEAN", "Ocean"), ("MOUNTAIN", "Mountains"), ("GLACIER", "Glacier"), ("TUNDRA", "Tundra"), ("FOREST", "Forest"),
                        ("DESERT", "Desert"), ("MARSH", "Wetland"), ("SWAMP", "Wetland")):
        if name.startswith(start):
            return kind
    return "Lake" if p in lakes else "Grassland" if "GRASS" in name or "SAVANNA" in name else "Hills"


def alignment(p):
    return "evil" if evilness[p] >= 66 else "good" if evilness[p] < 33 else "neutral"


regions, seen = [], set()
for p in XY:
    if p in seen:
        continue
    key, tiles, stack = (region_type(p), alignment(p)), [], [p]
    seen.add(p)
    while stack:
        q = stack.pop()
        tiles.append(q)
        for r in neighbours(q):
            if r not in seen and (region_type(r), alignment(r)) == key:
                seen.add(r)
                stack.append(r)
    regions.append((key, sorted(tiles, key=lambda t: (t[1], t[0]))))


def road(a, b):
    cost, came, open_set = {a: 0}, {}, {a}
    while open_set:
        p = min(open_set, key=lambda q: (cost[q], q))
        open_set.remove(p)
        if p == b:
            path = [p]
            while path[-1] in came:
                path.append(came[path[-1]])
            return path[::-1]
        for q in neighbours(p):
            if not is_ocean(q) and biome[q] != "MOUNTAIN":
                step = cost[p] + 1 + abs(elevation[q] - elevation[p]) * 0.1
                if step < cost.get(q, 1e9):
                    cost[q], came[q] = step, p
                    open_set.add(q)
    raise SystemExit(f"no way from {a} to {b}")


constructions = [("road", road(fortress["tile"], town["tile"])), ("road", road(town["tile"], town2["tile"])),
                 ("road", road(town["tile"], retreat["tile"]))]
road_tiles = {p for _, path in constructions for p in path}
for tile in sorted(road_tiles & set(river_dirs)):
    constructions.append(("bridge", [tile]))
underground = [("cavern", depth) for depth in (1, 2, 3)] + [("magma", 4), ("underworld", 5)]


# --- Writing the files -----------------------------------------------------------------------------------------------

def esc(value):
    return str(value).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


class Xml:
    def __init__(self, encoding):
        self.lines = [f"<?xml version=\"1.0\" encoding='{encoding}'?>", "<df_world>"]

    def put(self, name, value, depth=2):
        self.lines.append("\t" * depth + (f"<{name}/>" if value is None else f"<{name}>{esc(value)}</{name}>"))

    def open(self, name, depth):
        self.lines.append("\t" * depth + f"<{name}>")

    def close(self, name, depth):
        self.lines.append("\t" * depth + f"</{name}>")

    def group(self, name, values, depth=2):
        self.open(name, depth)
        for key, value in values:
            self.put(key, value, depth + 1)
        self.close(name, depth)


def tiles_text(tiles):
    return "".join(f"{x},{y}|" for x, y in tiles)


game, plus = Xml("CP437"), Xml("UTF-8")
plus.put("name", own_name("DWARF", 3), 0)
plus.put("altname", "The Realm of Beginnings", 0)


def section(name, *files):
    class Section:
        def __enter__(self):
            for f in files:
                f.open(name, 0)

        def __exit__(self, *_):
            for f in files:
                f.close(name, 0)
    return Section()


with section("landmasses", plus):
    land = [p for p in XY if not is_ocean(p)]
    plus.group("landmass", [("id", 0), ("name", "The Continent of Oaths"),
                            ("coord_1", f"{min(x for x, _ in land)},{min(y for _, y in land)}"),
                            ("coord_2", f"{max(x for x, _ in land)},{max(y for _, y in land)}")], 1)
with section("mountain_peaks", plus):
    for number, p in enumerate(peaks):
        plus.group("mountain_peak", [("id", number), ("name", f"The {rng.choice(FIRST).title()} {rng.choice(SECOND).title()}"),
                                     ("coords", f"{p[0]},{p[1]}"), ("height", elevation[p])] + ([("is_volcano", None)] if p == volcano else []), 1)
with section("regions", game, plus):
    for number, ((kind, side), tiles) in enumerate(regions):
        game.group("region", [("id", number), ("name", f"the {rng.choice(FIRST)} {kind.lower()} of {rng.choice(SECOND)}s"), ("type", kind)], 1)
        plus.group("region", [("id", number), ("coords", tiles_text(tiles)), ("evilness", side)], 1)
with section("underground_regions", game, plus):
    for number, (kind, depth) in enumerate(underground):
        game.group("underground_region", [("id", number), ("type", kind), ("depth", depth)], 1)
        plus.group("underground_region", [("id", number), ("coords", tiles_text(p for p in XY if not is_ocean(p)))], 1)
with section("rivers", plus):
    for path in rivers:
        steps = "".join(f"{x},{y},{min(20000, 800 * (i + 1))},8,{min(elevation[q] for q in path[:i + 1])}|" for i, (x, y) in enumerate(path[:-1]))
        plus.group("river", [("name", f"The {rng.choice(FIRST).title()} {rng.choice(SECOND).title()}"), ("path", steps),
                             ("end_pos", f"{path[-1][0]},{path[-1][1]}")], 1)
with section("creature_raw", plus):
    for ident, one, many, flags in (
            ("DWARF", "dwarf", "dwarves", ["has_male", "has_female", "occurs_as_entity_race"]), ("HUMAN", "human", "humans", ["has_male", "has_female", "occurs_as_entity_race"]),
            ("ELF", "elf", "elves", ["has_male", "has_female", "occurs_as_entity_race"]), ("GOBLIN", "goblin", "goblins", ["has_male", "has_female", "occurs_as_entity_race"]),
            ("KOBOLD", "kobold", "kobolds", ["has_male", "has_female", "occurs_as_entity_race"]), ("DRAGON", "dragon", "dragons", ["has_any_megabeast"]),
            ("HYDRA", "hydra", "hydras", ["has_any_megabeast"]), ("GIANT", "giant", "giants", ["has_any_semimegabeast"]),
            ("DEMON_1", "horned fiend", "horned fiends", ["generated"]), ("WOLF", "wolf", "wolves", ["large_roaming"]),
            ("TROLL", "troll", "trolls", []), ("COW", "cow", "cows", [])):
        plus.group("creature", [("creature_id", ident), ("name_singular", one), ("name_plural", many)] + [(f, None) for f in flags], 1)
with section("sites", game, plus):
    for site in sites:
        game.open("site", 1)
        plus.open("site", 1)
        for key, value in (("id", site["id"]), ("type", site["type"]), ("name", site["name"]), ("coords", "%d,%d" % site["tile"]),
                           ("rectangle", "%d,%d:%d,%d" % site["rect"])):
            game.put(key, value)
        plus.put("id", site["id"])
        if site["civ"]:
            plus.put("civ_id", site["civ"]["id"])
        if site["owner"]:
            plus.put("cur_owner_id", site["owner"]["id"])
        if site["structures"]:
            game.open("structures", 2)
            plus.open("structures", 2)
            for b in site["structures"]:
                values = [("local_id", b["id"]), ("type", b["type"]), ("name", b["name"])]
                if b["entity"]:
                    values.append(("entity_id", b["entity"]["id"]))
                if b["deity"]:
                    values.append(("worship_hfid", b["deity"]["id"]))
                game.group("structure", values, 3)
                values = [("id", b["id"]), ("type", b["type"].replace(" ", "_")), ("name", b["name"].title()), ("name2", b["name2"])]
                if b["deity"]:
                    values += [("deity_type", 1), ("religion", b["entity"]["id"])]
                plus.group("structure", values + [("inhabitant", r) for r in b["residents"]], 3)
            game.close("structures", 2)
            plus.close("structures", 2)
        game.close("site", 1)
        plus.close("site", 1)
with section("world_constructions", game, plus):
    for number, (kind, tiles) in enumerate(constructions):
        plus.group("world_construction", [("id", number), ("name", f"The {rng.choice(FIRST).title()} {rng.choice(SECOND).title()}"),
                                          ("type", kind), ("coords", tiles_text(tiles))], 1)
with section("artifacts", game, plus):
    for a in artifacts:
        game.open("artifact", 1)
        game.put("id", a["id"])
        game.put("name", a["name"])
        game.group("item", [("name_string", a["item"])] + ([("page_number", 40), ("page_written_content_id", a["writing"])] if a["writing"] is not None else []))
        if a["site"]:
            game.put("site_id", a["site"]["id"])
        if a["holder"]:
            game.put("holder_hfid", a["holder"]["id"])
        game.close("artifact", 1)
        values = [("id", a["id"]), ("item_type", a["type"])] + ([("item_subtype", a["subtype"])] if a["subtype"] else [])
        plus.group("artifact", values + [("mat", a["material"])], 1)
        # DFHack does not escape this one.
        plus.lines.insert(-2, f"\t\t<item_description>{a['text']}</item_description>")
with section("historical_figures", game, plus):
    for f in figures:
        game.open("historical_figure", 1)
        for key, value in (("id", f["id"]), ("name", f["name"].lower()), ("race", f["race"]), ("caste", f["caste"]), ("appeared", max(1, f["birth"])),
                           ("birth_year", f["birth"]), ("birth_seconds72", -1), ("death_year", f["death"]), ("death_seconds72", -1),
                           ("associated_type", f["job"].replace(" ", "_"))):
            game.put(key, value)
        for link, entity in f["entity"]:
            game.group("entity_link", [("link_type", link), ("entity_id", entity)])
        for position, entity, year in f.get("positions", []):
            game.group("entity_position_link", [("position_profile_id", position), ("entity_id", entity), ("start_year", year)])
        for link, site, building in f["site"]:
            game.group("site_link", [("link_type", link), ("site_id", site), ("sub_id", building), ("entity_id", -1)])
        for sphere in f["sphere"]:
            game.put("sphere", sphere)
        for flag in f["flags"]:
            game.put(flag, None)
        for link, other, strength in f["hf"]:
            game.group("hf_link", [("link_type", link), ("hfid", other), ("link_strength", strength)])
        for skill, points in f["skill"]:
            game.group("hf_skill", [("skill", skill), ("total_ip", points)])
        for kind, other in f["vague"]:
            game.group("vague_relationship", [(kind, None), ("hfid", other)])
        if "knowledge" in f:
            game.put("interaction_knowledge", f["knowledge"])
        for artifact in f["holds"]:
            game.put("holds_artifact", artifact)
        game.close("historical_figure", 1)
        plus.group("historical_figure", [("id", f["id"]), ("sex", f["sex"]), ("race", "horned fiend" if f["race"] == "DEMON_1" else f["race"].lower())], 1)
with section("entity_populations", game, plus):
    for number, (race, civ) in enumerate(civs.items()):
        game.group("entity_population", [("id", number)], 1)
        plus.group("entity_population", [("id", number), ("race", f"{race.lower()}:{rng.randint(200, 2000)}"), ("civ_id", civ["id"])], 1)
with section("entities", game, plus):
    for e in entities:
        game.group("entity", [("id", e["id"]), ("name", e["name"])], 1)
        plus.open("entity", 1)
        for key, value in [("id", e["id"]), ("race", e["race"].lower()), ("type", e["type"])] + ([("worship_id", w) for w in e["worship"]] if e["type"] == "religion" else []):
            plus.put(key, value)
        if e["parent"]:
            plus.group("entity_link", [("type", "PARENT"), ("target", e["parent"]["id"]), ("strength", 100)])
        for child in e["children"]:
            plus.group("entity_link", [("type", "CHILD"), ("target", child), ("strength", 100)])
        for position in e["positions"]:
            plus.group("entity_position", position.items())
        for assignment in e["assignments"]:
            plus.group("entity_position_assignment", assignment.items())
        for member in dict.fromkeys(e["members"]):
            plus.put("histfig_id", member)
        for child in e["children"]:
            plus.put("child", child)
        plus.close("entity", 1)
with section("historical_events", game, plus):
    for e in events:
        game.group("historical_event", [("id", e["id"]), ("year", e["year"]), ("seconds72", e["seconds"]), ("type", e["type"]), *e["fields"].items()], 1)
        if e["plus_type"]:
            plus.group("historical_event", [("id", e["id"]), ("type", e["plus_type"]), *e["plus"].items()], 1)
with section("historical_event_collections", game, plus):
    for c in collections:
        values = [("id", c["id"]), ("start_year", c["start"]), ("start_seconds72", 0), ("end_year", c["end"]), ("end_seconds72", -1 if c["end"] == -1 else 403199)]
        values += [("event", n) for n in sorted(e["id"] for e in c["events"])] + [("eventcol", n) for n in c["children"]] + [("type", c["type"])]
        if c["name"]:
            values.append(("name", c["name"]))
        if c["parent"] and c["type"] != "battle":
            values.append(("parent_eventcol", c["parent"]["id"]))
        if c["site"]:
            values += [("site_id", c["site"]["id"]), ("coords", "%d,%d" % c["site"]["tile"])]
        game.group("historical_event_collection", values + list(c["fields"].items()), 1)
with section("historical_eras", game, plus):
    game.group("historical_era", [("name", "Age of Myth"), ("start_year", -1)], 1)
    game.group("historical_era", [("name", "Age of Legends"), ("start_year", 73)], 1)
with section("written_contents", game, plus):
    for t in texts:
        game.group("written_content", [("id", t["id"]), ("title", t["title"]), ("author_hfid", t["author"]), ("author_roll", 40), ("form", t["form"]), ("form_id", -1)]
                   + [("style", f"{style}:{1 + len(style) % 3}") for style in t.get("styles", [])], 1)
        plus.open("written_content", 1)
        for key, value in (("id", t["id"]), ("title", t["title"]), ("page_start", 1), ("page_end", 40)):
            plus.put(key, value)
        for kind, about in t.get("refs", []):
            plus.group("reference", [("type", kind)] + ([("id", about)] if about is not None else []))
        for key, value in [("type", "".join(word.title() for word in t["form"].split()))] + [("style", style.title()) for style in t.get("styles", [])] + [("author", t["author"])]:
            plus.put(key, value)
        plus.close("written_content", 1)
for xml in (game, plus):
    xml.close("df_world", 0)

OUT.mkdir(parents=True, exist_ok=True)
(OUT / f"{PREFIX}-legends.xml").write_bytes(("\r\n".join(game.lines) + "\r\n").encode("cp437", "replace"))
(OUT / f"{PREFIX}-legends_plus.xml").write_bytes(("\n".join(plus.lines) + "\n").encode("utf-8"))
rows = [f"DFHACK_WORLD_MAP,3,{SIZE},{SIZE}", "x,y,biome_type,evilness,savagery,elevation,flags,volcanism,peak,river_dirs"]
for p in XY:
    flags = (p in lakes) + 2 * (p in river_dirs) + 4 * (p in road_tiles)
    rows.append(",".join(map(str, (p[0], p[1], BIOMES.index(biome[p]), evilness[p], savagery[p], elevation[p], flags, volcanism[p],
                                   2 if p == volcano else int(p in peaks), river_dirs.get(p, 0)))))
(OUT / f"{PREFIX}-world_map.csv").write_bytes(("\n".join(rows) + "\n").encode())

if __name__ == "__main__":
    letter = {"MOUNTAIN": "^", "OCEAN": "~", "GLACIER": "*", "TUNDRA": "-", "FOREST": "T", "DESERT": ".", "MARSH": "m", "SWAMP": "m"}
    spots = {s["tile"]: s["type"][0].upper() for s in sites}
    for y in range(SIZE):
        print("".join(spots.get((x, y)) or ("V" if (x, y) == volcano else "=" if (x, y) in river_dirs else "+" if (x, y) in road_tiles
                      else letter.get(biome[x, y].split("_")[0], '"')) for x in range(SIZE)))
    print(len(sites), "sites", len(figures), "figures", len(entities), "groups", len(events), "events", len(regions), "regions", len(rivers), "rivers")
