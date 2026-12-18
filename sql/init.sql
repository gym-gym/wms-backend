-- ============================================================
-- WMS 初始化脚本（MySQL 8.0）
-- 两个库：wms_doc（基础资料/单据/日志） / wms_inventory（库存/流水）
-- Seata AT 要求每个参与事务的库都有 undo_log 表
-- ============================================================
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS wms_doc DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS wms_inventory DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- ---------------- wms_doc ----------------
USE wms_doc;

CREATE TABLE IF NOT EXISTS wms_warehouse (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  address VARCHAR(255) DEFAULT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_warehouse_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_location (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  warehouse_id BIGINT NOT NULL,
  code VARCHAR(32) NOT NULL,
  area VARCHAR(32) DEFAULT NULL,
  type TINYINT NOT NULL DEFAULT 1,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_location_wh_code (warehouse_id, code),
  KEY idx_location_warehouse (warehouse_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_material (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  spec VARCHAR(128) DEFAULT NULL,
  unit VARCHAR(16) DEFAULT '个',
  category VARCHAR(32) DEFAULT NULL,
  safety_stock INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_material_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_inbound_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_no VARCHAR(64) NOT NULL,
  warehouse_id BIGINT NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0草稿 1已审核 2已作废',
  remark VARCHAR(255) DEFAULT NULL,
  created_by VARCHAR(64) DEFAULT 'system',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  audited_at DATETIME DEFAULT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_inbound_order_no (order_no),
  KEY idx_inbound_wh_status (warehouse_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_inbound_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  material_id BIGINT NOT NULL,
  location_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  batch_no VARCHAR(64) NOT NULL DEFAULT 'DEFAULT',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_inbound_item_order (order_id),
  KEY idx_inbound_item_material (material_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_outbound_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_no VARCHAR(64) NOT NULL,
  warehouse_id BIGINT NOT NULL,
  receiver VARCHAR(64) DEFAULT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0草稿 1已审核 2已作废',
  remark VARCHAR(255) DEFAULT NULL,
  created_by VARCHAR(64) DEFAULT 'system',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  audited_at DATETIME DEFAULT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_outbound_order_no (order_no),
  KEY idx_outbound_wh_status (warehouse_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_outbound_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  material_id BIGINT NOT NULL,
  location_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  batch_no VARCHAR(64) NOT NULL DEFAULT 'DEFAULT',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_outbound_item_order (order_id),
  KEY idx_outbound_item_material (material_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_operation_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  operator VARCHAR(64) DEFAULT NULL,
  action VARCHAR(128) DEFAULT NULL,
  method VARCHAR(255) DEFAULT NULL,
  cost_ms BIGINT DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_oplog_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Seata AT undo_log（wms_doc）
CREATE TABLE IF NOT EXISTS undo_log (
  branch_id BIGINT NOT NULL,
  xid VARCHAR(128) NOT NULL,
  context VARCHAR(128) NOT NULL,
  rollback_info LONGBLOB NOT NULL,
  log_status INT NOT NULL,
  log_created DATETIME(6) NOT NULL,
  log_modified DATETIME(6) NOT NULL,
  ext VARCHAR(100) DEFAULT NULL,
  UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------- wms_inventory ----------------
USE wms_inventory;

CREATE TABLE IF NOT EXISTS wms_inventory (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  warehouse_id BIGINT NOT NULL,
  location_id BIGINT NOT NULL,
  material_id BIGINT NOT NULL,
  batch_no VARCHAR(64) NOT NULL DEFAULT 'DEFAULT',
  quantity INT NOT NULL DEFAULT 0,
  locked_qty INT NOT NULL DEFAULT 0,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_inventory_key (warehouse_id, location_id, material_id, batch_no),
  KEY idx_inventory_material (material_id),
  CONSTRAINT chk_inventory_quantity CHECK (quantity >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wms_inventory_txn (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  biz_type VARCHAR(16) NOT NULL COMMENT 'INBOUND/OUTBOUND',
  biz_no VARCHAR(64) NOT NULL,
  warehouse_id BIGINT NOT NULL,
  location_id BIGINT NOT NULL,
  material_id BIGINT NOT NULL,
  batch_no VARCHAR(64) NOT NULL DEFAULT 'DEFAULT',
  change_qty INT NOT NULL,
  balance_qty INT NOT NULL,
  operator VARCHAR(64) DEFAULT 'system',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_txn_biz_no (biz_no),
  KEY idx_txn_material_time (material_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Seata AT undo_log（wms_inventory）
CREATE TABLE IF NOT EXISTS undo_log (
  branch_id BIGINT NOT NULL,
  xid VARCHAR(128) NOT NULL,
  context VARCHAR(128) NOT NULL,
  rollback_info LONGBLOB NOT NULL,
  log_status INT NOT NULL,
  log_created DATETIME(6) NOT NULL,
  log_modified DATETIME(6) NOT NULL,
  ext VARCHAR(100) DEFAULT NULL,
  UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------------- 演示数据（幂等：重复执行不会重复插入） ----------------
USE wms_doc;

INSERT IGNORE INTO wms_warehouse (id, code, name, address) VALUES
  (1, 'WH01', '泉州一号仓', '福建省泉州市'),
  (2, 'WH02', '福州二号仓', '福建省福州市闽侯县');

INSERT IGNORE INTO wms_location (id, warehouse_id, code, area, type) VALUES
  (1, 1, 'A-01-01', 'A区', 1),
  (2, 1, 'A-01-02', 'A区', 1),
  (3, 2, 'B-01-01', 'B区', 1);

INSERT IGNORE INTO wms_material (id, code, name, spec, unit, category, safety_stock) VALUES
  (1, 'M001', '螺丝 M4x10', 'M4*10 不锈钢', '个', '五金', 1000),
  (2, 'M002', '三相异步电机', '380V 1.5kW', '台', '电气', 20),
  (3, 'M003', '控制柜外壳', '800*600*200', '个', '钣金', 200);

USE wms_inventory;

INSERT IGNORE INTO wms_inventory (id, warehouse_id, location_id, material_id, batch_no, quantity) VALUES
  (1, 1, 1, 1, 'DEFAULT', 5000),
  (2, 1, 1, 2, 'DEFAULT', 50),
  (3, 1, 2, 3, 'DEFAULT', 300);
