"""Диаграмма классов UML (КТ3, пакет store — КТ4): models/classes.drawio + classes.png из одной геометрии.
Запуск: py uml.py <папка models>"""
import os, sys
from common import FONT, esc, render_png, save, svg_doc

FS, ROW, HEAD = 11, 15, 20
CW = 6.1          # средняя ширина символа Arial 11


# ---------------------------------------------------------------------------
# Классы: (имя, стереотип, x, y, атрибуты, методы); "{abstract}" — курсив
# ---------------------------------------------------------------------------
C = {}


def cls(key, name, stereo, x, y, attrs, methods, abstract=False):
    C[key] = dict(name=name, stereo=stereo, x=x, y=y, attrs=attrs, methods=methods, abstract=abstract)


# --- model ---
cls("Person", "Person", "abstract", 40, 90,
    ["- id: int", "- fullName: String"],
    ["# Person(id: int, fullName: String)", "+ getId(): int", "+ getFullName(): String",
     "+ describe(): String {abstract}"], abstract=True)
cls("Employee", "Employee", None, 40, 310,
    ["- department: Department", "- position: Position", "- hireDate: LocalDate"],
    ["+ getDepartment(): Department", "+ getPosition(): Position", "+ getHireDate(): LocalDate",
     "+ describe(): String"])
cls("Instructor", "Instructor", None, 260, 310, [], ["+ describe(): String"])
cls("Department", "Department", None, 40, 520, ["- id: int", "- name: String"],
    ["+ getId(): int", "+ getName(): String"])
cls("Position", "Position", None, 220, 520, ["- id: int", "- title: String"],
    ["+ getId(): int", "+ getTitle(): String"])
cls("Assignment", "Assignment", None, 440, 90,
    ["- id: int", "- employee: Employee", "- scenario: Scenario", "- instructor: Instructor",
     "- plannedDate: LocalDate", "- attempts: List<Attempt>"],
    ["+ addAttempt(id: int, attemptNo: int, startedAt: LocalDateTime,", "      durationSec: int, admitted: boolean): Attempt",
     "+ getAttempts(): List<Attempt>", "+ isClosed(calc: ScoreCalculator): boolean",
     "+ getId(): int", "+ getEmployee(): Employee", "+ getScenario(): Scenario",
     "+ getInstructor(): Instructor", "+ getPlannedDate(): LocalDate"])
cls("Attempt", "Attempt", None, 440, 430,
    ["- id: int", "- assignment: Assignment", "- attemptNo: int", "- startedAt: LocalDateTime",
     "- durationSec: int", "- admitted: boolean", "- errors: List<AttemptError>"],
    ["~ Attempt(id: int, assignment: Assignment, attemptNo: int, ...)",
     "+ recordError(criterion: Criterion, count: int): void", "+ getErrors(): List<AttemptError>",
     "+ getScenario(): Scenario", "+ getId(): int", "+ getAssignment(): Assignment", "+ getAttemptNo(): int",
     "+ getStartedAt(): LocalDateTime", "+ getDurationSec(): int", "+ isAdmitted(): boolean"])
cls("AttemptError", "AttemptError", None, 440, 800, ["+ MAX_COUNT: int = 100 {static}", "- criterion: Criterion", "- count: int"],
    ["+ AttemptError(criterion: Criterion, count: int)", "+ getCriterion(): Criterion", "+ getCount(): int"])
cls("Protocol", "Protocol", None, 40, 690,
    ["- attempt: Attempt", "- result: EvaluationResult", "- createdAt: LocalDateTime"],
    ["+ getAttempt(): Attempt", "+ getResult(): EvaluationResult", "+ getCreatedAt(): LocalDateTime",
     "+ getEmployee(): Employee", "+ getScenario(): Scenario", "+ getInstructor(): Instructor",
     "+ getResultText(): String"])
cls("Scenario", "Scenario", None, 900, 90,
    ["- id: int", "- title: String", "- passScore: int", "- timeLimitSec: int", "- maxAttempts: int",
     "- criteria: List<Criterion>"],
    ["+ addCriterion(criterion: Criterion): void", "+ getCriteria(): List<Criterion>", "+ getId(): int",
     "+ getTitle(): String", "+ getPassScore(): int", "+ getTimeLimitSec(): int", "+ getMaxAttempts(): int"])
cls("Criterion", "Criterion", "abstract", 900, 400,
    ["- id: int", "- name: String", "- penalty: int"],
    ["# Criterion(id: int, name: String, penalty: int)", "+ getId(): int", "+ getName(): String",
     "+ getPenalty(): int", "+ penaltyFor(count: int): int", "+ failsAttempt(count: int): boolean {abstract}",
     "+ marker(): String {abstract}", "+ isCritical(): boolean"], abstract=True)
cls("RegularCriterion", "RegularCriterion", None, 880, 690, [],
    ["+ failsAttempt(count: int): boolean", "+ marker(): String"])
cls("CriticalCriterion", "CriticalCriterion", None, 1140, 690, [],
    ["+ failsAttempt(count: int): boolean", "+ marker(): String"])

