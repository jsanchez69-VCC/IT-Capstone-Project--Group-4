#!/usr/bin/env bash
# Quick check of the API against a running backend. Each line prints PASS or FAIL.
# Needs the demo accounts, so start the app with the default or "memory" profile first:
#   mvn spring-boot:run -Dspring-boot.run.arguments=--spring.profiles.active=memory
#   bash api-tests.sh
# Safe to run more than once. Set BASE to test another address (default http://localhost:8081).

BASE=${BASE:-http://localhost:8081}
TMP=$(mktemp)
pass=0
fail=0

# api METHOD PATH TOKEN [JSON BODY]  ->  sets CODE (status) and BODY (response text)
api() {
  local m=$1 p=$2 t=$3 b=$4
  local args=(-s -D "$TMP.h" -o "$TMP" -w "%{http_code}" -X "$m" "$BASE$p")
  [ -n "$t" ] && args+=(-H "Authorization: Bearer $t")
  [ -n "$b" ] && args+=(-H "Content-Type: application/json" -d "$b")
  CODE=$(curl "${args[@]}")
  BODY=$(cat "$TMP")
}

# field 'python expression using d'  ->  prints a value from the last response (d = parsed JSON)
field() {
  echo "$BODY" | python3 -c "import sys,json; d=json.load(sys.stdin); print($1)" 2>/dev/null
}

# check NAME EXPECTED ACTUAL
check() {
  if [ "$2" == "$3" ]; then
    echo "PASS  $1"; pass=$((pass+1))
  else
    echo "FAIL  $1   (expected: $2, got: $3)"; fail=$((fail+1))
  fi
}

login() {
  for _ in 1 2 3 4 5 6 7 8 9 10; do
    api POST /api/auth/login "" "{\"username\":\"$1\",\"password\":\"$2\"}"
    [ "$CODE" == "200" ] && break
    sleep 1   # demo accounts can take a second to appear after startup
  done
  field "d['token']"
}
hdr() { grep -i "^$1:" "$TMP.h" | tr -d '\r' | awk '{print $2}'; }
ADMIN=$(login admin 'Admin123!'); IT=$(login it 'It123456!'); HR=$(login hr 'Hr123456!'); EMP=$(login employee 'Employee123!')
check "logins return tokens" "yes" "$([ -n "$ADMIN" ] && [ -n "$IT" ] && [ -n "$HR" ] && [ -n "$EMP" ] && echo yes || echo no)"
S=$RANDOM$RANDOM   # unique suffix so reruns don't clash
echo "--- v7 rules"
api POST /api/employees "$HR" "{\"fullName\":\"Al Future\",\"email\":\"al$S@x.com\",\"jobTitle\":\"Dev\",\"department\":\"IT\",\"startDate\":\"2030-01-01\"}"
AL=$(field "d['id']"); check "future start date -> UPCOMING" "UPCOMING" "$(field "d['status']")"
api POST /api/employees "$HR" "{\"fullName\":\"Bo Search$S\",\"email\":\"bo$S@x.com\",\"jobTitle\":\"QA\",\"department\":\"IT\"}"
BO=$(field "d['id']")
api GET "/api/employees?search=Search$S" "$HR"; check "employee search" "1" "$(field "len(d)")"
api POST /api/processes/start "$HR" "{\"employeeId\":$BO,\"type\":\"ONBOARDING\"}"; check "start onboarding" "200" "$CODE"
api POST /api/processes/start "$HR" "{\"employeeId\":$BO,\"type\":\"ONBOARDING\"}"; check "second unfinished onboarding -> 409" "409" "$CODE"
api DELETE "/api/employees/$BO" "$ADMIN"; check "delete employee with process -> 409" "409" "$CODE"
api POST /api/equipment "$IT" "{\"type\":\"Laptop\",\"serialNumber\":\"DUP-$S\"}"; EQ=$(field "d['id']")
api POST /api/equipment "$IT" "{\"type\":\"Laptop\",\"serialNumber\":\"DUP-$S\"}"; check "duplicate serial -> 409" "409" "$CODE"
api POST /api/auth/register "$ADMIN" "{\"username\":\"short$S\",\"email\":\"s$S@x.com\",\"password\":\"abc\",\"role\":\"EMPLOYEE\"}"; check "short password -> 400" "400" "$CODE"
api PATCH "/api/processes/tasks/999999" "$IT" '{"status":"BOGUS"}'; check "bad enum -> 400" "400" "$CODE"
api GET "/api/employees/abc" "$HR"; check "bad id format -> 400" "400" "$CODE"
api GET "/api/nope" "$ADMIN"; check "unknown url -> 404" "404" "$CODE"
api DELETE "/api/dashboard/summary" "$ADMIN"; check "wrong method -> 405" "405" "$CODE"
echo "--- link user"
api POST /api/auth/register "$ADMIN" "{\"username\":\"bo$S\",\"email\":\"other$S@x.com\",\"password\":\"Password1!\",\"role\":\"EMPLOYEE\"}"; UID_=$(field "d['id']")
api POST "/api/employees/$BO/link-user" "$HR" "{\"userId\":$UID_}"; check "HR cannot link user (403)" "403" "$CODE"
api POST "/api/employees/$BO/link-user" "$ADMIN" "{\"userId\":$UID_}"; check "admin links user" "200" "$CODE"
BOT=$(login bo$S 'Password1!'); api GET /api/me/employee "$BOT"; check "linked account sees own record" "$BO" "$(field "d['id']")"
api DELETE "/api/employees/$BO/link-user" "$ADMIN"; check "unlink" "200" "$CODE"
api GET /api/me/employee "$BOT"; check "unlinked account -> 400" "400" "$CODE"
echo "--- tickets + notifications"
api POST /api/tickets "$EMP" "{\"title\":\"Printer$S\"}"; TK=$(field "d['id']")
api PATCH "/api/tickets/$TK" "$IT" '{"status":"PENDING"}'; check "ticket PENDING status" "PENDING" "$(field "d['status']")"
api GET "/api/tickets?search=Printer$S" "$IT"; check "ticket search" "1" "$(field "len(d)")"
api GET "/api/notifications?unread=true" "$IT"; check "IT got a notice" "yes" "$(field "'yes' if any('Printer$S' in json.dumps(n) for n in d) else 'no'")"
N1=$(field "d[0]['id']")
api PATCH "/api/notifications/$N1/read" "$IT"; check "mark one read" "200" "$CODE"
api PATCH "/api/notifications/read-all" "$IT"; check "mark all read" "200" "$CODE"
api GET "/api/notifications?unread=true" "$IT"; check "no unread left" "0" "$(field "len(d)")"
api GET /api/notifications "$EMP"; check "employee notifications blocked/empty" "yes" "$([ "$CODE" == 403 ] || [ "$(field "len(d)")" == 0 ] && echo yes || echo no)"
echo "--- activity + dashboard"
api GET "/api/activity?limit=5" "$ADMIN"; check "admin activity log" "200/5" "$CODE/$(field "len(d)")"
api GET "/api/activity" "$HR"; check "HR cannot see activity (403)" "403" "$CODE"
api GET /api/dashboard/summary "$HR"; check "dashboard has upcomingEmployees" "yes" "$(echo "$BODY" | grep -q upcomingEmployees && echo yes || echo no)"
echo "--- v8 paging"
api GET "/api/employees" "$HR"; ALL=$(field "len(d)")
api GET "/api/employees?page=0&size=2" "$HR"; check "page size 2" "2" "$(field "len(d)")"
check "X-Total-Count header" "$ALL" "$(hdr X-Total-Count)"
check "X-Total-Pages header" "$(( (ALL+1)/2 ))" "$(hdr X-Total-Pages)"
api GET "/api/employees?page=-1" "$HR"; check "negative page -> 400" "400" "$CODE"
api GET "/api/employees?size=500" "$HR"; check "size 500 -> 400" "400" "$CODE"
for p in processes equipment tickets notifications; do api GET "/api/$p?page=0&size=1" "$ADMIN"; check "paging on $p" "200" "$CODE$( [ -n "$(hdr X-Total-Count)" ] || echo -nohdr)"; done
echo "--- v8 equipment history"
api POST /api/equipment/issue "$IT" "{\"equipmentId\":$EQ,\"employeeId\":$BO}"
api POST "/api/equipment/$EQ/return" "$IT" '{"condition":"GOOD"}'
api GET "/api/equipment/$EQ/history" "$IT"; check "item history has add+issue+return" "3" "$(field "len(d)")"
api GET "/api/equipment/history/employee/$BO" "$HR"; check "employee history has issue+return" "2" "$(field "len(d)")"
api GET "/api/equipment/$EQ/history" "$EMP"; check "employee cannot see history (403)" "403" "$CODE"
echo "--- passwords and disabled accounts"
api POST /api/auth/register "$ADMIN" "{\"username\":\"pw$S\",\"email\":\"pw$S@x.com\",\"password\":\"OldPass-123\",\"role\":\"EMPLOYEE\"}"; PWID=$(field "d['id']")
PWT=$(login pw$S 'OldPass-123'); PWT2=$(login pw$S 'OldPass-123')
api PUT /api/auth/password "$PWT" '{"currentPassword":"wrong-pass","newPassword":"NewPass-123"}'; check "wrong current password -> 400" "400" "$CODE"
api PUT /api/auth/password "$PWT" '{"currentPassword":"OldPass-123","newPassword":"NewPass-123"}'; check "change own password" "200" "$CODE"
api GET /api/auth/me "$PWT"; check "this login keeps working" "200" "$CODE"
api GET /api/auth/me "$PWT2"; check "other logins ended" "401" "$CODE"
api POST /api/auth/login "" "{\"username\":\"pw$S\",\"password\":\"NewPass-123\"}"; check "login with new password" "200" "$CODE"
api POST "/api/users/$PWID/reset-password" "$HR" '{"newPassword":"Reset-1234"}'; check "HR cannot reset passwords (403)" "403" "$CODE"
api POST "/api/users/$PWID/reset-password" "$ADMIN" '{"newPassword":"Reset-1234"}'; check "admin resets password" "200" "$CODE"
PWT=$(login pw$S 'Reset-1234')
api POST "/api/users/$PWID/disable" "$ADMIN"; check "admin disables account" "200/False" "$CODE/$(field "d['enabled']")"
api GET /api/auth/me "$PWT"; check "disabled account logged out" "401" "$CODE"
api POST /api/auth/login "" "{\"username\":\"pw$S\",\"password\":\"Reset-1234\"}"; check "disabled account cannot log in" "401" "$CODE"
api POST "/api/users/$PWID/enable" "$ADMIN"; check "admin enables account" "True" "$(field "d['enabled']")"
api GET /api/users "$IT"; check "only admin lists accounts (403)" "403" "$CODE"
api POST /api/auth/register "$ADMIN" "{\"username\":\"leave$S\",\"email\":\"leave$S@x.com\",\"password\":\"Leaver-123\",\"role\":\"EMPLOYEE\"}"
api POST /api/employees "$HR" "{\"fullName\":\"Leaver $S\",\"email\":\"leave$S@x.com\",\"jobTitle\":\"A\",\"department\":\"B\"}"; LV=$(field "d['id']")
LVT=$(login leave$S 'Leaver-123')
api POST /api/processes/start "$HR" "{\"employeeId\":$LV,\"type\":\"OFFBOARDING\"}"
RA=$(field "[t['id'] for t in d['tasks'] if t['description']=='Remove system access'][0]")
api PATCH "/api/processes/tasks/$RA" "$IT" '{"status":"DONE"}'
api GET /api/auth/me "$LVT"; check "offboarding 'Remove system access' logs them out" "401" "$CODE"
api POST /api/auth/login "" "{\"username\":\"leave$S\",\"password\":\"Leaver-123\"}"; check "offboarded employee cannot log in" "401" "$CODE"
echo "--- logout"
api POST /api/auth/logout "$BOT"; api GET /api/auth/me "$BOT"; check "token dead after logout" "401" "$CODE"
echo; echo "Passed: $pass   Failed: $fail"
rm -f "$TMP" "$TMP.h"
[ "$fail" == 0 ]
