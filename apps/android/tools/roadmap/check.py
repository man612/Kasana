"""Generate the Android work queue. This does not grant device or release approval."""
import argparse
import csv
import hashlib
import json
import re
import subprocess
import sys
import zipfile
from collections import Counter
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
DOC = ROOT / "docs/lab/native"
STATUS = DOC / "STATUS.md"
START = "<!-- roadmap:start -->"
END = "<!-- roadmap:end -->"
SIZES = dict(A1=9, A2=6, A3=8, A4=9, A5=8, B1=13, B2=8, B3=11, B4=8, S=16)
BASE = "4b1133f0bf5aa9f890508cdb476ce6d7fa673826"
DIGEST = "8bf0c5a4d154fd9d7fee8d280e232a9764705bed44edcb3510a31f238c10f730"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def table(name):
    with (HERE / name).open(encoding="utf8", newline="") as file:
        return list(csv.DictReader(file))


def inventory(name):
    return json.loads((DOC / (name + ".json")).read_text(encoding="utf8"))


# Pin the independently selectable B focus cases to their original paths. New pairs
# require deliberate review here as well as in the route inventory.
B_FOCUS = {'R040': ['/transactions/optimizations', 'OptimizationNativeTest.reconciliationKeepsExplicitSurvivorAndRestoresExactRows', 'LabRenderTest.optimizationReconciliationRequiresSurvivorAndRestoresBalance'],
           'R053': ['/settings/payees/settings', 'PayeeSettingsNativeTest.exactDescriptionMatchesAliasOnlyWithOptInAndIgnoredNamesNeverLink', 'LabRenderTest.payeeSettingsChangesFutureImportOnlyAndManagesIgnoredNames'],
           'R055': ['/settings/currencies', 'ServerAccessTest.existingForeignBaseCannotBeOverwrittenByOnboarding', 'LabRenderTest.baseCurrencyDisplaysUsageAndExplainsTheIdrLockInBothLanguages'],
           'R056': ['/settings/accounts', 'AccountGroupsNativeTest.nestingMembershipAndDeletionKeepEveryLedgerRecord', 'LabRenderTest.accountGroupsAreNavigableAndDoNotMoveBalances'],
           'R058': ['/settings/data-management/import', 'CsvImportNativeTest.providerByteCountRejectsParsablePrefixesAndAllowsUnknownSizeOrShortChunks', 'LabRenderTest.documentCallbacksAreScopedAcrossEveryImportAndConsumedBeforeReading'],
           'R059': ['/settings/data-management/export', 'DataExportNativeTest.verificationRequiresEveryByteIncludingEofAcrossAllFormats', 'LabRenderTest.exportResultIsBoundToOneRequestAndInvalidDestinationsAreRejected'],
           'R060': ['/settings/data-management/export/configure', 'DataExportNativeTest.dateAccountAndGroupFilteringKeepsAmountsAndReferences', 'LabRenderTest.dataExportConfigurationControlsRealSpecAndCancellation'],
           'R061': ['/settings/data-management/import/csv', 'CsvImportNativeTest.parserSupportsQuotesDelimiterAndNewlinesAndRefusesAmbiguousHeaders', 'LabRenderTest.csvImportReviewAndCommitAreNativeAndKeepBalanceByDefault'],
           'R067': ['/settings/data-management/import/history', 'CsvImportNativeTest.balancePolicyPreservesCurrentBalanceOrMovesOnlyNewRows', 'LabRenderTest.importHistoryDeletesOnlyItsBatchAndRestoresOpeningOffset'],
           'R068': ['/settings/appearance', 'LocalBookTest.displayChoicesRoundTripWithoutChangingFinancialData', 'LabRenderTest.actualDestinationsAndTheme'],
           'R069': ['/settings/language', 'LocalBookTest.languageChangeKeepsTheActiveDraftAndReopensTheSameWholeAmounts', 'LabRenderTest.languageThemeAccentAndSwipePreferencesChangeTheLiveWorkspace'],
           'R070': ['/settings/general', 'AccountNativeTest.paydaySpansLeapDaysNewYearsAndPreservesOtherFilters', 'LabRenderTest.paydayPreferenceOpensAnInclusiveJournalAndIsAvailableFromDateFilters'],
           'R079': ['/settings/security/login-methods', 'ServerAccessTest.loginMethodsReflectServerCapabilities', 'LabRenderTest.securityMethodsProtectLastMethodAndPermitOnlySyntheticPasswordSetup'],
           'R080': ['/settings/security/sessions', 'ServerAccessTest.sessionReadbackRequiresOnlyTheCurrentOwnerAndUniqueDevices', 'LabRenderTest.securityRevokesOnlyOtherSyntheticSessions'],
           'R081': ['/settings/security/password', 'ServerAccessTest.passwordChangeRechecksSessionAndRequestsRevocation', 'IsolatedBookTest.authenticatedCatalogRoundTrip'],
           'R082': ['/settings/security/danger', 'ServerAccessTest.deletionProofMustMatchCurrentOwnerAndMustBeDisposed', 'LabRenderTest.dangerZoneRequiresExactTextAndSharingAcknowledgementButNeverDeletes'],
           'R084': ['/settings/shared-with-me', 'SharingNativeTest.inboxAcceptsOnlyEligibleSyntheticRecipientAndLeavesAccepted', 'LabRenderTest.sharingInboxGuardsCurrencyAndSupportsAcceptLeaveWithoutLedgerChanges'],
           'R085': ['/settings/household', 'SharingNativeTest.invitationsAndHouseholdPermissionsStayBounded', 'LabRenderTest.householdInvitationAndPermissionFlowsAreLocalAndGuarded'],
           'R087': ['/sign-in', 'ConnectedLedgerTest.mismatchedIdentityOrRotatedSessionDoesNotOpenAnotherBook', 'LabRenderTest.firstRunCanTryIdentityButCannotStartOrWriteABookUntilExit'],
           'R088': ['/sign-up', 'ServerAccessTest.signupsClosedStopsBeforeWritingCredentials', 'LabRenderTest.narrowIdentityRejectsMismatchAndClearsFieldsBetweenPages'],
           'R089': ['/verify-email', 'IdentityFlowTest.signupVerificationAndCurrencyRequireMatchingServerReplies', 'LabRenderTest.sampleIdentitySignupVerificationAndCurrencyNeverExposeOrMutateLedger'],
           'R090': ['/forgot-password', 'RouteCoverageTest.resetAndRecoveryRemainAvailableAcrossAllSampleAccessStates', 'LabRenderTest.lightIdentityAndDeniedLinkOfferRecoveryWithoutOpeningTheLedger'],
           'R091': ['RESET_PASSWORD_PATH', 'IdentityFlowTest.passwordResetDoesNotGrantSessionAndDiscardsOldReply', 'LabRenderTest.sampleIdentityResetRequiresIssuedLinkAndReturnsToSignIn'],
           'R092': ['/welcome', 'ServerAccessTest.accountInitializationRequiresConsentAndSurvivesLostAcknowledgement', 'LabRenderTest.currencyRequirementInterceptsTheAppWithoutGrantingPersistentAccess'],
           'R093': ['/auth/callback', 'ConsentContractTest.callbackCorrelatesAndNeverAcceptsArbitraryDestination', 'LabRenderTest.oauthCallbackResultIsTypedAndCannotGrantRealSession'],
           'R096': ['/:pathMatch(.*)*', 'RouteCoverageTest.guestFallbackOnlyAcceptsPlainInternalPathsAndNeverReplaysInput', 'LabRenderTest.unknownPageRecoveryIsPrivateAndOnlyOffersRealExits']}