# --- scoring ---
cls("ScoringRule", "ScoringRule", "interface", 1480, 90, [],
    ["+ apply(attempt: Attempt, sheet: ScoreSheet): void"])
cls("CriteriaPenaltyRule", "CriteriaPenaltyRule", None, 1470, 240, [],
    ["+ apply(attempt: Attempt, sheet: ScoreSheet): void"])
cls("TimeLimitRule", "TimeLimitRule", None, 1820, 240, ["+ PENALTY_PER_MINUTE: int = 2 {static}"],
    ["+ apply(attempt: Attempt, sheet: ScoreSheet): void"])
cls("ScoreCalculator", "ScoreCalculator", None, 1990, 90,
    ["+ MAX_SCORE: int = 100 {static}", "- rules: List<ScoringRule>"],
    ["+ ScoreCalculator(rules: List<ScoringRule>)", "+ standard(): ScoreCalculator {static}",
     "+ evaluate(attempt: Attempt): EvaluationResult"])
cls("ScoreSheet", "ScoreSheet", None, 1470, 360,
    ["- score: int", "- critical: boolean", "- timePenalty: int", "- lines: List<PenaltyLine>"],
    ["+ ScoreSheet(startScore: int)", "+ subtract(points: int): void", "+ markCritical(): void",
     "+ addTimePenalty(points: int): void", "+ addLine(line: PenaltyLine): void",
     "+ toResult(passScore: int): EvaluationResult"])
cls("EvaluationResult", "EvaluationResult", None, 1880, 360,
    ["- score: int", "- passed: boolean", "- critical: boolean", "- timePenalty: int", "- lines: List<PenaltyLine>"],
    ["+ notAdmitted(): EvaluationResult {static}", "+ getScore(): int", "+ isPassed(): boolean",
     "+ isCritical(): boolean", "+ getTimePenalty(): int", "+ getLines(): List<PenaltyLine>"])
cls("PenaltyLine", "PenaltyLine", "record", 1700, 600,
    ["- criterion: Criterion", "- count: int", "- penalty: int"],
    ["+ criterion(): Criterion", "+ count(): int", "+ penalty(): int"])

# --- util ---
cls("MergeSorter", "MergeSorter<T>", None, 1465, 830, [],
    ["+ sort(items: List<T>, comparator: Comparator<T>): List<T>",
     "- merge(left: List<T>, right: List<T>, comparator: Comparator<T>): List<T>"])

# --- service ---
cls("TrainingRegistry", "TrainingRegistry", None, 40, 1030,
    ["- departments: Map<Integer, Department>", "- positions: Map<Integer, Position>",
     "- employees: Map<Integer, Employee>", "- instructors: Map<Integer, Instructor>",
     "- scenarios: Map<Integer, Scenario>", "- criteria: Map<Integer, Criterion>",
     "- assignments: Map<Integer, Assignment>", "- attempts: Map<Integer, Attempt>"],
    ["+ addX(x: X): void  — X: Department, Position, Employee,", "      Instructor, Scenario, Assignment, Attempt",
     "+ addCriterion(c: Criterion, owner: Scenario): void",
     "+ findX(id: int): Optional<X>  — для каждой сущности", "+ getXs(): List<X>  — для каждой сущности",
     "+ checkAssignment(...): AssignmentRequest  — правила операции 1",
     "+ checkAttempt(...): AttemptRequest  — правила операции 2",
     "+ addCreated(id: int, r: AssignmentRequest | AttemptRequest)",
     "+ assignModule(...): Assignment  — операция 1 в памяти",
     "+ nextAssignmentId(): int", "+ nextAttemptId(): int"])
cls("BusinessRuleException", "BusinessRuleException", "exception", 690, 1420, [],
    ["+ BusinessRuleException(message: String)"])
cls("AssignmentException", "AssignmentException", "exception", 40, 1420, [],
    ["+ AssignmentException(message: String)"])
cls("RatingService", "RatingService", None, 500, 1030,
    ["~ ORDER: Comparator<RatingRow> {static}", "- registry: TrainingRegistry", "- calculator: ScoreCalculator",
     "- sorter: MergeSorter<RatingRow>"],
    ["+ RatingService(registry: TrainingRegistry, calculator: ScoreCalculator)",
     "+ buildRating(scenario: Scenario): List<RatingRow>"])
cls("RatingRow", "RatingService.RatingRow", "record", 500, 1210,
    ["- employee: String", "- score: int", "- passed: boolean", "- durationSec: int", "- attemptNo: int"],
    ["+ employee(): String", "+ score(): int", "+ passed(): boolean", "+ durationSec(): int", "+ attemptNo(): int"])
cls("ProtocolService", "ProtocolService", None, 990, 1030,
    ["- registry: TrainingRegistry", "- calculator: ScoreCalculator", "- clock: Clock"],
    ["+ ProtocolService(registry, calculator, clock: Clock)", "+ buildProtocol(attempt: Attempt): Protocol", "+ employeeHistory(employee: Employee): List<HistoryRow>",
     "+ exportProtocols(outDir: Path, fileName: String,", "      formatter: ProtocolFormatter): Path"])
