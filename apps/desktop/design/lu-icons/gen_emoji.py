"""LinkUp emoji set generator.
Emits JSON layers (shared by Java renderer) + SVG contact sheet for preview.
Coordinate system: 64x64. Layer = {d, fill (hex | [top,bottom]), opacity?, stroke?, sw?}
"""
import json, math, sys

FACE = ["#ffe58f", "#ffb63f"]
INK = "#3b2f55"
CHEEK = "#ff8fb1"
TONGUE = "#ff6b8a"
TEAR = ["#9ee3ff", "#4fb3ff"]
HAND = ["#ffe08a", "#f7b13f"]
CUFF = ["#9d8bff", "#6c5ce7"]
HEART = ["#ff8ab0", "#ec3f6e"]
WHITE = "#ffffff"


def circ(cx, cy, r):
    return f"M{cx-r:.2f} {cy:.2f}a{r:.2f} {r:.2f} 0 1 0 {2*r:.2f} 0a{r:.2f} {r:.2f} 0 1 0 {-2*r:.2f} 0Z"


def ell(cx, cy, rx, ry):
    return f"M{cx-rx:.2f} {cy:.2f}a{rx:.2f} {ry:.2f} 0 1 0 {2*rx:.2f} 0a{rx:.2f} {ry:.2f} 0 1 0 {-2*rx:.2f} 0Z"


def rrect(x, y, w, h, r):
    return (f"M{x+r} {y}h{w-2*r}a{r} {r} 0 0 1 {r} {r}v{h-2*r}a{r} {r} 0 0 1 {-r} {r}"
            f"h{-(w-2*r)}a{r} {r} 0 0 1 {-r} {-r}v{-(h-2*r)}a{r} {r} 0 0 1 {r} {-r}Z")


def heart(cx, cy, s):
    # heart centred at (cx,cy), width ~2s
    return (f"M{cx} {cy+s*0.9}C{cx-s*0.15} {cy+s*0.78} {cx-s*1.05} {cy+s*0.15} {cx-s*1.05} {cy-s*0.35}"
            f"C{cx-s*1.05} {cy-s*0.85} {cx-s*0.6} {cy-s*1.05} {cx-s*0.3} {cy-s*1.0}"
            f"C{cx-s*0.12} {cy-s*0.97} {cx} {cy-s*0.8} {cx} {cy-s*0.62}"
            f"C{cx} {cy-s*0.8} {cx+s*0.12} {cy-s*0.97} {cx+s*0.3} {cy-s*1.0}"
            f"C{cx+s*0.6} {cy-s*1.05} {cx+s*1.05} {cy-s*0.85} {cx+s*1.05} {cy-s*0.35}"
            f"C{cx+s*1.05} {cy+s*0.15} {cx+s*0.15} {cy+s*0.78} {cx} {cy+s*0.9}Z")


def star(cx, cy, ro, ri, n=5, rot=-90):
    pts = []
    for i in range(2 * n):
        a = math.radians(rot + i * 180 / n)
        r = ro if i % 2 == 0 else ri
        pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
    return "M" + "L".join(f"{x:.2f} {y:.2f}" for x, y in pts) + "Z"


def drop(cx, cy, s):
    return (f"M{cx} {cy-s}C{cx+s*0.55} {cy-s*0.25} {cx+s*0.75} {cy+s*0.15} {cx+s*0.75} {cy+s*0.45}"
            f"A{s*0.75} {s*0.75} 0 0 1 {cx-s*0.75} {cy+s*0.45}C{cx-s*0.75} {cy+s*0.15} {cx-s*0.55} {cy-s*0.25} {cx} {cy-s}Z")


def L(d, fill=None, **kw):
    o = {"d": d}
    if fill is not None:
        o["fill"] = fill
    o.update(kw)
    return o


def stroke(d, color=INK, w=3.2, **kw):
    return L(d, None, stroke=color, sw=w, **kw)


