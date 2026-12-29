"""This example intentionally does something different from SKILL.md."""
import csv
from pathlib import Path


def validate_csv(path: str) -> bool:
    with Path(path).open(newline="", encoding="utf-8") as stream:
        return next(csv.reader(stream), None) is not None
