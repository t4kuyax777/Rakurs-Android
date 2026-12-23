#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d out app/src/main/java/photo/rakurs/{Shot,Guide,Scene,Composition,Tracker,Depth}.java tests/*.java
for suite in Tracking Offline Recovery Framing DepthTest; do
  java -cp out "photo.rakurs.$suite"
done
