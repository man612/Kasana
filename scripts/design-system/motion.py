"""Offline source inventory. A call site is structural evidence only, never a rendered PASS."""
from collections import Counter
from pathlib import Path
import argparse
import csv
import re
from check import REGISTRY_ROW, DOC, ROOT

OK, OLD, GAP, STILL, CUSTOM = "Compliant", "Legacy", "Missing", "Intentional static", "Exception"
MASK = re.compile(r'"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|//[^\n]*|/\*[\s\S]*?\*/')
CALL = re.compile(r'\b(\w+)\s*(?:<[^<>\n]+>)?\s*([({])')
FAMILIES = {row[2]: row[0] for row in REGISTRY_ROW.findall((DOC / "components.md").read_text())}
RAW = set("clickable toggleable combinedClickable selectable triStateToggleable Button TextButton IconButton "
          "Checkbox RadioButton Switch Slider FilterChip FloatingActionButton TextField OutlinedTextField "
          "DropdownMenu AlertDialog ModalBottomSheet BasicTextField".split())
SPEC = set("spring tween keyframes infiniteRepeatable repeatable garageTime garagePhase changePhase rememberReveal".split())
TIMERS = set("delay withFrameMillis withFrameNanos postDelayed animateFrameNanos".split())
INPUT = set("pointerInput draggable draggable2D anchoredDraggable nestedScroll scrollable awaitEachGesture "
            "awaitPointerEventScope transformable VelocityTracker onFocusChanged focusable".split())
API = set("AnimatedVisibility AnimatedContent Crossfade Transition Animatable animate animateTo animateContentSize "
          "animateItem updateTransition rememberInfiniteTransition fadeIn fadeOut sharedElement sharedBounds "
          "SharedTransitionLayout graphicsLayer drawWithCache blur RenderEffect RuntimeShader snap "
          "animateScrollBy animateScrollTo animateScrollToItem MotionClock MotionDurationScale "
          "createLifecycleAwareWindowRecomposer".split())
TRANSITIONS = set("fadeIn fadeOut scaleIn scaleOut slideInHorizontally slideOutHorizontally slideInVertically "
                  "slideOutVertically expandHorizontally expandVertically shrinkHorizontally shrinkVertically "
                  "animateContentSize Crossfade animateItem animateTo".split())
REGISTERED = set("Action MotionSlider SharedArtwork Field Label CatalogRow LajurIconButton RollingMoney MotionStudio "
                 "DeckToggle ChoiceCheck SmallToggle Badge GarageOption GarageCheck GarageSearch GarageLine "
                 "GarageMenuRow IntentAction GarageProgress MotionProfilePicker SelectionGlyph "
                 "componentEntrance changePhase revealAt reform cardPress controlFace rememberDigitRoll "
                 "ChoiceSegments ChoiceMotion IconAction LabSwitch SearchEntry AmountInput SelectionGlyph "
                 "MotionVisibility IntentAction CountAction GarageAction GarageRound GarageLabel GarageTransfer "
                 "GarageOverlay GarageThumb GarageFocus garageFocus garageChange garageHandle garageBackdrop "
                 "LedgerTextInput TextEntry MultilineField ProjectionChart Card BookWorkspace Overlay PageHost "
                 "LabApp MotionEnvironment LazyColumn LazyRow BackHandler CircularProgressIndicator".split())
EXCEPTIONS = {
    ("Dock","selectable"): "dock scrub and tab press share a source",
    ("Overlay","clickable"): "dismiss scrim, sheet owns the visual response",
    ("SharedEditor","clickable"): "standalone KMP trial only, Android injects its own actions",
    ("SharedEditor","BasicTextField"): "native caret and selection, live digit paint",
    ("Fields","BasicTextField"): "LedgerTextInput owns IME and focus",
    **{(name,"BasicTextField"): "vehicle input owns selection and focus"
       for name in ("GarageEditor","GarageIdentity","GarageControls")},
}
# Named owners of domain timers and one-frame layout barriers. Keep raw time off the visual path.
BARRIERS = {
    "GarageDetail": "undo timeout", "Garage": "undo timeout", "Session": "document timeout",
    "IdentityPanel": "expiry countdown", "ComponentCatalog": "synthetic pending state",
    "WalletTextures": "texture warmup", "WidgetUI": "placement", "Workspace": "viewport",
    "AccountPanels": "focus", "EntrySheet": "keyboard positioning"
}
GESTURES = {
    "GarageStudio", "GarageSelection", "GarageEditor", "GarageDetail", "GarageDecision", "GarageMotion",
    "GarageAdd", "GarageModal", "Dock", "Overlay", "DragOffset", "Entrance", "WorkspaceSwipe",
    "ActivityMap", "CardInspector", "BalanceInspector", "BalancePocket", "ProjectionChart",
    "ProjectionTrace", "WalletDeck", "Workspace", "MainActivity", "MotionStudio"
}

def arguments(text, start):
    depth = 1
    for i in range(start, len(text)):
        if text[i] == "(": depth += 1
        if text[i] == ")": depth -= 1
        if not depth: return text[start:i]
    return ""

