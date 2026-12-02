import html, math, os, subprocess

FONT = "Arial, Helvetica, sans-serif"
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"


def esc(s):
    return html.escape(s, quote=True)


def wrap(text, width_px, fs):
    """Перенос по словам; явные \n сохраняются."""
    per = max(4, int((width_px - 8) / (fs * 0.52)))
    out = []
    for para in text.split("\n"):
        line = ""
        for word in para.split(" "):
            cand = (line + " " + word).strip()
            if len(cand) <= per or not line:
                line = cand
            else:
                out.append(line)
                line = word
        out.append(line)
    return out


def svg_text(cx, cy, text, w, fs=12, bold=False, anchor="middle", lh=None):
    lines = wrap(text, w, fs)
    lh = lh or fs * 1.2
    y0 = cy - (len(lines) - 1) * lh / 2 + fs * 0.35
    weight = ' font-weight="bold"' if bold else ""
    parts = []
    for i, ln in enumerate(lines):
        parts.append(f'<text x="{cx:.1f}" y="{y0 + i * lh:.1f}" font-family="{FONT}" font-size="{fs}"'
                     f'{weight} text-anchor="{anchor}" fill="#000">{esc(ln)}</text>')
    return "".join(parts)


def polyline(points, arrow=True, dashed=False, width=1.3):
    d = " ".join(f"{x:.1f},{y:.1f}" for x, y in points)
    s = f'<polyline points="{d}" fill="none" stroke="#000" stroke-width="{width}"'
    if dashed:
        s += ' stroke-dasharray="5,4"'
    if arrow:
        s += ' marker-end="url(#arr)"'
    return s + "/>"


SVG_DEFS = ('<defs><marker id="arr" viewBox="0 0 10 10" refX="10" refY="5" markerWidth="9" '
            'markerHeight="9" orient="auto-start-reverse"><path d="M0,1 L10,5 L0,9 z" fill="#000"/>'
            '</marker></defs>')


def svg_doc(w, h, body):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">'
            f'{SVG_DEFS}<rect width="{w}" height="{h}" fill="#fff"/>{body}</svg>')


def render_png(svg_path, png_path, w, h, scale=2):
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars",
                    f"--force-device-scale-factor={scale}", f"--window-size={w},{h}",
                    f"--screenshot={png_path}", "file:///" + svg_path.replace("\\", "/")],
                   check=True, capture_output=True)


# ---------------- draw.io ----------------

def drawio_doc(name, cells, w=1600, h=1200):
    body = "".join(cells)
    return (f'<mxfile host="app.diagrams.net"><diagram id="{esc(name)}" name="{esc(name)}">'
            f'<mxGraphModel dx="{w}" dy="{h}" grid="1" gridSize="10" guides="1" tooltips="1" connect="1" '
            f'arrows="1" fold="1" page="1" pageScale="1" pageWidth="{w}" pageHeight="{h}" math="0" shadow="0">'
            f'<root><mxCell id="0"/><mxCell id="1" parent="0"/>{body}</root></mxGraphModel></diagram></mxfile>')


def dio_vertex(cid, label, style, x, y, w, h, parent="1"):
    return (f'<mxCell id="{cid}" value="{esc(label)}" style="{style}" vertex="1" parent="{parent}">'
            f'<mxGeometry x="{x:.1f}" y="{y:.1f}" width="{w:.1f}" height="{h:.1f}" as="geometry"/></mxCell>')


def dio_edge(cid, points, style, label="", arrow=True, source=None, target=None):
    st = style + ("endArrow=block;endFill=1;" if arrow else "endArrow=none;")
    src = f' source="{source}"' if source else ""
    tgt = f' target="{target}"' if target else ""
    mid = "".join(f'<mxPoint x="{x:.1f}" y="{y:.1f}"/>' for x, y in points[1:-1])
    (sx, sy), (tx, ty) = points[0], points[-1]
    return (f'<mxCell id="{cid}" value="{esc(label)}" style="{st}" edge="1" parent="1"{src}{tgt}>'
            f'<mxGeometry relative="1" as="geometry"><mxPoint x="{sx:.1f}" y="{sy:.1f}" as="sourcePoint"/>'
            f'<mxPoint x="{tx:.1f}" y="{ty:.1f}" as="targetPoint"/>'
            f'<Array as="points">{mid}</Array></mxGeometry></mxCell>')


def save(path, text):
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
