#!/usr/bin/env python3
"""
Zero-dependency validator for SmartAppDrawer assets/default_rules.json.
Used locally and in GitHub Actions CI to keep community rule PRs clean.
"""
import json
import re
import sys
from pathlib import Path

RESERVED_CATS = {"전체", "자주 쓰는 앱", "최근", "숨긴 앱", "null", "기타"}
RISKY_GENERIC_MATCHES = {"github", "com", "org", "net", "app", "android", "google", "http", "www"}
HANZI_RE = re.compile(r"[\u4e00-\u9fff]")


def is_valid_category(cat: str) -> bool:
    if not isinstance(cat, str):
        return False
    t = cat.strip()
    if not t or len(t) > 12:
        return False
    if t.lower() == "null" or t in RESERVED_CATS:
        return False
    return all(ch not in t for ch in ("\n", "\r", "{", "}", ","))


def validate(path: Path) -> int:
    errors = []
    warnings = []

    try:
        raw = path.read_text(encoding="utf-8")
        data = json.loads(raw)
    except Exception as exc:
        print(f"ERROR: Failed to parse JSON {path}: {exc}")
        return 1

    if not isinstance(data, dict):
        print("ERROR: Root JSON must be an object.")
        return 1

    for key in ("categories", "exceptions", "rules"):
        if key not in data:
            errors.append(f"Missing required top-level key: '{key}'")

    categories = data.get("categories", [])
    exceptions = data.get("exceptions", [])
    rules = data.get("rules", {})
    rule_order = data.get("rule_order", [])

    if not isinstance(categories, list) or not categories:
        errors.append("'categories' must be a non-empty array.")
        categories = []
    seen_cats = set()
    for c in categories:
        if not is_valid_category(c):
            errors.append(f"Invalid category name: {c!r}")
        elif c in seen_cats:
            errors.append(f"Duplicate category in 'categories': {c!r}")
        seen_cats.add(c)

    if not isinstance(exceptions, list) or not exceptions:
        errors.append("'exceptions' must be a non-empty array.")
        exceptions = []
    seen_matches = set()
    for idx, ex in enumerate(exceptions):
        if not isinstance(ex, dict):
            errors.append(f"exceptions[{idx}] must be an object.")
            continue
        match = ex.get("match", "")
        tags = ex.get("tags", [])
        if not isinstance(match, str) or not match.strip():
            errors.append(f"exceptions[{idx}] missing non-empty 'match'.")
            continue
        norm_match = match.strip().lower()
        if HANZI_RE.search(match):
            errors.append(f"Chinese (Hanzi) exception match is not allowed: {match!r}")
        if norm_match in seen_matches:
            errors.append(f"Duplicate exception match: {norm_match!r}")
        seen_matches.add(norm_match)
        if norm_match in RISKY_GENERIC_MATCHES:
            errors.append(
                f"Risky overly generic exception match {norm_match!r}; use specific package name instead."
            )
        if len(norm_match) <= 1:
            errors.append(f"Exception match too short: {norm_match!r}")
        if not isinstance(tags, list) or not tags:
            errors.append(f"exceptions[{idx}] ({norm_match!r}) must have non-empty 'tags' array.")
            continue
        for t in tags:
            if not is_valid_category(t):
                errors.append(f"exceptions[{idx}] ({norm_match!r}) has invalid tag: {t!r}")
            elif t not in seen_cats:
                warnings.append(f"exceptions[{idx}] ({norm_match!r}) uses tag {t!r} not in 'categories'.")

    if not isinstance(rules, dict) or not rules:
        errors.append("'rules' must be a non-empty object.")
        rules = {}

    total_tokens = 0
    for cat, tokens in rules.items():
        if not is_valid_category(cat):
            errors.append(f"Invalid rule category key: {cat!r}")
        elif cat not in seen_cats:
            warnings.append(f"Rule category {cat!r} is not listed in 'categories'.")
        if not isinstance(tokens, list):
            errors.append(f"rules[{cat!r}] must be an array.")
            continue
        seen_tok = set()
        for tok in tokens:
            if not isinstance(tok, str) or not tok.strip():
                errors.append(f"rules[{cat!r}] contains empty/non-string token: {tok!r}")
                continue
            t = tok.strip()
            low = t.lower()
            if HANZI_RE.search(t):
                errors.append(f"Chinese (Hanzi) token in rules[{cat!r}] is not allowed: {t!r}")
            if low in seen_tok:
                warnings.append(f"Duplicate token in rules[{cat!r}]: {t!r}")
            seen_tok.add(low)
            if t.startswith("re:"):
                pattern = t[3:]
                try:
                    re.compile(pattern, re.IGNORECASE)
                except re.error as exc:
                    errors.append(f"Invalid regex in rules[{cat!r}] ({t!r}): {exc}")
            total_tokens += 1

    if rule_order:
        if not isinstance(rule_order, list):
            errors.append("'rule_order' must be an array.")
        else:
            seen_order = set()
            for cat in rule_order:
                if cat in seen_order:
                    errors.append(f"Duplicate category in 'rule_order': {cat!r}")
                seen_order.add(cat)
                if cat not in rules:
                    warnings.append(f"'rule_order' references {cat!r} missing from 'rules'.")

    size_bytes = len(raw.encode("utf-8"))
    if size_bytes < 1024 or size_bytes > 512 * 1024:
        errors.append(f"Unexpected rules file size: {size_bytes} bytes (expected 1KB..512KB).")

    print(
        f"Rules summary: {len(categories)} categories, "
        f"{len(exceptions)} exceptions, "
        f"{total_tokens} keyword/regex tokens, "
        f"{size_bytes} bytes"
    )
    for w in warnings:
        print(f"WARNING: {w}")
    for e in errors:
        print(f"ERROR: {e}")

    if errors:
        print(f"FAILED: {len(errors)} error(s), {len(warnings)} warning(s)")
        return 1
    print(f"PASSED: 0 errors, {len(warnings)} warning(s)")
    return 0


if __name__ == "__main__":
    target = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("assets/default_rules.json")
    sys.exit(validate(target))
