#!/usr/bin/env python3
"""Fix Scaladoc navigation after jQuery was removed from generated pages."""

from pathlib import Path
import sys


path = Path(sys.argv[1]) / "scripts" / "ux.js"
source = path.read_text()
old_start = "      $.get(href, function (data) {"
new_start = """      fetch(href)
        .then((response) => {
          if (!response.ok) throw new Error(`HTTP ${response.status}: ${href}`);
          return response.text();
        })
        .then(function (data) {"""
old_end = """          .scrollTo({ top: 0, left: 0, behavior: "instant" });
      });"""
new_end = """          .scrollTo({ top: 0, left: 0, behavior: "instant" });
        })
        .catch(() => window.location.assign(href));"""

if new_start in source and new_end in source and old_start not in source:
    sys.exit(0)
if source.count(old_start) != 1 or source.count(old_end) != 1:
    sys.exit(f"{path}: Scaladoc navigation changed; review or remove this workaround")
patched = source.replace(old_start, new_start).replace(old_end, new_end)
path.write_text(patched.rstrip("\n") + "\n")
