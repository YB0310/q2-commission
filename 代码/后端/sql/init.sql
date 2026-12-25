-- Q2 乡镇负责人计提测算系统 · MySQL 初始化脚本
-- 仅含脱敏基础数据与演示账号，不含任何原始业务数据
CREATE DATABASE IF NOT EXISTS commission_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE commission_db;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS operation_log;
DROP TABLE IF EXISTS commission_result;
DROP TABLE IF EXISTS import_batch;
DROP TABLE IF EXISTS rule_ladder;
DROP TABLE IF EXISTS rule_version;
DROP TABLE IF EXISTS actual_record;
DROP TABLE IF EXISTS target_record;
DROP TABLE IF EXISTS base_org;
DROP TABLE IF EXISTS sys_user;
SET FOREIGN_KEY_CHECKS = 1;

-- 1. 用户与角色：BRANCH 分公司用户 / CITY_ADMIN 市公司管理员 / SYS_ADMIN 系统管理员
CREATE TABLE sys_user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(64) NOT NULL UNIQUE,
  display_name VARCHAR(64) NOT NULL,
  password_hash VARCHAR(128) NOT NULL COMMENT 'SHA-256(password)',
  role VARCHAR(32) NOT NULL,
  org_name VARCHAR(64) COMMENT '所属分公司（分公司用户必填）',
  enabled TINYINT DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 2. 基础数据：乡镇/分公司主数据