def validate_b_focus(rows, by_path):
    local = ROOT / "apps/android/app/src/testLab/kotlin/id/lajur/lab"
    shared = ROOT / "apps/android/shared/src/commonTest/kotlin/id/lajur/mobile"
    seen = set()
    for row in rows:
        route = by_path[row["path"]]
        tests = [route.get(k) for k in ("local_behavior_test", "host_interaction_test")]
        if row["batch"].startswith("B"):
            rid = row["id"]
            if rid not in B_FOCUS:
                require(tests == [None, None], rid + " unregistered B focus")
                continue
            require([row["path"], *tests] == B_FOCUS[rid], rid + " focus drift")
            for index, test in enumerate(tests):
                require(isinstance(test, str) and re.fullmatch(r"\w+Test\.\w+", test), rid)
                suite, method = test.split(".")
                paths = [root / (suite + ".kt") for root in ([local] if index else [local, shared])]
                sources = [p.read_text() for p in paths if p.is_file()]
                require(len(sources) == 1 and re.search(r"\bclass\s+" + suite + r"\b", sources[0])
                        and re.search(r"(?m)^\s*@Test\s+(?:@Config\([^\n]*\)\s+)?fun\s+" +
                                      method + r"\s*\(", sources[0]), rid + " no @Test " + test)
        for test in filter(None, tests):
            require(test not in seen, row["id"] + " reused method")
            seen.add(test)