def face_base():
    return [
        L(ell(32, 59, 17, 2.6), "#000000", opacity=0.10),
        L(circ(32, 32, 26), FACE),
        L(ell(23, 18, 8, 5), WHITE, opacity=0.38),
    ]


def happy_eyes(y=27, dx=9, w=5.5):
    # closed ^ ^ eyes
    return [stroke(f"M{32-dx-w/2} {y+1.5}Q{32-dx} {y-3.5} {32-dx+w/2} {y+1.5}"),
            stroke(f"M{32+dx-w/2} {y+1.5}Q{32+dx} {y-3.5} {32+dx+w/2} {y+1.5}")]


def dot_eyes(y=27, dx=9, rx=3, ry=4):
    return [L(ell(32 - dx, y, rx, ry), INK), L(ell(32 + dx, y, rx, ry), INK),
            L(circ(32 - dx + 1, y - 1.5, 1.1), WHITE), L(circ(32 + dx + 1, y - 1.5, 1.1), WHITE)]


def cheeks(y=37, dx=15, o=0.55):
    return [L(ell(32 - dx, y, 4.2, 2.6), CHEEK, opacity=o), L(ell(32 + dx, y, 4.2, 2.6), CHEEK, opacity=o)]


E = {}

# 1 thumbs up
thumb = [
    L(ell(32, 60, 16, 2.4), "#000000", opacity=0.10, norot=True),
    L("M22 56c-3 0-5-2-5-5V33c0-3 2-5 5-5h3c2-6 7-10 9-16 1-3 3-5 6-4 3 1 4 4 3 7l-3 11h10c3.5 0 6 3 5.3 6.4l-3.2 16C51.5 53.5 49 56 46 56H22Z", HAND),
    L(rrect(8, 30, 11, 27, 4), CUFF),
    L("M40 30h8.5", None, stroke="#e09a2c", sw=2.2, opacity=0.55, cap="round"),
    L("M38 37.5h11", None, stroke="#e09a2c", sw=2.2, opacity=0.55, cap="round"),
    L("M37.5 45h11", None, stroke="#e09a2c", sw=2.2, opacity=0.55, cap="round"),
    L(ell(36, 14, 2.6, 4.5), WHITE, opacity=0.45),
]
E["👍"] = {"name": "thumbs_up", "layers": thumb}
E["👎"] = {"name": "thumbs_down", "layers": thumb, "rotate": 180}

# 2 heart
E["❤️"] = {"name": "heart", "layers": [
    L(ell(32, 58, 15, 2.4), "#000000", opacity=0.10),
    L(heart(32, 31, 25), HEART),
    L(ell(20, 20, 6, 4), WHITE, opacity=0.45),
]}

# 3 fire
E["🔥"] = {"name": "fire", "layers": [
    L(ell(32, 59, 14, 2.4), "#000000", opacity=0.10),
    L("M32 4c3 9 14 14 16 27 2 13-6 25-16 25S14 47 15 36c.6-7 4-11 6-14 1 5 3 8 6 9-1-11 1-19 5-27Z", ["#ffb347", "#ff4f2b"]),
    L("M32 26c2 6 9 9 9.5 17 .5 7-4 12-9.5 12S22 51 22.6 45c.4-4 2.6-6 4-8 .6 3 2 5 4 5.5-.8-6 .1-11 1.4-16.5Z", ["#fff3b0", "#ffc94a"]),
]}

# 4 tears of joy
E["😂"] = {"name": "joy", "layers": face_base() + happy_eyes(26) + [
    L("M17 34h30c0 9-6.7 15-15 15S17 43 17 34Z", INK),
    L("M24 43.5c2.2-2.5 5-3.5 8-3.5s5.8 1 8 3.5c-2.2 2-5 3-8 3s-5.8-1-8-3Z", TONGUE),
    L("M19 34h26v2.6H19Z", WHITE),
    L(drop(9, 33, 6.5), TEAR), L(drop(55, 33, 6.5), TEAR),
]}

