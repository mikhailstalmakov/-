"""Физическая модель данных (КТ4) по db/schema.sql: .drawio + .png.

Диаграмма строится разбором schema.sql, поэтому всегда соответствует созданной схеме.
Запуск из корня репозитория:  py tools/diagrams/er_physical.py db/schema.sql models
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import FONT, esc, svg_text, polyline, svg_doc, render_png, drawio_doc, dio_vertex, save  # noqa: E402
from er import end_marks  # noqa: E402

EW, HDR, ROW = 440, 30, 21
COLS = [30, 570, 1110, 1650, 2190]
LAYOUT = {  # таблица: (колонка, y)
    "departments": (0, 30), "positions": (0, 250),
    "employees": (1, 30), "instructors": (1, 390),
    "assignments": (2, 30), "attempts": (2, 380), "protocols": (2, 720),
    "scenarios": (3, 30),
    "criteria": (4, 30), "attempt_errors": (4, 380),
}
# сторона выхода у «одного» и входа у «многих»
SIDES = {
    ("departments", "employees"): ("right", "left"), ("positions", "employees"): ("right", "left"),
    ("employees", "assignments"): ("right", "left"), ("instructors", "assignments"): ("right", "left"),
    ("scenarios", "assignments"): ("left", "right"), ("assignments", "attempts"): ("bottom", "top"),
    ("attempts", "protocols"): ("bottom", "top"), ("scenarios", "criteria"): ("right", "left"),
    ("criteria", "attempt_errors"): ("bottom", "top"), ("attempts", "attempt_errors"): ("right", "left"),
}


def parse(sql):
    """Таблицы: {имя: {"cols": [...], "notes": [...]}}, связи: [(родитель, ребёнок, столбец, правило, уникальна)]."""
    sql = re.sub(r"--[^\n]*", "", sql)
    tables, rels = {}, []
    for name, body in re.findall(r"CREATE TABLE (\w+) \((.*?)\n\);", sql, re.S):
        cols, notes = [], []
        parts = re.split(r",\n", body.strip())
        for part in parts:
            p = " ".join(part.split())
            if re.match(r"(CONSTRAINT|PRIMARY KEY)", p):
                m = re.search(r"(?:CONSTRAINT (\w+) )?(UNIQUE|PRIMARY KEY) \(([^)]*)\)", p)
                kind = "PK" if m.group(2) == "PRIMARY KEY" else "U"
                for c in cols:
                    if c["name"] in [x.strip() for x in m.group(3).split(",")]:
                        c["key"].append(kind if kind == "PK" else "U1")
                if kind == "U":
                    notes.append(f"U1: UNIQUE ({m.group(3)})")
                continue
            m = re.match(r"(\w+) (.*)", p)
            cname, rest = m.group(1), m.group(2)
            typ = re.match(r"(varchar\(\d+\)|smallint|integer|boolean|date|timestamp)", rest).group(1)
            key, extra = [], []
            if "PRIMARY KEY" in rest:
                key.append("PK")
            fk = re.search(r"REFERENCES (\w+) \(id\)(?: ON DELETE (\w+))?", rest)
            if fk:
                key.append("FK")
                rels.append((fk.group(1), name, cname, fk.group(2) or "NO ACTION", "UNIQUE" in rest))
            if re.search(r"\bUNIQUE\b", rest):
                key.append("U")
            if "IDENTITY" in rest:
                extra.append("IDENTITY")
            d = re.search(r"DEFAULT (?!AS)([\w()]+)", rest)
            if d:
                extra.append("DEFAULT " + d.group(1))
            ch = re.search(r"CHECK \((.*)\)\s*$", rest) or re.search(r"CHECK \((.*?)\)(?: |$)", rest)
            if ch:
                c = ch.group(1)
                c = (c.replace("btrim(", "").replace(") <> ''", " ≠ ''").replace(" BETWEEN ", " ∈ [")
                     .replace(" AND 100", "..100]").replace(">=", "≥"))
                c = re.sub(r"result IN \(.*\)", "result ∈ {зачтено, не зачтено}", c)
                c = re.sub(r"^" + cname + r"\b ?", "", c)          # имя столбца и так в строке
                c = "непустое" if c == "≠ ''" else c
                extra.append("CHECK " + c)
            nn = "NOT NULL" in rest or "PRIMARY KEY" in rest
            cols.append({"name": cname, "type": typ, "key": key, "nn": nn, "extra": ", ".join(extra)})
        tables[name] = {"cols": cols, "notes": notes}
    for ix, tname, cols in re.findall(r"CREATE INDEX (\w+) ON (\w+) \(([^)]*)\)", sql):
        tables[tname]["notes"].append(f"INDEX ({cols})")
    for trg, tname in re.findall(r"CREATE TRIGGER (\w+)\s+BEFORE INSERT OR UPDATE ON (\w+)", sql):
        tables[tname]["notes"].append(f"TRIGGER {trg}: критерий из сценария попытки")
    return tables, rels


def box(t, tables):
    col, y = LAYOUT[t]
    n = len(tables[t]["cols"]) + len(tables[t]["notes"])
    return COLS[col], y, EW, HDR + ROW * n + (6 if tables[t]["notes"] else 0)


def col_y(t, cname, tables):
    x, y, w, h = box(t, tables)
    names = [c["name"] for c in tables[t]["cols"]]
    return y + HDR + ROW * names.index(cname) + ROW / 2


def rel_points(parent, child, cname, tables):
    s1, s2 = SIDES[(parent, child)]
    px, py, pw, ph = box(parent, tables)
    cx, cy, cw, ch = box(child, tables)
    if s1 in ("left", "right"):
        p1 = (px + pw if s1 == "right" else px, col_y(parent, "id", tables))
    else:
        p1 = (px + pw / 2, py + ph if s1 == "bottom" else py)
    if s2 in ("left", "right"):
        p2 = (cx if s2 == "left" else cx + cw, col_y(child, cname, tables))
    else:
        p2 = (cx + cw / 2, cy if s2 == "top" else cy + ch)
    if s1 in ("left", "right") and s2 in ("left", "right"):
        if abs(p1[1] - p2[1]) < 1:
            return [p1, p2]
        mx = (p1[0] + p2[0]) / 2
        return [p1, (mx, p1[1]), (mx, p2[1]), p2]
    if s1 in ("top", "bottom") and s2 in ("top", "bottom"):
        if abs(p1[0] - p2[0]) < 1:
            return [p1, p2]
        my = (p1[1] + p2[1]) / 2
        return [p1, (p1[0], my), (p2[0], my), p2]
    return [p1, (p2[0], p1[1]), p2]


def label_pos(pts):
    # середина самого длинного отрезка
    best = max(range(len(pts) - 1), key=lambda i: abs(pts[i][0] - pts[i + 1][0]) + abs(pts[i][1] - pts[i + 1][1]))
    (x1, y1), (x2, y2) = pts[best], pts[best + 1]
    return (x1 + x2) / 2, (y1 + y2) / 2, abs(y1 - y2) > abs(x1 - x2)


def build(schema_path, out_dir):
    tables, rels = parse(open(schema_path, encoding="utf-8").read())
    W, H = COLS[-1] + EW + 30, 1060
    b = []
    for parent, child, cname, rule, unique in rels:
        pts = rel_points(parent, child, cname, tables)
        b.append(polyline(pts, arrow=False, width=1.3))
        b.append(end_marks(pts[0], pts[1], "one"))
        b.append(end_marks(pts[-1], pts[-2], "zero_one" if unique else "many"))
        lx, ly, vertical = label_pos(pts)
        txt = rule
        if vertical:
            b.append(f'<text x="{lx+6}" y="{ly+4}" font-family="{FONT}" font-size="10" fill="#333">{txt}</text>')
        else:
            b.append(f'<rect x="{lx-30}" y="{ly-15}" width="60" height="12" fill="#fff"/>')
            b.append(f'<text x="{lx}" y="{ly-5}" font-family="{FONT}" font-size="10" fill="#333" text-anchor="middle">{txt}</text>')
    for t in LAYOUT:
        x, y, w, h = box(t, tables)
        b.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="#fff" stroke="#000" stroke-width="1.4"/>')
        b.append(f'<rect x="{x}" y="{y}" width="{w}" height="{HDR}" fill="#e8eef7" stroke="#000" stroke-width="1.4"/>')
        b.append(svg_text(x + w / 2, y + HDR / 2, t, w, fs=13, bold=True))
        for i, c in enumerate(tables[t]["cols"]):
            ry = y + HDR + ROW * i + ROW / 2
            key = ",".join(c["key"])
            b.append(f'<text x="{x+6}" y="{ry+4}" font-family="{FONT}" font-size="10" font-weight="bold">{esc(key)}</text>')
            deco = ' font-weight="bold" text-decoration="underline"' if "PK" in c["key"] else ""
            b.append(f'<text x="{x+62}" y="{ry+4}" font-family="{FONT}" font-size="12"{deco}>{esc(c["name"])}</text>')
            b.append(f'<text x="{x+165}" y="{ry+4}" font-family="{FONT}" font-size="11" fill="#1f3b73">{esc(c["type"])}</text>')
            b.append(f'<text x="{x+252}" y="{ry+4}" font-family="{FONT}" font-size="10">{"NN" if c["nn"] else "NULL"}</text>')
            b.append(f'<text x="{x+282}" y="{ry+4}" font-family="{FONT}" font-size="9.5" fill="#444">{esc(c["extra"])}</text>')
        n0 = len(tables[t]["cols"])
        if tables[t]["notes"]:
            sy = y + HDR + ROW * n0 + 3
            b.append(f'<line x1="{x}" y1="{sy}" x2="{x+w}" y2="{sy}" stroke="#000" stroke-width="0.8"/>')
            for j, note in enumerate(tables[t]["notes"]):
                ry = sy + 3 + ROW * j + ROW / 2
                b.append(f'<text x="{x+6}" y="{ry+4}" font-family="{FONT}" font-size="10.5" font-style="italic">{esc(note)}</text>')
    # легенда
    lx, ly = 1650, 760
    b.append(f'<rect x="{lx}" y="{ly}" width="900" height="270" fill="#fff" stroke="#000" stroke-width="1"/>')
    b.append(f'<text x="{lx+12}" y="{ly+22}" font-family="{FONT}" font-size="13" font-weight="bold">'
             f'Физическая модель, PostgreSQL 18 (схема db/schema.sql). Обозначения</text>')
    legend = [("one", "ровно одна запись (сторона PRIMARY KEY)"), ("many", "ноль или много (внешний ключ)"),
              ("zero_one", "ноль или одна (внешний ключ с UNIQUE)")]
    for i, (kind, txt) in enumerate(legend):
        yy = ly + 50 + i * 28
        b.append(polyline([(lx + 15, yy), (lx + 85, yy)], arrow=False))
        b.append(end_marks((lx + 85, yy), (lx + 15, yy), kind))
        b.append(f'<text x="{lx+100}" y="{yy+4}" font-family="{FONT}" font-size="12">{txt}</text>')
    notes = ["PK — первичный ключ, FK — внешний ключ, U — UNIQUE, U1 — составной UNIQUE (см. строку под таблицей)",
             "NN — NOT NULL; IDENTITY — integer GENERATED BY DEFAULT AS IDENTITY",
             "Подпись связи — правило ON DELETE внешнего ключа (RESTRICT — запрет удаления, CASCADE — каскадное)",
             "INDEX — индекс под операции (история, рейтинг, проверки внешних ключей)",
             "Связи M:N сотрудник — сценарий и попытка — критерий разрешены таблицами assignments и attempt_errors"]
    for i, t in enumerate(notes):
        b.append(f'<text x="{lx+15}" y="{ly+150+i*22}" font-family="{FONT}" font-size="12">{esc(t)}</text>')
    sp = os.path.abspath(os.path.join(out_dir, "_er_physical.svg"))
    save(sp, svg_doc(W, H, "".join(b)))
    render_png(sp, os.path.abspath(os.path.join(out_dir, "er_physical.png")), W, H, scale=1.6)
    os.remove(sp)

    # draw.io: таблицы-контейнеры со строками столбцов
    cells = []
    for t in LAYOUT:
        x, y, w, h = box(t, tables)
        cells.append(dio_vertex(t, t, "swimlane;fontStyle=1;childLayout=stackLayout;horizontal=1;startSize=30;"
                                "horizontalStack=0;resizeParent=1;resizeLast=0;collapsible=0;marginBottom=0;"
                                "fillColor=#E8EEF7;strokeColor=#000000;fontFamily=Arial;fontSize=13;html=1;", x, y, w, h))
        rows = [(",".join(c["key"]), f'{c["name"]} : {c["type"]}  {"NOT NULL" if c["nn"] else "NULL"}'
                 + (f'  {c["extra"]}' if c["extra"] else ""), "PK" in c["key"]) for c in tables[t]["cols"]]
        rows += [("", n, False) for n in tables[t]["notes"]]
        for i, (key, text, pk) in enumerate(rows):
            st = ("text;strokeColor=none;fillColor=none;align=left;verticalAlign=middle;spacingLeft=6;"
                  "fontFamily=Arial;fontSize=11;html=1;" + ("fontStyle=5;" if pk else "")
                  + ("fontStyle=2;" if i >= len(tables[t]["cols"]) else ""))
            cells.append(dio_vertex(f"{t}_c{i}", (key + "  " if key else "") + text, st, 0, HDR + ROW * i, w, ROW, parent=t))
    for i, (parent, child, cname, rule, unique) in enumerate(rels):
        pts = rel_points(parent, child, cname, tables)
        end = "ERzeroToOne" if unique else "ERzeroToMany"
        st = (f"edgeStyle=orthogonalEdgeStyle;html=1;rounded=0;strokeColor=#000000;startArrow=ERmandOne;"
              f"startFill=0;endFill=0;endSize=12;startSize=12;endArrow={end};fontSize=10;")
        mid = "".join(f'<mxPoint x="{x:.1f}" y="{y:.1f}"/>' for x, y in pts[1:-1])
        cells.append(f'<mxCell id="r{i}" value="{esc("ON DELETE " + rule)}" style="{st}" edge="1" parent="1" '
                     f'source="{parent}" target="{child}"><mxGeometry relative="1" as="geometry">'
                     f'<mxPoint x="{pts[0][0]:.1f}" y="{pts[0][1]:.1f}" as="sourcePoint"/>'
                     f'<mxPoint x="{pts[-1][0]:.1f}" y="{pts[-1][1]:.1f}" as="targetPoint"/>'
                     f'<Array as="points">{mid}</Array></mxGeometry></mxCell>')
    save(os.path.join(out_dir, "er_physical.drawio"), drawio_doc("Физическая модель", cells, W, H))
    print("er_physical", W, H, len(tables), "tables", len(rels), "FK")


if __name__ == "__main__":
    build(sys.argv[1], sys.argv[2])
