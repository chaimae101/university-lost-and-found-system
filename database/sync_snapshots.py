"""Refresh the teacher-facing SQL snapshots from the canonical Flyway scripts."""

from pathlib import Path

ROOT = Path(__file__).resolve().parent
MIGRATIONS = ROOT / "migrations"


def version_order(path: Path) -> int:
    return int(path.name.split("__", 1)[0][1:])


def export(source_names: list[str], target_name: str, header: str) -> None:
    target = ROOT / target_name
    sql = "\n\n".join(
        (MIGRATIONS / source_name).read_text(encoding="utf-8").rstrip()
        for source_name in source_names
    )
    target.write_text(f"{header}\n\n{sql}\n", encoding="utf-8", newline="\n")


def main() -> None:
    export(
        [
            path.name
            for path in sorted(MIGRATIONS.glob("V*__*.sql"), key=version_order)
            if not path.name.endswith("_reference_data.sql")
        ],
        "schema.sql",
        "-- Generated schema snapshot from all DDL migrations; edit migrations, then regenerate.",
    )
    export(
        ["V2__reference_data.sql"],
        "seed.sql",
        "-- Generated snapshot from migrations/V2__reference_data.sql; edit the migration, then regenerate.",
    )
    print("Updated database/schema.sql and database/seed.sql from the Flyway migrations.")


if __name__ == "__main__":
    main()
