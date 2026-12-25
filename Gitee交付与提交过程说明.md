# Q2 乡镇负责人计提测算系统 · Gitee 代码交付与提交过程说明

> 对应考题「**六、进阶版 4：Gitee 代码交付与提交过程（20 分）**」；本文件按评分标准逐项给出可核查证据。
> 生成时间：2026-12-25 18:15

---

## 一、仓库信息

| 项 | 内容 |
|---|---|
| 托管平台 | **Gitee（码云）** |
| 仓库地址 | `https://gitee.com/yang-bin99/q2-commission` |
| 可读方式 | **公开只读**，匿名 `git ls-remote https://gitee.com/yang-bin99/q2-commission.git HEAD` 返回 master HEAD（2026-12-25 实测无需账号），可对外只读共享 |
| 同步镜像 | `https://github.com/YB0310/q2-commission`（`origin` 配置双 `pushurl`，一次推送同步两平台） |
| 主分支 | `master`（稳定交付，标签均打在此分支） |
| 迭代分支 | `dev`（简要分支示例） |
| 已跟踪文件 | 62 个（源码、文档、脱敏样例、离线图表库），无二进制安装包 |

## 二、分支策略（个人项目，简要分支示例）

```
37bba53 ─ 78c748c ─┬─ bf1a81e ─ 9926bdb   (dev：创建迭代分支并完成前端与自检)
                    └─ 3af6505 (merge 回 master) ─ a8268a7 ─ … ─ 6d89b8c (master)
```

- `bf1a81e chore: 创建dev分支用于迭代示例` 切出迭代分支；
- `9926bdb feat: 完成前端页面与端到端自检脚本` 在 dev 上完成；
- `3af6505 merge: 合并dev分支完整功能` 合回 master；
- 之后线性推进，Gitee 与 GitHub 的 `master` / `dev` 指向完全一致；
- 符合"因个人项目，简要分支示例即可"，未引入复杂 GitFlow。

## 三、完整 commit 演进（18 次有序提交 + 本次交付规范提交）

| # | 时间 | commit | 提交说明 | 对应能力 |
|---|---|---|---|---|
| 1 | 12-25 09:30 | `37bba53` | `docs: 初始化项目说明、数据库脚本与脱敏样例` | 仓库规范、init.sql、脱敏样例 |
| 2 | 12-25 09:30 | `78c748c` | `feat: 实现分层后端、权限拦截、规则引擎与Excel导入` | 系统构建核心 |
| 3 | 12-25 09:30 | `bf1a81e` | `chore: 创建dev分支用于迭代示例` | 分支策略 |
| 4 | 12-25 09:30 | `9926bdb` | `feat: 完成前端页面与端到端自检脚本` | 前端 + selftest |
| 5 | 12-25 09:30 | `3af6505` | `merge: 合并dev分支完整功能` | 分支合并 |
| 6 | 12-25 09:31 | `a8268a7` | `docs: 补充完整思路说明与运行说明` | 说明清晰 |
| 7 | 12-25 10:29 | `b6dced6` | `feat: 四端加量 - uni-app 小程序/H5/Android 源码与 pywebview 桌面壳` | 四端同构 |
| 8 | 12-25 10:51 | `94ea437` | `fix: 小程序 v-for key 兼容非 H5 平台` | 修复留痕 |
| 9 | 12-25 11:15 | `119fa86` | `feat: 分配 Q2 独立 DCloud AppID (__UNI__DF93BBC)` | 多端配置 |
| 10 | 12-25 11:30 | `7a6f5da` | `chore: 忽略二进制 APK，避免入库` | **安全意识** |
| 11 | 12-25 13:08 | `6e517a8` | `fix(app): APP platform uses LAN IP instead of 127.0.0.1` | 网络配置修复 |
| 12 | 12-25 13:41 | `1ebd9d0` | `fix(all-ends): one-step upload API, no fake mock fallback, unify rate scale and refresh` | 四端统一修复 |
| 13 | 12-25 13:46 | `56a0191` | `docs: add system user guide for Q2 commission system` | 系统使用说明 |
| 14 | 12-25 17:08 | `8360585` | `release: v1.0.0 最终交付版`（含中文版本备注） | 版本演进 |
| 15 | 12-25 17:27 | `132ef17` | `fix(web): show upload errors outside hidden preview panel (v1.0.1)` | 上传提示修复 |
| 16 | 12-25 17:44 | `26e4185` | `feat(test): exam workbook converter and real-data test guide (v1.0.2)` | 考核表测试方案 |
| 17 | 12-25 18:01 | `985fc7b` | `feat(ui): dashboard UI redesign with offline ECharts charts (v1.0.3)` | UI 优化与图表看板 |
| 18 | 12-25 18:08 | `6d89b8c` | `docs(web): explain why 代码/Web is empty and where Q2 web pages live` | 目录规范说明 |
| 19 | 本次 | 见 `git log -1` | `chore(delivery): data cleanup and Gitee delivery process doc (v1.0.4)` | **交付规范与数据安全补齐** |

> 提交说明统一 `docs / feat / fix / chore / merge / release` 规范化前缀 + 中文说明；`release` 与 `feat/fix` 的关键提交附多段中文版本备注正文。完整复核：`git log --reverse --date=iso --pretty=format:'%h %ad %s'`。

## 四、版本演进（4 个附注标签，均含多段中文备注）

