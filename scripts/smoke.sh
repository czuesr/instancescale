#!/usr/bin/env bash
set -euo pipefail
BASE="${INSTANCESCALE_BASE_URL:-http://localhost:8080}"

health="$(curl -fsS "$BASE/actuator/health")"
echo "$health" | grep -q '"status":"UP"'
echo "$health" | grep -q '"rocketMq":{"status":"UP"}'
echo "$health" | grep -q '"localMessage":{"status":"UP"}'
echo "$health" | grep -q '"minio":{"status":"UP"}'
code="$(curl -sS -o /tmp/instancescale-unauth.json -w '%{http_code}' -X POST "$BASE/api/order/create" -H "Content-Type: application/json" -d '{}')"
test "$code" = "401"

login="$(curl -fsS -X POST "$BASE/api/user/login" -H "Content-Type: application/json" \
  -d '{"phone":"13800000001","password":"Demo@123456"}')"
token="$(python3 -c "import json,sys; print(json.load(sys.stdin)['data']['token'])" <<<"$login")"

page_zero="$(curl -sS -o /tmp/instancescale-page.json -w '%{http_code}' "$BASE/api/product/list?currentPage=1&pageSize=0")"
test "$page_zero" = "400"
bad_id="$(curl -sS -o /tmp/instancescale-bad-id.json -w '%{http_code}' "$BASE/api/product/get?id=0")"
test "$bad_id" = "400"
bad_create="$(curl -sS -o /tmp/instancescale-bad-create.json -w '%{http_code}' -X POST "$BASE/api/order/create" \
  -H "Content-Type: application/json" -H "Authorization: Bearer $token" \
  -d '{"productId":0,"quantity":1,"address":"smoke"}')"
test "$bad_create" = "400"
long_name="$(python3 -c "print('n'*257)")"
long_name_code="$(curl -sS -o /tmp/instancescale-long-name.json -w '%{http_code}' "$BASE/api/product/list?productName=$long_name")"
test "$long_name_code" = "400"
prom="$(curl -sS -o /tmp/instancescale-prom.txt -w '%{http_code}' "$BASE/actuator/prometheus")"
test "$prom" = "200"

product="$(curl -fsS "$BASE/api/product/get?id=1")"
python3 -c "import json,sys; d=json.load(sys.stdin)['data']; assert d['createTime'].endswith('Z'), d['createTime']" <<<"$product"
stock_before="$(python3 -c "import json,sys; print(json.load(sys.stdin)['data']['stock'])" <<<"$product")"

created="$(curl -fsS -X POST "$BASE/api/order/create" \
  -H "Content-Type: application/json" -H "Authorization: Bearer $token" \
  -d '{"productId":1,"quantity":1,"address":"smoke"}')"
order_id="$(python3 -c "import json,sys; print(json.load(sys.stdin)['data'])" <<<"$created")"
order="$(curl -fsS "$BASE/api/order/get?id=$order_id" -H "Authorization: Bearer $token")"
python3 -c "import json,sys; t=json.load(sys.stdin)['data']['createTime']; assert t.endswith('Z'), t" <<<"$order"

after="$(curl -fsS "$BASE/api/product/get?id=1")"
python3 -c "import json,sys; t=json.load(sys.stdin)['data']['modifyTime']; assert t.endswith('Z'), t" <<<"$after"

curl -fsS -X POST "$BASE/api/order/cancel?id=$order_id" -H "Authorization: Bearer $token" >/dev/null
restored="$(curl -fsS "$BASE/api/product/get?id=1")"
python3 -c "import json,sys; s=json.load(sys.stdin)['data']['stock']; assert s==int(sys.argv[1]), s" "$stock_before" <<<"$restored"

sleep 4
created2="$(curl -fsS -X POST "$BASE/api/order/create" \
  -H "Content-Type: application/json" -H "Authorization: Bearer $token" \
  -d '{"productId":1,"quantity":1,"address":"smoke-pay"}')"
order_id2="$(python3 -c "import json,sys; print(json.load(sys.stdin)['data'])" <<<"$created2")"
curl -fsS -X POST "$BASE/api/order/pay?id=$order_id2" -H "Authorization: Bearer $token" >/dev/null
curl -fsS -X POST "$BASE/api/order/ship?id=$order_id2" -H "Authorization: Bearer $token" >/dev/null
curl -fsS -X POST "$BASE/api/order/complete?id=$order_id2" -H "Authorization: Bearer $token" >/dev/null
done="$(curl -fsS "$BASE/api/order/get?id=$order_id2" -H "Authorization: Bearer $token")"
python3 -c "import json,sys; s=json.load(sys.stdin)['data']['status']; assert s==4, s" <<<"$done"
peer="$(curl -fsS "$BASE/api/user/peer" -H "Authorization: Bearer $token")"
python3 -c "import json,sys; assert json.load(sys.stdin)['code']=='OK'" <<<"$peer"
me="$(curl -fsS "$BASE/api/user/me" -H "Authorization: Bearer $token")"
user_id="$(python3 -c "import json,sys; print(json.load(sys.stdin)['data']['id'])" <<<"$me")"
curl -fsS -X POST "$BASE/api/user/update" -H "Content-Type: application/json" -H "Authorization: Bearer $token" \
  -d "{\"id\":$user_id,\"bio\":\"smoke\"}" >/dev/null
sleep 4
logs="$(curl -fsS "$BASE/api/user/logs" -H "Authorization: Bearer $token")"
python3 -c "import json,sys; rows=json.load(sys.stdin)['data']; assert rows; assert rows[0]['createTime'].endswith('Z')" <<<"$logs"
printf 'instancescale-upload\n' > /tmp/instancescale-upload.txt
upload="$(curl -fsS -X POST "$BASE/api/file/upload" -H "Authorization: Bearer $token" -F "file=@/tmp/instancescale-upload.txt")"
python3 -c "import json,sys; assert json.load(sys.stdin)['code']=='OK'" <<<"$upload"
mismatch="$(curl -sS -o /tmp/instancescale-mismatch.json -w '%{http_code}' -X POST "$BASE/api/file/upload" \
  -H "Authorization: Bearer $token" -F "file=@/tmp/instancescale-upload.txt;type=application/javascript")"
test "$mismatch" = "400"
raw_upload_url="$(python3 -c "import json,sys; print(json.load(sys.stdin)['data']['url'])" <<<"$upload")"
anon_code="$(curl -sS -o /tmp/instancescale-anon-file -w '%{http_code}' "$raw_upload_url")"
test "$anon_code" != "200"
upload_url="$(python3 -c "import json,sys,urllib.parse; print(urllib.parse.quote(json.load(sys.stdin)['data']['url'], safe=''))" <<<"$upload")"
curl -fsS "$BASE/api/file/download?url=$upload_url" -H "Authorization: Bearer $token" >/dev/null
curl -fsS -X POST "$BASE/api/user/logout" -H "Authorization: Bearer $token" >/dev/null
code="$(curl -sS -o /tmp/instancescale-logout.json -w '%{http_code}' "$BASE/api/user/me" -H "Authorization: Bearer $token")"
test "$code" = "401"
echo "SMOKE OK orderId=$order_id2"
