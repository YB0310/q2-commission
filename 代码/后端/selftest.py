# -*- coding: utf-8 -*-
"""Q2 端到端自检：登录、权限越权拦截、拖入预览、确认导入、自动测算、规则配置化重算。"""
import os
import pandas as pd
import requests

BASE = "http://127.0.0.1:8081"
SAMPLE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "样例数据")
os.makedirs(SAMPLE, exist_ok=True)


def login(u):
    r = requests.post(BASE + "/api/auth/login", json={"username": u, "password": "123456"}, timeout=10).json()
    assert r["code"] == 0, r
    return {"X-Token": r["data"]["token"]}


def main():
    # 生成脱敏样例文件
    target_file = os.path.join(SAMPLE, "样例_目标导入_滑县.xlsx")
    target_denied = os.path.join(SAMPLE, "样例_目标导入_越权示例.xlsx")
    actual_file = os.path.join(SAMPLE, "样例_完成值导入.xlsx")
    pd.DataFrame({"分公司": ["滑县"], "目标值": [100], "期间": ["2026-08"]}).to_excel(target_file, index=False)
    pd.DataFrame({"分公司": ["滑县", "汤阴"], "目标值": [100, 120], "期间": ["2026-08"] * 2}).to_excel(target_denied, index=False)
    pd.DataFrame({"分公司": ["滑县", "汤阴", "林州"], "完成值": [115, 50, 130], "期间": ["2026-08"] * 3}).to_excel(actual_file, index=False)

    branch, city, admin = login("branch1"), login("city"), login("admin")
    print("[1] 三角色登录 OK")

    r = requests.get(BASE + "/api/data/results", timeout=10)
    assert r.status_code == 401, r.status_code
    print("[2] 未登录拦截 401 OK")

    r = requests.post(BASE + "/api/data/import/confirm", headers=branch,
                      json={"importType": "ACTUAL", "fileName": "x.xlsx", "defaultPeriod": "2026-08", "rows": []}, timeout=10)
    assert r.status_code == 403, (r.status_code, r.text)
    print("[3] 分公司用户越权导入完成值拦截 403 OK")

    r = requests.post(BASE + "/api/admin/rules", headers=city, json={}, timeout=10)
    assert r.status_code == 403, (r.status_code, r.text)
    print("[4] 市公司管理员越权改规则拦截 403 OK")

    # 分公司用户拖入含其他单位的目标文件 → 越权行被标记
    with open(target_denied, "rb") as f:
        pd_res = requests.post(BASE + "/api/data/import/preview", headers=branch,
                               data={"importType": "TARGET", "period": "2026-08"},
                               files={"file": ("样例_目标导入_越权示例.xlsx", f)}, timeout=20).json()
    assert pd_res["data"]["errorRows"] == 1, pd_res
    print("[5a] 分公司用户跨单位目标行越权校验 OK")

    # 分公司用户拖入本单位目标文件并预览
    with open(target_file, "rb") as f:
        p = requests.post(BASE + "/api/data/import/preview", headers=branch,
                          data={"importType": "TARGET", "period": "2026-08"},
                          files={"file": ("样例_目标导入_滑县.xlsx", f)}, timeout=20).json()
    assert p["code"] == 0 and p["data"]["errorRows"] == 0, p
    print("[5b] 目标拖入预览 OK，字段映射:", p["data"]["headerMapping"])

    c = requests.post(BASE + "/api/data/import/confirm", headers=branch,
                      json={"importType": "TARGET", "fileName": p["data"]["fileName"],
                            "defaultPeriod": p["data"]["defaultPeriod"], "rows": p["data"]["rows"]}, timeout=30).json()
    assert c["code"] == 0, c
    print("[6] 目标确认导入 + 自动测算 OK:", c["data"])

    # 市公司管理员拖入完成值
    with open(actual_file, "rb") as f:
        p2 = requests.post(BASE + "/api/data/import/preview", headers=city,
                           data={"importType": "ACTUAL", "period": "2026-08"},
                           files={"file": ("样例_完成值导入.xlsx", f)}, timeout=20).json()
    assert p2["code"] == 0 and p2["data"]["errorRows"] == 0, p2
    c2 = requests.post(BASE + "/api/data/import/confirm", headers=city,
                       json={"importType": "ACTUAL", "fileName": p2["data"]["fileName"],
                             "defaultPeriod": p2["data"]["defaultPeriod"], "rows": p2["data"]["rows"]}, timeout=30).json()
    assert c2["code"] == 0, c2
    print("[7] 完成值拖入导入 + 自动测算 OK:", c2["data"])

    res = requests.get(BASE + "/api/data/results?period=2026-08", headers=city, timeout=10).json()["data"]
    print("[8] 计提结果（含阶梯/封顶/否决项）:")
    for row in res:
        print(f"   {row['org_name']}: 目标{row['target_value']} 完成{row['actual_value']} "
              f"达成率{row['achieve_rate']} 阶梯{row['raw_commission']} 最终{row['final_commission']} 标记{row['adjust_flag']}")

    # 规则配置化：新增更严规则后重算即生效
    rule = {
        "versionName": "2026自测规则v2", "effectiveFrom": "2026-01", "effectiveTo": "2026-12",
        "calcMode": "EXCESS", "capAmount": 100000, "floorAmount": 0, "vetoRate": 0.6,
        "ladders": [{"lowerBound": 0, "upperBound": 100, "rate": 0},
                    {"lowerBound": 100, "upperBound": 999999, "rate": 0.08}]
    }
    rr = requests.post(BASE + "/api/admin/rules", headers=admin, json=rule, timeout=10).json()
    assert rr["code"] == 0, rr
    rc = requests.post(BASE + "/api/data/recalculate", headers=admin, json={"period": "2026-08"}, timeout=20).json()
    assert rc["code"] == 0, rc
    res2 = requests.get(BASE + "/api/data/results?period=2026-08", headers=admin, timeout=10).json()["data"]
    print("[9] 新增规则版本并重算生效 OK:", rc["data"], "最终计提:", [x["final_commission"] for x in res2])
    logs = requests.get(BASE + "/api/admin/logs", headers=admin, timeout=10).json()["data"]
    print("[10] 操作日志条数:", len(logs), "越权记录:", sum(1 for x in logs if x["result"] == "DENIED"))

    # 恢复默认规则 v1，避免自测规则影响现场演示
    requests.post(BASE + f"/api/admin/rules/{rr['data']['ruleId']}/toggle", headers=admin, timeout=10)
    requests.post(BASE + "/api/data/recalculate", headers=admin, json={"period": "2026-08"}, timeout=20)
    print("[11] 已恢复默认规则 v1 并重算")


if __name__ == "__main__":
    main()
