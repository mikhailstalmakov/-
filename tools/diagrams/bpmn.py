"""BPMN 2.0: .bpmn (семантика + DI) и .png из одной геометрии."""
import os, sys
from common import *

LANES = ["Руководитель подразделения", "Специалист отдела обучения (инструктор)",
         "Сотрудник (обучаемый)", "VR-система обучения", "Отдел кадров"]
POOL = "Проведение VR-тренировки сотрудника с оценкой результата"
TOP, LH, X0, COLW = 20, 140, 80, 120
TW, TH, ER, GS = 106, 66, 18, 46

NODES = [
    ("StartEvent_need", "start", "Выявлена потребность в обучении", 0, 0),
    ("Task_request", "user", "Сформировать заявку на обучение", 1, 0),
    ("Task_assign", "user", "Назначить сценарий, сотрудника и дату", 2, 1),
    ("Timer_date", "timer", "Наступила дата тренировки", 3, 1),
    ("Task_admit", "user", "Проверить допуск к тренировке", 4, 1),
    ("Gw_admitted", "xor", "Допущен?", 5, 1),
    ("Task_load", "service", "Загрузить сценарий под сотрудника", 6, 3),
    ("Task_intro", "manual", "Пройти вводную часть", 7, 2),
    ("Task_main", "manual", "Выполнить основной сценарий", 8, 2),
    ("Task_record", "service", "Зафиксировать действия, ошибки и время", 8, 3),
    ("Task_score", "service", "Рассчитать оценку по критериям", 9, 3),
    ("Gw_passed", "xor", "Зачтено?", 10, 3),
    ("Task_review", "user", "Разобрать ошибки с сотрудником", 10, 1),
    ("Gw_limit", "xor", "Лимит попыток исчерпан?", 11, 1),
    ("Gw_merge", "xor", "", 12, 3),
    ("Task_protocol", "service", "Сформировать протокол", 13, 3),
    ("Gw_split", "and", "", 14, 3),
    ("Task_head", "user", "Ознакомиться с протоколом", 15, 0),
    ("Task_hr", "user", "Внести запись в кадровый учёт", 15, 4),
    ("Gw_join", "and", "", 16, 3),
    ("EndEvent_done", "end", "Протокол передан", 17, 3),
]

EDGES = [
    ("Flow_1", "StartEvent_need", "Task_request", "", "h"),
    ("Flow_2", "Task_request", "Task_assign", "", "h"),
    ("Flow_3", "Task_assign", "Timer_date", "", "h"),
    ("Flow_4", "Timer_date", "Task_admit", "", "h"),
    ("Flow_5", "Task_admit", "Gw_admitted", "", "h"),
    ("Flow_6", "Gw_admitted", "Task_load", "Да", "h"),
    ("Flow_7", "Gw_admitted", "Task_assign", "Нет, перенести дату", "back_bottom"),
    ("Flow_8", "Task_load", "Task_intro", "", "h"),
    ("Flow_9", "Task_intro", "Task_main", "", "h"),
    ("Flow_10", "Task_main", "Task_record", "", "vert"),
    ("Flow_11", "Task_record", "Task_score", "", "h"),
    ("Flow_12", "Task_score", "Gw_passed", "", "h"),
    ("Flow_13", "Gw_passed", "Gw_merge", "Да", "h"),
    ("Flow_14", "Gw_passed", "Task_review", "Нет", "vert"),
    ("Flow_15", "Task_review", "Gw_limit", "", "h"),
    ("Flow_16", "Gw_limit", "Gw_merge", "Да", "h"),
    ("Flow_17", "Gw_limit", "Task_admit", "Нет, повторная попытка", "back_top"),
    ("Flow_18", "Gw_merge", "Task_protocol", "", "h"),
    ("Flow_19", "Task_protocol", "Gw_split", "", "h"),
    ("Flow_20", "Gw_split", "Task_head", "", "v"),
    ("Flow_21", "Gw_split", "Task_hr", "", "v"),
    ("Flow_22", "Task_head", "Gw_join", "", "h"),
    ("Flow_23", "Task_hr", "Gw_join", "", "h"),
    ("Flow_24", "Gw_join", "EndEvent_done", "", "h"),
]

CONDITIONS = {
    "Flow_6": "${admitted}", "Flow_7": "${!admitted}",
    "Flow_13": "${score >= passScore && !critical}", "Flow_14": "${score < passScore || critical}",
    "Flow_16": "${attempts >= maxAttempts}", "Flow_17": "${attempts < maxAttempts}",
}


