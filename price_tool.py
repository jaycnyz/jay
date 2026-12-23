#!/usr/bin/env python3
"""PriceLens 命令行与演示网页入口。"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from price_scout.cli import main

if __name__ == "__main__":
    raise SystemExit(main())