def classify(owner, name, args):
    if (owner, name) in EXCEPTIONS: return CUSTOM, EXCEPTIONS[owner, name]
    if name == "Slider" and owner == "MotionSlider": return OK, "contact halo / native progress"
    if name in RAW:
        if owner == "Press": return OK, "pressLight"
        return GAP, "use a registered interactive role"
    if name in {"rememberInfiniteTransition", "infiniteRepeatable", "postDelayed", "ValueAnimator",
                "ObjectAnimator", "LaunchedAnimation", "AnimationTimer", "rememberTransitionClock"}:
        return OLD, "parallel or unbounded clock"
    if name in TIMERS:
        if owner in {"GarageStudio","Continuity"} and name == "withFrameNanos":
            return CUSTOM, "manual integration, must consume MotionDurationScale"
        allowed = {"GarageDetail":"5500","Garage":"5500","Session":"30_000L","IdentityPanel":"1000","ComponentCatalog":"900"}
        if (name == "delay" and allowed.get(owner) == args.strip()) or (
                owner in BARRIERS and owner not in allowed and name == "withFrameNanos"):
            return STILL, BARRIERS[owner]
        return OLD, "unclassified time source"
    if name in TRANSITIONS and not re.search(r'Motion\.|\b(?:tween|spring|snap)\(|animationSpec\s*=',args):
        return OLD, "default transition outside the vocabulary"
    if name in ("AnimatedVisibility","AnimatedContent") and not re.search(r'enter\s*=|transitionSpec\s*=',args):
        return GAP, "specify reversible enter and exit"
    if name in SPEC and owner != "Motion":
        if owner == "SharedEditor" and "DigitEntry" in args: return OK, "KMP typography tokens"
        if name == "spring" and "Motion." not in args and "DockDamping" not in args:
            return OLD, "unowned physics"
        if name in ("garageTime","garagePhase","tween") and "Motion." not in args:
            if args.strip().startswith("duration,") and owner in {"Entrance","Continuity","GarageMaterials"}:
                return OK, "tokenized sequence"
            return OLD, "unowned duration"
        if re.search(r'(?:durationMillis|delayMillis|stiffness|dampingRatio)\s*=\s*[.\d]', args):
            return OLD, "literal spec"
        if name in ("rememberReveal","changePhase") and re.search(r',\s*\d+\s*(?:,|$)',args):
            return OLD, "literal phase"
        if name in ("keyframes","repeatable"): return OLD, "define centrally"
    if name in INPUT or name.startswith("detect") and name.endswith("Gestures"):
        if name in {"onFocusChanged","focusable"}: return STILL, "native focus ownership"
        if owner not in GESTURES: return GAP, "review gesture ownership, cancellation and reduction"
        return CUSTOM, "gesture owner " + owner
    if name in API | SPEC | TRANSITIONS or re.fullmatch(r'animate\w+AsState', name):
        if name.startswith("animate") and name.endswith("AsState") and not re.search(r'Motion\.|\bsnap\(|\btween\(|\bspring\(', args):
            return GAP, "missing state spec"
        return OK, "Compose / window scale"
    if name in FAMILIES or name in REGISTERED or re.fullmatch(r'motion(?:Click|IconClick|Option|Toggle|Select|Checkbox)',name):
        return OK, FAMILIES.get(name,"registered component")
    if name in ("BasicText","Text","Image","Canvas","Icon","imePadding"):
        return STILL, "content or IME owned by parent"
    return None

def scan(path, source):
    code = MASK.sub(lambda m: re.sub('[^\n]', ' ', m[0]), source)
    aliases = dict((alias, name) for name,alias in re.findall(r'import\s+[.\w]+\.(\w+)\s+as\s+(\w+)',code))
    for match in CALL.finditer(code):
        name = aliases.get(match[1], match[1])
        if re.search(r'\b(?:fun|class)\s+(?:\w+\.)?$',code[max(0,match.start()-60):match.start()]): continue
        needs_args = name in SPEC | TIMERS | TRANSITIONS | {"AnimatedVisibility","AnimatedContent"} or name.endswith("AsState")
        args = arguments(code,match.end()) if needs_args and match[2]=="(" else ""
        result = classify(path.stem, name, args)
        if result:
            yield (str(path), code.count("\n",0,match.start())+1, name, *result)
    if path.stem == "MotionEnvironment" and not all(x in code for x in (
            "MotionProfile.Quick -> Motion.QuickScale","MotionProfile.System -> animator",
            "MotionProfile.Reduced -> 0f","animator <= 0f","unregisterContentObserver")):
        yield (str(path),1,"profile",GAP,"check accessibility, observer and scale contract")
    if path.stem in ("GarageStudio","Continuity") and "withFrameNanos" in code and "motionDeltaMillis" not in code:
        yield (str(path),1,"frame scale",GAP,"manual clock bypasses profile")
    if path.stem == "MainActivity" and not all(x in code for x in ("createLifecycleAwareWindowRecomposer(motionClock", "MotionEnvironment(")):
        yield (str(path),1,"window",GAP,"no shared clock")
    if path.stem not in ("MotionEnvironment","MainActivity") and re.search(
            r'\b(?:MotionDurationScale|WindowRecomposerPolicy|Choreographer|Recomposer|ANIMATOR_DURATION_SCALE)\b',code):
        yield (str(path),1,"clock",OLD,"custom clock or scale")