cls("HistoryRow", "ProtocolService.HistoryRow", "record", 990, 1220,
    ["- startedAt: LocalDateTime", "- scenario: String", "- attemptNo: int", "- score: int", "- passed: boolean"],
    ["+ startedAt(): LocalDateTime", "+ scenario(): String", "+ attemptNo(): int", "+ score(): int", "+ passed(): boolean"])

# --- format ---
cls("ProtocolFormatter", "ProtocolFormatter", "interface", 1480, 1030, [],
    ["+ format(protocol: Protocol): String", "+ formatAll(protocols: List<Protocol>): String {default}"])
cls("TextProtocolFormatter", "TextProtocolFormatter", None, 1470, 1180, [],
    ["+ format(p: Protocol): String"])
cls("JsonProtocolFormatter", "JsonProtocolFormatter", None, 1700, 1180, ["- CREATED: DateTimeFormatter {static}"],
    ["+ format(protocol: Protocol): String", "+ formatAll(protocols: List<Protocol>): String",
     "- toMap(p: Protocol): Map<String, Object>"])

# --- io ---
cls("JsonDataStore", "JsonDataStore", None, 2170, 1030, [],
    ["+ load(path: Path): TrainingRegistry", "+ build(root: Map<String, Object>): TrainingRegistry",
     "+ save(reg: TrainingRegistry, path: Path): void",
     "- checkNoAttemptsAfterPass(reg, problems): void {static}"])
cls("JsonParser", "JsonParser", None, 2170, 1150, ["- text: String", "- pos: int"],
    ["+ parse(text: String): Object {static}", "- readValue(): Object", "- readObject(): Map<String, Object>",
     "- readArray(): List<Object>", "- readString(): String", "- readNumber(): Object"])
cls("JsonWriter", "JsonWriter", None, 2170, 1360, [],
    ["+ write(value: Object): String {static}", "- writeValue(sb: StringBuilder, value: Object, level: int): void"])
cls("DataValidationException", "DataValidationException", "exception", 2170, 1480, ["- problems: List<String>"],
    ["+ getProblems(): List<String>"])

# --- App ---
cls("App", "App", None, 1600, 1380,
    ["- registry: TrainingRegistry", "- store: TrainingStore", "- calculator: ScoreCalculator", "- ratingService: RatingService",
     "- protocolService: ProtocolService", "- textFormatter: ProtocolFormatter",
     "- jsonFormatter: ProtocolFormatter", "- out: PrintStream"],
    ["+ main(args: String[]): void {static}", "~ run(args: String[], out: PrintStream): int {static}",
     "~ openStore(source: String): TrainingStore {static}",
     "~ execute(command: String, a: String[]): int", "- printScores(): void", "- printRating(): void",
     "- printProtocol(attemptId: int): int", "- printHistory(employeeId: int): int",
     "- assign(...): int", "- attempt(a: String[]): int", "- runDemo(): void"])

# --- store (КТ4) ---
cls("TrainingStore", "TrainingStore", "interface", 2750, 1030, [],
    ["+ load(): TrainingRegistry", "+ saveAssignment(reg: TrainingRegistry, r: AssignmentRequest): Assignment",
     "+ saveAttempt(reg: TrainingRegistry, r: AttemptRequest): Attempt",
     "+ saveProtocols(protocols: List<Protocol>): int", "+ describe(): String"])
cls("JdbcTrainingStore", "JdbcTrainingStore", None, 2750, 1220,
    ["- TABLES: String[][] {static}", "- config: DbConfig"],
    ["+ load(): TrainingRegistry", "+ saveAssignment(reg, r): Assignment", "+ saveAttempt(reg, r): Attempt",
     "+ saveProtocols(protocols): int", "+ describe(): String", "+ describe(e: SQLException): String {static}",
     "- connect(): Connection"])
cls("JsonFileStore", "JsonFileStore", None, 3150, 1220,
    ["- source: Path", "- outDir: Path", "- json: JsonDataStore"],
    ["+ load(): TrainingRegistry", "+ saveAssignment(reg, r): Assignment", "+ saveAttempt(reg, r): Attempt",
     "+ saveProtocols(protocols): int", "+ describe(): String"])
cls("DbConfig", "DbConfig", "record", 2750, 1480,
    ["- url: String", "- user: String", "- password: String"],
    ["+ fromEnvironment(): DbConfig {static}", "+ toString(): String  — без пароля"])
cls("StoreException", "StoreException", "exception", 3150, 1480, [],
    ["+ StoreException(message: String, cause: Throwable)"])

PACKAGES = [  # имя, x, y, w, h
    ("ru.mirea.vrtraining.model", 20, 50, 1410, 890),
    ("scoring", 1450, 50, 880, 720),
    ("util", 1450, 790, 520, 120),
    ("service", 20, 970, 1410, 520),
    ("format", 1450, 970, 670, 340),
    ("io", 2150, 970, 560, 600),
    ("(корневой пакет)", 1450, 1340, 670, 370),
    ("store", 2730, 970, 860, 640),
]


