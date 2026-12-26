"""Verify the desktop Surefire XML reports for the Premodern CI run."""

import argparse
from collections import Counter
from pathlib import Path
import xml.etree.ElementTree as ET


REQUIRED_SUITES = (
    "forge.ai.premodern.PremodernSparringTest",
    "forge.ai.premodern.PremodernSmokeTest",
    "forge.ai.strategy.DragonstormAiTest",
    "forge.game.CommanderDamageRuleTest",
)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("report_directory", type=Path)
    parser.add_argument("--require-contracts", action="store_true", help="Require the T01 suite in addition to T00")
    parser.add_argument("--require-lot1", action="store_true", help="Require T01 and all five lot 1 integration suites")
    args = parser.parse_args()

    reports = sorted(args.report_directory.glob("TEST-*.xml"))
    if not reports:
        parser.exit(1, f"No Surefire XML reports in {args.report_directory}\n")

    counts_by_class = {}
    for report in reports:
        for case in ET.parse(report).iter("testcase"):
            counts = counts_by_class.setdefault(case.attrib["classname"], Counter())
            status = next(
                (status for status in ("error", "failure", "skipped") if case.find(status) is not None),
                "passed",
            )
            counts[status] += 1

    totals = Counter()
    for classname, counts in sorted(counts_by_class.items()):
        totals.update(counts)
        print(
            f"{classname}: {counts['passed']} passed, {counts['failure']} failed, "
            f"{counts['error']} errors, {counts['skipped']} skipped"
        )

    print(
        f"Total: {sum(totals.values())} tests, {totals['passed']} passed, "
        f"{totals['failure']} failed, {totals['error']} errors, {totals['skipped']} skipped"
    )
    required = list(REQUIRED_SUITES)
    if args.require_contracts or args.require_lot1:
        required.append("forge.ai.premodern.PremodernContractsTest")
    if args.require_lot1:
        required.extend(f"forge.ai.premodern.Premodern{name}Test" for name in (
            "Observation", "Match", "Catalog", "Sideboard", "Integration",
        ))
    missing = [suite for suite in required if not counts_by_class.get(suite)]
    if missing:
        parser.exit(1, f"Missing test cases for: {', '.join(missing)}\n")
    return int(any(totals[status] for status in ("failure", "error", "skipped")))


if __name__ == "__main__":
    raise SystemExit(main())