def routes(files):
    def body(owner, enum):
        return re.search(r'enum class '+enum+r'\b[^{]*\{([^}]*)}',files[owner])[1]
    def entries(owner,enum):
        return re.findall(r'(?:^|,)\s*([A-Z]\w*)\s*\(', body(owner,enum))
    for kind in ["Tab","Panel"]:
        for key in re.findall(r'\w+',body("Session",kind)):
            role = "BookWorkspace"
            if kind=="Panel":
                match = re.search(r'\bPanel\.'+key+r'\b(?:\s*,\s*Panel\.\w+)*\s*->\s*(?:PresentationRole\.(\w+)|(report.presentation))',files["Presentation"])
                role = (match[1] or match[2]) if match else ""
            yield kind,key,role
    for enum,prefix,owner in (("FeatureRoute","feature-","Navigation"),("ReportKind","menu-report-","Navigation"),
                              ("WidgetId","widget-","WidgetCatalog"),("LabPage","lab-open-","ComponentCatalog")):
        for key in entries(owner,enum): yield enum,prefix+key,owner
    for key in re.findall(r'\(\d+,\s*"([^"]+)"', body("StartGuide","StartTask")): yield "StartTask", key,"StartGuide"
    for key in re.findall(r'SettingLink\([^)]*?"([^"]+)"\)',files["AdaptiveSections"]): yield "Setting","/settings/"+key,"AdaptiveSections"
    for key in sorted(set(re.findall(r'FeatureRoute\.(\w+)',files["DirectoryIndex"]))):
        yield "Search","cari-"+key,"DirectoryIndex"
    for enum,owner in [("AccountPage","AccountPanels"),("InternalRecord","InternalCompatibilityRoutes"), ("IdentityPage","IdentityFlow")]:
        for key in entries(owner,enum): yield enum,key,owner
    for key in re.findall(r'\w+',body("InternalCompatibilityRoutes","InternalPage")):
        yield "InternalPage",key,"InternalRoutePanel"
    for key in re.findall(r'data (?:class|object) (\w+)',files["ServerCashPanel"].split("sealed interface CashAction {")[1].split("}")[0]):
        yield "CashAction",key,"ServerCashPanel"
    nested=files["DirectoryPanel"].split("private fun nestedDestinations")[1].split("internal fun SearchEntry")[0]
    for key in re.findall(r'\bitem\("([^"]+)"',nested): yield "Shortcut","jump-"+key,"DirectoryPanel"
    for key in re.findall(r'Destination\("([\w-]+)"',files["DirectoryPanel"]):
        if not key.endswith("-"): yield "Shortcut",key,"DirectoryPanel"

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root",type=Path,default=ROOT)
    parser.add_argument("--out",type=Path)
    args=parser.parse_args()
    base=args.root/"apps/android"
    files={}
    rows=[]
    for path in sorted(base.glob("*/src/**/*.kt")):
        if "test" in path.relative_to(base).parts[2].lower(): continue
        source=path.read_text()
        files[path.stem]=source
        rows.extend(scan(path.relative_to(base),source))
    entries=list(routes(files))
    recorded = DOC.parent / "lab/native/preview/performance/g45/motion/cp46/inventaris.csv"
    with recorded.open(encoding="utf-8-sig") as stream:
        historical = list(csv.DictReader(stream))
    active = {key for _,key,_ in entries}
    for item in historical:
        if item["Jenis"] != "Rincian" and item["ID"] not in active:
            rows.append(("routes",0,item["ID"],GAP,"unresolved CP46 route"))
    for kind,key,owner in entries:
        if not owner: rows.append(("Presentation.kt",1,key,GAP,"unmapped route"))
    if not rows or not entries or "MainActivity" not in files: raise SystemExit("empty inventory")
    if len(entries) != len(set(entries)): raise SystemExit("duplicate route key")
    if args.out:
        args.out.mkdir(parents=True, exist_ok=True)
        for name,header,data in [("calls","source line api status reason",rows),("routes","type key owner",entries)]:
            with (args.out/(name+".csv")).open("w",newline="") as stream:
                writer=csv.writer(stream,lineterminator="\n")
                writer.writerow(header.split())
                writer.writerows(data)
    print(len(files),"Kotlin files", len(entries),"route entries",Counter(row[0] for row in entries))
    print(len(rows),"sites",Counter(row[3] for row in rows))
    bad=[row for row in rows if row[3] in {GAP,OLD}]
    for row in bad: print(*row)
    return int(bool(bad))

if __name__=="__main__": raise SystemExit(main())
