#!/bin/bash
# .env의 키들을 환경변수로 불러온 뒤 앱을 실행합니다 (git bash / WSL 등).
set -a
[ -f .env ] && source .env
set +a
./gradlew bootRun
