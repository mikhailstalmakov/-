"""Блок-схемы по ГОСТ 19.701-90: .drawio + .png (одна геометрия на оба файла)."""
import os, sys
from common import *

GAP = 26
DW, DH = 210, 80          # решение
BR_GAP = 34               # отступ ветки от ромба


def N(shape, label, w=220, h=48):
    return ("node", shape, label, w, h)


def IF(cond, yes, no=None, labels=("Да", "Нет")):
    return ("if", cond, yes, no or [], labels)


def LOOP(start, end, body):
    return ("loop", start, end, body)


def measure(items):
    L = R = H = 0
    for k, it in enumerate(items):
        l, r, h = measure_item(it)
        L, R = max(L, l), max(R, r)
        H += h + (GAP if k else 0)
    return L, R, H


def measure_item(it):
    t = it[0]
    if t == "node":
        return it[3] / 2, it[3] / 2, it[4]
    if t == "loop":
        l, r, h = measure(it[3])
        return max(115, l), max(115, r), 50 + GAP + h + GAP + 50
    if t == "if":
        yes, no = it[2], it[3]
        yl, yr, yh = measure(yes)
        if not no:
            dx = DW / 2 + BR_GAP + yl
            bottom = max(DH / 2 + 30 + yh + 26, DH + 26)
            return DW / 2, dx + yr, bottom
        nl, nr, nh = measure(no)
        dxl = DW / 2 + BR_GAP + yr
        dxr = DW / 2 + BR_GAP + nl
        bottom = max(DH / 2 + 30 + max(yh, nh) + 26, DH + 26)
        return dxl + yl, dxr + nr, bottom




def layout(items, cx, y, shapes, edges, texts):
    prev = None
    for it in items:
        if prev is not None:
            y += GAP
            edges.append(([(cx, prev), (cx, y)], True))
        y = layout_item(it, cx, y, shapes, edges, texts)
        prev = y
    return y


def layout_item(it, cx, y, shapes, edges, texts):
    t = it[0]
    if t == "node":
        _, shape, label, w, h = it
        shapes.append((shape, label, cx - w / 2, y, w, h))
        return y + h
    if t == "loop":
        _, start, end, body = it
        shapes.append(("loopstart", start, cx - 115, y, 230, 50))
        y2 = y + 50 + GAP
        edges.append(([(cx, y + 50), (cx, y2)], True))
        yb = layout(body, cx, y2, shapes, edges, texts)
        y3 = yb + GAP
        edges.append(([(cx, yb), (cx, y3)], True))
        shapes.append(("loopend", end, cx - 115, y3, 230, 50))
        return y3 + 50
    if t == "if":
        _, cond, yes, no, (ly, ln) = it
        shapes.append(("decision", cond, cx - DW / 2, y, DW, DH))
        my = y + DH / 2
        top = my + 30
        yl, yr, yh = measure(yes)
        if not no:
            bx = cx + DW / 2 + BR_GAP + yl
            edges.append(([(cx + DW / 2, my), (bx, my), (bx, top)], True))
            texts.append((cx + DW / 2 + 14, my - 8, ly))
            yb = layout(yes, bx, top, shapes, edges, texts)
            merge = max(yb + 26, y + DH + 26)
            edges.append(([(bx, yb), (bx, merge), (cx, merge)], True))
            edges.append(([(cx, y + DH), (cx, merge)], False))
            texts.append((cx + 16, y + DH + 10, ln))
            return merge
        nl, nr, nh = measure(no)
        lx = cx - (DW / 2 + BR_GAP + yr)
        rx = cx + (DW / 2 + BR_GAP + nl)
        edges.append(([(cx - DW / 2, my), (lx, my), (lx, top)], True))
        edges.append(([(cx + DW / 2, my), (rx, my), (rx, top)], True))
        texts.append((cx - DW / 2 - 14, my - 8, ly))
        texts.append((cx + DW / 2 + 14, my - 8, ln))
        yb1 = layout(yes, lx, top, shapes, edges, texts)
        yb2 = layout(no, rx, top, shapes, edges, texts)
        merge = max(yb1, yb2, y + DH) + 26
        edges.append(([(lx, yb1), (lx, merge), (cx, merge)], False))
        edges.append(([(rx, yb2), (rx, merge), (cx, merge)], False))
        return merge


DIO_STYLE = {
    "term": "rounded=1;arcSize=50;whiteSpace=wrap;html=1;",
    "proc": "rounded=0;whiteSpace=wrap;html=1;",
    "decision": "rhombus;whiteSpace=wrap;html=1;",
    "data": "shape=parallelogram;perimeter=parallelogramPerimeter;whiteSpace=wrap;html=1;fixedSize=1;size=15;",
    "predef": "shape=process;whiteSpace=wrap;html=1;backgroundOutline=1;size=0.05;",
    "loopstart": "shape=loopLimit;whiteSpace=wrap;html=1;size=12;",
    "loopend": "shape=loopLimit;whiteSpace=wrap;html=1;size=12;direction=west;",
}
BASE = "fontFamily=Arial;fontSize=12;strokeColor=#000000;fillColor=#FFFFFF;fontColor=#000000;"


