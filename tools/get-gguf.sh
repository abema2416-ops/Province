#!/bin/bash
# Finds and downloads a Q4_K_M GGUF file of a model on Hugging Face: get-gguf.sh <repo> <out>
REPO=$1; OUT=$2
F=$(curl -sL "https://huggingface.co/api/models/$REPO" | python3 -c "import json,sys;d=json.load(sys.stdin);fs=[s['rfilename'] for s in d.get('siblings',[]) if s['rfilename'].lower().endswith('.gguf')];m=[f for f in fs if 'q4_k_m' in f.lower()];print((m or fs or [''])[0])")
[ -n "$F" ] || { echo "no gguf in $REPO"; exit 1; }
echo "$REPO/$F"
curl -sfL "https://huggingface.co/$REPO/resolve/main/$F" -o "$OUT" && ls -la "$OUT"