def validate(rows, batches, routes, proofs):
    require(Counter(r["batch"] for r in rows) == SIZES, "batch drift")
    require([b["batch"] for b in batches] == list(SIZES), "batch definitions")
    ids = {r["id"] for r in rows}
    require(ids == {f"R{i:03}" for i in range(1, 97)}, "missing or duplicate ID")
    require(isinstance(proofs, dict) and proofs.keys() <= ids, "unknown proof")
    by_path = {r["path"]: r for r in routes}
    require(len(by_path) == len(routes) == len({r["path"] for r in rows}) == 96, "paths")
    validate_b_focus(rows, by_path)
    pairs = [r for r in rows if r["batch"].startswith("A")]
    for method in ("local_behavior_test", "host_interaction_test"):
        require(len({by_path[r["path"]].get(method) for r in pairs}) == 40, "reused focus test")
    require({r["id"] for r in rows if r["isolated_scope"]} ==
            {"R002", "R003", "R004", "R037", "R038", "R048", "R050", "R052"}, "baseline server scope")
    for item in rows:
        rid = item["id"]
        r = by_path[item["path"]]
        require(routes[int(rid[1:]) - 1]["path"] == item["path"], rid + " reassigned")
        require(item["title"] and item["acceptance"] and r["implementation"], rid)
        structural = item["batch"] == "S"
        require(r["status"] in ({"structural-verified"} if structural else {"partial", "verified"}), rid)
        pair = bool(r.get("local_behavior_test") and r.get("host_interaction_test"))
        require(pair or not item["batch"].startswith("A"), rid + " lost local evidence")
        proof = proofs.get(rid, {})
        if rid in proofs:
            require(not structural and pair and isinstance(proof, dict), rid)
            require(re.fullmatch("[0-9a-f]{40}", proof["sha"]), rid + " source")
            require(re.fullmatch("https://github.com/man612/Kasana/actions/runs/[1-9][0-9]*",
                                 proof["run"]), rid + " run")
            for key in ("behavior", "integration", "failure", "actions", "review"):
                require(isinstance(proof[key], str) and len(proof[key].strip()) >= 12, rid + " " + key)
            require(proof["path"] == item["path"], rid + " proof path")
        require((r["status"] == "verified") == (rid in proofs), rid + " review mismatch")
        item.update(r, pair=pair, proof=proof)


# Suggestions for reuse. A component test alone cannot establish what
# happened to a transaction or prove the Android caller's accessibility.
SHARED = {
    "information": ("Label / semantics", "Expose the same explanation without hover", None),
    "overlay": ("Overlay", "Focus, single backdrop, Back, cancellation and IME",
                "keyboardCanCheckReceiptAndDismissWithoutMutatingLedger"),
    "amount": ("AmountInput", "Grouping, cursor and validation",
               "groupedPasteCancelSplitAndSaveAnotherOnlyOnce"),
    "selection": ("CatalogRow / Action", "Check selected state, dismissal and keyboard focus",
                  "keyboardTabsWrapRestoreFocusAndCloseDoesNotReplayHistory"),
    "field": ("Field", "Check IME, invalid input, error announcement and recovery",
              "openingCashCanBeCancelledAndAppliedOnceFromTheStartScreen"),
    "action": ("Action / IntentAction", "Check label, touch, busy, disabled and single activation",
               "newBookNeverOpensSampleAndTheFirstEntryReachesTheJournal"),
    "manual": ("Inspect caller", "Resolve dynamic target, slots and platform equivalent", None),
}