def geom():
    g = {}
    for nid, kind, label, col, lane in NODES:
        cx = X0 + 70 + col * COLW
        cy = TOP + lane * LH + LH / 2
        if kind in ("user", "service", "manual"):
            hw, hh = TW / 2, TH / 2
        elif kind in ("xor", "and"):
            hw = hh = GS / 2
        else:
            hw = hh = ER
        g[nid] = dict(kind=kind, label=label, cx=cx, cy=cy, hw=hw, hh=hh, lane=lane)
    return g


def route(g, src, dst, mode):
    s, d = g[src], g[dst]
    if mode == "vert":
        if d["cy"] > s["cy"]:
            return [(s["cx"], s["cy"] + s["hh"]), (d["cx"], d["cy"] - d["hh"])]
        return [(s["cx"], s["cy"] - s["hh"]), (d["cx"], d["cy"] + d["hh"])]
    if mode == "h":
        p0 = (s["cx"] + s["hw"], s["cy"])
        if abs(s["cy"] - d["cy"]) < 1:
            return [p0, (d["cx"] - d["hw"], d["cy"])]
        end = (d["cx"], d["cy"] - d["hh"]) if d["cy"] > s["cy"] else (d["cx"], d["cy"] + d["hh"])
        return [p0, (d["cx"], s["cy"]), end]
    if mode == "v":
        p0 = (s["cx"], s["cy"] + s["hh"]) if d["cy"] > s["cy"] else (s["cx"], s["cy"] - s["hh"])
        return [p0, (s["cx"], d["cy"]), (d["cx"] - d["hw"], d["cy"])]
    lane_top = TOP + s["lane"] * LH
    if mode == "back_top":
        y = lane_top + 14
        return [(s["cx"], s["cy"] - s["hh"]), (s["cx"], y), (d["cx"], y), (d["cx"], d["cy"] - d["hh"])]
    if mode == "back_bottom":
        y = lane_top + LH - 14
        return [(s["cx"], s["cy"] + s["hh"]), (s["cx"], y), (d["cx"], y), (d["cx"], d["cy"] + d["hh"])]


def label_box(n):
    """Положение подписи событий/шлюзов (под или над фигурой)."""
    if n["kind"] in ("xor", "and"):
        if n["label"] in ("Зачтено?", "Лимит попыток исчерпан?"):
            return n["cx"] - 60, n["cy"] + n["hh"] + 4, 120, 30
        return n["cx"] - 60, n["cy"] - n["hh"] - 36, 120, 30
    return n["cx"] - 55, n["cy"] + n["hh"] + 4, 110, 34


