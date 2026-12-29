#!/usr/bin/env bash
set -euo pipefail

# Generates structured Spanish release notes for GitHub Releases from:
# 1. Optional CHANGELOG.md section matching the target version
# 2. Git commits since the previous tag
# 3. Top modified files sorted by lines changed
# 4. Concise single-line signing status and attachment list
# 5. Full Changelog comparison link

TAG="${TAG:?TAG is required}"
VERSION_NAME_RAW="${VERSION_NAME_RAW:?VERSION_NAME_RAW is required}"
VERSION_CODE="${VERSION_CODE:?VERSION_CODE is required}"
SLUG="${SLUG:?SLUG is required}"
NOTES_FILE="${NOTES_FILE:?NOTES_FILE is required}"

RELEASE_READY="${RELEASE_READY:-false}"
DEBUG_KEYSTORE_GENERATED="${DEBUG_KEYSTORE_GENERATED:-false}"
GITHUB_REPOSITORY="${GITHUB_REPOSITORY:-}"
TARGET_REF="${GITHUB_SHA:-HEAD}"
CHANGELOG_FILE="${CHANGELOG_FILE:-CHANGELOG.md}"
MAX_COMMITS="${MAX_COMMITS:-25}"
MAX_FILES="${MAX_FILES:-15}"

SEMVER="${TAG#v}"

# 1. Concise single-line status (detailed diagnostics stay in GitHub Actions logs)
if [ "$RELEASE_READY" = "true" ]; then
  STATUS_LINE="Estado: Incluye APK \`release\` firmado y APK \`debug\`."
elif [ "$DEBUG_KEYSTORE_GENERATED" = "true" ]; then
  STATUS_LINE="Estado: Solo APK \`debug\` (firma temporal)."
else
  STATUS_LINE="Estado: Solo APK \`debug\`."
fi