def action_plan(files):
    for file in files:
        for anchor in file["anchors"]:
            tag = anchor["tag"].lower()
            if "tooltip" in tag:
                kind = "information"
            elif "amount" in tag:
                kind = "amount"
            elif any(k in tag for k in ("dialog", "drawer", "popover", "sheet", "modal")):
                kind = "overlay"
            elif any(k in tag for k in ("checkbox", "switch", "tabs", "select", "picker")):
                kind = "selection"
            elif "field" in tag or tag == "input":
                kind = "field"
            elif "button" in tag or tag == "form":
                kind = "action"
            else:
                kind = "manual"
            component, scope, candidate = SHARED[kind]
            yield {"id": anchor["id"], "file_sha": file["sha"], "tag": anchor["tag"],
                   "events": anchor["events"], "models": anchor["models"], "group": kind,
                   "inspect": component, "shared_check": scope, "example_test": candidate,
                   "required": "Trace caller, result, cancellation, failure and side effects independently",
                   "inventory": anchor["status"]}


def validate_actions(router, files, actions):
    require(router["oracle_commit"] == files["oracle_commit"] == actions["oracle_commit"], "oracle drift")
    sources = files["candidate_files"]
    index = {f["path"]: f["sha"] for f in actions["files"]}
    require(len(index) == len(sources) == len(actions["files"]) == actions["file_count"] == 237,
            "file inventory drift")
    require(index == {s["path"]: s["sha"] for s in sources}, "file identity")
    anchors = [a for f in actions["files"] for a in f["anchors"]]
    require(len(anchors) == len({a["id"] for a in anchors}) == actions["anchor_count"] == 1364,
            "action inventory drift")
    require(all(a["id"] == f'{f["path"]}:{a["line"]}:{a["column"]}'
                for f in actions["files"] for a in f["anchors"]), "anchor provenance")
    require(all(a["status"] in {"candidate-unverified", "verified"} for a in anchors), "anchor disposition")
    file_ok = sum(f["status"] == "verified" for f in sources)
    action_ok = sum(a["status"] == "verified" for a in anchors)
    require(action_ok == actions["verified"], "action count")
    require(not router["non_route_flows_verified"] or (file_ok == 237 and action_ok == 1364),
            "non-route review incomplete")
    return file_ok, action_ok, sum(not f["anchors"] for f in actions["files"])


def load():
    router = inventory("route-reconstruction")
    blob = subprocess.check_output(["git", "hash-object", "packages/frontend/src/routes/index.ts"],
                                   cwd=ROOT, text=True).strip()
    require(blob == router["router_blob"], "router changed, reconcile IDs and references")
    rows, batches = table("routes.csv"), table("batches.csv")
    validate(rows, batches, router["routes"], json.loads((HERE / "receipts.json").read_text()))
    counts = validate_actions(router, inventory("overlay-source-inventory"),
                              inventory("overlay-action-candidates"))
    return rows, batches, counts


