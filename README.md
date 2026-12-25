# Q2 乡镇负责人计提测算系统（数智AI开发技能比武）

Spring Boot 2.7.18 + MySQL 8 + JdbcTemplate + POI，分层清晰（controller / service / config / common）。

## 核心能力
- **7 类业务数据入库与查询**：基础数据、目标、完成值、规则配置、计提结果、导入批次、操作日志；
- **角色权限与越权拦截**：分公司用户仅录入本单位目标，市公司管理员统一导入完成值，系统管理员维护规则与用户，越权返回 403 并记审计日志；
- **拖入导入**：自动识别表头与字段映射、预览校验、默认当前期间、上传后自动触发测算；
- **规则配置化**：阶梯（超额累进/全额比例）、封顶、保底、否决项、生效期间，新增规则版本后重算即生效，不改代码；
- **数据可视化看板**：计提结果页含 5 张 KPI 卡片与 3 张离线 ECharts 图表（目标 vs 完成 + 达成率双轴图、计提金额排行、调整标记分布），支持期间筛选联动、响应式窄屏适配，图表库随 jar 本地打包无 CDN 依赖；
- **基础容错**：文件不存在、空文件、格式错误、字段缺失、非法日期/数值、重复导入、目标为 0 均友好提示不崩溃。

## 目录
```
代码/后端/
├─ pom.xml
├─ sql/init.sql                 建库建表 + 脱敏演示数据 + 3 个角色账号
├─ src/main/java/com/contest/commission/
│  ├─ common/   ApiResult、GlobalExceptionHandler
│  ├─ config/   AuthContext、AuthInterceptor、WebConfig
│  ├─ service/  AuthService、ExcelImportService、RuleEngineService、CommissionService
│  └─ controller/ AuthController、DataController、AdminController
├─ src/main/resources/static/   登录、拖入导入、结果、规则配置、日志页面
├─ 样例数据/                    脱敏 Excel 样例（含考核表结构脱敏版，仅「样例_」前缀入库）
├─ 工具/转换考核表为导入文件.py  把竞赛原始考核表转成合规导入文件（输出「本地生成_不入库/」）
├─ 工具/生成脱敏样例.py          可复现生成对外公开的脱敏样例
└─ selftest.py                  端到端自检脚本
```

## 快速开始
面向实际操作与评审演示的完整步骤见 `系统使用说明.md`；用竞赛原始考核表做真实数据测试见 `考核表测试运用说明.md`；**Gitee 交付过程、commit 演进、分支策略、脱敏策略与评分标准逐项自评见 `Gitee交付与提交过程说明.md`**；环境与构建细则见 `启动说明.md`。演示账号密码均为 `123456`：`branch1`（分公司）、`city`（市公司管理员）、`admin`（系统管理员）。

## 数据安全
仓库仅含脱敏样例与演示账号，不含原始业务数据。