CREATE TABLE base_org (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  org_code VARCHAR(64) NOT NULL UNIQUE,
  org_name VARCHAR(64) NOT NULL,
  manager_name VARCHAR(64) COMMENT '负责人',
  status VARCHAR(16) DEFAULT 'ACTIVE',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3. 导入批次
CREATE TABLE import_batch (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  batch_no VARCHAR(64) NOT NULL UNIQUE,
  import_type VARCHAR(24) NOT NULL COMMENT 'TARGET/ACTUAL',
  period VARCHAR(16) NOT NULL COMMENT '期间 yyyy-MM',
  operator VARCHAR(64) NOT NULL,
  org_name VARCHAR(64) COMMENT '分公司用户所属单位',
  file_name VARCHAR(255),
  row_count INT DEFAULT 0,
  success_count INT DEFAULT 0,
  fail_count INT DEFAULT 0,
  status VARCHAR(16) DEFAULT 'SUCCESS',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 4. 目标值（分公司用户录入本单位目标）
CREATE TABLE target_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  period VARCHAR(16) NOT NULL,
  org_name VARCHAR(64) NOT NULL,
  target_value DECIMAL(18,4) NOT NULL COMMENT '目标值（万元）',
  batch_id BIGINT,
  operator VARCHAR(64),
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_target (period, org_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 5. 完成值（市公司管理员统一导入）
CREATE TABLE actual_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  period VARCHAR(16) NOT NULL,
  org_name VARCHAR(64) NOT NULL,
  actual_value DECIMAL(18,4) NOT NULL COMMENT '完成值（万元）',
  batch_id BIGINT,
  operator VARCHAR(64),
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_actual (period, org_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 6. 规则版本（生效期间 + 封顶/保底/否决项，改版本无需改代码）
CREATE TABLE rule_version (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  version_name VARCHAR(64) NOT NULL,
  effective_from VARCHAR(16) NOT NULL COMMENT '生效起始期间 yyyy-MM',
  effective_to VARCHAR(16) NOT NULL COMMENT '生效结束期间 yyyy-MM',
  calc_mode VARCHAR(16) DEFAULT 'EXCESS' COMMENT 'EXCESS超额累进 / FULL全额比例',
  cap_amount DECIMAL(18,4) DEFAULT 0 COMMENT '封顶金额（元），0表示不封顶',
  floor_amount DECIMAL(18,4) DEFAULT 0 COMMENT '保底金额（元）',
  veto_rate DECIMAL(10,4) DEFAULT 0 COMMENT '否决阈值（达成率低于此值计提为0）',
  enabled TINYINT DEFAULT 1,
  remark VARCHAR(255),
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 7. 规则阶梯（按完成值金额区间，单位：万元）
CREATE TABLE rule_ladder (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  rule_id BIGINT NOT NULL,
  lower_bound DECIMAL(18,4) NOT NULL COMMENT '区间下限（万元，含）',
  upper_bound DECIMAL(18,4) NOT NULL COMMENT '区间上限（万元，不含；999999表示无上限）',
  rate DECIMAL(10,6) NOT NULL COMMENT '计提比例，如 0.035 表示 3.5%',
  sort_no INT DEFAULT 0,
  FOREIGN KEY (rule_id) REFERENCES rule_version(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 8. 计提结果
CREATE TABLE commission_result (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  period VARCHAR(16) NOT NULL,
  org_name VARCHAR(64) NOT NULL,
  target_value DECIMAL(18,4),
  actual_value DECIMAL(18,4),
  achieve_rate DECIMAL(12,6),
  base_amount DECIMAL(18,4) COMMENT '计提基数（元）',
  raw_commission DECIMAL(18,4) COMMENT '阶梯计算原始计提（元）',
  final_commission DECIMAL(18,4) COMMENT '最终计提（元）',
  adjust_flag VARCHAR(32) COMMENT 'CAP/FLOOR/VETO/NORMAL',
  rule_id BIGINT,
  rule_version VARCHAR(64),
  calc_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_result (period, org_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 9. 操作日志（含越权拦截记录）
CREATE TABLE operation_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  operator VARCHAR(64),
  role VARCHAR(32),
  action VARCHAR(64),
  target VARCHAR(128),
  detail VARCHAR(500),
  result VARCHAR(16) COMMENT 'SUCCESS/DENIED/ERROR',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ============ 演示数据（全部脱敏） ============
-- 三个演示账号密码均为 123456（SHA-256 哈希，不存明文）
INSERT INTO sys_user (username, display_name, password_hash, role, org_name) VALUES
('branch1', '滑县分公司用户', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', 'BRANCH', '滑县'),
('city',    '市公司管理员',   '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', 'CITY_ADMIN', NULL),
('admin',   '系统管理员',     '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', 'SYS_ADMIN', NULL);

INSERT INTO base_org (org_code, org_name, manager_name) VALUES
('DEMO001', '滑县', '示例负责人A'),
('DEMO002', '汤阴', '示例负责人B'),
('DEMO003', '林州', '示例负责人C'),
('DEMO004', '内黄', '示例负责人D'),
('DEMO005', '安阳县', '示例负责人E'),
('DEMO006', '东区', '示例负责人F'),
('DEMO007', '铁西', '示例负责人G');

INSERT INTO rule_version (version_name, effective_from, effective_to, calc_mode, cap_amount, floor_amount, veto_rate, enabled, remark)
VALUES ('2026年度计提规则v1', '2026-01', '2026-12', 'EXCESS', 500000, 0, 0.6000, 1, '超额累进+封顶+否决项示例');
INSERT INTO rule_ladder (rule_id, lower_bound, upper_bound, rate, sort_no) VALUES
(1, 0, 80, 0.000000, 1),
(1, 80, 100, 0.020000, 2),
(1, 100, 120, 0.035000, 3),
(1, 120, 999999, 0.050000, 4);

-- 示例目标与完成值（脱敏演示数据）
INSERT INTO target_record (period, org_name, target_value, operator) VALUES
('2026-08', '滑县', 100, 'branch1'), ('2026-08', '汤阴', 120, 'city'),
('2026-08', '林州', 90, 'city'), ('2026-08', '内黄', 150, 'city');
INSERT INTO actual_record (period, org_name, actual_value, operator) VALUES
('2026-08', '滑县', 115, 'city'), ('2026-08', '汤阴', 50, 'city'),
('2026-08', '林州', 130, 'city'), ('2026-08', '内黄', 160, 'city');