def svg(g, W, H):
    b = []
    pool_h = len(LANES) * LH
    b.append(f'<rect x="20" y="{TOP}" width="{W-40}" height="{pool_h}" fill="#fff" stroke="#000" stroke-width="1.5"/>')
    b.append(f'<line x1="50" y1="{TOP}" x2="50" y2="{TOP+pool_h}" stroke="#000" stroke-width="1.5"/>')
    b.append(f'<g transform="translate(35,{TOP+pool_h/2}) rotate(-90)">'
             + svg_text(0, 0, POOL, 600, fs=13, bold=True) + "</g>")
    for i, name in enumerate(LANES):
        y = TOP + i * LH
        if i:
            b.append(f'<line x1="50" y1="{y}" x2="{W-20}" y2="{y}" stroke="#000" stroke-width="1"/>')
        b.append(f'<g transform="translate(65,{y+LH/2}) rotate(-90)">' + svg_text(0, 0, name, LH - 8, fs=11) + "</g>")
    b.append(f'<line x1="{X0}" y1="{TOP}" x2="{X0}" y2="{TOP+pool_h}" stroke="#000" stroke-width="1"/>')
    for eid, s, d, label, mode in EDGES:
        pts = route(g, s, d, mode)
        b.append(polyline(pts, True, width=1.2))
        if label:
            (x0, y0), (x1, y1) = pts[0], pts[1]
            if mode in ("back_top", "back_bottom"):
                (x0, y0), (x1, y1) = pts[1], pts[2]
                b.append(svg_text((x0 + x1) / 2, y0 - 7 if mode == "back_top" else y0 + 9, label, 300, fs=11))
            elif abs(y0 - y1) < 1:
                b.append(svg_text(x0 + 16, y0 - 9, label, 60, fs=11))
            else:
                b.append(svg_text(x0 + 14, y0 + (12 if y1 > y0 else -12), label, 60, fs=11))
    for nid, n in g.items():
        cx, cy, k = n["cx"], n["cy"], n["kind"]
        if k in ("user", "service", "manual"):
            b.append(f'<rect x="{cx-TW/2}" y="{cy-TH/2}" width="{TW}" height="{TH}" rx="9" fill="#fff" stroke="#000" stroke-width="1.4"/>')
            ix, iy = cx - TW / 2 + 11, cy - TH / 2 + 11
            if k == "user":
                b.append(f'<circle cx="{ix}" cy="{iy-2}" r="3.2" fill="none" stroke="#000"/>'
                         f'<path d="M{ix-6},{iy+7} Q{ix},{iy-1} {ix+6},{iy+7} Z" fill="none" stroke="#000"/>')
            elif k == "service":
                b.append(f'<circle cx="{ix}" cy="{iy}" r="6" fill="none" stroke="#000" stroke-dasharray="2.2,1.6" stroke-width="2"/>'
                         f'<circle cx="{ix}" cy="{iy}" r="2.4" fill="none" stroke="#000"/>')
            else:
                b.append(f'<path d="M{ix-6},{iy+5} h9 a2,2 0 0 0 0,-4 h3 a2,2 0 0 0 0,-4 h-6 l2,-4 h-5 l-3,5 z" fill="none" stroke="#000" stroke-width="0.9"/>')
            b.append(svg_text(cx + 3, cy + 6, n["label"], TW - 10, fs=11))
            continue
        if k in ("xor", "and"):
            h = GS / 2
            b.append(f'<polygon points="{cx},{cy-h} {cx+h},{cy} {cx},{cy+h} {cx-h},{cy}" fill="#fff" stroke="#000" stroke-width="1.4"/>')
            if k == "xor":
                b.append(f'<path d="M{cx-7},{cy-7} L{cx+7},{cy+7} M{cx+7},{cy-7} L{cx-7},{cy+7}" stroke="#000" stroke-width="3"/>')
            else:
                b.append(f'<path d="M{cx},{cy-10} V{cy+10} M{cx-10},{cy} H{cx+10}" stroke="#000" stroke-width="3"/>')
        elif k == "start":
            b.append(f'<circle cx="{cx}" cy="{cy}" r="{ER}" fill="#fff" stroke="#000" stroke-width="1.5"/>')
        elif k == "end":
            b.append(f'<circle cx="{cx}" cy="{cy}" r="{ER}" fill="#fff" stroke="#000" stroke-width="4"/>')
        elif k == "timer":
            b.append(f'<circle cx="{cx}" cy="{cy}" r="{ER}" fill="#fff" stroke="#000" stroke-width="1.3"/>'
                     f'<circle cx="{cx}" cy="{cy}" r="{ER-3.5}" fill="#fff" stroke="#000" stroke-width="1.3"/>'
                     f'<circle cx="{cx}" cy="{cy}" r="9" fill="#fff" stroke="#000" stroke-width="1.3"/>'
                     f'<path d="M{cx},{cy-6} V{cy} L{cx+5},{cy+2}" fill="none" stroke="#000" stroke-width="1.3"/>')
        if n["label"]:
            x, y, w, h = label_box(n)
            b.append(svg_text(x + w / 2, y + h / 2, n["label"], w, fs=11))
    return svg_doc(W, H, "".join(b))


