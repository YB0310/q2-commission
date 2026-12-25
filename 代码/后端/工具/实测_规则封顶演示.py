# -*- coding: utf-8 -*-
"""验证：新增封顶规则版本 → 重算即生效（CAP）→ 停用恢复原规则。"""
import json
import urllib.request
import urllib.error

BASE = "http://127.0.0.1:8081"


def call(path, body=None, token=None, method=None):
    data = json.dumps(body).encode() if isinstance(body, (dict, list)) else body
    req = urllib.request.Request(BASE + path, data=data,
                                 method=method or ("POST" if data is not None else "GET"))
    if isinstance(body, (dict, list)):
        req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("X-Token", token)
    try:
        r = urllib.request.urlopen(req, timeout=30)
        return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8", "replace"))


def login(user):
    return call("/api/auth/login", {"username": user, "password": "123456"})[1]["data"]["token"]


def recalc(token):
    s, d = call("/api/data/recalculate", {"period": "2026-12"}, token)
    return s, d.get("data", {}).get("recalculated")


def snapshot(token):
    s, d = call("/api/data/results?period=2026-12", token=token)
    rows = d.get("data", [])
    from collections import Counter
    return Counter(r["adjust_flag"] for r in rows), [
        (r["org_name"], r["final_commission"], r["adjust_flag"])
        for r in rows if r["adjust_flag"] == "CAP"][:4]


admin, city = login("admin"), login("city")
print("原规则:", [(r["id"], r["version_name"], r["cap_amount"], r["enabled"])
                 for r in call("/api/admin/rules", token=admin)[1]["data"]])
print("重算前:", snapshot(city))

new_rule = {
    "versionName": "2026-12封顶演示v2", "effectiveFrom": "2026-12", "effectiveTo": "2026-12",
    "calcMode": "EXCESS", "capAmount": 100000, "floorAmount": 0, "vetoRate": 0.6,
    "remark": "考核表数据测试：封顶10万元演示，验证后停用",
    "ladders": [
        {"lowerBound": 0, "upperBound": 80, "rate": 0},
        {"lowerBound": 80, "upperBound": 100, "rate": 0.02},
        {"lowerBound": 100, "upperBound": 120, "rate": 0.035},
        {"lowerBound": 120, "upperBound": 999999, "rate": 0.05},
    ],
}
s, d = call("/api/admin/rules", new_rule, admin)
print("新增规则:", s, d.get("message"), d.get("data"))
rid = d["data"]["ruleId"]
print("重算:", recalc(admin))
print("重算后(应出现 CAP):", snapshot(city))

s, d = call("/api/admin/rules/%s/toggle" % rid, {}, admin)
print("停用新规则:", s, d.get("message"))
print("恢复重算:", recalc(admin))
print("恢复后:", snapshot(city))
