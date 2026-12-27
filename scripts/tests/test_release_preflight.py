#!/usr/bin/env python3
"""Black-box regression tests for scripts/release-preflight.sh."""

from pathlib import Path
import os
import subprocess
import tempfile
import unittest

SOURCE_ROOT = Path(__file__).resolve().parents[2]


class ReleasePreflightTests(unittest.TestCase):

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="kirana-preflight-")
        self.root = Path(self.temp.name)

        (self.root / "scripts").mkdir()

        (self.root / "scripts" / "release-preflight.sh").write_bytes(
            (SOURCE_ROOT / "scripts" / "release-preflight.sh").read_bytes()
        )

        self.migrations = self.root / "migrations"
        self.migrations.mkdir()

        for version in range(1, 13):
            (self.migrations / f"V{version}__migration_{version}.sql").write_text(
                "-- fixture only; never applied to a database\n",
                encoding="utf-8"
            )

        (self.root / ".env.example").write_text(
            "# sample\n", encoding="utf-8"
        )

        (self.root / "pom.xml").write_text(
            "<project/>\n", encoding="utf-8"
        )

        (self.root / "src" / "main" / "resources").mkdir(parents=True)

        (self.root / "src" / "main" / "resources" / "application-prod.yml").write_text(
            "spring: {}\n", encoding="utf-8"
        )

        (self.root / "scripts" / "backup-postgres.sh").write_text(
            "#!/usr/bin/env bash\n", encoding="utf-8"
        )

        (self.root / "scripts" / "restore-postgres.sh").write_text(
            "#!/usr/bin/env bash\n", encoding="utf-8"
        )

        # Test-only environment fixture; never used for real credentials.
        (self.root / ".env").write_text(
            "DB_USERNAME=test_user\n"
            "DB_PASSWORD=not-a-real-password\n"
            "JWT_SECRET=not-a-real-jwt-secret\n",
            encoding="utf-8"
        )

        (self.root / "compose.production.yaml").write_text(
            "services:\n  app:\n    image: example/app:latest\n",
            encoding="utf-8"
        )

        (self.root / "Dockerfile").write_text(
            "FROM scratch\n", encoding="utf-8"
        )

        (self.root / "frontend").mkdir()

        (self.root / "frontend" / "Dockerfile").write_text(
            "FROM scratch\n", encoding="utf-8"
        )

        (self.root / "frontend" / "package.json").write_text(
            "{}\n", encoding="utf-8"
        )

        (self.root / "frontend" / "src").mkdir()

        (self.root / "frontend" / "src" / "api.js").write_text(
            "export {};\n", encoding="utf-8"
        )

        self.bin = self.root / "bin"
        self.bin.mkdir()

        docker = self.bin / "docker"

        docker.write_text(
            "#!/usr/bin/env bash\n"
            "[[ \"$*\" == *' config --quiet'* ]]\n",
            encoding="utf-8"
        )

        docker.chmod(0o755)

    def tearDown(self):
        self.temp.cleanup()

    def run_preflight(self):
        env = os.environ.copy()

        env.update({
            "PATH": f"{self.bin}:{env['PATH']}",
            "PREFLIGHT_SKIP_TOOL_CHECKS": "1",
            "PREFLIGHT_MIGRATION_DIR": str(self.migrations),
            "PREFLIGHT_ENV_FILE": str(self.root / ".env"),
            "PREFLIGHT_COMPOSE_FILE": str(
                self.root / "compose.production.yaml"
            ),
        })

        return subprocess.run(
            ["bash", str(self.root / "scripts" / "release-preflight.sh")],
            cwd=self.root,
            env=env,
            text=True,
            capture_output=True,
            check=False
        )

    def test_correct_migration_inventory_accepts_twelve_sequential_files(self):
        result = self.run_preflight()

        self.assertEqual(
            result.returncode, 0, result.stdout + result.stderr
        )

        self.assertIn(
            "12 migrations, sequential V1 through V12",
            result.stdout
        )

    def test_missing_migration_is_rejected(self):
        (self.migrations / "V7__migration_7.sql").unlink()

        result = self.run_preflight()

        self.assertNotEqual(result.returncode, 0)

        self.assertIn(
            "expected V7 but found V8",
            result.stdout
        )

    def test_duplicate_migration_version_is_rejected(self):
        (self.migrations / "V12__duplicate.sql").write_text(
            "-- fixture\n", encoding="utf-8"
        )

        result = self.run_preflight()

        self.assertNotEqual(result.returncode, 0)

        self.assertIn(
            "Duplicate Flyway migration version detected: V12",
            result.stdout
        )

    def test_invalid_migration_filename_is_rejected(self):
        (self.migrations / "V13-missing-separator.sql").write_text(
            "-- fixture\n", encoding="utf-8"
        )

        result = self.run_preflight()

        self.assertNotEqual(result.returncode, 0)

        self.assertIn(
            "Invalid Flyway migration filename",
            result.stdout
        )

    def test_missing_production_environment_variable_is_rejected(self):
        (self.root / ".env").write_text(
            "DB_USERNAME=test_user\n"
            "JWT_SECRET=not-a-real-jwt-secret\n",
            encoding="utf-8"
        )

        result = self.run_preflight()

        self.assertNotEqual(result.returncode, 0)

        self.assertIn(
            "Required production environment variable is missing: DB_PASSWORD",
            result.stdout
        )


if __name__ == "__main__":
    unittest.main(verbosity=2)
