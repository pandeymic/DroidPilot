#!/bin/bash
set -euo pipefail
model=vosk-model-small-en-us-0.15
mkdir -p app/src/main/assets app/src/androidTest/assets
curl -fsSL --retry 4 "https://alphacephei.com/vosk/models/$model.zip" -o /tmp/v-model.zip
unzip -qo /tmp/v-model.zip -d app/src/main/assets
test -s app/src/main/assets/$model/am/final.mdl
sudo apt-get update -qq
sudo apt-get install -y espeak-ng sox
for word in 'hey vee' 'open settings' 'hello world' 'hey vee open settings'; do
  espeak-ng -v en-us -s 135 -w /tmp/v.wav "$word"
  sox /tmp/v.wav -r 16000 -c 1 -b 16 -e signed-integer -L -t raw "app/src/androidTest/assets/$word.pcm" pad 0.3 1.8
done
