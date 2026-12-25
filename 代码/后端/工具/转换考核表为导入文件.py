# -*- coding: utf-8 -*-
"""
把竞赛原始考核表转换成「乡镇负责人计提测算系统」可导入的目标 / 完成值文件。

背景：
    原始《1、网格月度绩效统一考核（12月）1217.xlsx》共 12 个 Sheet，其中前 10 个是
    「分类 / 指标 / 分值 / 考核办法 / 得分规则」的考核模板说明，不含可导入的数值；
    只有「进展」与「Sheet3」两张数据表含 11 个乡镇网格的「目标 / 完成」成对列。
    系统 ExcelImportService 只读第一个 Sheet，且要求表头含
    「分公司/乡镇/单位」+「目标值/完成值/目标/完成」(+可选「期间」)，
    因此原始表直接拖入必然报「表头识别失败」。

本脚本抽取指定指标的「目标 / 完成」两列，生成两种粒度的导入文件：
    A 乡镇口径：11 行，用「网格名称」作为「乡镇」列 —— 贴合乡镇负责人计提考题；
    B 分公司口径：按「分公司」聚合 1 行 —— 贴合系统三角色权限与封顶演示。

用法：
    python 转换考核表为导入文件.py [源xlsx] [输出目录] [--metric 指标名]
    不带参数时使用默认路径与默认指标「客户新增20」。

注意：原始指标是业务量（户/笔），系统规则引擎把数值按「万元」作为计提基数，
      因此这里是演示用的口径映射，不代表真实财务计提金额。

数据安全：本脚本输出含真实网格名与真实业务量，仅用于本地测试，
      默认写到「本地生成_不入库/」（已在 .gitignore 中排除），严禁提交到公开仓库。
      可对外公开的脱敏样例请用同目录的「生成脱敏样例.py」生成。
"""
import os
import sys
import argparse
from collections import defaultdict

import openpyxl
from openpyxl.styles import Font, Alignment, PatternFill

DEFAULT_SRC = r"D:/ContestSubmit/AI开发技能比武竞赛考题/1、网格月度绩效统一考核（12月）1217.xlsx"
DEFAULT_OUT = r"D:/ContestSubmit/Q2/本地生成_不入库"
PERIOD = "2026-12"  # 12 月考核；规则版本 2026-01~2026-12 生效

# 指标名 -> (Sheet 名, 目标列, 完成列, 名称列, 分公司列)
# 列号均为 1-based，对应 openpyxl 读到的原始行元组索引 + 1
METRICS = {
    "客户新增20": ("Sheet3", 11, 12, 2, None),
    "算力产品10": ("Sheet3", 5, 6, 2, None),
    "满卡满融15": ("Sheet3", 18, 19, 2, None),
    "宽带净增15": ("Sheet3", 22, 23, 2, None),
    "融合发展5_Sheet3": ("Sheet3", 32, 33, 2, None),
    "销售净收": ("进展", 9, 10, 3, 1),
    "移动有效客户": ("进展", 15, 16, 3, 1),
    "宽带发展20": ("进展", 21, 22, 3, 1),
    "FTTR10": ("进展", 27, 28, 3, 1),
    "融合发展5": ("进展", 36, 37, 3, 1),
    "权益10": ("进展", 42, 43, 3, 1),
    "专线净增": ("进展", 50, 51, 3, 1),
    "企宽净增": ("进展", 54, 55, 3, 1),
    "商客价值套餐": ("进展", 58, 59, 3, 1),
    "装维随销": ("进展", 62, 63, 3, 1),
    "异网主卡": ("进展", 66, 67, 3, 1),
}

# 「进展」Sheet 的分公司映射：Sheet3 无分公司列，用网格代码归属（原始表全部属滑县）
BRANCH_OF_GRID = "滑县"


def num(v):
    """把单元格转成可写入的数值；空/文本返回 None。"""
    if v is None or v == "" or v == "-":
        return None
    if isinstance(v, (int, float)):
        return v
    try:
        return float(str(v).replace(",", "").strip())
    except ValueError:
        return None