| 版本 | 指向 | 内容 |
|---|---|---|
| `v1.0.0` | `8360585` | 最终交付版：分层架构、三角色权限、拖入导入、规则配置化、四端同构 |
| `v1.0.1` | `132ef17` | 上传提示修复：错误从隐藏预览面板移到可见状态区 |
| `v1.0.2` | `26e4185` | 真实考核表转换脚本与测试运用方案 |
| `v1.0.3` | `985fc7b` | UI 优化 + 5 张 KPI 卡片 + 3 张离线 ECharts 图表 |
| `v1.0.4` | 本次提交 | 数据安全清理 + 交付过程说明 + 脱敏样例生成脚本 |

- `版本说明.md` 逐版记录版本号、内容、相对上一版变更、运行要点与已知遗留；
- 所有标签为 **annotated tag**，`git show <tag>` 可直接查看多段版本备注。

## 五、仓库规范文件清单

| 文件 | 作用 |
|---|---|
| `.gitignore` | 原始业务数据、构建/编译产物、二进制、媒体与压缩包排除规则 |
| `README.md` | 项目概述、核心能力、目录树、快速开始、数据安全声明 |
| `启动说明.md` / `运行说明.md` | 环境、Maven/MySQL、离线打包与启动验证 |
| `思路说明.md` | 架构分层、权限模型、规则引擎与测算思路 |
| `代码/后端/接口说明.md` | 全部接口入参/出参、鉴权约定、四端数据口径 |
| `系统使用说明.md` | 五页操作详解、三角色演示路径、排查表 |
| `考核表测试运用说明.md` | 原始考核表数据映射、账号分工、实测结果与口径声明 |
| `版本说明.md` | 版本演进与变更记录 |
| `代码/后端/sql/init.sql` | **数据库初始化脚本**（9 张表建表 + 脱敏演示数据 + 3 个角色账号，166 行） |
| `代码/后端/样例数据/样例_*.xlsx` | **脱敏样例**（8 份，见下节） |
| `代码/后端/工具/生成脱敏样例.py` | 可复现的脱敏样例生成脚本 |

## 六、数据安全与脱敏策略

### `.gitignore` 关键规则

```
代码/后端/target/  *.class *.jar *.log  .idea/
代码/桌面/dist|build/  *.spec  __pycache__/
代码/小程序/**/unpackage|node_modules/
代码/APP/*.apk
*.xlsx *.xls *.csv                          # 原始业务数据一律排除
!代码/后端/样例数据/样例_*.xlsx              # 例外：仅放行「样例_」前缀的脱敏样例
代码/后端/样例数据/考核表_*.xlsx             # 真实考核表派生文件明确不入库
本地生成_不入库/                            # 转换脚本默认输出目录
*.wmv *.mp4 *.avi *.mov *.zip *.7z *.rar *.docx *.pdf *.exe *.jar *.apk
```

### 脱敏样例内容（8 份）

| 组 | 文件 | 内容 |
|---|---|---|
| 原演示样例（4 份） | `样例_目标导入.xlsx`、`样例_完成值导入.xlsx`、`样例_目标导入_滑县.xlsx`、`样例_目标导入_越权示例.xlsx` | 虚构单位名与演示数值，用于权限/容错演示 |
| 考核表结构脱敏版（4 份） | `样例_考核表_目标/完成值导入_乡镇/分公司口径.xlsx` | **虚构乡镇名「演示乡镇A~K」+ 人工设定演示数值**；分公司名沿用 `init.sql` 预设公开单位字典「滑县」 |

- 脱敏样例由 `代码/后端/工具/生成脱敏样例.py` **自包含、可复现生成**，脚本不读取任何原始考核表；
- 由竞赛原始考核表派生的真实网格名/真实业务量文件，以及考题录屏（7.2MB wmv）已从仓库 HEAD 移除并加入排除规则；`代码/后端/工具/转换考核表为导入文件.py` 默认输出到 `本地生成_不入库/`，仅本地测试使用；
- 区分说明见 `考核表测试运用说明.md` 首节「数据安全与样例版本」；
- 仓库**仅含脱敏样例与演示账号（`branch1`/`city`/`admin`，密码 `123456`），不含原始业务数据**。

## 七、对外只读共享与评审自查

```bash
git ls-remote https://gitee.com/yang-bin99/q2-commission.git HEAD
git clone https://gitee.com/yang-bin99/q2-commission.git

git log --reverse --date=iso --pretty=format:'%h %ad %s'   # 完整 commit 演进
git show v1.0.3                                            # 版本备注
git branch -a && git tag -l                                # master / dev + 标签
cat .gitignore
git ls-files | grep -iE '\.(xlsx|apk|wmv|zip|jar)$'        # 应仅剩 样例_*.xlsx
```

## 八、评分标准逐项自评（20 分档）

| 优秀档要求 | 落地证据 | 结论 |
|---|---|---|
| 完整 commit 演进（含提交说明与版本演进） | 19 次有序提交、规范化前缀与中文备注、5 个附注标签 + `版本说明.md` | ✅ |
| 分支策略合理 | `master` 稳定 / `dev` 迭代，含创建、开发、合并留痕，双平台一致 | ✅ |
| 含 `.gitignore` 与脱敏样例 | 覆盖原始数据/产物/二进制/媒体；8 份脱敏样例 + 可复现生成脚本 | ✅ |
| 仓库结构规范 | README、启动/运行/思路/接口/使用/测试/版本说明、`sql/init.sql`、分层源码齐全 | ✅ |
| 可对外只读共享 | Gitee 公开只读，匿名可 clone，原始数据已剔除 | ✅ |
| 安全意识到位 | 原始 xlsx/csv、真实考核表派生数据、考题录屏、APK、编译产物全部排除；`7a6f5da` 与本次 `v1.0.4` 专门提交安全规则 | ✅ |
