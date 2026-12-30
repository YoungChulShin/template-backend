#!/usr/bin/env python3
import json
from pathlib import Path
import re
import subprocess
import sys

WORKSPACE = Path(__file__).resolve().parents[1]
DEPENDENCIES = {
    "member-core": {"async-trait", "chrono"},
    "commerce-core": {"async-trait", "chrono"},
}
ADAPTERS = {
    "member-service": {"mysql", "routes"},
    "commerce-service": {"member_client", "mysql", "notifications", "redis_store", "routes"},
}


def references_adapter(path, adapter):
    text = path.read_text()
    qualified = rf"\b(?:crate|super)\s*::\s*(?:\{{[^}}]*\b)?{adapter}\b"
    return re.search(qualified, text) is not None


def check():
    metadata = json.loads(subprocess.check_output(
        ["cargo", "metadata", "--locked", "--no-deps", "--format-version", "1"],
        cwd=WORKSPACE,
    ))
    errors = []
    for package in metadata["packages"]:
        name = package["name"]
        actual = {item["name"] for item in package["dependencies"]}
        if name in DEPENDENCIES and (extra := actual - DEPENDENCIES[name]):
            errors.append(f"{name}에서 허용하지 않는 의존성 {', '.join(sorted(extra))}")
    for service, adapters in ADAPTERS.items():
        for module in adapters:
            src = WORKSPACE / service / "src"
            paths = [src / f"{module}.rs", *sorted((src / module).rglob("*.rs"))]
            for path in paths:
                for other in sorted(adapters - {module}):
                    if references_adapter(path, other):
                        relative = path.relative_to(WORKSPACE)
                        errors.append(f"{relative}에서 다른 어댑터 {other} 참조")
    if errors:
        print("\n".join(errors), file=sys.stderr)
        return 1
    print("도메인과 어댑터의 의존 방향을 확인했습니다.")
    return 0


if __name__ == "__main__":
    sys.exit(check())