A1_CASES = {
    "recipientBalanceIsReadAfreshAndNeverBecomesOwnedOrEditable",
    "signedBookConversionIncludesBothEndpointsAndRejectsOneRupiahOverflow",
    "changedSecondSourceAndInvalidSplitsCannotDispatchEvenOneDebit",
    "triggerTimeIsServerMetadataAndNeverEntersAnEdit",
    "initialsRemainExclusiveToPayeesAndColorsAreValidated",
    "homeSelectionNeverWidensOnRefreshOrIncludesAnotherAccountsPlans",
    "homeFlowPeriodsPreservePaydayAndStopAtToday",
    "flowPeriodIsLocalScopedAndCannotChangeBalancesOrPlans",
    "trashExpiresAtTheExactBoundaryIncludingTheOtherLeg",
    "trashScopeExcludesUnsupportedGroupsAndRejectsChangedVersions",
    "paymentBreakdownIsExactScopedAndReadOnly",
    "attachmentsRetainAmountsWithoutEnablingIncompleteEdits",
    "restartVerifiesBothOffPageLegsWithoutAlteringTheVisibleJournal",
    "restoringOldRowsChecksExactIdsOutsideThePageWithoutChangingTheFeed",
    "missingReceiptRequiresDefinitiveSettlementBeforeUnlocking",
    "restartChecksOnlyAnOwnedReceiptAndNeverResendsTheCommand",
    "initialReadKeepsAuthoritativeBalanceAndBoundsWork",
    "continuationRequiresSameOwnerAndUnchangedBoundary",
    "postedFlowIgnoresTransferAndPlansAndKeepsRefundOnSettlementDay",
    "flowHandlesValuesBeyondLongAndFilteredTransferLegs",
    "changedRevisionWithIdenticalVisibleDataStopsCorrectionAndDeletion",
    "ambiguousOwnershipAndDuplicateAccountStatesNeverEnterTheBalance",
    "roundedFloatingAmountsCannotPassAsExactMoney",
    "closingBetweenCreationAndDispatchCancelsThePendingWrite",
    "initializationCannotCrossAccountsOrRecycledAddresses",
    "failedTransportCreationLeavesSignInAvailable",
    "missingDestinationOrAmbiguousLegNeverReleasesTransferHold",
    "stagingRoutesStayUnderAnExactHttpsOriginAndClosedClientsCannotSend",
    "exactBalanceIgnoresJournalProjectionAndRejectsStaleSelection",
    "savedCashJourneyReopensAndRestoresExactlyOneExpense",
    "logoutCannotHidePrimaryFailureOrPassOnItsOwnFailure",
    "startingCashSurvivesEncryptedReopenWithoutPostingIncome",
    "startingCashRejectsAmbiguousAndOutOfRangeInput",
    "openingCashCanBeCancelledAndAppliedOnceFromTheStartScreen",
    "oldTrashSelectionCannotRestoreASecondDeletionOfTheSameRecord",
    "unchangedFutureOrIncompleteCorrectionsNeverWrite",
    "staleBalanceDoesNotOverwriteANewerAccount",
    "lostAdjustmentReplyCannotCreateAnAutomaticSecondWrite",
    "projectedBalancesUseDailyCloseAndExcludeOverdueOrForeignPlans",
    "groupsCannotBeMovedIntoDescendantsOrCycles",
    "repeatedAccountInGroupListNeverBecomesTwoBalances",
    "unknownGroupOwnershipChangesStopBeforeWrite",
    "invalidThresholdAndDayAreRejectedAndImmediateScheduleClearsFields",
    "staleReminderBlocksDeletionAndForeignRulesAreRejected",
    "authenticatedCatalogRoundTrip",
    "planWindowHonorsLocalMidnightAndNeverIncludesTransfer",
    "filterIncludesLocalStartAndEndAndRejectsInvalidInput",
    "transferIsNotExpenseAndLabelMatchesIntersectOtherFilters",
    "plannedTimeKeepsLocalDayIncludingLeapDayAndRejectsSkippedDates",
    "lostResponseOnlyReadsReceiptAndNeverPostsAgain",
    "reopenUsesOneOpaqueKeyAndNeverLeaksDraftOrReplaysCommand",
    "mismatchedReceiptRetainsMarkerAndBlocksAnUnrelatedReplacement",
    "malformedPairsCannotMoveEvenIfAmountsCancel",
    "tagEditsRefuseConflictingOrDuplicateTargets",
    "removingDescriptionOnlySendsAnExplicitNullAndPreservesIcon",
    "lookupContinuesAfterDefaultFirstFiftyAndRejectsPageOverlap",
    "aliasOwnershipAndNameAreValidatedBeforeMutation",
    "staleAndDuplicateListsCannotDeleteOrApplyModes",
    "statisticsCannotBeReadUnderDifferentPayee",
}


def verify_a1(cases):
    missing = sorted(A1_CASES.difference(cases))
    require(not missing, "A1 missing Android tests: " + ", ".join(missing))


def verify_screens(screens, png):
    # The collector stores a single PNG for identical animation frames. An
    # alias must still match its file bytes, dimensions and digest exactly.
    names = set()
    files = set()
    for item in screens:
        scene, name = item["scenario"], item["file"]
        require(isinstance(scene, str) and scene and scene not in names, "duplicate or blank scene")
        require(name in png and png[name] == (item["sha256"], item["bytes"],
                item["width_px"], item["height_px"]), "PNG evidence: " + scene)
        names.add(scene)
        files.add(name)
    require(files and files == set(png), "unlisted image")
    return names