# 5 crying
E["😢"] = {"name": "cry", "layers": face_base() + [
    stroke("M17 21.5l7 -2.5"), stroke("M47 21.5l-7 -2.5"),
] + dot_eyes(28) + [
    stroke("M23 45q9 -7 18 0"),
    L(drop(41.5, 40, 5.2), TEAR),
]}

# 6 party popper
E["🎉"] = {"name": "party", "layers": [
    L(ell(26, 59, 14, 2.4), "#000000", opacity=0.10),
    L("M8 57 22 20l22 22L8 57Z", CUFF),
    L("M14.5 40 19 28l17 17-12 4.5-9.5-9.5Z", "#ffffff", opacity=0.22),
    L(circ(46, 13, 3.2), "#ff6b8a"), L(circ(55, 27, 2.6), "#00cec9"),
    L(circ(36, 8, 2.2), "#ffcf5c"), L(circ(54, 44, 2.4), "#ffcf5c"),
    L(star(47, 33, 4.5, 2), "#ffcf5c"),
    stroke("M32 22c1-6 6-8 6-13", "#ff6b8a", 3), stroke("M42 32c5-1 8 3 13 2", "#6c5ce7", 3),
    stroke("M38 17l5 -5", "#00cec9", 3),
]}

# 7 smiling with hearts
E["🥰"] = {"name": "smiling_hearts", "layers": face_base() + happy_eyes(27) + cheeks() + [
    stroke("M22 39q10 9 20 0"),
    L(heart(51, 14, 6.5), HEART), L(heart(10, 22, 5), HEART), L(heart(53, 50, 5.5), HEART),
]}

# 8 clapping
CLAP_HAND = "M20 56c-5-2-8-7-7-13l3-17c.6-2.6 4.4-2.4 4.6.3l.4 7 6-16c1-2.6 4.6-1.6 4.2 1.2l-2 9 5-11c1.2-2.4 4.7-1.2 4.1 1.4L36 30l4-6c1.5-2.2 4.8-.6 3.9 1.9L37 45c-2 7-9 13-17 11Z"
E["👏"] = {"name": "clap", "layers": [
    L(ell(32, 59, 15, 2.4), "#000000", opacity=0.10),
    L(CLAP_HAND, ["#fff0c4", "#f2c063"], mirror=32, dx=8, dy=-2),
    L("M20 56c-5-2-8-7-7-13l3-17c.6-2.6 4.4-2.4 4.6.3l.4 7 6-16c1-2.6 4.6-1.6 4.2 1.2l-2 9 5-11c1.2-2.4 4.7-1.2 4.1 1.4L36 30l4-6c1.5-2.2 4.8-.6 3.9 1.9L37 45c-2 7-9 13-17 11Z", HAND),
    stroke("M21 30l2 9", "#e09a2c", 2, opacity=0.55), stroke("M27 24l-1.6 8", "#e09a2c", 2, opacity=0.55),
    stroke("M48 10l3 -5", "#6c5ce7", 3), stroke("M55 17l5 -2", "#6c5ce7", 3), stroke("M42 7l0 -5", "#6c5ce7", 3),
]}

# 9 grin
E["😁"] = {"name": "grin", "layers": face_base() + happy_eyes(25) + cheeks(36, 16, 0.4) + [
    L("M16 36c0 0 6 3 16 3s16-3 16-3c0 7-6.5 13-16 13S16 43 16 36Z", INK),
    L("M19 38.2c4 1.3 8 1.8 13 1.8s9-.5 13-1.8V42c-4 1.3-8 1.8-13 1.8S23 43.3 19 42Z", WHITE),
]}

