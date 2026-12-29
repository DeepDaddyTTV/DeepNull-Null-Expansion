"""Crafting grids for the wiki, drawn from the mod's own recipe files.

Minecraft items use the textures from the official Minecraft client jar for the same game version, downloaded at build
time and kept in a cache folder (they are never committed). If the jar can't be fetched, those slots show the item's name
instead of a picture.
"""
import html
import io
import json
import os
import urllib.request
import zipfile
from pathlib import Path

from PIL import Image

MOD = "nullexpansion"
DEEPNULL = "deepnullreforged"
TIERS = ["redstone", "lapis", "iron", "gold", "diamond", "emerald", "creative"]
TAG_NAMES = {"minecraft:wool": "Any Wool"}
OTHER_NAMES = {f"{DEEPNULL}:upgrade_core": "Upgrade Core"}
OTHER_NAMES |= {f"{DEEPNULL}:deep_null_panel_{n}": f"{t.title()} DeepNull Panel" for n, t in enumerate(TIERS[:6])}
OTHER_NAMES |= {f"{DEEPNULL}:deep_null_{n}": f"Empty {t.title()} DeepNull" for n, t in enumerate(TIERS[:6])}

# Which recipes each wiki page shows, under its Crafting heading.
PAGES = {
    "DripNull": ["tiers:drip"], "DexNull": ["tiers:dex"], "DIYNull": ["tiers:diy"],
    "DepotNull": ["tiers:depot"], "DrinkNull": ["tiers:drink"], "DeskNull": ["tiers:desk"], "DrainNull": ["tiers:drain"], "DiscNull": ["tiers:disc"],
    "DraftNull": ["tiers:draft"], "Blueprint": ["blueprint"],
    "Mend-Upgrade": ["mend_upgrade"], "Net-Upgrade": ["dex_net_upgrade"], "Breeding-Upgrade": ["dex_breeding_upgrade"],
    "Milk-Upgrade": ["dex_milk_upgrade"], "Shear-Upgrade": ["dex_shear_upgrade"], "Bait": ["bait"],
    "Farm-Upgrade": ["dex_farm_upgrade"], "Duplicator-Upgrade": ["dex_duplicator_upgrade"], "Danger-Upgrade": ["dex_danger_upgrade"],
    "Beheading-Upgrade": ["dex_beheading_upgrade"], "Auto-Drink-Upgrade": ["drink_auto_drink_upgrade"], "Auto-Throw-Upgrade": ["drink_auto_throw_upgrade"],
    "Auto-Brew-Upgrade": ["drink_auto_brew_upgrade"],
}


class Vanilla:
    def __init__(self, mc, cache):
        self.jar = None
        self.lang = {}
        path = Path(cache) / f"client-{mc}.jar"
        try:
            if not path.exists():
                path.parent.mkdir(parents=True, exist_ok=True)
                manifest = json.load(urllib.request.urlopen("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", timeout=30))
                ver = next(v for v in manifest["versions"] if v["id"] == mc)
                client = json.load(urllib.request.urlopen(ver["url"], timeout=30))["downloads"]["client"]
                tmp = path.with_suffix(".part")
                urllib.request.urlretrieve(client["url"], tmp)
                tmp.rename(path)
            self.jar = zipfile.ZipFile(path)
            self.lang = json.loads(self.jar.read("assets/minecraft/lang/en_us.json"))
        except Exception as e:  # no network: names only
            print(f"recipes: Minecraft textures unavailable ({e}); vanilla slots show names")

    def read(self, path):
        try:
            return self.jar.read(path) if self.jar else None
        except KeyError:
            return None

    def json(self, path):
        data = self.read(path)
        return json.loads(data) if data else None

    def texture(self, ref):
        ns, _, p = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
        data = self.read(f"assets/{ns}/textures/{p}.png")
        if not data:
            return None
        img = Image.open(io.BytesIO(data)).convert("RGBA")
        return img.crop((0, 0, img.width, img.width))  # first frame of animated textures

    def model(self, ref):
        ns, _, p = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
        textures, parent = {}, f"{ns}:{p}"
        chain = []
        while parent:
            pns, _, pp = parent.partition(":") if ":" in parent else ("minecraft", "", parent)
            m = self.json(f"assets/{pns}/models/{pp}.json")
            if not m:
                break
            chain.append(pp)
            for k, v in m.get("textures", {}).items():
                textures.setdefault(k, v["sprite"] if isinstance(v, dict) else v)  # glass has render options too
            parent = m.get("parent")
        def res(v):
            seen = 0
            while v and v.startswith("#") and seen < 8:
                v, seen = textures.get(v[1:]), seen + 1
            return v
        return chain, {k: res(v) for k, v in textures.items()}


