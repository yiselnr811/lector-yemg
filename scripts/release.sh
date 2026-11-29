#!/usr/bin/env bash
# Sube cambios, lanza el workflow, espera y descarga APK + herramienta a ./dist
set -euo pipefail
git add -A && git commit -m "${1:-release}" || true
git push
sleep 5
RUN="$(gh run list --workflow build.yml --limit 1 --json databaseId -q '.[0].databaseId')"
gh run watch "$RUN" --exit-status
rm -rf dist && gh run download "$RUN" -D dist
echo "Listo en ./dist"
