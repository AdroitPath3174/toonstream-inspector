#!/bin/bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export PATH=$JAVA_HOME/bin:$PATH
cd /workspaces/toonstream-inspector/aniyomi-extensions
rm -f /workspaces/toonstream-inspector/tooniboy.apk
if ./gradlew :src:all:tooniboy:assembleDebug --console=plain > /tmp/build.log 2>&1; then
  cp src/all/tooniboy/build/outputs/apk/debug/aniyomi-all.tooniboy-v14.1-debug.apk /workspaces/toonstream-inspector/tooniboy.apk
  echo "BUILD OK at $(date +%T) -> tooniboy.apk"
else
  echo "BUILD FAILED. Errors:"
  grep -E "^e: |FAILED|error:" /tmp/build.log | head -20
fi
