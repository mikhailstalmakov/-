"""ER-диаграмма логической модели (нотация IE, «вороньи лапки»): .drawio + .png"""
import os, sys
from common import *

EW, HDR, ROW = 250, 30, 22
COLS = [30, 330, 630, 930, 1230]

ENT = {
    "dep": ("Подразделение (departments)", [("PK", "id", "INTEGER"), ("", "name", "VARCHAR(100)")], 0, 30),
    "pos": ("Должность (positions)", [("PK", "id", "INTEGER"), ("", "title", "VARCHAR(100)")], 0, 200),
    "emp": ("Сотрудник (employees)", [("PK", "id", "INTEGER"), ("", "full_name", "VARCHAR(150)"),
                                      ("", "hire_date", "DATE"), ("FK", "department_id", "INTEGER"),
                                      ("FK", "position_id", "INTEGER")], 1, 30),
    "ins": ("Инструктор (instructors)", [("PK", "id", "INTEGER"), ("", "full_name", "VARCHAR(150)")], 1, 330),
    "asg": ("Назначение (assignments)", [("PK", "id", "INTEGER"), ("FK", "employee_id", "INTEGER"),
                                        ("FK", "scenario_id", "INTEGER"), ("FK", "instructor_id", "INTEGER"),
                                        ("", "planned_date", "DATE")], 2, 30),
    "att": ("Попытка (attempts)", [("PK", "id", "INTEGER"), ("FK", "assignment_id", "INTEGER"),
                                   ("", "attempt_no", "SMALLINT"), ("", "started_at", "TIMESTAMP"),
                                   ("", "duration_sec", "INTEGER"), ("", "admitted", "BOOLEAN")], 2, 330),
    "pro": ("Протокол (protocols)", [("PK", "id", "INTEGER"), ("FK,U", "attempt_id", "INTEGER"),
                                     ("", "created_at", "TIMESTAMP"), ("", "score", "SMALLINT"),
                                     ("", "result", "VARCHAR(12)")], 2, 600),
    "scn": ("Сценарий (scenarios)", [("PK", "id", "INTEGER"), ("", "title", "VARCHAR(150)"),
                                     ("", "pass_score", "SMALLINT"), ("", "time_limit_sec", "INTEGER"),
                                     ("", "max_attempts", "SMALLINT")], 3, 30),
    "cri": ("Критерий (criteria)", [("PK", "id", "INTEGER"), ("FK", "scenario_id", "INTEGER"),
                                    ("", "name", "VARCHAR(200)"), ("", "penalty", "SMALLINT"),
                                    ("", "is_critical", "BOOLEAN")], 4, 30),
    "err": ("Ошибка попытки (attempt_errors)", [("PK,FK", "attempt_id", "INTEGER"),
                                                ("PK,FK", "criterion_id", "INTEGER"),
                                                ("", "count", "SMALLINT")], 4, 330),
}

# (one, many, сторона выхода у «один», сторона входа у «много», вид конца «много»)
RELS = [
    ("dep", "emp", "right", "left", "many"),
    ("pos", "emp", "right", "left", "many"),
    ("emp", "asg", "right", "left", "many"),
    ("scn", "asg", "left", "right", "many"),
    ("ins", "asg", "right", "left", "many"),
    ("asg", "att", "bottom", "top", "many"),
    ("att", "pro", "bottom", "top", "zero_one"),
    ("scn", "cri", "right", "left", "many"),
    ("cri", "err", "bottom", "top", "many"),
    ("att", "err", "right", "left", "many"),
]


def box(k):
    title, attrs, col, y = ENT[k]
    return COLS[col], y, EW, HDR + ROW * len(attrs)


def anchor(k, side, frac=0.5):
    x, y, w, h = box(k)
    if side == "left":
        return x, y + HDR + ROW * frac
    if side == "right":
        return x + w, y + HDR + ROW * frac
    if side == "top":
        return x + w / 2, y
    return x + w / 2, y + h


