# -*- coding: utf-8 -*-
"""
生成可对外公开的脱敏导入样例（自包含、可复现，不读取任何原始考核表）。

数据安全约定：
  - 乡镇名全部虚构（演示乡镇A~K），不含真实网格名、真实人员编号；
    分公司名沿用 sql/init.sql 中预设的公开单位名字典「滑县」，便于 branch1 演示权限链路；
  - 数值为人工设定的演示值，不是竞赛原始考核表中的任何真实业务量；
  - 期间 2026-12 落在规则生效期内，用于演示拖入导入 → 自动测算 → 看板图表全流程。

运行：python 生成脱敏样例.py
输出：代码/后端/样例数据/样例_考核表_*.xlsx（.gitignore 仅放行「样例_」前缀）
"""
import os
import sys

try:
    from openpyxl import Workbook
except ImportError:
    print("需要 openpyxl：pip install openpyxl")
    sys.exit(1)

OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "样例数据")
OUT_DIR = os.path.abspath(OUT_DIR)
PERIOD = "2026-12"

# 11 组虚构演示数据：目标 / 完成（人为设定，与真实考核表无对应关系）
# 达成率覆盖 <60%（触发否决）、60%~100%、>100%（触发阶梯超额累进）三种区间
DEMO = [
    ("演示乡镇A", 420, 258),
    ("演示乡镇B", 570, 349),
    ("演示乡镇C", 380, 187),
    ("演示乡镇D", 510, 522),
    ("演示乡镇E", 460, 301),
    ("演示乡镇F", 630, 407),
    ("演示乡镇G", 395, 412),
    ("演示乡镇H", 540, 268),
    ("演示乡镇I", 480, 505),
    ("演示乡镇J", 610, 388),
    ("演示乡镇K", 445, 231),
]
BRANCH = "滑县"  # 预设公开单位名字典，非真实业务数据


def write(path, header, rows):
    wb = Workbook()
    ws = wb.active
    ws.title = "导入数据"
    ws.append(header)
    for r in rows:
        ws.append(list(r))
    wb.save(path)
    print("生成 %-52s %2d 行" % (os.path.basename(path), len(rows)))


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    write(os.path.join(OUT_DIR, "样例_考核表_目标导入_乡镇口径.xlsx"),
          ["乡镇", "目标值", "期间"],
          [(n, t, PERIOD) for n, t, _ in DEMO])
    write(os.path.join(OUT_DIR, "样例_考核表_完成值导入_乡镇口径.xlsx"),
          ["乡镇", "完成值", "期间"],
          [(n, a, PERIOD) for n, _, a in DEMO])
    t_sum = sum(t for _, t, _ in DEMO)
    a_sum = sum(a for _, _, a in DEMO)
    write(os.path.join(OUT_DIR, "样例_考核表_目标导入_分公司口径.xlsx"),
          ["分公司", "目标值", "期间"], [(BRANCH, t_sum, PERIOD)])
    write(os.path.join(OUT_DIR, "样例_考核表_完成值导入_分公司口径.xlsx"),
          ["分公司", "完成值", "期间"], [(BRANCH, a_sum, PERIOD)])
    print("\n脱敏口径：%d 个虚构乡镇，目标合计 %d / 完成合计 %d，达成率 %.2f%%"
          % (len(DEMO), t_sum, a_sum, a_sum * 100.0 / t_sum))
    print("导入分工：乡镇口径目标用 admin、完成值用 city；分公司口径目标用 branch1、完成值用 city。")
    print("说明：本脚本不读取原始考核表；真实数据版由 转换考核表为导入文件.py 本地生成且不入库。")


if __name__ == "__main__":
    main()
