#!/usr/bin/env python3
"""Publish Maven Surefire/Failsafe XML results to the GitHub Actions run summary."""

import argparse
import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def discover_reports(report_dirs):
    return sorted(
        {
            report
            for report_dir in report_dirs
            if report_dir.is_dir()
            for report in report_dir.glob("TEST-*.xml")
        }
    )


def code_fence(text):
    longest = max((len(match.group()) for match in re.finditer(r"`+", text)), default=0)
    return "`" * max(3, longest + 1)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("report_dirs", nargs="+", type=Path)
    args = parser.parse_args()

    reports = discover_reports(args.report_dirs)
    totals = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
    issues = []
    report_errors = []

    for report in reports:
        try:
            root = ET.parse(report).getroot()
        except (ET.ParseError, OSError) as exc:
            report_errors.append(f"`{report}`: {exc}")
            continue

        suites = [root] if root.tag == "testsuite" else root.findall(".//testsuite")
        if not suites:
            report_errors.append(f"`{report}` contains no test suite records.")
            continue

        for suite in suites:
            for key in totals:
                totals[key] += int(suite.attrib.get(key, "0"))

            for test_case in suite.findall(".//testcase"):
                class_name = test_case.attrib.get("classname", suite.attrib.get("name", ""))
                test_name = test_case.attrib.get("name", "<unknown test>")
                for result in test_case:
                    if result.tag not in {"failure", "error"}:
                        continue
                    issues.append(
                        {
                            "kind": result.tag,
                            "test": f"{class_name}.{test_name}".strip("."),
                            "type": result.attrib.get("type", ""),
                            "message": result.attrib.get("message", ""),
                            "details": (result.text or "").strip(),
                        }
                    )

    maven_outcome = os.environ.get("MAVEN_OUTCOME", "unknown")
    passed = (
        bool(reports)
        and totals["tests"] > 0
        and totals["failures"] == 0
        and totals["errors"] == 0
        and not report_errors
        and maven_outcome == "success"
    )
    status = "PASSED" if passed else "FAILED"

    lines = [
        f"# Maven test results: {status}",
        "",
        f"- Maven command: **{maven_outcome}**",
        f"- XML reports: **{len(reports)}**",
    ]
    if reports:
        lines.extend(
            [
                f"- Tests: **{totals['tests']}**",
                f"- Passed: **{totals['tests'] - totals['failures'] - totals['errors'] - totals['skipped']}**",
                f"- Failures: **{totals['failures']}**",
                f"- Errors: **{totals['errors']}**",
                f"- Skipped: **{totals['skipped']}**",
            ]
        )
    else:
        lines.append("- No Surefire or Failsafe XML test reports were found.")

    if report_errors:
        lines.extend(["", "## Report parsing errors", ""])
        lines.extend(f"- {error}" for error in report_errors)

    if issues:
        lines.extend(["", "## Test failures and errors", ""])
        for issue in issues:
            title = f"### `{issue['test']}` - {issue['kind']}"
            if issue["type"]:
                title += f" (`{issue['type']}`)"
            lines.extend([title, ""])
            if issue["message"]:
                lines.extend([f"**Message:** {issue['message']}", ""])
            if issue["details"]:
                fence = code_fence(issue["details"])
                lines.extend([f"{fence}text", issue["details"], fence, ""])

    summary = "\n".join(lines).rstrip() + "\n"
    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as summary_file:
            summary_file.write(summary)
        print(f"Maven test summary written to {summary_path}")
    else:
        print(summary)

    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
