#!/usr/bin/env bash
# Nacos 三节点集群 + 双模板实例：注册、配置、跨实例令牌、停掉一个节点后仍可发现。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

wait_http() {
  local url="$1" name="$2"
  for _ in $(seq 1 40); do
    if curl -fsS "$url" >/dev/null 2>&1; then
      return 0
    fi
    sleep 3
  done
  echo "timeout waiting for $name"
  return 1
}

wait_nacos() {
  local port="$1" name="$2"
  for _ in $(seq 1 80); do
    if curl -fsS "http://127.0.0.1:${port}/nacos/v3/admin/core/state/readiness" | grep -q '"data":"ok"'; then
      return 0
    fi
    sleep 3
  done
  echo "timeout waiting for $name"
  return 1
}

registered_hosts() {
  curl -fsS "http://127.0.0.1:8848/nacos/v3/admin/ns/instance/list?serviceName=instancescale-template&groupName=DEFAULT_GROUP&namespaceId=public" \
    | python3 -c "import json,sys; print(len(json.load(sys.stdin).get('data') or []))"
}

docker compose --profile deps --profile nacos up -d
wait_nacos 8848 nacos1
wait_nacos 8858 nacos2
wait_nacos 8868 nacos3

servers="$(curl -fsS "http://127.0.0.1:8848/nacos/v3/admin/core/cluster/node/list")"
python3 -c "import json,sys; n=len([x for x in (json.load(sys.stdin).get('data') or []) if x.get('state')=='UP']); assert n>=3, n" <<<"$servers"

curl -fsS -X POST "http://127.0.0.1:8848/nacos/v3/admin/cs/config" \
  --data-urlencode "dataId=instancescale-template.yaml" \
  --data-urlencode "groupName=DEFAULT_GROUP" \
  --data-urlencode "namespaceId=public" \
  --data-urlencode "type=yaml" \
  --data-urlencode $'content=instancescale:\n  template:\n    cluster-probe: nacos-ok\n' >/dev/null

jar="instancescale-template/instancescale-apiserver/target/instancescale-apiserver-1.0.0-SNAPSHOT.jar"
test -f "$jar"

export NACOS_SERVER_ADDR="127.0.0.1:8848,127.0.0.1:8858,127.0.0.1:8868"
unset INSTANCESCALE_WORKER_ID || true
java -jar "$jar" --spring.profiles.active=nacos --server.port=8080 --instancescale.template.self-url= >/tmp/instancescale-nacos-8080.log 2>&1 &
pid1=$!
INSTANCESCALE_WORKER_ID=2 java -jar "$jar" --spring.profiles.active=nacos --server.port=8081 --instancescale.template.self-url= >/tmp/instancescale-nacos-8081.log 2>&1 &
pid2=$!
cleanup() {
  kill "$pid1" "$pid2" >/dev/null 2>&1 || true
  docker compose --profile nacos start nacos3 >/dev/null 2>&1 || true
  wait_nacos 8868 nacos3-restart || true
}
trap cleanup EXIT

wait_http "http://127.0.0.1:8080/actuator/health" template-8080
wait_http "http://127.0.0.1:8081/actuator/health" template-8081

hosts=0
for _ in $(seq 1 20); do
  hosts="$(registered_hosts)"
  if [ "$hosts" -ge 2 ]; then
    break
  fi
  sleep 3
done
test "$hosts" -ge 2

info="$(curl -fsS "http://127.0.0.1:8080/actuator/info")"
echo "$info" | grep -q "nacos-ok"

login="$(curl -fsS -X POST "http://127.0.0.1:8080/api/user/login" -H "Content-Type: application/json" -d '{"phone":"13800000001","password":"Demo@123456"}')"
token="$(python3 -c "import json,sys; print(json.load(sys.stdin)['data']['token'])" <<<"$login")"
me="$(curl -fsS "http://127.0.0.1:8081/api/user/me" -H "Authorization: Bearer $token")"
echo "$me" | grep -q '"code":"OK"'

docker compose --profile nacos stop nacos3
sleep 5
hosts="$(registered_hosts)"
test "$hosts" -ge 2
me="$(curl -fsS "http://127.0.0.1:8081/api/user/me" -H "Authorization: Bearer $token")"
echo "$me" | grep -q '"code":"OK"'

echo "CLUSTER SMOKE OK hosts=$hosts"