def size(c):
    lines = [c["name"]] + c["attrs"] + c["methods"]
    w = max(len(s) for s in lines) * CW + 20
    w = max(w, 150)
    head = HEAD + (14 if c["stereo"] else 0)
    ah = max(len(c["attrs"]), 0) * ROW + 8
    mh = max(len(c["methods"]), 1) * ROW + 8
    return w, head, ah, mh


for c in C.values():
    c["w"], c["head"], c["ah"], c["mh"] = size(c)
    c["h"] = c["head"] + c["ah"] + c["mh"]


def side(k, s, f=0.5):
    c = C[k]
    x, y, w, h = c["x"], c["y"], c["w"], c["h"]
    return {"t": (x + w * f, y), "b": (x + w * f, y + h), "l": (x, y + h * f), "r": (x + w, y + h * f)}[s]


# ---------------------------------------------------------------------------
# Связи: (вид, от, сторона, доля, к, сторона, доля, кратность_от, кратность_к, излом)
# вид: inh, real, comp, aggr, assoc, dep. Для comp/aggr «от» — целое.
# излом: None (L-образно), ("y", значение) или ("x", значение) для трёх отрезков
# ---------------------------------------------------------------------------
E = [
    ("inh", "Employee", "t", .5, "Person", "b", .25, "", "", "y280"),
    ("inh", "Instructor", "t", .5, "Person", "b", .75, "", "", "y280"),
    ("assoc", "Employee", "b", .3, "Department", "t", .5, "0..*", "1", "y490"),
    ("assoc", "Employee", "b", .8, "Position", "t", .5, "0..*", "1", "y490"),
    ("assoc", "Assignment", "l", .16, "Person", "r", .3, "0..*", "1 employee", "x360"),
    ("assoc", "Assignment", "l", .5, "Instructor", "r", .5, "0..*", "1", "x425"),
    ("assoc", "Assignment", "r", .2, "Scenario", "l", .2, "0..*", "1", "x870"),
    ("comp", "Assignment", "b", .5, "Attempt", "t", .5, "1", "0..*", None),
    ("comp", "Attempt", "b", .3, "AttemptError", "t", .5, "1", "0..*", "y760"),
    ("comp", "Scenario", "b", .5, "Criterion", "t", .45, "1", "0..*", "y360"),
    ("assoc", "AttemptError", "r", .5, "Criterion", "r", .78, "0..*", "1", "x1395"),
    ("inh", "RegularCriterion", "t", .5, "Criterion", "b", .3, "", "", "y655"),
    ("inh", "CriticalCriterion", "t", .5, "Criterion", "b", .75, "", "", "y655"),
    ("assoc", "Protocol", "r", .1, "Attempt", "l", .91, "0..1", "1", "x340"),
    ("assoc", "Protocol", "b", .5, "EvaluationResult", "b", .55, "0..*", "1", "y925"),
    ("real", "CriteriaPenaltyRule", "t", .5, "ScoringRule", "b", .3, "", "", "y205"),
    ("real", "TimeLimitRule", "t", .5, "ScoringRule", "b", .7, "", "", "y205"),
    ("aggr", "ScoreCalculator", "l", .29, "ScoringRule", "r", .5, "1", "1..*", None),
    ("dep", "ScoringRule", "l", .5, "ScoreSheet", "l", .3, "", "«use»", "x1460"),
    ("comp", "ScoreSheet", "b", .8, "PenaltyLine", "t", .25, "1", "0..*", "y575"),
    ("comp", "EvaluationResult", "b", .2, "PenaltyLine", "r", .4, "1", "0..*", "L"),
    ("dep", "ScoreSheet", "r", .85, "EvaluationResult", "l", .79, "", "«create»", None),
    ("assoc", "PenaltyLine", "l", .4, "Criterion", "r", .5, "0..*", "1", "x1440"),
    ("dep", "ScoreCalculator", "r", .8, "EvaluationResult", "r", .5, "", "«create»", "x2315"),
    ("assoc", "RatingService", "l", .3, "TrainingRegistry", "r", .128, "0..*", "1", None),
    ("assoc", "ProtocolService", "t", .2, "TrainingRegistry", "t", .9, "0..*", "1", "y1003"),
    ("assoc", "RatingService", "t", .9, "MergeSorter", "b", .05, "", "1", "y955"),
    ("comp", "RatingService", "b", .5, "RatingRow", "t", .5, "", "0..*", None),
    ("comp", "ProtocolService", "b", .4, "HistoryRow", "t", .5, "", "0..*", None),
    ("dep", "TrainingRegistry", "b", .2, "AssignmentException", "t", .5, "", "«throws»", None),
    ("inh", "AssignmentException", "r", .5, "BusinessRuleException", "l", .5, "", "", None),
    ("dep", "TrainingRegistry", "b", .75, "BusinessRuleException", "t", .5, "", "«throws»", "y1414"),
    ("dep", "ProtocolService", "r", .5, "ProtocolFormatter", "l", .6, "", "«use»", "x1415"),
    ("real", "TextProtocolFormatter", "t", .5, "ProtocolFormatter", "b", .25, "", "", "y1145"),
    ("real", "JsonProtocolFormatter", "t", .5, "ProtocolFormatter", "b", .75, "", "", "y1145"),
    ("dep", "JsonProtocolFormatter", "r", .5, "JsonWriter", "l", .5, "", "«use»", "x2100"),
    ("dep", "JsonDataStore", "b", .5, "JsonParser", "t", .5, "", "«use»", None),
    ("dep", "JsonDataStore", "r", .7, "DataValidationException", "r", .5, "", "«throws»", "x2660"),
    ("assoc", "App", "r", .23, "TrainingStore", "l", .5, "", "1", "x2722"),
    ("real", "JdbcTrainingStore", "t", .5, "TrainingStore", "b", .3, "", "", "y1195"),
    ("real", "JsonFileStore", "t", .5, "TrainingStore", "b", .8, "", "", "y1195"),
    ("assoc", "JdbcTrainingStore", "b", .3, "DbConfig", "t", .3, "", "1", None),
    ("dep", "JdbcTrainingStore", "b", .8, "StoreException", "l", .5, "", "«throws»", "L"),
    ("dep", "JdbcTrainingStore", "l", .25, "JsonDataStore", "r", .4, "", "«use» build", "x2690"),
    ("assoc", "App", "l", .3, "ProtocolService", "b", .95, "", "1", "L"),
    ("assoc", "App", "t", .166, "TextProtocolFormatter", "b", .95, "", "1", None),
    ("assoc", "App", "t", .554, "JsonProtocolFormatter", "b", .3, "", "1", None),
]



