from __future__ import annotations

from pathlib import Path
from typing import Any

from .web.server import render_index


def export_standalone_html(report: dict[str, Any], output_path: str | Path) -> Path:
    target = Path(output_path)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(render_index(report, standalone=True), encoding="utf-8")
    return target