def bpmn_xml(g, W):
    tag = {"start": "startEvent", "end": "endEvent", "timer": "intermediateCatchEvent",
           "user": "userTask", "service": "serviceTask", "manual": "manualTask",
           "xor": "exclusiveGateway", "and": "parallelGateway"}
    inc = {nid: [] for nid in g}
    out = {nid: [] for nid in g}
    for eid, s, d, _, _ in EDGES:
        out[s].append(eid)
        inc[d].append(eid)
    p = []
    p.append('<?xml version="1.0" encoding="UTF-8"?>\n'
             '<bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" '
             'xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI" '
             'xmlns:dc="http://www.omg.org/spec/DD/20100524/DC" '
             'xmlns:di="http://www.omg.org/spec/DD/20100524/DI" '
             'xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" '
             'id="Definitions_vr_training" targetNamespace="http://bpmn.io/schema/bpmn" '
             'exporter="hand-written generator" exporterVersion="1.0">\n')
    p.append(f'  <bpmn:collaboration id="Collaboration_1">\n'
             f'    <bpmn:participant id="Participant_1" name="{esc(POOL)}" processRef="Process_vr_training"/>\n'
             f'  </bpmn:collaboration>\n')
    p.append('  <bpmn:process id="Process_vr_training" name="Проведение VR-тренировки" isExecutable="false">\n')
    p.append('    <bpmn:laneSet id="LaneSet_1">\n')
    for i, name in enumerate(LANES):
        p.append(f'      <bpmn:lane id="Lane_{i}" name="{esc(name)}">\n')
        for nid, n in g.items():
            if n["lane"] == i:
                p.append(f'        <bpmn:flowNodeRef>{nid}</bpmn:flowNodeRef>\n')
        p.append('      </bpmn:lane>\n')
    p.append('    </bpmn:laneSet>\n')
    for nid, n in g.items():
        t = tag[n["kind"]]
        attrs = f' id="{nid}"' + (f' name="{esc(n["label"])}"' if n["label"] else "")
        if n["kind"] == "xor" and nid == "Gw_admitted":
            pass
        p.append(f'    <bpmn:{t}{attrs}>\n')
        for e in inc[nid]:
            p.append(f'      <bpmn:incoming>{e}</bpmn:incoming>\n')
        for e in out[nid]:
            p.append(f'      <bpmn:outgoing>{e}</bpmn:outgoing>\n')
        if n["kind"] == "timer":
            p.append('      <bpmn:timerEventDefinition id="TimerDef_1">\n'
                     '        <bpmn:timeDate xsi:type="bpmn:tFormalExpression">${plannedDate}</bpmn:timeDate>\n'
                     '      </bpmn:timerEventDefinition>\n')
        p.append(f'    </bpmn:{t}>\n')
    for eid, s, d, label, _ in EDGES:
        name = f' name="{esc(label)}"' if label else ""
        if eid in CONDITIONS:
            p.append(f'    <bpmn:sequenceFlow id="{eid}"{name} sourceRef="{s}" targetRef="{d}">\n'
                     f'      <bpmn:conditionExpression xsi:type="bpmn:tFormalExpression">{esc(CONDITIONS[eid])}</bpmn:conditionExpression>\n'
                     f'    </bpmn:sequenceFlow>\n')
        else:
            p.append(f'    <bpmn:sequenceFlow id="{eid}"{name} sourceRef="{s}" targetRef="{d}"/>\n')
    p.append('  </bpmn:process>\n')
    p.append('  <bpmndi:BPMNDiagram id="BPMNDiagram_1">\n'
             '    <bpmndi:BPMNPlane id="BPMNPlane_1" bpmnElement="Collaboration_1">\n')
    pool_h = len(LANES) * LH
    p.append(f'      <bpmndi:BPMNShape id="Participant_1_di" bpmnElement="Participant_1" isHorizontal="true">\n'
             f'        <dc:Bounds x="20" y="{TOP}" width="{W-40}" height="{pool_h}"/>\n      </bpmndi:BPMNShape>\n')
    for i in range(len(LANES)):
        p.append(f'      <bpmndi:BPMNShape id="Lane_{i}_di" bpmnElement="Lane_{i}" isHorizontal="true">\n'
                 f'        <dc:Bounds x="50" y="{TOP+i*LH}" width="{W-70}" height="{LH}"/>\n      </bpmndi:BPMNShape>\n')
    for nid, n in g.items():
        x, y = n["cx"] - n["hw"], n["cy"] - n["hh"]
        extra = ' isMarkerVisible="true"' if n["kind"] == "xor" else ""
        p.append(f'      <bpmndi:BPMNShape id="{nid}_di" bpmnElement="{nid}"{extra}>\n'
                 f'        <dc:Bounds x="{x:.0f}" y="{y:.0f}" width="{2*n["hw"]:.0f}" height="{2*n["hh"]:.0f}"/>\n')
        if n["kind"] not in ("user", "service", "manual") and n["label"]:
            lx, ly, lw, lh = label_box(n)
            p.append(f'        <bpmndi:BPMNLabel><dc:Bounds x="{lx:.0f}" y="{ly:.0f}" width="{lw}" height="{lh}"/></bpmndi:BPMNLabel>\n')
        p.append('      </bpmndi:BPMNShape>\n')
    for eid, s, d, label, mode in EDGES:
        p.append(f'      <bpmndi:BPMNEdge id="{eid}_di" bpmnElement="{eid}">\n')
        for x, y in route(g, s, d, mode):
            p.append(f'        <di:waypoint x="{x:.0f}" y="{y:.0f}"/>\n')
        p.append('      </bpmndi:BPMNEdge>\n')
    p.append('    </bpmndi:BPMNPlane>\n  </bpmndi:BPMNDiagram>\n</bpmn:definitions>\n')
    return "".join(p)


if __name__ == "__main__":
    out = sys.argv[1]
    g = geom()
    W = int(X0 + 70 + 17 * COLW + 80)
    H = TOP * 2 + len(LANES) * LH
    sp = os.path.join(out, "_bpmn.svg")
    save(sp, svg(g, W, H))
    render_png(sp, os.path.join(out, "bpmn_process.png"), W, H)
    os.remove(sp)
    save(os.path.join(out, "bpmn_process.bpmn"), bpmn_xml(g, W))
    print("bpmn", W, H)
