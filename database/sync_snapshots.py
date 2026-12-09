"""Refresh the teacher-facing SQL snapshots from the canonical Flyway scripts."""

from pathlib import Path

ROOT = Path(__file__).resolve().parent
MIGRATIONS = ROOT / "migrations"


def export(source_name: str, target_name: str, header: str) -> None:
    source = MIGRATIONS / source_name
    target = ROOT / target_name
    sql = source.read_text(encoding="utf-8").rstrip()
    target.write_text(f"{header}\n\n{sql}\n", encoding="utf-8", newline="\n")


def main() -> None:
    export(
        "V1__initial_schema.sql",
        "schema.sql",
        "-- Generated snapshot from migrations/V1__initial_schema.sql; edit the migration, then regenerate.",
    )
    export(
        "V2__reference_data.sql",
        "seed.sql",
        "-- Generated snapshot from migrations/V2__reference_data.sql; edit the migration, then regenerate.",
    )
    print("Updated database/schema.sql and database/seed.sql from the Flyway migrations.")


if __name__ == "__main__":
    main()