def iso(top, left, right, size=64):
    """A block drawn the way Minecraft draws it in a slot: top, front-left and right faces."""
    out = Image.new("RGBA", (size, size))
    s = size / 64
    faces = [
        (top, (0, 16), (32, 0), (32, 32), 1.0),
        (left, (0, 16), (32, 32), (0, 48), 0.8),
        (right, (32, 32), (64, 16), (32, 64), 0.6),
    ]
    for tex, o, pu, pv, shade in faces:
        if tex is None:
            continue
        w = tex.width
        ax, ay = (pu[0] - o[0]) * s / w, (pu[1] - o[1]) * s / w
        bx, by = (pv[0] - o[0]) * s / w, (pv[1] - o[1]) * s / w
        det = ax * by - bx * ay
        ia, ib, id_, ie = by / det, -bx / det, -ay / det, ax / det
        ox, oy = o[0] * s, o[1] * s
        data = (ia, ib, -(ia * ox + ib * oy), id_, ie, -(id_ * ox + ie * oy))
        face = tex.transform((size, size), Image.AFFINE, data, resample=Image.NEAREST)
        if shade != 1.0:
            r, g, b, a = face.split()
            r, g, b = (c.point(lambda x, f=shade: int(x * f)) for c in (r, g, b))
            face = Image.merge("RGBA", (r, g, b, a))
        out = Image.alpha_composite(out, face)
    return out