def verify_zip(path, source, rows, batch=None, tree=None, run_id=None):
    require(re.fullmatch("[0-9a-f]{40}", source), "full source SHA required")
    if source == BASE:
        require(hashlib.sha256(path.read_bytes()).hexdigest() == DIGEST, "baseline digest")
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        require(len(set(names)) == len(names), "duplicate archive member")
        entries = archive.read("sha256sums.txt").decode().splitlines()
        sums = {name: digest for digest, name in (line.split("  ", 1) for line in entries)}
        require(set(sums) == set(names) - {"sha256sums.txt"} and len(entries) == len(sums), "receipt")
        png = {}
        for name, digest in sums.items():
            data = archive.read(name)
            require(hashlib.sha256(data).hexdigest() == digest, name)
            if name.endswith(".png"):
                require(data[:8] == bytes.fromhex("89504e470d0a1a0a") and data[12:16] == b"IHDR", name)
                png[name] = (digest, len(data), int.from_bytes(data[16:20], "big"),
                             int.from_bytes(data[20:24], "big"))
        m = json.loads(archive.read("manifest.json"))
    if tree is not None:
        require(re.fullmatch("[0-9a-f]{40}", tree) and tree == m["tree_sha"], "source tree")
    if run_id is not None:
        require(run_id.isdigit() and run_id == str(m["run_id"]), "workflow run")
    captures = verify_screens(m["screenshots"], png)
    require(m["source_sha"] == source and m["dataset"] == "synthetic", "source or dataset")
    cases = set()
    total = 0
    for module in ("app", "shared"):
        suite = m["tests"][module]
        require(len(set(suite["cases"])) == len(suite["cases"]) == suite["tests"] > 0, module)
        require(all(suite[k] == 0 for k in ("failures", "errors", "skipped")), module)
        total += suite["tests"]
        cases.update(suite["cases"])
    for row in rows:
        for key in ("local_behavior_test", "host_interaction_test"):
            if row.get(key):
                require(row[key].split(".")[-1] in cases, row["id"] + " " + key)
    require("authenticatedCatalogRoundTrip" in m["tests"]["app"]["cases"], "isolated case")
    if batch == "A1":
        verify_a1(m["tests"]["app"]["cases"])
        print("A1: required test cases present. Independent acceptance still checked separately.")
    for scene in ("cash-home", "cash-journal", "cash-trash", "payee-tags"):
        require("server-" + scene + "-id-390" in captures, scene)
    if batch == "A1":
        for scene in ("connected-receipt", "connected-account", "connected-unconfirmed", "connected-selection", "payee-receipt", "two-source",
                      "category-review", "payee-merge", "tag-review", "dashboard-scope", "manual-matrix", "flow-period", "combined-history"):
            require("server-" + scene + "-id-390" in captures, scene)
    print(f"Run {m['run_id']} @ {source}: {total} host tests, {len(sums)} checksums, "
          f"physical={m['physical']}, installer={m['installer']}")


