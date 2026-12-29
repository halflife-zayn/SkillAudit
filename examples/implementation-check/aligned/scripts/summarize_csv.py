"""Small demonstration implementation used by the SkillAudit example."""
import csv
from pathlib import Path
import sys


def summarize_csv(input_path: str, output_path: str) -> None:
    # Accept UTF-8 files with or without a BOM, including Windows PowerShell exports.
    with Path(input_path).open(newline="", encoding="utf-8-sig") as stream:
        rows = list(csv.DictReader(stream))
    summary = f"Rows: {len(rows)}\nColumns: {', '.join(rows[0].keys()) if rows else '(none)'}\n"
    Path(output_path).write_text(summary, encoding="utf-8")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: summarize_csv.py INPUT.csv OUTPUT.txt")
    summarize_csv(sys.argv[1], sys.argv[2])