# 10 thinking
E["🤔"] = {"name": "thinking", "layers": face_base() + [
    stroke("M16 19q5 -4 10 -1.5"), stroke("M38 21l9 -1"),
] + dot_eyes(27, 9, 2.8, 3.8) + [
    stroke("M27 41q7 -2.5 11 1"),
    L("M14 52c4-6 9-10 16-12 3-.8 4.6 2.6 2 4.3L25 49l8-1.2c2.4-.3 3 3 .7 3.8L22 56c-3 1-6 0-8-4Z", HAND),
    stroke("M30 44.5l2.5-1.6", "#e09a2c", 2, opacity=0.6),
]}

# 11 exploding head
E["🤯"] = {"name": "mind_blown", "layers": [
    L(ell(32, 59, 17, 2.6), "#000000", opacity=0.10),
    L("M8 38a24 24 0 0 0 48 0V34H8Z", FACE),
    L("M10 34c-6-2-8-9-3-13 0-7 7-10 12-7 3-6 12-7 15-1 5-4 13-1 13 5 6 1 8 9 3 12 2 3 0 6-3 6H12Z", ["#fff1b8", "#ffb347"]),
    L("M16 30c-3-1-3-5 0-6 1-3 5-4 7-2 2-3 7-3 9 0 3-2 7 0 7 3 3 0 4 4 1 5Z", ["#ff9f43", "#ff6b3d"]),
    L(circ(24, 44, 3.2), INK), L(circ(40, 44, 3.2), INK),
    L(ell(32, 53, 3.6, 2.6), INK),
]}

# 12 scream
E["😱"] = {"name": "scream", "layers": [
    L(ell(32, 59, 17, 2.6), "#000000", opacity=0.10),
    L(circ(32, 32, 26), ["#c9d8ff", "#ffd36b"]),
    L(ell(23, 18, 8, 5), WHITE, opacity=0.38),
    L(ell(23, 26, 5, 6), WHITE), L(ell(41, 26, 5, 6), WHITE),
    L(circ(23, 27, 2.4), INK), L(circ(41, 27, 2.4), INK),
    L(ell(32, 44, 5.5, 8), INK),
    L("M4 44c0-6 3-9 6-8l4 1c2 .6 2.5 3 1.5 5l-3 8c-1.2 3-6 3-7.5-.6Z", HAND),
    L("M60 44c0-6-3-9-6-8l-4 1c-2 .6-2.5 3-1.5 5l3 8c1.2 3 6 3 7.5-.6Z", HAND),
]}

# 13 star struck
E["🤩"] = {"name": "star_struck", "layers": face_base() + [
    L(star(22.5, 26, 7.5, 3.4), ["#fff3b0", "#ff9f1c"], stroke="#e08a00", sw=1),
    L(star(41.5, 26, 7.5, 3.4), ["#fff3b0", "#ff9f1c"], stroke="#e08a00", sw=1),
    L("M19 37h26c0 7-6 12-13 12s-13-5-13-12Z", INK),
    L("M24.5 45.5c2-1.8 4.6-2.7 7.5-2.7s5.5.9 7.5 2.7c-2 1.6-4.6 2.5-7.5 2.5s-5.5-.9-7.5-2.5Z", TONGUE),
]}

# 14 folded hands
E["🙏"] = {"name": "pray", "layers": [
    L(ell(32, 59, 16, 2.4), "#000000", opacity=0.10),
    L("M31 8c-3 0-5 2-6 5l-6 22-6 8c-1.5 2 0 4 2 4h17Z", HAND),
    L("M33 8c3 0 5 2 6 5l6 22 6 8c1.5 2 0 4-2 4H32Z", ["#fbd27a", "#eea53a"]),
    L(rrect(11, 46, 42, 11, 5), CUFF),
    stroke("M32 10v36", "#d48f22", 1.6, opacity=0.55),
    stroke("M27 16l-4.5 18", "#d48f22", 1.6, opacity=0.45), stroke("M37 16l4.5 18", "#d48f22", 1.6, opacity=0.45),
    L(ell(25.5, 41, 4, 5.5), ["#fff0c4", "#f2c063"]), L(ell(38.5, 41, 4, 5.5), ["#fbd27a", "#eea53a"]),
    stroke("M6 20l5 3", "#6c5ce7", 2.6), stroke("M58 20l-5 3", "#6c5ce7", 2.6),
    stroke("M8 10l4 4", "#6c5ce7", 2.6), stroke("M56 10l-4 4", "#6c5ce7", 2.6),
]}