def route(a, s1, f1, b, s2, f2, bend):
    p1, p2 = side(a, s1, f1), side(b, s2, f2)
    if bend is None:
        if abs(p1[0] - p2[0]) < 1 or abs(p1[1] - p2[1]) < 1:
            return [p1, p2]
        if s1 in "tb" and s2 in "tb":
            my = (p1[1] + p2[1]) / 2
            return [p1, (p1[0], my), (p2[0], my), p2]
        mx = (p1[0] + p2[0]) / 2
        return [p1, (mx, p1[1]), (mx, p2[1]), p2]
    if bend == "L":
        return [p1, (p1[0], p2[1]), p2] if s1 in "tb" else [p1, (p2[0], p1[1]), p2]
    v = float(bend[1:])
    if bend[0] == "y":
        return [p1, (p1[0], v), (p2[0], v), p2]
    return [p1, (v, p1[1]), (v, p2[1]), p2]


# ---------------------------------------------------------------------------
# SVG
# ---------------------------------------------------------------------------

def text(x, y, s, size=FS, bold=False, italic=False, anchor="start", fill="#000"):
    st = (' font-weight="bold"' if bold else "") + (' font-style="italic"' if italic else "")
    return (f'<text x="{x:.1f}" y="{y:.1f}" font-family="{FONT}" font-size="{size}" text-anchor="{anchor}"'
            f' fill="{fill}"{st}>{esc(s)}</text>')


def class_svg(c):
    x, y, w = c["x"], c["y"], c["w"]
    out = [f'<rect x="{x}" y="{y}" width="{w:.1f}" height="{c["h"]:.1f}" fill="#fff" stroke="#000" stroke-width="1.2"/>',
           f'<rect x="{x}" y="{y}" width="{w:.1f}" height="{c["head"]}" fill="#eef3fa" stroke="#000" stroke-width="1.2"/>']
    ty = y + 14
    if c["stereo"]:
        out.append(text(x + w / 2, ty, "«" + c["stereo"] + "»", size=10, anchor="middle"))
        ty += 14
    out.append(text(x + w / 2, ty, c["name"], bold=True, italic=c["abstract"], anchor="middle"))
    ay = y + c["head"]
    for i, a in enumerate(c["attrs"]):
        out.append(text(x + 6, ay + 4 + ROW * (i + 1) - 3, a, italic="{abstract}" in a))
    my = ay + c["ah"]
    out.append(f'<line x1="{x}" y1="{my:.1f}" x2="{x + w:.1f}" y2="{my:.1f}" stroke="#000" stroke-width="1"/>')
    for i, m in enumerate(c["methods"]):
        u = "{static}" in m
        t = text(x + 6, my + 4 + ROW * (i + 1) - 3, m, italic="{abstract}" in m)
        if u:
            t = t.replace("<text ", '<text text-decoration="underline" ')
        out.append(t)
    return "".join(out)


