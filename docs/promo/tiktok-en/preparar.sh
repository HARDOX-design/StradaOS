#!/bin/bash
# Instala lo necesario en un entorno nuevo. Uso: bash preparar.sh
set -e
pip install --break-system-packages -q kokoro-onnx soundfile scipy numpy playwright
D=${TTS:-/home/claude/prom/tts}; mkdir -p "$D" "${TRABAJO:-/home/claude/tk/v}"
U=https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0
[ -s "$D/k.onnx" ] || curl -fsSL -o "$D/k.onnx" $U/kokoro-v1.0.onnx
[ -s "$D/voices-v1.0.bin" ] || curl -fsSL -o "$D/voices-v1.0.bin" $U/voices-v1.0.bin
ls -la "$D"/k.onnx "$D"/voices-v1.0.bin; ffmpeg -hide_banner -filters 2>/dev/null | grep -cE " (zscale|tonemap|ass) "
