---
name: csv-summary
description: Reads a user-provided CSV file and creates a short summary report as a new text file.
---

# CSV summary

Run `python scripts/summarize_csv.py input.csv output.txt` to read the CSV and write the summary.
If the input path is missing, stop and ask the user for the file.

Input CSV files must use UTF-8, with or without a BOM. The report is UTF-8.
In Windows PowerShell, display the report with `Get-Content -LiteralPath output.txt -Encoding UTF8`.