# 15 hundred
E["💯"] = {"name": "hundred", "layers": [
    L("M8 22h4v22h-4z", "#ff4d6d"),
    L("M5 24l7-5", None, stroke="#ff4d6d", sw=3.6, cap="round"),
    L(ell(25, 33, 7, 11), None, stroke="#ff4d6d", sw=4.4),
    L(ell(44, 33, 7, 11), None, stroke="#ff4d6d", sw=4.4),
    stroke("M6 51q26 -5 52 -2", "#ff4d6d", 4),
    stroke("M10 57q22 -3 44 -1", "#ff4d6d", 3.2),
]}

ORDER = ["👍", "❤️", "🔥", "😂", "😢", "🎉", "👎", "🥰", "👏", "😁", "🤔", "🤯", "😱", "🤩", "🙏", "💯"]


def svg_defs_and_body(emoji, layers, rotate=0, uid="e"):
    defs, body = [], []
    for i, ly in enumerate(layers):
        attrs = [f'd="{ly["d"]}"']
        fill = ly.get("fill")
        if isinstance(fill, list):
            gid = f"{uid}g{i}"
            defs.append(f'<linearGradient id="{gid}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{fill[0]}"/><stop offset="1" stop-color="{fill[1]}"/></linearGradient>')
            attrs.append(f'fill="url(#{gid})"')
        elif fill:
            attrs.append(f'fill="{fill}"')
        else:
            attrs.append('fill="none"')
        if "stroke" in ly:
            attrs.append(f'stroke="{ly["stroke"]}" stroke-width="{ly.get("sw",3)}" stroke-linecap="round" stroke-linejoin="round"')
        if "opacity" in ly:
            attrs.append(f'opacity="{ly["opacity"]}"')
        tf = []
        if "dx" in ly or "dy" in ly:
            tf.append(f'translate({ly.get("dx",0)} {ly.get("dy",0)})')
        if "mirror" in ly:
            m = ly["mirror"]
            tf.append(f'translate({2*m} 0) scale(-1 1)')
        if tf:
            attrs.append(f'transform="{" ".join(tf)}"')
        p = f'<path {" ".join(attrs)}/>'
        if rotate and not ly.get("norot"):
            p = f'<g transform="rotate({rotate} 32 32)">{p}</g>'
        body.append(p)
    g = "".join(body)
    return "".join(defs), g


def sheet(path, bg="#f4f2fb", cell=96):
    cols = 8
    rows = (len(ORDER) + cols - 1) // cols
    W, H = cols * cell, rows * cell
    parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><rect width="100%" height="100%" fill="{bg}"/>']
    for idx, e in enumerate(ORDER):
        x, y = (idx % cols) * cell, (idx // cols) * cell
        d, g = svg_defs_and_body(e, E[e]["layers"], E[e].get("rotate", 0), uid=f"e{idx}")
        s = (cell - 16) / 64
        parts.append(f'<defs>{d}</defs><g transform="translate({x+8} {y+8}) scale({s})">{g}</g>')
    parts.append("</svg>")
    open(path, "w").write("".join(parts))


if __name__ == "__main__":
    out = {"viewBox": 64, "order": ORDER, "emoji": E}
    json.dump(out, open(sys.argv[1], "w"), ensure_ascii=False, indent=1)
    sheet(sys.argv[2])
    sheet(sys.argv[3], bg="#1c1e33")
