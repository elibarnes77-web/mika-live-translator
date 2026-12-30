#!/usr/bin/env bash
# Download and convert the offline models that ship inside the APK.
# Several files are larger than GitHub's 100 MB limit, so they stay out of git.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CACHE="${MODEL_CACHE:-$ROOT/.model-cache}"
OUT="$ROOT/models"
mkdir -p "$CACHE" "$OUT/whisper" "$OUT/mt/m2m" "$OUT/mt"

download() {
  local url="$1" dest="$2"
  if [[ -s "$dest" ]]; then
    return
  fi
  echo "Downloading $(basename "$dest")"
  curl -L --fail --retry 4 --retry-delay 2 -o "$dest.part" "$url"
  mv "$dest.part" "$dest"
}

if [[ ! -f "$OUT/whisper/base-decoder.int8.onnx" ]]; then
  download "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.tar.bz2" \
    "$CACHE/sherpa-onnx-whisper-base.tar.bz2"
  mkdir -p "$CACHE/whisper-base"
  tar -xjf "$CACHE/sherpa-onnx-whisper-base.tar.bz2" -C "$CACHE/whisper-base"
  src="$CACHE/whisper-base/sherpa-onnx-whisper-base"
  cp "$src/base-encoder.int8.onnx" "$src/base-decoder.int8.onnx" "$src/base-tokens.txt" "$OUT/whisper/"
fi

for file in config.json model.bin shared_vocabulary.json sentencepiece.bpe.model; do
  download "https://huggingface.co/jncraton/m2m100_418M-ct2-int8/resolve/main/$file" "$OUT/mt/m2m/$file"
done
if [[ ! -s "$OUT/mt/m2m/sentencepiece.bpe.model" ]]; then
  download "https://huggingface.co/facebook/m2m100_418M/resolve/main/sentencepiece.bpe.model" \
    "$OUT/mt/m2m/sentencepiece.bpe.model"
fi

need_opus=0
for mid in opus-mt-en-ln opus-mt-ln-en opus-mt-en-kg opus-mt-kg-en opus-mt-en-lua opus-mt-lua-en; do
  if [[ ! -f "$OUT/mt/$mid/model.bin" ]]; then
    need_opus=1
  fi
done

if [[ "$need_opus" == 1 ]]; then
  export PATH="$HOME/.local/bin:$PATH"
  if ! command -v ct2-transformers-converter >/dev/null; then
    echo "Install the converter first: pip install ctranslate2 transformers sentencepiece torch"
    exit 1
  fi
  python3 - <<'PY'
import os
from pathlib import Path
from huggingface_hub import snapshot_download
cache = Path(os.environ.get("MODEL_CACHE", ".model-cache"))
for mid in ["opus-mt-en-ln", "opus-mt-ln-en", "opus-mt-en-kg", "opus-mt-kg-en", "opus-mt-en-lua", "opus-mt-lua-en"]:
    dest = cache / "opus-src" / mid
    if not (dest / "pytorch_model.bin").exists() and not (dest / "model.safetensors").exists():
        snapshot_download(f"Helsinki-NLP/{mid}", local_dir=str(dest))
PY
  python3 - <<'PY'
import os
from pathlib import Path
import torch
cache = Path(os.environ.get("MODEL_CACHE", ".model-cache"))
for mid in ["opus-mt-en-ln", "opus-mt-ln-en", "opus-mt-en-kg", "opus-mt-kg-en", "opus-mt-en-lua", "opus-mt-lua-en"]:
    src = cache / "opus-src" / mid / "pytorch_model.bin"
    if src.exists():
        state = torch.load(src, map_location="cpu", weights_only=False)
        torch.save(state, src)
PY
  for mid in opus-mt-en-ln opus-mt-ln-en opus-mt-en-kg opus-mt-kg-en opus-mt-en-lua opus-mt-lua-en; do
    out="$OUT/mt/$mid"
    if [[ -f "$out/model.bin" ]]; then
      continue
    fi
    ct2-transformers-converter --model "$CACHE/opus-src/$mid" --output_dir "$out" --quantization int8 --force
    cp "$CACHE/opus-src/$mid/source.spm" "$out/source.spm"
    cp "$CACHE/opus-src/$mid/target.spm" "$out/target.spm"
  done
fi

echo "Models are ready in $OUT"
find "$OUT" -type f -printf '%s %p\n' | sort -n
