"""Builds the Null Expansion documentation site from docs/wiki.

Usage: python docs/site/build.py [output-dir]   (default: _site)
Needs: markdown, pillow. Downloads the Minecraft client jar once for vanilla item textures (cached in
~/.cache/deepnull-site, or DN_MC_CACHE).

docs/site/deepnull holds the few DeepNull Reforged files the pages draw with: its Null model, frame, panels and Upgrade Core.
"""
import html
import json
import os
import re
import shutil
import sys
from pathlib import Path

import markdown

sys.path.insert(0, str(Path(__file__).resolve().parent))
from recipes import Grids, TIERS  # noqa: E402

SITE = Path(__file__).resolve().parent
ROOT = SITE.parents[1]
WIKI = ROOT / "docs" / "wiki"
TEX = ROOT / "src/main/resources/assets/nullexpansion/textures/item"
OUT = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else ROOT / "_site"
REPO = "https://github.com/DeepDaddyTTV/DeepNull-Null-Expansion"
BRANCH = "26.1"
BASE = os.environ.get("SITE_BASE", "/DeepNull-Null-Expansion/")
SITE_URL = "https://deepdaddyttv.github.io/DeepNull-Null-Expansion/"

COLOURS = dict(zip(TIERS, ("#c62121", "#3a63cf", "#ebebeb", "#eae31c", "#29afce", "#0fdd74", "#9718e4")))
NULLS = [("drip", "DripNull", "Armor and gear loadouts"), ("dex", "DexNull", "Mobs, caught and released"),
         ("diy", "DIYNull", "Tools and wrenches"), ("depot", "DepotNull", "Everything that doesn't stack"),
         ("drink", "DrinkNull", "Potions, also drunk for you"), ("desk", "DeskNull", "Enchantments and new books"),
         ("drain", "DrainNull", "XP you can spend"), ("disc", "DiscNull", "Music discs that play"),
         ("draft", "DraftNull", "Builds to copy and place")]

# Page icon: a file under media/, or one of the mod's item textures.
ICONS = {
    "DripNull": "media/nulls/drip-diamond.png", "DexNull": "media/nulls/dex-emerald.png", "DIYNull": "media/nulls/diy-gold.png",
    "DepotNull": "media/nulls/depot-iron.png", "DrinkNull": "media/nulls/drink-creative.png", "DeskNull": "media/nulls/desk-diamond.png",
    "DrainNull": "media/nulls/drain-emerald.png", "DiscNull": "media/nulls/disc-redstone.png",
    "DraftNull": "media/nulls/draft-diamond.png", "Blueprint": "blueprint_filled",
    "Mend-Upgrade": "mend_upgrade", "Net-Upgrade": "dex_net_upgrade", "Breeding-Upgrade": "dex_breeding_upgrade",
    "Milk-Upgrade": "dex_milk_upgrade", "Shear-Upgrade": "dex_shear_upgrade", "Bait": "bait",
    "Farm-Upgrade": "dex_farm_upgrade", "Duplicator-Upgrade": "dex_duplicator_upgrade", "Danger-Upgrade": "dex_danger_upgrade",
    "Beheading-Upgrade": "dex_beheading_upgrade", "Auto-Drink-Upgrade": "drink_auto_drink_upgrade", "Auto-Throw-Upgrade": "drink_auto_throw_upgrade",
    "Auto-Brew-Upgrade": "drink_auto_brew_upgrade",
    "Colors-and-Trims": "media/nulls/drip-creative.png", "Getting-Started": "media/nulls/diy-redstone.png",
}
LINK = re.compile(r'(href|src)="([^"]+)"')


def props():
    lines = (ROOT / "gradle.properties").read_text().splitlines()
    return dict(line.split("=", 1) for line in lines if "=" in line and not line.startswith("#"))


