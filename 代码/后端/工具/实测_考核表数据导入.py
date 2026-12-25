# -*- coding: utf-8 -*-
"""用真实考核表转换出的导入文件，端到端实测 Q2 计提系统。"""
import json
import uuid
import urllib.request
import urllib.error

BASE = "http://127.0.0.1:8081"
DIR = "D:/ContestSubmit/Q2/代码/后端/样例数据/"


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
        try:
            return e.code, json.loads(e.read().decode("utf-8", "replace"))
        except Exception:
            return e.code, {}


def login(user, pwd="123456"):
    s, d = call("/api/auth/login", {"username": user, "password": pwd})
    assert s == 200 and d.get("code") == 0, (user, s, d)
    return d["data"]["token"]


def upload(path, filename, import_type, token, period="2026-12"):
    raw = open(path, "rb").read()
    b = "----wb" + uuid.uuid4().hex
    head = ("--%s\r\nContent-Disposition: form-data; name=\"file\"; filename=\"%s\"\r\n"
            "Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet\r\n\r\n"
            % (b, filename)).encode("utf-8")
    tail = ("\r\n--%s\r\nContent-Disposition: form-data; name=\"importType\"\r\n\r\n%s\r\n"
            "--%s\r\nContent-Disposition: form-data; name=\"period\"\r\n\r\n%s\r\n"
            "--%s--\r\n" % (b, import_type, b, period, b)).encode("utf-8")
    req = urllib.request.Request(BASE + "/api/data/import/upload", data=head + raw + tail,
                                 method="POST")
    req.add_header("X-Token", token)
    req.add_header("Content-Type", "multipart/form-data; boundary=" + b)
    try:
        r = urllib.request.urlopen(req, timeout=60)
        return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8", "replace"))


def show_results(token, tag):
    s, d = call("/api/data/results?period=2026-12", token=token)
    rows = d.get("data", []) if isinstance(d.get("data"), list) else []
    print("\n---- %s：计提结果 %d 条 ----" % (tag, len(rows)))
    print("%-16s %9s %9s %9s %12s %-8s" % ("单位", "目标", "完成", "达成率", "最终计提(元)", "标记"))
    for r in rows:
        print("%-16s %9s %9s %8.2f%% %12s %-8s" % (
            r["org_name"], r["target_value"], r["actual_value"],
            float(r["achieve_rate"]) * 100, r["final_commission"], r["adjust_flag"]))
    return rows


def main():
    admin, city, branch = login("admin"), login("city"), login("branch1")
    print("三角色登录 OK")

    print("\n======== A. 乡镇口径（11 个乡镇网格） ========")
    s, d = upload(DIR + "考核表_目标导入_乡镇口径.xlsx", "考核表_目标导入_乡镇口径.xlsx", "TARGET", admin)
    print("目标导入(admin)  HTTP", s, "code", d.get("code"), d.get("message"),
          "| 成功", d.get("data", {}).get("successCount"), "失败", d.get("data", {}).get("failCount"),
          "重算", d.get("data", {}).get("recalculated"), "批次", d.get("data", {}).get("batchNo"))
    assert d.get("code") == 0, d
    s, d = upload(DIR + "考核表_完成值导入_乡镇口径.xlsx", "考核表_完成值导入_乡镇口径.xlsx", "ACTUAL", city)
    print("完成值导入(city) HTTP", s, "code", d.get("code"), d.get("message"),
          "| 成功", d.get("data", {}).get("successCount"), "失败", d.get("data", {}).get("failCount"),
          "重算", d.get("data", {}).get("recalculated"), "批次", d.get("data", {}).get("batchNo"))
    assert d.get("code") == 0, d
    rows = show_results(city, "city 视角")
    assert len(rows) == 11, "期望 11 条计提结果，实际 %d" % len(rows)

    print("\n-- 权限验证：branch1(滑县) 查结果应只见本单位 --")
    s, d2 = call("/api/data/results?period=2026-12", token=branch)
    print("branch1 results:", s, "条数", len(d2.get("data", [])), d2.get("data", []))

    print("\n-- 越权验证：branch1 尝试导入乡镇目标 --")
    s, d3 = upload(DIR + "考核表_目标导入_乡镇口径.xlsx", "x.xlsx", "TARGET", branch)
    dd = d3.get("data", {}) or {}
    print("HTTP", s, "code", d3.get("code"), "成功", dd.get("successCount"),
          "失败", dd.get("failCount"), "异常行", dd.get("errorRows"))

    print("\n======== B. 分公司口径（滑县聚合，演示封顶） ========")
    s, d = upload(DIR + "考核表_目标导入_分公司口径.xlsx", "考核表_目标导入_分公司口径.xlsx", "TARGET", branch)
    print("目标导入(branch1) HTTP", s, "code", d.get("code"),
          "| 成功", d.get("data", {}).get("successCount"), "失败", d.get("data", {}).get("failCount"))
    s, d = upload(DIR + "考核表_完成值导入_分公司口径.xlsx", "考核表_完成值导入_分公司口径.xlsx", "ACTUAL", city)
    print("完成值导入(city) HTTP", s, "code", d.get("code"),
          "| 成功", d.get("data", {}).get("successCount"), "重算", d.get("data", {}).get("recalculated"))
    s, d = call("/api/data/results?period=2026-12&org=%E6%BB%91%E5%8E%BF", token=city)
    print("滑县计提结果:", json.dumps(d.get("data", []), ensure_ascii=False, indent=2)[:900])

    print("\n======== 数据回读核对 ========")
    for p in ["/api/data/targets", "/api/data/actuals", "/api/data/batches"]:
        s, d = call(p, token=city)
        arr = d.get("data", [])
        print(p, "HTTP", s, "条数", len(arr) if isinstance(arr, list) else arr)
    print("\n全部实测完成")


if __name__ == "__main__":
    main()