class Grids:
    def __init__(self, root, out, mc):
        self.res = Path(root) / "src/main/resources"
        self.tex = self.res / f"assets/{MOD}/textures/item"
        self.site = Path(__file__).resolve().parent
        self.out = Path(out) / "items"
        self.out.mkdir(parents=True, exist_ok=True)
        cache = os.environ.get("DN_MC_CACHE", str(Path.home() / ".cache" / "deepnull-site"))
        self.vanilla = Vanilla(mc, cache)
        self.lang = json.loads((self.res / f"assets/{MOD}/lang/en_us.json").read_text())
        folder = self.res / f"data/{MOD}/recipe"
        self.recipes = {str(p.relative_to(folder).with_suffix("")): json.loads(p.read_text()) for p in folder.rglob("*.json")}
        self.icons = {}

    # ---------- names and pictures ----------
    def name(self, item):
        ns, _, p = item.partition(":")
        for key in (f"item.{ns}.{p}", f"block.{ns}.{p}"):
            for lang in (self.lang, self.vanilla.lang):
                if key in lang:
                    return lang[key]
        return OTHER_NAMES.get(item, p.replace("_", " ").title())

    def icon(self, item):
        """Site path of the item's picture, or None."""
        if item not in self.icons:
            ns, _, p = item.partition(":")
            img = self.vanilla_icon(p) if ns == "minecraft" and self.vanilla.jar else self.mod_icon(ns, p)
            self.icons[item] = f"items/{ns}-{p}.png" if img else None
            if img:
                img.save(self.out / f"{ns}-{p}.png")
        return self.icons[item]

    def mod_icon(self, ns, p):
        kind, _, tier = p.partition("_null_")
        if ns == MOD and tier.isdigit():
            return Image.open(self.site / f"media/nulls/{kind}-{TIERS[int(tier)]}.png")
        path = (self.tex if ns == MOD else self.site / "deepnull") / f"{p}.png"
        return Image.open(path).convert("RGBA") if path.exists() else None

    def vanilla_icon(self, p):
        item = self.vanilla.json(f"assets/minecraft/items/{p}.json")
        ref = item["model"].get("model") if item and isinstance(item.get("model"), dict) else None
        ref = ref or f"minecraft:item/{p}"
        chain, tex = self.vanilla.model(ref)
        if "layer0" in tex:
            return self.vanilla.texture(tex["layer0"])
        pick = lambda *keys: next((tex[k] for k in keys if tex.get(k)), None)
        top = pick("up", "top", "end", "all", "particle")
        left = pick("front", "north", "side", "all", "particle")
        right = pick("east", "side", "all", "particle")
        if not top:
            return None
        return iso(*(self.vanilla.texture(t) for t in (top, left, right)))

    # ---------- HTML ----------
    def slot(self, rel, choices, label=None, count=1, out=False):
        cls = "slot out" if out else "slot"
        if not choices:
            return f'<span class="{cls}"></span>'
        title = html.escape(label or self.name(choices[0]))
        imgs = []
        for item in choices:
            path = self.icon(item)
            if path:
                smooth = ' class="null3"' if "_null_" in item and "panel" not in item else ""
                imgs.append(f'<img{smooth} src="{rel}{path}" alt="{html.escape(self.name(item))}" loading="lazy"{" hidden" if imgs else ""}>')
        if not imgs:
            short = " ".join(w[:4] for w in (label or self.name(choices[0])).split()[:3])
            imgs = [f'<b class="txt">{html.escape(short)}</b>']
        cycle = " data-cycle" if len(imgs) > 1 else ""
        n = f'<i class="n">{count}</i>' if count > 1 else ""
        return f'<span class="{cls}" title="{title}" role="img" aria-label="{title}"{cycle}>{"".join(imgs)}{n}</span>'

    def ingredient(self, v):
        if not v.startswith("#"):
            return [v], None
        data = self.vanilla.json(f"data/minecraft/tags/item/{v.partition(':')[2]}.json") or {"values": []}
        items = [x for x in data["values"] if isinstance(x, str) and not x.startswith("#")]
        return items or [v[1:]], TAG_NAMES.get(v[1:], v)

    def recipe(self, rel, key, caption=None):
        r = self.recipes[key]
        if r["type"] == f"{DEEPNULL}:null_workbench":
            return self.workbench(rel, r)
        cells = [([], None)] * 9
        if "pattern" in r:
            for y, row in enumerate(r["pattern"]):
                for x, ch in enumerate(row):
                    if ch != " ":
                        cells[y * 3 + x] = self.ingredient(r["key"][ch])
        else:
            for i, v in enumerate(r["ingredients"]):
                cells[i] = self.ingredient(v)
            caption = "Shapeless: any arrangement works"
        slots = "".join(self.slot(rel, c, label) for c, label in cells)
        cap = f"<figcaption>{html.escape(caption)}</figcaption>" if caption else ""
        result = self.slot(rel, [r["result"]["id"]], count=r["result"].get("count", 1), out=True)
        return (f'<figure class="craft">{cap}<div class="craft-row"><div class="grid3">{slots}</div>'
                f'<span class="arrow" aria-hidden="true"></span>{result}</div></figure>')

    def workbench(self, rel, r):
        slots = "".join(self.slot(rel, *self.ingredient(i["ingredient"]), count=i.get("count", 1)) for i in r["ingredients"])
        slots += self.slot(rel, []) * (4 - len(r["ingredients"]))
        result = self.slot(rel, [r["result"]["id"]], out=True)
        return (f'<figure class="craft"><figcaption>Null Workbench</figcaption><div class="craft-row"><div class="grid4">{slots}</div>'
                f'<span class="arrow" aria-hidden="true"></span>{result}</div></figure>')

    def tiered(self, rel, kind):
        tabs, panes = [], []
        for n, tier in enumerate(TIERS[:6]):
            key = f"{kind}_null_{n}"
            crafts = self.recipe(rel, key, "New")
            if n:
                crafts = self.recipe(rel, key + "_upgrade", f"Upgrade from {TIERS[n - 1].title()}, keeping everything in it") + crafts
            crafts += self.recipe(rel, "null_workbench/" + key)
            tabs.append(f'<button type="button" role="tab" aria-selected="{"false" if n else "true"}" data-tier-tab="{n}" style="--tc:var(--tier-{tier})">{tier.title()}</button>')
            panes.append(f'<div class="craft-set" data-tier-pane="{n}" role="tabpanel"{" hidden" if n else ""}>{crafts}</div>')
        return f'<div class="craft-tiers"><div class="craft-tabs" role="tablist" aria-label="Tier">{"".join(tabs)}</div>{"".join(panes)}</div>'

    def html_for(self, slug, rel):
        return "".join(self.tiered(rel, k[6:]) if k.startswith("tiers:") else f'<div class="crafts">{"".join(self.recipe(rel, r, "Crafting Table" if "null_workbench/" + k in self.recipes else None) for r in (k, "null_workbench/" + k) if r in self.recipes)}</div>'
                       for k in PAGES.get(slug, []))
