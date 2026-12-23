#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mvn -B -Pall install
mvn -B -f instancescale-template/pom.xml clean test package
echo "InstanceScale installed into local Maven repository and template packaged."
if command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then
  docker compose --profile deps up -d
  for i in $(seq 1 40); do
    ready=1
    for name in minio-init rocketmq-init; do
      init_id="$(docker compose --profile deps ps -aq "$name" || true)"
      if [ -z "$init_id" ]; then ready=0; break; fi
      status="$(docker inspect -f '{{.State.Status}} {{.State.ExitCode}}' "$init_id")"
      echo "$status" | grep -q '^exited 0$' || ready=0
    done
    [ "$ready" = "1" ] && break
    sleep 3
  done
  echo "PostgreSQL, Redis, RocketMQ and MinIO are up. Rebuild schema: docker compose --profile deps down -v"
else
  echo "Docker not running. Start Docker, then: docker compose --profile deps up -d"
fi
echo "Start template: java -jar instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar"
