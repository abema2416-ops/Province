#!/bin/bash
# Downloads the candidate models; writes models.json with the chosen weights of each.
set -x
D=$PWD/bench-models; mkdir -p $D; echo '[' > models.json; first=1
for spec in "onnx-community/Qwen2.5-0.5B-Instruct:quantized,q4" "onnx-community/Qwen2.5-1.5B-Instruct:q4,quantized" "onnx-community/gemma-3-1b-it-ONNX:q4,quantized" "onnx-community/Qwen2.5-0.5B-Instruct:q4"; do
  MID=${spec%%:*}; PREF=${spec##*:}; M=$D/$MID; mkdir -p $M/onnx
  curl -sL "https://huggingface.co/api/models/$MID" | python3 -c "import json,sys;d=json.load(sys.stdin);print('\n'.join(s['rfilename'] for s in d.get('siblings',[])))" > $M/files.txt
  cat $M/files.txt
  for f in config.json generation_config.json tokenizer.json tokenizer_config.json special_tokens_map.json; do grep -qx "$f" $M/files.txt && curl -sfL "https://huggingface.co/$MID/resolve/main/$f" -o $M/$f; done
  for n in ${PREF//,/ }; do
    if grep -qx "onnx/model_$n.onnx" $M/files.txt; then
      curl -sfL "https://huggingface.co/$MID/resolve/main/onnx/model_$n.onnx" -o $M/onnx/model_$n.onnx || continue
      grep -qx "onnx/model_$n.onnx_data" $M/files.txt && curl -sfL "https://huggingface.co/$MID/resolve/main/onnx/model_$n.onnx_data" -o $M/onnx/model_$n.onnx_data
      dt=$n; [ "$n" = quantized ] && dt=q8
      ns=false; [[ $MID == *gemma* ]] && ns=true
      [ $first = 1 ] || echo ',' >> models.json; first=0
      echo "{\"id\":\"$MID\",\"dtype\":\"$dt\",\"nosys\":$ns,\"mb\":$(du -m $M/onnx/model_$n.onnx | cut -f1)}" >> models.json
      break
    fi
  done
done
echo ']' >> models.json; cat models.json; du -sh $D/*/*
