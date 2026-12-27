#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"
FAILURES=0
WARNINGS=0
MIGRATION_DIR="${PREFLIGHT_MIGRATION_DIR:-$ROOT_DIR/src/main/resources/db/migration}"
ENV_FILE="${PREFLIGHT_ENV_FILE:-$ROOT_DIR/.env}"
COMPOSE_FILE="${PREFLIGHT_COMPOSE_FILE:-$ROOT_DIR/compose.production.yaml}"

pass() { printf 'PASS  %s\n' "$1"; }
warn() { printf 'WARN  %s\n' "$1"; WARNINGS=$((WARNINGS + 1)); }
fail() { printf 'FAIL  %s\n' "$1"; FAILURES=$((FAILURES + 1)); }

# Read dotenv values without sourcing the file (sourcing would execute shell code).
get_config_value() {
  local key="$1" value=""
  if [[ -n "${!key-}" ]]; then
    printf '%s' "${!key}"
    return 0
  fi
  if [[ -f "$ENV_FILE" ]]; then
    value="$(awk -v key="$key" '
      /^[[:space:]]*#/ || /^[[:space:]]*$/ { next }
      {
        line=$0
        sub(/^[[:space:]]*export[[:space:]]+/, "", line)
        split(line, pair, "=")
        if (pair[1] == key) {
          sub(/^[^=]*=/, "", line)
          sub(/[[:space:]]+#.*/, "", line)
          if ((line ~ /^".*"$/) || (line ~ /^'"'"'.*'"'"'$/)) line=substr(line, 2, length(line)-2)
          result=line
        }
      }
      END { printf "%s", result }
    ' "$ENV_FILE")"
  fi
  printf '%s' "$value"
}

printf 'Kirana Management System release preflight\n'
printf 'Project: %s\n\n' "$ROOT_DIR"

if [[ "${PREFLIGHT_SKIP_TOOL_CHECKS:-0}" != "1" ]]; then
  if command -v java >/dev/null 2>&1; then
    JAVA_VERSION="$(java -version 2>&1 | awk -F '"' '/version/ {print $2; exit}')"
    if [[ "$JAVA_VERSION" == 21* ]]; then pass "Java 21 detected ($JAVA_VERSION)"; else fail "Java 21 required; detected ${JAVA_VERSION:-unknown}"; fi
  else fail "Java is not installed"; fi
  command -v mvn >/dev/null 2>&1 && pass "Maven executable detected" || fail "Maven is missing; backend compile and tests cannot run"
  command -v node >/dev/null 2>&1 && pass "Node.js detected ($(node --version))" || fail "Node.js is missing"
  command -v npm >/dev/null 2>&1 && pass "npm detected ($(npm --version))" || fail "npm is missing"
else
  warn "Tool checks skipped (PREFLIGHT_SKIP_TOOL_CHECKS=1; test mode only)"
fi

# Validate every regular file in the Flyway directory; do not use a fixed count.
if [[ ! -d "$MIGRATION_DIR" ]]; then
  fail "Flyway migration directory is missing: $MIGRATION_DIR"
else
  shopt -s nullglob
  migration_files=("$MIGRATION_DIR"/*)
  shopt -u nullglob
  versions=()
  invalid_names=0
  for file in "${migration_files[@]}"; do
    [[ -f "$file" ]] || continue
    base="$(basename "$file")"
    if [[ "$base" =~ ^V([1-9][0-9]*)__([A-Za-z][A-Za-z0-9_]*)\.sql$ ]]; then
      versions+=("${BASH_REMATCH[1]}")
    else
      fail "Invalid Flyway migration filename: $base (expected V<positive_integer>__Description.sql)"
      invalid_names=$((invalid_names + 1))
    fi
  done

  if (( ${#versions[@]} == 0 )); then
    fail "No valid Flyway SQL migrations found"
  else
    mapfile -t sorted_versions < <(printf '%s\n' "${versions[@]}" | sort -n)
    duplicate_found=0
    previous=""
    for version in "${sorted_versions[@]}"; do
      if [[ "$version" == "$previous" ]]; then
        fail "Duplicate Flyway migration version detected: V$version"
        duplicate_found=1
      fi
      previous="$version"
    done
    expected=1
    gaps=0
    for version in "${sorted_versions[@]}"; do
      if [[ "$version" != "$expected" ]]; then
        fail "Flyway migration sequence is not contiguous: expected V$expected but found V$version"
        gaps=1
        expected=$((10#$version + 1))
      else
        expected=$((expected + 1))
      fi
    done
    if (( invalid_names == 0 && duplicate_found == 0 && gaps == 0 )); then
      pass "Flyway inventory valid: ${#versions[@]} migrations, sequential V1 through V${sorted_versions[-1]}"
    fi
  fi
fi

# Required release configuration files.
for required_file in .env.example pom.xml src/main/resources/application-prod.yml scripts/backup-postgres.sh scripts/restore-postgres.sh "$COMPOSE_FILE" Dockerfile frontend/Dockerfile frontend/package.json frontend/src/api.js; do
  if [[ "$required_file" == "$COMPOSE_FILE" ]]; then
    [[ -f "$COMPOSE_FILE" ]] && pass "Production Compose file exists" || fail "Production Compose file is missing: $COMPOSE_FILE"
  else
    [[ -f "$ROOT_DIR/$required_file" ]] && pass "Required file exists: $required_file" || fail "Required file is missing: $required_file"
  fi
done

if [[ -f "$ENV_FILE" ]]; then pass "Environment file exists: $ENV_FILE"; else warn "No .env file found; checking exported environment variables only"; fi
for key in DB_USERNAME DB_PASSWORD JWT_SECRET; do
  value="$(get_config_value "$key")"
  if [[ -z "$value" ]]; then
    fail "Required production environment variable is missing: $key"
  elif [[ "$value" =~ ^(replace_|changeme|change_me|your_|<.*>) ]]; then
    fail "Required production environment variable contains a placeholder: $key"
  else
    pass "Required production environment variable is set: $key"
  fi
done
JWT_VALUE="$(get_config_value JWT_SECRET)"
if [[ -n "$JWT_VALUE" && ${#JWT_VALUE} -lt 32 ]]; then fail "JWT_SECRET must contain at least 32 characters"; fi

# Validate Compose with Docker Compose's own parser/interpolator. This catches
# syntax, interpolation and service dependency errors instead of grepping YAML.
if [[ -f "$COMPOSE_FILE" ]]; then
  if command -v docker >/dev/null 2>&1; then
    if [[ -f "$ENV_FILE" ]]; then
      compose_result=(docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" config --quiet)
    else
      compose_result=(docker compose -f "$COMPOSE_FILE" config --quiet)
    fi
    if "${compose_result[@]}" >/dev/null 2>&1; then
      pass "Production Compose configuration validates"
    else
      fail "Production Compose validation failed (run: docker compose -f '$COMPOSE_FILE' config)"
    fi
  elif [[ "${PREFLIGHT_SKIP_TOOL_CHECKS:-0}" == "1" ]]; then
    warn "Docker Compose parser skipped in test mode"
  else
    fail "Docker is missing; production Compose configuration cannot be validated"
  fi
fi

if grep -q "sessionStorage" frontend/src/api.js 2>/dev/null; then fail "Browser bearer token is stored in sessionStorage; public production release is blocked"; else pass "No sessionStorage token storage detected"; fi

if (( FAILURES > 0 )); then
  printf '\nRESULT: BLOCKED (%d failure(s), %d warning(s)).\n' "$FAILURES" "$WARNINGS"
  exit 2
fi
printf '\nRESULT: PRE-FLIGHT CHECKS PASSED (%d warning(s)). This does not replace build, integration, security or restore tests.\n' "$WARNINGS"