def end_marker(kind, pts, at_start):
    """Маркер на начале (для comp/aggr — ромб у целого) или в конце (стрелки)."""
    if at_start:
        (x, y), (px, py) = pts[0], pts[1]
    else:
        (x, y), (px, py) = pts[-1], pts[-2]
    dx, dy = px - x, py - y
    L = (dx * dx + dy * dy) ** 0.5 or 1
    ux, uy = dx / L, dy / L          # от конца внутрь линии
    nx, ny = -uy, ux
    if kind in ("comp", "aggr") and at_start:
        a = (x, y)
        b = (x + ux * 9 + nx * 6, y + uy * 9 + ny * 6)
        c2 = (x + ux * 18, y + uy * 18)
        d = (x + ux * 9 - nx * 6, y + uy * 9 - ny * 6)
        fill = "#000" if kind == "comp" else "#fff"
        return f'<polygon points="{a[0]:.1f},{a[1]:.1f} {b[0]:.1f},{b[1]:.1f} {c2[0]:.1f},{c2[1]:.1f} {d[0]:.1f},{d[1]:.1f}" fill="{fill}" stroke="#000" stroke-width="1.2"/>'
    if kind in ("inh", "real"):
        b = (x + ux * 14 + nx * 8, y + uy * 14 + ny * 8)
        d = (x + ux * 14 - nx * 8, y + uy * 14 - ny * 8)
        return f'<polygon points="{x:.1f},{y:.1f} {b[0]:.1f},{b[1]:.1f} {d[0]:.1f},{d[1]:.1f}" fill="#fff" stroke="#000" stroke-width="1.2"/>'
    if kind in ("assoc", "dep", "comp", "aggr"):
        b = (x + ux * 11 + nx * 6, y + uy * 11 + ny * 6)
        d = (x + ux * 11 - nx * 6, y + uy * 11 - ny * 6)
        return f'<polyline points="{b[0]:.1f},{b[1]:.1f} {x:.1f},{y:.1f} {d[0]:.1f},{d[1]:.1f}" fill="none" stroke="#000" stroke-width="1.2"/>'
    return ""


def mult_pos(pts, at_start):
    (x, y), (px, py) = (pts[0], pts[1]) if at_start else (pts[-1], pts[-2])
    if abs(px - x) < 1:      # вертикальный отрезок
        return x + 6, y + (16 if py > y else -8), "start"
    return x + (8 if px > x else -8), y - 5, "start" if px > x else "end"


def edge_svg(kind, pts, m1, m2):
    dash = ' stroke-dasharray="6,4"' if kind in ("real", "dep") else ""
    d = " ".join(f"{x:.1f},{y:.1f}" for x, y in pts)
    out = [f'<polyline points="{d}" fill="none" stroke="#000" stroke-width="1.1"{dash}/>']
    if kind in ("comp", "aggr"):
        out.append(end_marker(kind, pts, True))
        if m2 not in ("",):
            pass
    out.append(end_marker(kind, pts, False) if kind != "comp" and kind != "aggr" else "")
    for lab, start in ((m1, True), (m2, False)):
        if lab:
            x, y, anc = mult_pos(pts, start)
            out.append(text(x, y, lab, size=10, anchor=anc, fill="#222"))
    return "".join(out)


def package_svg(name, x, y, w, h):
    tw = max(len(name) * 6.6 + 16, 80)
    return (f'<rect x="{x}" y="{y}" width="{tw:.0f}" height="20" fill="#f6f6f6" stroke="#777" stroke-width="1"/>'
            f'<rect x="{x}" y="{y + 20}" width="{w}" height="{h - 20}" fill="none" stroke="#777" stroke-width="1"/>'
            + text(x + 8, y + 14, name, size=11, bold=True, fill="#444"))


def overview_svg(x0, y0):
    """Общая схема пакетов (зависимости)."""
    boxes = {"model": (x0 + 20, y0 + 40), "scoring": (x0 + 190, y0 + 40), "util": (x0 + 360, y0 + 40),
             "service": (x0 + 20, y0 + 130), "format": (x0 + 190, y0 + 130), "io": (x0 + 360, y0 + 130),
             "App": (x0 + 190, y0 + 215), "store": (x0 + 360, y0 + 215)}
    out = [f'<rect x="{x0}" y="{y0}" width="500" height="280" fill="#fff" stroke="#000" stroke-width="1"/>',
           text(x0 + 10, y0 + 20, "Схема пакетов ru.mirea.vrtraining", bold=True)]
    W, H = 120, 34
    for n, (x, y) in boxes.items():
        out.append(f'<rect x="{x}" y="{y}" width="{W}" height="{H}" fill="#f6f6f6" stroke="#555"/>')
        out.append(text(x + W / 2, y + 21, n, anchor="middle", bold=True))

    def arrow(a, b, sa, sb):
        (ax, ay), (bx, by) = boxes[a], boxes[b]
        pa = {"t": (ax + W / 2, ay), "b": (ax + W / 2, ay + H), "l": (ax, ay + H / 2), "r": (ax + W, ay + H / 2)}[sa]
        pb = {"t": (bx + W / 2, by), "b": (bx + W / 2, by + H), "l": (bx, by + H / 2), "r": (bx + W, by + H / 2)}[sb]
        return edge_svg("dep", [pa, pb], "", "")

    for a, b, sa, sb in [("model", "scoring", "r", "l"), ("scoring", "model", "l", "r"), ("model", "util", "t", "t"),
                         ("service", "model", "t", "b"), ("service", "scoring", "r", "b"), ("format", "model", "t", "b"),
                         ("format", "io", "r", "l"), ("io", "service", "b", "b"), ("App", "service", "l", "b"),
                         ("App", "format", "t", "b"), ("App", "store", "r", "l"), ("store", "io", "t", "b"),
                         ("store", "service", "b", "b")]:
        if a == "model" and b == "util":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            pts = [(ax + W / 2, ay), (ax + W / 2, ay - 10), (bx + W / 2, ay - 10), (bx + W / 2, by)]
            out.append(edge_svg("dep", pts, "", ""))
        elif a == "io" and b == "service":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            pts = [(ax + W / 2, ay + H), (ax + W / 2, ay + H + 12), (bx + W / 2 + 20, ay + H + 12), (bx + W / 2 + 20, by + H)]
            out.append(edge_svg("dep", pts, "", ""))
        elif a == "scoring" and b == "model":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            out.append(edge_svg("dep", [(ax, ay + H / 2 + 8), (bx + W, by + H / 2 + 8)], "", ""))
        elif a == "model" and b == "scoring":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            out.append(edge_svg("dep", [(ax + W, ay + H / 2 - 8), (bx, by + H / 2 - 8)], "", ""))
        elif a == "App" and b == "service":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            out.append(edge_svg("dep", [(ax, ay + H / 2), (bx + W / 2, ay + H / 2), (bx + W / 2, by + H)], "", ""))
        elif a == "store" and b == "service":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            out.append(edge_svg("dep", [(ax + W / 2, ay + H), (ax + W / 2, ay + H + 14), (bx + 30, ay + H + 14), (bx + 30, by + H)], "", ""))
        elif a == "service" and b == "scoring":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            out.append(edge_svg("dep", [(ax + W, ay + 8), (bx + 20, ay + 8), (bx + 20, by + H)], "", ""))
        elif a == "format" and b == "model":
            (ax, ay), (bx, by) = boxes[a], boxes[b]
            out.append(edge_svg("dep", [(ax + 20, ay), (ax + 20, ay - 22), (bx + W - 20, ay - 22), (bx + W - 20, by + H)], "", ""))
        else:
            out.append(arrow(a, b, sa, sb))
    return "".join(out)


