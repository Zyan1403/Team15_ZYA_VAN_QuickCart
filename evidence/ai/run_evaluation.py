"""Reproduces the numbers in evidence/ai/evaluation.md.

Usage (from the repository root, with JAVA_HOME pointing at Java 21):
    python3 evidence/ai/run_evaluation.py <empty-work-directory>
Everything is run in the work directory; the repository is not modified.
"""
import csv, json, os, re, shutil, subprocess, sys, xml.etree.ElementTree as ET
from pathlib import Path

repo = Path.cwd()
work = Path(sys.argv[1]).resolve() / "project"
shutil.rmtree(work, ignore_errors=True)
work.mkdir(parents=True)
shutil.copy(repo / "pom.xml", work / "pom.xml")
shutil.copytree(repo / "src", work / "src")
tests = work / "src/test/java/edu/testing/quickcart/service"
prod = work / "src/main/java/edu/testing/quickcart/service/PricingService.java"

# Extract the two AI classes. Only the class name changes, so both can coexist.
blocks = re.findall(r"^```java\n(.*?)^```", (repo / "evidence/ai/relevant-output.md").read_text(), re.S | re.M)
AI = {"AI prompt 1": "PricingServiceAiCodeOnlyTest", "AI prompt 2": "PricingServiceAiSpecTest"}
for code, name in zip(blocks, AI.values()):
    (tests / f"{name}.java").write_text(code.replace("class PricingServiceAiTest", f"class {name}"))
SUITES = {k: [v] for k, v in AI.items()}
SUITES["Team pricing tests"] = ["PricingServiceTest", "InputValidationTest"]

def mvn(*args):
    r = subprocess.run(["mvn", "-B", "-q", *args], cwd=work, capture_output=True, text=True)
    if r.returncode:
        sys.exit(r.stdout[-6000:] + r.stderr[-2000:])

def run(classes):
    shutil.rmtree(work / "target", ignore_errors=True)
    mvn("test", "-DexcludedGroups=", "-Dmaven.test.failure.ignore=true",
        "-Dtest=" + ",".join(f"{c}*" for c in classes))
    total, failed = 0, {}
    for f in (work / "target/surefire-reports").glob("TEST-*.xml"):
        for case in ET.parse(f).getroot().iter("testcase"):
            total += 1
            bad = case.find("failure") if case.find("failure") is not None else case.find("error")
            if bad is not None:
                failed[f'{case.get("classname").split(".")[-1]}: {case.get("name")}'] = (bad.get("message") or "")[:200]
    row = next(r for r in csv.DictReader(open(work / "target/site/jacoco/jacoco.csv")) if r["CLASS"] == "PricingService")
    cov = {k: f'{row[k + "_COVERED"]}/{int(row[k + "_COVERED"]) + int(row[k + "_MISSED"])}' for k in ("LINE", "BRANCH")}
    return {"total": total, "failed": failed, "coverage": cov}

buggy = prod.read_text()
FIXES = {  # defect -> (original code, code that follows the spec)
    "P2 bulk at 10": ("item.quantity() > 10", "item.quantity() >= 10"),
    "P5 coupon dates inclusive": ("return d.isAfter(c.startDate()) && d.isBefore(c.endDate());",
                                  "return !d.isBefore(c.startDate()) && !d.isAfter(c.endDate());"),
    "P7 free shipping at $100": ("compareTo(FREE_SHIPPING_THRESHOLD) > 0", "compareTo(FREE_SHIPPING_THRESHOLD) >= 0"),
    "P8 tax includes shipping": ("BigDecimal tax = merchandise.multiply(taxRate)",
                                 "BigDecimal tax = merchandise.add(shipping).multiply(taxRate)"),
}
def source(skip=None):
    s = buggy
    for name, (old, new) in FIXES.items():
        assert old in s, name
        if name != skip:
            s = s.replace(old, new)
    return s

results = {}
for suite, classes in SUITES.items():
    prod.write_text(buggy);    original = run(classes)
    prod.write_text(source()); corrected = run(classes)
    detects = {}
    for defect in FIXES:       # corrected code with exactly one defect put back
        prod.write_text(source(skip=defect))
        detects[defect] = sorted(set(run(classes)["failed"]) - set(corrected["failed"]))
    results[suite] = {"original": original, "corrected": corrected, "detects": detects}

# Mutation testing on PricingService only, on the original and on the corrected code.
# PIT needs a green suite, so tests that fail on the code under mutation are tagged
# "defect" (excluded by pom.xml), the same policy the team uses.
pom = (work / "pom.xml").read_text()
pristine = {p: p.read_text() for p in tests.glob("*.java")}
for variant, code in (("original", buggy), ("corrected", source())):
    prod.write_text(code)
    for path, text in pristine.items():
        if variant == "corrected":   # tests tagged for these defects pass now, so include them
            text = text.replace('@Tag("defect")', "")
        for suite in SUITES:
            for key in results[suite][variant]["failed"]:
                cls, method = key.split(": ")
                if cls.split("$")[0] != path.stem:
                    continue
                method = method.split("(")[0]
                pattern = rf"\n([ \t]*(?:@\w+[^\n]*\n[ \t]*)*)(void {method}\()"
                text, n = re.subn(pattern, r'\n\1@org.junit.jupiter.api.Tag("defect") \2', text) \
                    if f'Tag("defect") void {method}(' not in text else (text, 1)
                assert n == 1, key
        path.write_text(text)
    for suite, classes in SUITES.items():
        p = pom.replace("<targetClasses><param>edu.testing.quickcart.*</param></targetClasses>",
            "<targetClasses><param>edu.testing.quickcart.service.PricingService</param></targetClasses>")
        p = p.replace("<targetTests><param>edu.testing.quickcart.*</param></targetTests>",
            "<targetTests>" + "".join(f"<param>edu.testing.quickcart.service.{c}*</param>" for c in classes)
            + "</targetTests><outputFormats><param>XML</param></outputFormats><timestampedReports>false</timestampedReports>")
        assert p.count("PricingService</param></targetClasses>") == 1
        (work / "pom.xml").write_text(p)
        shutil.rmtree(work / "target", ignore_errors=True)
        mvn("test-compile", "org.pitest:pitest-maven:mutationCoverage")
        muts = ET.parse(work / "target/pit-reports/mutations.xml").getroot().findall("mutation")
        results[suite]["mutation_" + variant] = {
            "total": len(muts), "killed": sum(m.get("detected") == "true" for m in muts),
            "survivors": sorted(f'line {m.findtext("lineNumber")}: {m.findtext("description")} [{m.get("status")}]'
                                for m in muts if m.get("detected") != "true")}
    (work / "pom.xml").write_text(pom)

(work.parent / "results.json").write_text(json.dumps(results, indent=2))
print(json.dumps(results, indent=2))
