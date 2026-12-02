#!/bin/bash
# Downloads the residents' neural network and transformers.js into the Android assets.
set -x
A=android/app/src/main/assets/llm; M=$A/models/$MODEL
mkdir -p $M/onnx
curl -sL "https://huggingface.co/api/models/$MODEL" | python3 -c "import json,sys;d=json.load(sys.stdin);print('\n'.join(s['rfilename'] for s in d.get('siblings',[])))" > files.txt
for f in config.json generation_config.json tokenizer.json tokenizer_config.json special_tokens_map.json; do
  if grep -qx "$f" files.txt; then curl -sfL "https://huggingface.co/$MODEL/resolve/main/$f" -o $M/$f || echo "no $f"; fi
done
DT=""
for c in "quantized:q8" "int8:int8" "q4:q4" "uint8:uint8"; do
  n=${c%%:*}; d=${c##*:}
  if grep -qx "onnx/model_$n.onnx" files.txt; then
    if curl -sfL "https://huggingface.co/$MODEL/resolve/main/onnx/model_$n.onnx" -o $M/onnx/model_$n.onnx; then DT=$d; break; fi
  fi
done
[ -n "$DT" ] || { echo "NO MODEL"; exit 1; }
echo "{\"model\":\"$MODEL\",\"dtype\":\"$DT\"}" > $A/brain.json
ls -la $M $M/onnx
W=$PWD
mkdir -p /tmp/tjs && cd /tmp/tjs && npm init -y >/dev/null && ONNXRUNTIME_NODE_INSTALL_CUDA=skip npm i --onnxruntime-node-install-cuda=skip @huggingface/transformers@3.7.6 || exit 2
ls node_modules/@huggingface/transformers/dist/
cp node_modules/@huggingface/transformers/dist/transformers.min.js $W/$A/ || exit 3
cp node_modules/@huggingface/transformers/dist/ort-wasm-simd-threaded.jsep.* $W/$A/ || exit 4
ls -la $W/$A
echo "dtype=$DT" >> $GITHUB_OUTPUT
echo OK