LEGEND = [("inh", "наследование"), ("real", "реализация интерфейса"), ("comp", "композиция"),
          ("aggr", "агрегация"), ("assoc", "ассоциация (направленная)"), ("dep", "зависимость")]


def legend_svg(x0, y0):
    out = [f'<rect x="{x0}" y="{y0}" width="500" height="150" fill="#fff" stroke="#000" stroke-width="1"/>',
           text(x0 + 10, y0 + 18, "Обозначения", bold=True)]
    for i, (k, t) in enumerate(LEGEND):
        col, row = i % 2, i // 2
        x, y = x0 + 15 + col * 245, y0 + 45 + row * 34
        pts = [(x, y), (x + 70, y)] if k not in ("comp", "aggr") else [(x + 70, y), (x, y)]
        if k in ("comp", "aggr"):
            pts = [(x, y), (x + 70, y)]
        out.append(edge_svg(k, pts, "", ""))
        out.append(text(x + 80, y + 4, t))
    out.append(text(x0 + 15, y0 + 140, "Видимость: + public, - private, # protected, ~ package; подчёркнуто — static", size=10))
    return "".join(out)


def build_edges():
    res = []
    for kind, a, sa, fa, b, sb, fb, m1, m2, bend in E:
        res.append((kind, route(a, sa, fa, b, sb, fb, bend), m1, m2, a, b))
    return res


def main(out_dir):
    W, H = 3620, 1830
    edges = build_edges()
    body = []
    for p in PACKAGES:
        body.append(package_svg(*p))
    for kind, pts, m1, m2, a, b in edges:
        body.append(edge_svg(kind, pts, m1, m2))
    for c in C.values():
        body.append(class_svg(c))
    body.append(overview_svg(20, 1510))
    body.append(legend_svg(540, 1510))
    body.append(text(1060, 1735, "Диаграмма классов ООП-реализации (Java 21), КТ3–КТ4", size=16, bold=True))
    body.append(text(1060, 1760, "Классы model соответствуют сущностям логической модели КТ2;", size=12))
    body.append(text(1060, 1778, "Person и подклассы Criterion введены для общего поведения (см. отчёт).", size=12))
    body.append(text(1060, 1796, "Пакет store отделяет доступ к данным (PostgreSQL или JSON-файл) от бизнес-логики.", size=12))
    sp = os.path.join(out_dir, "_classes.svg")
    save(sp, svg_doc(W, H, "".join(body)))
    render_png(sp, os.path.join(out_dir, "classes.png"), W, H, scale=1.6)
    os.remove(sp)
    save(os.path.join(out_dir, "classes.drawio"), drawio(edges, W, H))
    print("classes", W, H, len(C), "classes")


# ---------------------------------------------------------------------------
# draw.io
# ---------------------------------------------------------------------------

def dv(s):
    return esc(s).replace("\n", "&#xa;")