def rel_points(one, many, s1, s2):
    p1 = anchor(one, s1, 0.5)
    # у «много» стыкуемся к строке внешнего ключа
    fk_row = 0
    title, attrs, _, _ = ENT[many]
    if s2 in ("left", "right"):
        target_fk = {"dep": "department_id", "pos": "position_id", "emp": "employee_id",
                     "scn": "scenario_id", "ins": "instructor_id", "att": "attempt_id"}.get(one)
        for i, a in enumerate(attrs):
            if a[1] == target_fk:
                fk_row = i
        x, y, w, h = box(many)
        p2 = (x if s2 == "left" else x + w, y + HDR + ROW * fk_row + ROW / 2)
    else:
        p2 = anchor(many, s2)
    if s1 in ("left", "right") and s2 in ("left", "right"):
        if abs(p1[1] - p2[1]) < 1:
            return [p1, p2]
        mx = (p1[0] + p2[0]) / 2
        return [p1, (mx, p1[1]), (mx, p2[1]), p2]
    if s1 in ("top", "bottom") and s2 in ("top", "bottom"):
        return [p1, p2] if abs(p1[0] - p2[0]) < 1 else [p1, (p1[0], (p1[1] + p2[1]) / 2), (p2[0], (p1[1] + p2[1]) / 2), p2]
    return [p1, (p2[0], p1[1]), p2]


def end_marks(pt, prev, kind):
    """Рисует нотацию на конце pt (направление от prev к pt)."""
    (x, y), (px, py) = pt, prev
    dx, dy = x - px, y - py
    L = (dx * dx + dy * dy) ** 0.5
    ux, uy = dx / L, dy / L          # вдоль линии к сущности
    nx, ny = -uy, ux                 # перпендикуляр
    out = []

    def line(a, b):
        out.append(f'<line x1="{a[0]:.1f}" y1="{a[1]:.1f}" x2="{b[0]:.1f}" y2="{b[1]:.1f}" stroke="#000" stroke-width="1.3"/>')

    def bar(d):
        c = (x - ux * d, y - uy * d)
        line((c[0] + nx * 7, c[1] + ny * 7), (c[0] - nx * 7, c[1] - ny * 7))

    def circle(d):
        c = (x - ux * d, y - uy * d)
        out.append(f'<circle cx="{c[0]:.1f}" cy="{c[1]:.1f}" r="5" fill="#fff" stroke="#000" stroke-width="1.3"/>')

    if kind == "one":
        bar(8); bar(14)
    elif kind == "many":
        base = (x - ux * 14, y - uy * 14)
        for s in (-8, 0, 8):
            line(base, (x + nx * s, y + ny * s))
        circle(21)
    elif kind == "zero_one":
        bar(9); circle(19)
    return "".join(out)