def svg_shape(kind, label, x, y, w, h):
    s = 'fill="#fff" stroke="#000" stroke-width="1.3"'
    if kind == "term":
        g = f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{h/2}" {s}/>'
    elif kind in ("proc",):
        g = f'<rect x="{x}" y="{y}" width="{w}" height="{h}" {s}/>'
    elif kind == "predef":
        g = (f'<rect x="{x}" y="{y}" width="{w}" height="{h}" {s}/>'
             f'<line x1="{x+11}" y1="{y}" x2="{x+11}" y2="{y+h}" stroke="#000" stroke-width="1.3"/>'
             f'<line x1="{x+w-11}" y1="{y}" x2="{x+w-11}" y2="{y+h}" stroke="#000" stroke-width="1.3"/>')
    elif kind == "decision":
        g = (f'<polygon points="{x+w/2},{y} {x+w},{y+h/2} {x+w/2},{y+h} {x},{y+h/2}" {s}/>')
    elif kind == "data":
        k = 15
        g = f'<polygon points="{x+k},{y} {x+w},{y} {x+w-k},{y+h} {x},{y+h}" {s}/>'
    elif kind == "loopstart":
        c = 12
        g = f'<polygon points="{x+c},{y} {x+w-c},{y} {x+w},{y+c} {x+w},{y+h} {x},{y+h} {x},{y+c}" {s}/>'
    elif kind == "loopend":
        c = 12
        g = f'<polygon points="{x},{y} {x+w},{y} {x+w},{y+h-c} {x+w-c},{y+h} {x+c},{y+h} {x},{y+h-c}" {s}/>'
    tw = w * (0.62 if kind == "decision" else 0.92)
    return g + svg_text(x + w / 2, y + h / 2, label, tw, fs=12)


def build(name, title, items, out_dir):
    shapes, edges, texts = [], [], []
    L, R, H = measure(items)
    margin = 30
    cx = margin + L
    layout(items, cx, margin, shapes, edges, texts)
    W = int(cx + R + margin)
    Ht = int(margin + H + margin)
    # SVG
    body = []
    for pts, arrow in edges:
        body.append(polyline(pts, arrow))
    for sh in shapes:
        body.append(svg_shape(*sh))
    for x, y, t in texts:
        body.append(svg_text(x, y, t, 60, fs=12))
    svg = svg_doc(W, Ht, "".join(body))
    svg_path = os.path.join(out_dir, "_" + name + ".svg")
    save(svg_path, svg)
    render_png(svg_path, os.path.join(out_dir, name + ".png"), W, Ht)
    os.remove(svg_path)
    # draw.io
    cells = []
    for i, (kind, label, x, y, w, h) in enumerate(shapes):
        cells.append(dio_vertex(f"s{i}", label, DIO_STYLE[kind] + BASE, x, y, w, h))
    for i, (pts, arrow) in enumerate(edges):
        cells.append(dio_edge(f"e{i}", pts, "edgeStyle=none;html=1;rounded=0;strokeColor=#000000;endSize=7;",
                              arrow=arrow))
    for i, (x, y, t) in enumerate(texts):
        cells.append(dio_vertex(f"t{i}", t, "text;html=1;align=center;verticalAlign=middle;fontFamily=Arial;fontSize=12;",
                                x - 20, y - 10, 40, 20))
    save(os.path.join(out_dir, name + ".drawio"), drawio_doc(title, cells, W, Ht))
    print(name, W, Ht)


ALGO1 = [
    N("term", "Начало", 160, 40),
    N("data", "Ввод: criteria (m критериев), errors (k ошибок), duration, time_limit, pass_score", 300, 62),
    N("proc", "score := 100\ncritical := ложь"),
    LOOP("A\nдля каждого criterion из criteria", "A", [
        N("proc", "count := 0", 180, 40),
        LOOP("B\nдля каждой error из errors", "B", [
            IF("error.criterion_id = criterion.id ?", [N("proc", "count := count + error.count", 200, 44)]),
        ]),
        IF("count > 0 ?", [
            N("proc", "score := score − criterion.penalty · count", 220, 50),
            IF("criterion.is_critical ?", [N("proc", "critical := истина", 170, 40)]),
        ]),
    ]),
    IF("duration > time_limit ?", [
        N("proc", "over := ⌈(duration − time_limit) / 60⌉\nscore := score − over · 2", 260, 54),
    ]),
    IF("score < 0 ?", [N("proc", "score := 0", 150, 40)]),
    N("proc", "passed := (score ≥ pass_score) и не critical", 260, 48),
    N("data", "Вывод: score, passed, critical", 260, 46),
    N("term", "Конец", 160, 40),
]

ALGO2 = [
    N("term", "Начало merge_sort(items, key)", 230, 44),
    IF("len(items) ≤ 1 ?", [N("proc", "result := копия items", 190, 44)], [
        N("proc", "middle := len(items) div 2", 220, 44),
        N("predef", "left := merge_sort(items[0 : middle], key)", 250, 50),
        N("predef", "right := merge_sort(items[middle : n], key)", 250, 50),
        N("proc", "result := [ ]; i := 0; j := 0", 230, 44),
        LOOP("C\nпока i < len(left) и j < len(right)", "C", [
            IF("key(left[i]) ≤ key(right[j]) ?",
               [N("proc", "добавить left[i] в result; i := i + 1", 190, 56)],
               [N("proc", "добавить right[j] в result; j := j + 1", 190, 56)]),
        ]),
        N("proc", "добавить в result остаток left[i:] и right[j:]", 260, 50),
    ]),
    N("data", "Вывод: result (отсортированный список)", 270, 46),
    N("term", "Конец", 160, 40),
]

if __name__ == "__main__":
    out = sys.argv[1]
    build("algo1_calculate_score", "Алгоритм 1. Расчёт оценки попытки", ALGO1, out)
    build("algo2_merge_sort", "Алгоритм 2. Сортировка слиянием", ALGO2, out)
