#!/usr/bin/env bash
# Descarga los modelos OCR (tessdata_fast, Apache-2.0) y los coloca en assets. Falla si están incompletos.
set -euo pipefail
D=app/src/main/assets/tessdata; mkdir -p "$D"
for l in spa eng; do
  [ -s "$D/$l.traineddata" ] || curl -fL --retry 3 -o "$D/$l.traineddata" \
    "https://github.com/tesseract-ocr/tessdata_fast/raw/main/$l.traineddata"
  [ "$(stat -c%s "$D/$l.traineddata")" -gt 1000000 ] || { echo "Modelo $l inválido"; exit 1; }
done
echo "Modelos OCR listos."