def read_sidebar():
    """Returns [(title, slug, depth)] from _Sidebar.md."""
    found = re.findall(r"^(\s*)- \[(.+?)\]\((.+?)\)", (WIKI / "_Sidebar.md").read_text(), re.M)
    return [(title, slug, len(indent.strip("\n")) // 2) for indent, title, slug in found]


def page_url(slug, rel):
    return rel + ("" if slug == "Home" else slug + "/") or "./"


def rewrite_links(body, rel, pages):
    def fix(m):
        attr, url = m.groups()
        if re.match(r"^[a-z]+:|^#|^/", url):
            return m.group(0)
        if url.startswith("images/"):
            return f'{attr}="{rel}{url}"'
        page, _, anchor = url.partition("#")
        if page not in pages:
            raise SystemExit(f"Link to a page that does not exist: {url}")
        return f'{attr}="{page_url(page, rel)}{"#" + anchor if anchor else ""}"'
    return LINK.sub(fix, body)


def plain(text):
    text = re.sub(r'<a class="anchor"[^>]*>.*?</a>', "", text)
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", text))).strip()


def stage_models():
    """Writes model/<kind>.json for viewer.js: the DeepNull's own model with this mod's frames and glass."""
    dest = OUT / "model"
    dest.mkdir()
    elements = json.loads((SITE / "deepnull/deep_null.json").read_text())["elements"]
    for kind, _, _ in NULLS:
        glass = [f"{kind}_glass_{t}.png" for t in TIERS]
        frame = f"{kind}_frame.png"
        for name in (frame, *glass):
            shutil.copy(TEX / name, dest)
        spec = {"elements": elements, "textures": {"0": frame, "1": glass[0]}, "translucent": ["1"],
                "tiers": {"key": "1", "names": TIERS, "urls": glass}}
        (dest / f"{kind}.json").write_text(json.dumps(spec))


def model_figure(kind, label, rel, tier=0):
    return (f'<figure class="model3d" data-spec="{rel}model/{kind}.json" data-tier="{tier}" tabindex="0" role="img" '
            f'aria-label="3D view of the {label}. Drag to turn it. Tap to change tier.">'
            f'<figcaption><span class="m3-tier">Redstone</span> {label}</figcaption></figure>')


def hero(rel):
    cards = "".join(f'<li>{model_figure(kind, label, rel, tier)}<a href="{rel}{label}/"><b>{label}</b><small>{what}</small></a></li>'
                    for (kind, label, what), tier in zip(NULLS, (4, 5, 3, 2, 6, 4, 5, 0, 4)))
    return f"""<section class="hero">
  <div class="hero-in">
    <h1 class="sr">DeepNull: Null Expansion</h1>
    <img class="logo" src="{rel}media/logo.png" alt="DeepNull: Null Expansion">
    <p class="lede">More Nulls for DeepNull Reforged: for the gear you wear, the mobs you catch, the tools you need, and for your potions, enchantments, XP, music and builds.</p>
    <div class="cta"><a class="btn primary" href="{rel}Getting-Started/">Get started</a><a class="btn" href="{rel}Controls/">Controls</a><a class="btn" href="{REPO}">GitHub</a></div>
    <ol class="kinds" aria-label="The Nulls">{cards}</ol>
  </div>
</section>
<script type="module" src="{rel}viewer.js"></script>"""


def icon(slug, rel):
    spec = ICONS.get(slug)
    if spec and not spec.startswith("media/"):
        (OUT / "icons").mkdir(exist_ok=True)
        shutil.copy(TEX / f"{spec}.png", OUT / "icons")
        spec = f"icons/{spec}.png"
    return rel + spec if spec else None


def nav_html(nav, rel, current):
    items = []
    for title, slug, depth in nav:
        pic = icon(slug, rel)
        pic = f'<img src="{pic}" alt="" width="16" height="16">' if pic else '<span class="dot"></span>'
        here = ' aria-current="page"' if slug == current else ""
        items.append(f'<li class="d{depth}"><a href="{page_url(slug, rel)}"{here}>{pic}<span>{html.escape(title)}</span></a></li>')
    return "".join(items)


def pager_html(nav, slug, rel):
    order = [s for _, s, _ in nav]
    at = order.index(slug)

    def link(i, label, cls):
        if not 0 <= i < len(nav):
            return "<span></span>"
        return f'<a class="{cls}" href="{page_url(order[i], rel)}"><small>{label}</small><b>{html.escape(nav[i][0])}</b></a>'
    return f'<nav class="pager" aria-label="Pages">{link(at - 1, "Previous", "prev")}{link(at + 1, "Next", "next")}</nav>'


def fill(template, **values):
    for key, value in values.items():
        template = template.replace("{{" + key + "}}", value)
    return template


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir(parents=True)
    shutil.copytree(SITE / "media", OUT / "media")
    shutil.copytree(WIKI / "images", OUT / "images")
    shutil.copy(ROOT / "artwork/null_expansion_logo.png", OUT / "media/logo.png")
    for name in ("style.css", "site.js", "viewer.js"):
        shutil.copy(SITE / name, OUT)
    (OUT / ".nojekyll").write_text("")
    stage_models()

    mc = props()["minecraft_version"]
    grids = Grids(ROOT, OUT, mc)
    nav = read_sidebar()
    pages = [slug for _, slug, _ in nav]
    unlisted = {p.stem for p in WIKI.glob("[!_]*.md")} ^ set(pages)
    if unlisted:
        raise SystemExit(f"Pages and _Sidebar.md don't match: {', '.join(sorted(unlisted))}")
    template = fill((SITE / "template.html").read_text(), mc=mc, repo=REPO, site=SITE_URL)
    kinds = {label: kind for kind, label, _ in NULLS}
    index = []
    for slug in pages:
        home = slug == "Home"
        rel = "" if home else "../"
        title, _, text = (WIKI / f"{slug}.md").read_text().partition("\n")
        title = title.lstrip("# ").strip()
        md = markdown.Markdown(extensions=["tables", "fenced_code", "toc", "sane_lists"],
                               extension_configs={"toc": {"permalink": "#", "permalink_class": "anchor"}})
        body = rewrite_links(md.convert(text), rel, pages)
        body = re.sub(r'(<h2 id="crafting">.*?</h2>)', lambda m: m.group(1) + grids.html_for(slug, rel), body)
        body = body.replace("<table>", '<div class="tbl"><table>').replace("</table>", "</table></div>")
        for tier, colour in COLOURS.items():
            body = body.replace(f"<td>{tier.title()}</td>", f'<td data-tier style="--tc:{colour}">{tier.title()}</td>')
        body = re.sub(r'<p><img alt="([^"]*)" src="([^"]+)" ?/?></p>',
                      r'<figure class="shot"><img src="\2" alt="\1" loading="lazy"></figure>', body)
        if slug in kinds:
            body = model_figure(kinds[slug], slug, rel) + f'<script type="module" src="{rel}viewer.js"></script>' + body
        heads = [t for top in md.toc_tokens for t in [top, *top["children"]] if t["level"] in (2, 3)]
        toc = "".join(f'<li class="l{t["level"]}"><a href="#{t["id"]}">{t["name"]}</a></li>' for t in heads)
        pic = icon(slug, rel)
        words = plain(body)
        first = plain(re.search(r"<p>(.*?)</p>", body, re.S).group(1))
        dest = OUT if home else OUT / slug
        dest.mkdir(exist_ok=True)
        (dest / "index.html").write_text(fill(
            template, doctitle="Null Expansion Wiki" if home else f"{html.escape(title)} · Null Expansion Wiki",
            description=html.escape(first), rel=rel, bodyclass="home" if home else "page", hero=hero(rel) if home else "",
            nav=nav_html(nav, rel, slug), hicon=f'<img class="hicon" src="{pic}" alt="" width="48" height="48">' if pic else "",
            title=html.escape(title), content=body, pager=pager_html(nav, slug, rel),
            edit=f"{REPO}/blob/{BRANCH}/docs/wiki/{slug}.md", editlabel="Edit this page on GitHub",
            toc=f'<nav class="toc" aria-label="On this page"><b>On this page</b><ul>{toc}</ul></nav>' if toc and not home else ""))
        index.append({"t": title, "u": "" if home else slug + "/", "h": [t["name"] for t in heads], "x": words[:4000]})
    (OUT / "search.json").write_text(json.dumps(index, separators=(",", ":")))
    (OUT / "404.html").write_text(fill(
        template, doctitle="Page not found · Null Expansion Wiki", description="Page not found", rel=BASE, bodyclass="page", hero="",
        nav=nav_html(nav, BASE, ""), hicon="", title="Page not found", pager="", toc="", edit=f"{REPO}/issues", editlabel="Report a broken link",
        content=f'<p>That page does not exist. Try the search above, or go back to the <a href="{BASE}">wiki home</a>.</p>'))
    print(f"Built {len(index)} pages into {OUT}")


if __name__ == "__main__":
    main()
