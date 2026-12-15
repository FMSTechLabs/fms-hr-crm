#!/usr/bin/env python3
"""Fail the build when overall line coverage drops below the floor.

Reads the merged JaCoCo report (app/target/site/jacoco-aggregate/jacoco.xml, built by `./mvnw verify`).
Raise MIN_LINE_COVERAGE as coverage grows; never lower it to make a build pass.
Usage: python3 scripts/ci/check-coverage.py [report.xml]
"""
import sys
import xml.etree.ElementTree as ET

MIN_LINE_COVERAGE = 66.0  # % of lines; measured 68.1% on 2026-12-15

report = sys.argv[1] if len(sys.argv) > 1 else "app/target/site/jacoco-aggregate/jacoco.xml"
root = ET.parse(report).getroot()

def pct(node):
    for counter in node.findall("counter"):
        if counter.get("type") == "LINE":
            missed, covered = int(counter.get("missed")), int(counter.get("covered"))
            return 100.0 * covered / (missed + covered) if missed + covered else 100.0
    return 100.0

for group in root.findall("group"):
    print(f"  {group.get('name'):<10} {pct(group):5.1f}% lines")
total = pct(root)
print(f"  {'total':<10} {total:5.1f}% lines (floor {MIN_LINE_COVERAGE}%)")
if total < MIN_LINE_COVERAGE:
    print("Line coverage is below the floor: add tests for the new code.")
    sys.exit(1)
