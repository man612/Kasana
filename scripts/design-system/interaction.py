"""Additional selection, input and geometry checks. Run alongside the locked guard."""
import re
import sys

import check

TRACK = "designsystem/motion/ChoiceMotion"
MATERIAL = "designsystem/material/ControlFaces"
FIELDS = "designsystem/components/Fields"

# Entry points with a deliberate role. Hidden or non-interactive controls
# still use the same group layout. A local spring is not a substitute.
GROUPS = {
    "AccountPanels", "VehiclePanel", "ImportEntry", "InvestmentCalculator",
    "TransactionTemplatePanel", "WidgetUI", "RefundPreview", "ReportPanels",
    "AiCategorizationPanel", "ServiceBoundaryPanels", "InstitutionPicker", "BillBalances",
}
CHECKS = {
    "BudgetPanel": "selected||inherited",
    "TrackerPanels": "c.id in categories",
    "CategoryPanel": "tag.id in tags",
    "TransactionGroupPanel": "active,enabled",
}
MOTION = ("PressDuration", "ReleaseDuration", "ChoiceDuration", "DestinationEnter",
          "DestinationExit", "SheetEnter", "SheetExit", "PickerDuration",
          "ExpansionDuration", "ChartDuration", "FilterChipDuration", "PeriodFocusDuration")


def deviations(name, text):
    source = check.clean(text)
    issues = []
    for pattern, rule in (
        (r"\bmotionSelect\s*\([^)]*(?:Role\s*\.\s*Checkbox|\s+in\s+)", "use motionCheckbox or motionOption"),
        (r"\b(?:drawChoice|animateSelectionOffset)\s*\(", "use measured ChoiceMotion slots"),
        (r"(?<!val )\bprimary\s*=\s*(?:!|[^,{}\n)]*(?:==|\bin\b))", "do not style selectors as actions"),
        (r"\bimport\s+[\w.]+\.(?:BasicTextField|motionSelect|toggleable|selectable)\s+as\s+", "use canonical entry point"),
    ):
        if re.search(pattern, source):
            issues.append(f"{name}: {rule}")
    if name != FIELDS and re.search(r"\bBasicTextField\s*\(", source):
        issues.append(f"{name}: use LedgerTextInput or Field")
    if name != TRACK and re.search(r"\bAnimatable\s*\(\s*Rect\.Zero\b", source):
        issues.append(f"{name}: selection rect belongs to ChoiceMotion")
    return issues


def validate(sources, motion_doc):
    issues = [problem for name, text in sources.items() for problem in deviations(name, text)]
    required = {
        **{name: ["ChoiceSegments("] for name in GROUPS},
        "EntrySheet": ["choice.track(", "choice.field("],
        "SectionTabs": ["choice.track(", "choice.field("],
        "ScheduledEntries": ["choice.track(", "choice.field("],
        "Navigation": ["choice.track(", "choice.field("],
        "Overlay": ["WindowInsetsSides.Bottom", "if (anchored) 0.dp", "popupDim(alert)"],
        "GlassMaterial": ["if (visible) drawContent() else clipRect(", "if (!status.hardware) null"],
        "AccountPortfolio": ["portfolioWeave(s,radius)", "RoundedCornerShape(radius)"],
        MATERIAL: ["RoundedCornerShape(topStart = radius, topEnd = radius)", "settings.floating"],
        "TransactionTemplatePanel": ["ChoiceSegments(", "multiple = target == TemplateField.Tags"],
    }
    for name, tokens in required.items():
        source = re.sub(r"\s+", "", check.clean(sources.get(name, "")))
        for token in tokens:
            if re.sub(r"\s+", "", token) not in source:
                issues.append(f"{name}: missing shared behavior {token}")
    for name, args in [*CHECKS.items(), ("TrackerPanels", "e.id in selected")]:
        if "motionCheckbox(" + args.replace(" ", "") not in re.sub(r"\s+", "", check.clean(sources[name])):
            issues.append(f"{name}: expected independent check for {args}")
    for key in MOTION:
        value = re.search(r"\bconst val " + key + r"\s*=\s*(\d+)\b", sources["Motion"])
        if not value or not re.search(rf"^\|\s*`{key}`\s*\|\s*{value[1]}\s*\|$", motion_doc, re.M):
            issues.append(f"LL-04: synchronize motion.md with {key}")
    return issues


if __name__ == "__main__":
    errors = validate(check.load_sources(), (check.DOC / "motion.md").read_text())
    if errors:
        sys.exit("\n".join(errors))
    print("Interaction checks OK (shared selectors, multi-select, input, surfaces and timing)")