# 2. Optional CHANGELOG.md extraction for matching version header (e.g. ## [0.4.43] or ## v0.4.43)
CHANGELOG_BODY=""
if [ -f "$CHANGELOG_FILE" ]; then
  CHANGELOG_BODY="$(awk -v ver="$SEMVER" '
    function trim_blank(arr, n,   s, e, i, out) {
      s = 1; while (s <= n && arr[s] ~ /^[[:space:]]*$/) s++
      e = n; while (e >= s && arr[e] ~ /^[[:space:]]*$/) e--
      out = ""
      for (i = s; i <= e; i++) {
        out = (out == "" ? arr[i] : out "\n" arr[i])
      }
      return out
    }
    BEGIN { in_sec = 0; count = 0 }
    /^##[[:space:]]+/ {
      if (in_sec) exit
      header = $0
      sub(/^##[[:space:]]+/, "", header)
      gsub(/^[[:space:]]*\[?v?/, "", header)
      if (index(header, ver) == 1) {
        rest = substr(header, length(ver) + 1)
        if (rest == "" || rest ~ /^(\]|-|—|\(|[[:space:]])/) {
          in_sec = 1
          next
        }
      }
    }
    in_sec { lines[++count] = $0 }
    END {
      if (count > 0) print trim_blank(lines, count)
    }
  ' "$CHANGELOG_FILE")"
fi

# 3. Resolve previous tag and git diff range
PREV_TAG=""
if PREV_CANDIDATE="$(git describe --tags --abbrev=0 --exclude="$TAG" "$TARGET_REF" 2>/dev/null)"; then
  PREV_TAG="$PREV_CANDIDATE"
fi

if [ -n "$PREV_TAG" ]; then
  COMMIT_RANGE="${PREV_TAG}..${TARGET_REF}"
  COMMITS_HEADING="### Commits incluidos (desde \`${PREV_TAG}\`)"
  DIFF_BASE="$PREV_TAG"
else
  COMMIT_RANGE="$TARGET_REF"
  COMMITS_HEADING="### Commits incluidos"
  # Empty tree hash works even on a single-commit repository
  DIFF_BASE="4b825dc642cb6eb9a060e54bf8d69288fbee4904"
fi

TOTAL_COMMITS=$(git rev-list --no-merges --count "$COMMIT_RANGE" 2>/dev/null || echo 0)
COMMIT_LINES=""
if [ "$TOTAL_COMMITS" -gt 0 ]; then
  COMMIT_LINES="$(git log --no-merges -n "$MAX_COMMITS" --pretty=format:'- %s (`%h`)' "$COMMIT_RANGE" 2>/dev/null || true)"
fi

# 4. Top modified files sorted by change volume (additions + deletions)
TOTAL_FILES=0
FILE_LINES=""
DIFF_STATS="$(git diff --numstat "$DIFF_BASE" "$TARGET_REF" 2>/dev/null || true)"
if [ -n "$DIFF_STATS" ]; then
  TOTAL_FILES="$(printf '%s\n' "$DIFF_STATS" | sed '/^[[:space:]]*$/d' | wc -l | tr -d ' ')"
  FILE_LINES="$(printf '%s\n' "$DIFF_STATS" | awk -v max="$MAX_FILES" '
    NF >= 3 {
      add = $1; del = $2
      path = $3
      if (NF > 3) {
        for (i = 4; i <= NF; i++) path = path " " $i
      }
      if (add == "-" || del == "-") {
        score = 0
        label = "binario"
      } else {
        score = add + del
        label = "+" add " / -" del
      }
      printf "%d\t%s\t%s\n", score, path, label
    }
  ' | sort -t$'\t' -k1,1nr -k2,2 | head -n "$MAX_FILES" | awk -F'\t' '{ printf "- `%s` (%s)\n", $2, $3 }')"
fi

# 5. Write release notes markdown
mkdir -p "$(dirname "$NOTES_FILE")"
cat > "$NOTES_FILE" <<EOF
## kobaltPOS ${VERSION_NAME_RAW} (build ${VERSION_CODE})

${STATUS_LINE}
EOF

if [ -n "$CHANGELOG_BODY" ]; then
  cat >> "$NOTES_FILE" <<EOF

### Resumen de cambios
${CHANGELOG_BODY}
EOF
fi

if [ -n "$COMMIT_LINES" ]; then
  cat >> "$NOTES_FILE" <<EOF

${COMMITS_HEADING}
${COMMIT_LINES}
EOF
  if [ "$TOTAL_COMMITS" -gt "$MAX_COMMITS" ]; then
    EXTRA_COMMITS=$((TOTAL_COMMITS - MAX_COMMITS))
    cat >> "$NOTES_FILE" <<EOF
- _…y ${EXTRA_COMMITS} commits adicionales._
EOF
  fi
fi

if [ "$TOTAL_FILES" -gt 0 ] && [ -n "$FILE_LINES" ]; then
  if [ "$TOTAL_FILES" -eq 1 ]; then
    FILES_LABEL="1 archivo modificado"
  else
    FILES_LABEL="${TOTAL_FILES} archivos modificados"
  fi
  cat >> "$NOTES_FILE" <<EOF

### Archivos principales modificados
${FILES_LABEL}:
${FILE_LINES}
EOF
  if [ "$TOTAL_FILES" -gt "$MAX_FILES" ]; then
    EXTRA_FILES=$((TOTAL_FILES - MAX_FILES))
    cat >> "$NOTES_FILE" <<EOF
- _…y ${EXTRA_FILES} archivos más._
EOF
  fi
fi

cat >> "$NOTES_FILE" <<EOF

### Archivos adjuntos
- \`${SLUG}-debug.apk\` — Compilación de depuración lista para instalar y probar.
EOF

if [ "$RELEASE_READY" = "true" ]; then
  cat >> "$NOTES_FILE" <<EOF
- \`${SLUG}-release.apk\` — Compilación de producción firmada.
EOF
fi

cat >> "$NOTES_FILE" <<EOF
- \`SHA256SUMS.txt\` — Sumas de verificación SHA-256 de los binarios.
EOF

if [ -n "$PREV_TAG" ]; then
  if [ -n "$GITHUB_REPOSITORY" ]; then
    COMPARE_URL="https://github.com/${GITHUB_REPOSITORY}/compare/${PREV_TAG}...${TAG}"
    cat >> "$NOTES_FILE" <<EOF

---
**Full Changelog**: [${PREV_TAG}...${TAG}](${COMPARE_URL})
EOF
  else
    cat >> "$NOTES_FILE" <<EOF

---
**Full Changelog**: \`${PREV_TAG}...${TAG}\`
EOF
  fi
fi