def drawio(edges, W, H):
    cells = []
    for i, (name, x, y, w, h) in enumerate(PACKAGES):
        cells.append(f'<mxCell id="pkg{i}" value="{dv(name)}" style="shape=folder;fontStyle=1;tabWidth={max(len(name)*6.6+16,80):.0f};'
                     f'tabHeight=20;tabPosition=left;html=0;verticalAlign=top;align=left;spacingLeft=8;spacingTop=-2;'
                     f'fillColor=none;strokeColor=#777777;fontColor=#444444;fontSize=11;" vertex="1" parent="1">'
                     f'<mxGeometry x="{x}" y="{y}" width="{w}" height="{h}" as="geometry"/></mxCell>')
    for k, c in C.items():
        title = ("«" + c["stereo"] + "»\n" if c["stereo"] else "") + c["name"]
        fs = "3" if c["abstract"] else "1"
        cells.append(f'<mxCell id="{k}" value="{dv(title)}" style="swimlane;fontStyle={fs};align=center;verticalAlign=top;'
                     f'childLayout=stackLayout;horizontal=1;startSize={c["head"]};horizontalStack=0;resizeParent=1;'
                     f'resizeParentMax=0;resizeLast=0;collapsible=0;marginBottom=0;html=0;fillColor=#EEF3FA;'
                     f'strokeColor=#000000;fontFamily=Arial;fontSize=11;swimlaneFillColor=#FFFFFF;" vertex="1" parent="1">'
                     f'<mxGeometry x="{c["x"]}" y="{c["y"]}" width="{c["w"]:.0f}" height="{c["h"]:.0f}" as="geometry"/></mxCell>')
        tstyle = ("text;strokeColor=none;fillColor=none;align=left;verticalAlign=top;spacingLeft=4;spacingRight=4;"
                  "overflow=hidden;rotatable=0;html=0;fontFamily=Arial;fontSize=11;")
        cells.append(f'<mxCell id="{k}_a" value="{dv(chr(10).join(c["attrs"]))}" style="{tstyle}" vertex="1" parent="{k}">'
                     f'<mxGeometry y="{c["head"]}" width="{c["w"]:.0f}" height="{c["ah"]}" as="geometry"/></mxCell>')
        cells.append(f'<mxCell id="{k}_l" value="" style="line;strokeWidth=1;fillColor=none;align=left;verticalAlign=middle;'
                     f'spacingTop=-1;spacingLeft=3;spacingRight=3;rotatable=0;labelPosition=right;points=[];" vertex="1" parent="{k}">'
                     f'<mxGeometry y="{c["head"] + c["ah"]}" width="{c["w"]:.0f}" height="1" as="geometry"/></mxCell>')
        cells.append(f'<mxCell id="{k}_m" value="{dv(chr(10).join(c["methods"]))}" style="{tstyle}" vertex="1" parent="{k}">'
                     f'<mxGeometry y="{c["head"] + c["ah"] + 1}" width="{c["w"]:.0f}" height="{c["mh"] - 1}" as="geometry"/></mxCell>')
    styles = {
        "inh": "endArrow=block;endFill=0;endSize=14;",
        "real": "endArrow=block;endFill=0;endSize=14;dashed=1;",
        "comp": "startArrow=diamondThin;startFill=1;startSize=16;endArrow=none;",
        "aggr": "startArrow=diamondThin;startFill=0;startSize=16;endArrow=none;",
        "assoc": "endArrow=open;endFill=0;endSize=10;",
        "dep": "endArrow=open;endFill=0;endSize=10;dashed=1;",
    }
    for i, (kind, pts, m1, m2, a, b) in enumerate(edges):
        st = "edgeStyle=none;html=0;rounded=0;strokeColor=#000000;fontSize=10;" + styles[kind]
        mid = "".join(f'<mxPoint x="{x:.1f}" y="{y:.1f}"/>' for x, y in pts[1:-1])
        cells.append(f'<mxCell id="e{i}" value="" style="{st}" edge="1" parent="1" source="{a}" target="{b}">'
                     f'<mxGeometry relative="1" as="geometry"><mxPoint x="{pts[0][0]:.1f}" y="{pts[0][1]:.1f}" as="sourcePoint"/>'
                     f'<mxPoint x="{pts[-1][0]:.1f}" y="{pts[-1][1]:.1f}" as="targetPoint"/>'
                     f'<Array as="points">{mid}</Array></mxGeometry></mxCell>')
        for j, (lab, start) in enumerate(((m1, True), (m2, False))):
            if lab:
                x, y, anc = mult_pos(pts, start)
                w = len(lab) * 6 + 6
                lx = x if anc == "start" else x - w
                cells.append(f'<mxCell id="e{i}m{j}" value="{dv(lab)}" style="text;html=0;fontSize=10;align={"left" if anc == "start" else "right"};'
                             f'verticalAlign=middle;fontFamily=Arial;" vertex="1" parent="1">'
                             f'<mxGeometry x="{lx:.1f}" y="{y - 10:.1f}" width="{w}" height="14" as="geometry"/></mxCell>')
    return ('<mxfile host="app.diagrams.net"><diagram id="classes" name="Диаграмма классов">'
            f'<mxGraphModel dx="{W}" dy="{H}" grid="1" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" '
            f'fold="1" page="1" pageScale="1" pageWidth="{W}" pageHeight="{H}" math="0" shadow="0">'
            '<root><mxCell id="0"/><mxCell id="1" parent="0"/>' + "".join(cells) + '</root></mxGraphModel></diagram></mxfile>')


if __name__ == "__main__":
    main(sys.argv[1])