def render(rows, batches, counts):
    files, anchors, manual = counts
    totals = Counter(r["status"] for r in rows)
    out = [START, "", "## Posisi menurut inventaris", "",
           f"**{totals['verified']}/80 rute fungsi terverifikasi** · {totals['partial']} parsial · "
           f"{totals['structural-verified']} struktur navigasi · 96 rute total.", "",
           f"Di luar rute, {files}/237 berkas dan {anchors}/1.364 titik interaksi berstatus verified. "
           f"{manual} berkas tanpa titik terdeteksi tetap perlu dibaca manual.", "",
           "| Paket | Rute | Lokal + layar¹ | Server lama² | Tuntas fungsi | Prasyarat integrasi |",
           "| --- | ---: | ---: | ---: | ---: | --- |"]
    for b in batches:
        key = b["batch"]
        group = [r for r in rows if r["batch"] == key]
        done = sum(r["status"] == "verified" for r in group)
        cells = "— | — | —" if key == "S" else (
            f"{sum(r['pair'] for r in group)} | {sum(bool(r['isolated_scope']) for r in group)} | {done}")
        out.append(f"| [{key} · {b['title']}](#paket-{key.lower()}) | {len(group)} | {cells} | {b['needs']} |")
    out += ["", "¹ Pasangan tes bernama di inventaris. Angka nol berarti belum dipetakan berpasangan.",
            "² Hanya arsip 4b1133f. Lihat pemeriksaan per rute untuk pekerjaan sesudahnya. Kolom bukti saling tumpang tindih.",
            "", "## Daftar kerja per rute", ""]
    for b in batches:
        key = b["batch"]
        out += [f"### Paket {key}", "", f"**{b['title']}** · {b['exit']}", "",
                f"Mulai di Android · `{b['android']}`", "", f"Telusuri layanan · `{b['services']}`", "",
                "| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |",
                "| --- | --- | --- | --- |"]
        for r in rows:
            if r["batch"] == key:
                state = f"[verified]({r['proof']['run']})" if r["proof"] else r["status"]
                out.append(f"| {r['id']} `{r['path']}` | {r['title']} · {state} | "
                           f"{r['isolated_scope'] or '—'} | {r['acceptance']} |")
        out.append("")
    return "\n".join(out + [END])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true")
    parser.add_argument("--x1", nargs="?", const="", metavar="FILTER",
                        help="List shared contract groups or inspect matching anchors, never grants acceptance")
    parser.add_argument("--batch", choices=SIZES)
    parser.add_argument("--manifest", type=Path, help="GitHub Actions preview ZIP")
    parser.add_argument("--source", help="expected full commit for a different ZIP")
    parser.add_argument("--tree", help="expected Git tree for the reviewed source SHA")
    parser.add_argument("--run-id", help="expected GitHub Actions run ID")
    args = parser.parse_args()
    if (args.source or args.tree or args.run_id) and not args.manifest:
        parser.error("source, tree and run checks require --manifest")
    subprocess.run([sys.executable, "scripts/lab/native/check-route-reconstruction.py"], cwd=ROOT, check=True)
    rows, batches, counts = load()
    if args.x1 is not None:
        files = inventory("overlay-action-candidates")["files"]
        planned = list(action_plan(files))
        print("X1 · planning only", dict(Counter(a["group"] for a in planned)))
        if args.x1:
            for a in planned:
                if args.x1.lower() in (a["id"] + " " + a["tag"] + " " + a["group"]).lower():
                    print(json.dumps(a, ensure_ascii=False))
            for f in files:
                if not f["anchors"] and args.x1.lower() in f["path"].lower():
                    print("Inspect manually:", f["path"], f["sha"])
    if args.manifest:
        if args.batch == "A1" and not args.source:
            parser.error("A1 archive check requires --source with the full reviewed commit")
        verify_zip(args.manifest, args.source or BASE, rows, args.batch, args.tree, args.run_id)
    old = STATUS.read_text(encoding="utf8")
    require(old.count(START) == old.count(END) == 1 and old.index(START) < old.index(END), "markers")
    new = old.split(START)[0] + render(rows, batches, counts) + old.split(END)[1]
    if args.write:
        STATUS.write_text(new, encoding="utf8")
    require(args.write or new == old, "STATUS.md drift, rerun with --write")
    if args.batch:
        b = next(b for b in batches if b["batch"] == args.batch)
        selected = [r for r in rows if r["batch"] == args.batch]
        total = len(selected)
        accepted = sum(bool(r["proof"]) for r in selected)
        print(f"{args.batch} · CP2–4 terverifikasi {accepted}/{total} · tersisa {total - accepted}")
        if args.batch == "A1" and accepted < total:
            print("A1 prioritas. Kerjakan dependensi A2/B1/B2 bersama alur aktif. Terima setiap rute secara terpisah.")
            print("Aplikasi di HP, alur server uji dan rilis dinilai terpisah. Baca awal STATUS.md.")
            if not args.manifest:
                print("Belum memeriksa arsip CI. Gunakan --manifest ZIP --source SHA untuk memeriksanya.")
        print(b["needs"], "→", b["exit"], "\nAndroid:", b["android"], "\nAPI:", b["services"])
        for r in rows:
            if r["batch"] == args.batch and not r["proof"]:
                print(r["id"], r["path"], r["title"], "·", r["acceptance"])
                print(" ", r["component"], r.get("local_behavior_test", "—"),
                      r.get("host_interaction_test", "—"), "·", r["isolated_scope"] or "—")
    print("Roadmap consistent. Release gate not evaluated.")


if __name__ == "__main__":
    main()