def build(out_dir):
    W, H = COLS[-1] + EW + 30, 760
    b = []
    for one, many, s1, s2, kind in RELS:
        pts = rel_points(one, many, s1, s2)
        b.append(polyline(pts, arrow=False, width=1.3))
        b.append(end_marks(pts[0], pts[1], "one"))
        b.append(end_marks(pts[-1], pts[-2], kind))
    for k, (title, attrs, col, y) in ENT.items():
        x, y, w, h = box(k)
        b.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="#fff" stroke="#000" stroke-width="1.4"/>')
        b.append(f'<rect x="{x}" y="{y}" width="{w}" height="{HDR}" fill="#e8eef7" stroke="#000" stroke-width="1.4"/>')
        b.append(svg_text(x + w / 2, y + HDR / 2, title, w, fs=12, bold=True))
        b.append(f'<line x1="{x+46}" y1="{y+HDR}" x2="{x+46}" y2="{y+h}" stroke="#999" stroke-width="0.8"/>')
        for i, (key, name, typ) in enumerate(attrs):
            ry = y + HDR + ROW * i + ROW / 2
            b.append(svg_text(x + 23, ry, key, 46, fs=10, bold=True))
            weight = ' font-weight="bold" text-decoration="underline"' if "PK" in key else ""
            b.append(f'<text x="{x+52}" y="{ry+4}" font-family="{FONT}" font-size="12"{weight}>{esc(name)}</text>')
            b.append(f'<text x="{x+w-6}" y="{ry+4}" font-family="{FONT}" font-size="11" fill="#444" text-anchor="end">{esc(typ)}</text>')
    # легенда
    lx, ly = 980, 600
    b.append(f'<rect x="{lx}" y="{ly}" width="500" height="130" fill="#fff" stroke="#000" stroke-width="1"/>')
    b.append(f'<text x="{lx+10}" y="{ly+20}" font-family="{FONT}" font-size="12" font-weight="bold">Обозначения (нотация IE)</text>')
    legend = [("one", "ровно один"), ("many", "ноль или много"), ("zero_one", "ноль или один")]
    for i, (kind, txt) in enumerate(legend):
        yy = ly + 45 + i * 26
        b.append(polyline([(lx + 15, yy), (lx + 85, yy)], arrow=False))
        b.append(end_marks((lx + 85, yy), (lx + 15, yy), kind))
        b.append(f'<text x="{lx+100}" y="{yy+4}" font-family="{FONT}" font-size="12">{txt}</text>')
    b.append(f'<text x="{lx+250}" y="{ly+49}" font-family="{FONT}" font-size="12">PK — первичный ключ</text>')
    b.append(f'<text x="{lx+250}" y="{ly+75}" font-family="{FONT}" font-size="12">FK — внешний ключ</text>')
    b.append(f'<text x="{lx+250}" y="{ly+101}" font-family="{FONT}" font-size="12">U — уникальное значение</text>')
    sp = os.path.join(out_dir, "_er.svg")
    save(sp, svg_doc(W, H, "".join(b)))
    render_png(sp, os.path.join(out_dir, "er_diagram.png"), W, H)
    os.remove(sp)

    # draw.io: таблицы как контейнеры со строками-атрибутами
    cells = []
    for k, (title, attrs, col, y) in ENT.items():
        x, y, w, h = box(k)
        cells.append(dio_vertex(k, title, "swimlane;fontStyle=1;childLayout=stackLayout;horizontal=1;startSize=30;"
                                "horizontalStack=0;resizeParent=1;resizeLast=0;collapsible=0;marginBottom=0;"
                                "fillColor=#E8EEF7;strokeColor=#000000;fontFamily=Arial;fontSize=12;html=1;", x, y, w, h))
        for i, (key, name, typ) in enumerate(attrs):
            label = f"{key + ' ' if key else ''}{name} : {typ}"
            st = "text;strokeColor=none;fillColor=none;align=left;verticalAlign=middle;spacingLeft=6;fontFamily=Arial;fontSize=12;html=1;"
            if "PK" in key:
                st += "fontStyle=5;"
            cells.append(dio_vertex(f"{k}_a{i}", label, st, 0, HDR + ROW * i, w, ROW, parent=k))
    ends = {"many": "ERzeroToMany", "zero_one": "ERzeroToOne"}
    for i, (one, many, s1, s2, kind) in enumerate(RELS):
        pts = rel_points(one, many, s1, s2)
        st = (f"edgeStyle=orthogonalEdgeStyle;html=1;rounded=0;strokeColor=#000000;startArrow=ERmandOne;"
              f"startFill=0;endFill=0;endSize=12;startSize=12;endArrow={ends[kind]};")
        mid = "".join(f'<mxPoint x="{x:.1f}" y="{y:.1f}"/>' for x, y in pts[1:-1])
        cells.append(f'<mxCell id="r{i}" style="{st}" edge="1" parent="1" source="{one}" target="{many}">'
                     f'<mxGeometry relative="1" as="geometry"><mxPoint x="{pts[0][0]:.1f}" y="{pts[0][1]:.1f}" as="sourcePoint"/>'
                     f'<mxPoint x="{pts[-1][0]:.1f}" y="{pts[-1][1]:.1f}" as="targetPoint"/>'
                     f'<Array as="points">{mid}</Array></mxGeometry></mxCell>')
    save(os.path.join(out_dir, "er_diagram.drawio"), drawio_doc("ER-диаграмма", cells, W, H))
    print("er", W, H)


if __name__ == "__main__":
    build(sys.argv[1])