def extract(src, metric):
    sheet_name, t_col, a_col, name_col, branch_col = METRICS[metric]
    wb = openpyxl.load_workbook(src, data_only=True, read_only=True)
    ws = wb[sheet_name]
    rows = list(ws.iter_rows(values_only=True))

    # Sheet3 数据从第 4 行（索引 3）起，共 11 个网格，之后是合计/其它区块
    # 「进展」数据从第 5 行（索引 4）起，末行为合计
    start = 3 if sheet_name == "Sheet3" else 4
    towns = []
    seen = set()
    for r in rows[start:]:
        name = r[name_col - 1] if name_col - 1 < len(r) else None
        # 主数据区连续排列，遇到合计/空行即结束；避免串入 Sheet3 下方
        # 「政企主动进攻」等第二个数据区块造成重复行与脏数值
        if not name or str(name).strip() in ("合计", "网格名称", ""):
            break
        name = str(name).strip()
        if name in seen:
            break
        seen.add(name)
        t = num(r[t_col - 1]) if t_col - 1 < len(r) else None
        a = num(r[a_col - 1]) if a_col - 1 < len(r) else None
        if t is None or a is None:
            continue
        branch = (str(r[branch_col - 1]).strip()
                  if branch_col and branch_col - 1 < len(r) and r[branch_col - 1]
                  else BRANCH_OF_GRID)
        towns.append({"org": str(name).strip(), "branch": branch,
                      "target": int(t) if float(t).is_integer() else t,
                      "actual": int(a) if float(a).is_integer() else a})
    return sheet_name, towns


def write_xlsx(path, header, rows):
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "Sheet1"  # 系统只读第一个 Sheet
    head_fill = PatternFill("solid", fgColor="DDEBF7")
    for c, h in enumerate(header, 1):
        cell = ws.cell(row=1, column=c, value=h)
        cell.font = Font(bold=True)
        cell.fill = head_fill
        cell.alignment = Alignment(horizontal="center")
    for r, row in enumerate(rows, 2):
        for c, v in enumerate(row, 1):
            ws.cell(row=r, column=c, value=v)
    for c, w in enumerate([22, 16, 14], 1):
        ws.column_dimensions[chr(64 + c)].width = w
    wb.save(path)
    print("  生成 %-58s %2d 行" % (os.path.basename(path), len(rows)))


def main():
    ap = argparse.ArgumentParser(description="考核表 -> 计提系统导入文件")
    ap.add_argument("src", nargs="?", default=DEFAULT_SRC)
    ap.add_argument("out", nargs="?", default=DEFAULT_OUT)
    ap.add_argument("--metric", default="客户新增20", choices=sorted(METRICS.keys()))
    ap.add_argument("--period", default=PERIOD)
    args = ap.parse_args()

    if not os.path.isfile(args.src):
        print("源文件不存在：%s" % args.src)
        return 1
    os.makedirs(args.out, exist_ok=True)

    sheet, towns = extract(args.src, args.metric)
    if not towns:
        print("未抽取到有效数据行，请检查指标列配置")
        return 1
    print("指标：%s（来源 Sheet「%s」），抽取 %d 个乡镇网格，期间 %s"
          % (args.metric, sheet, len(towns), args.period))

    # A 乡镇口径：一行一个乡镇
    write_xlsx(os.path.join(args.out, "考核表_目标导入_乡镇口径.xlsx"),
               ["乡镇", "目标值", "期间"],
               [[t["org"], t["target"], args.period] for t in towns])
    write_xlsx(os.path.join(args.out, "考核表_完成值导入_乡镇口径.xlsx"),
               ["乡镇", "完成值", "期间"],
               [[t["org"], t["actual"], args.period] for t in towns])

    # B 分公司口径：按分公司求和
    agg = defaultdict(lambda: [0, 0])
    for t in towns:
        agg[t["branch"]][0] += t["target"]
        agg[t["branch"]][1] += t["actual"]
    branches = sorted(agg.items())
    write_xlsx(os.path.join(args.out, "考核表_目标导入_分公司口径.xlsx"),
               ["分公司", "目标值", "期间"],
               [[b, v[0], args.period] for b, v in branches])
    write_xlsx(os.path.join(args.out, "考核表_完成值导入_分公司口径.xlsx"),
               ["分公司", "完成值", "期间"],
               [[b, v[1], args.period] for b, v in branches])

    print("\n合计：目标 %s，完成 %s" %
          (sum(t["target"] for t in towns), sum(t["actual"] for t in towns)))
    print("提示：目标文件用 admin/branch1 导入，完成值文件用 city 导入；")
    print("      乡镇口径请用 admin 导目标（branch1 会判定越权），分公司口径可用 branch1。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
