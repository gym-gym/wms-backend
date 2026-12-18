package com.example.wms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.wms.annotation.Idempotent;
import com.example.wms.common.BusinessException;
import com.example.wms.dto.InboundOrderCreateDTO;
import com.example.wms.dto.OrderItemDTO;
import com.example.wms.entity.InboundItem;
import com.example.wms.entity.InboundOrder;
import com.example.wms.entity.Inventory;
import com.example.wms.entity.InventoryTxn;
import com.example.wms.entity.Location;
import com.example.wms.entity.Material;
import com.example.wms.mapper.doc.InboundItemMapper;
import com.example.wms.mapper.doc.InboundOrderMapper;
import com.example.wms.mapper.doc.LocationMapper;
import com.example.wms.mapper.doc.MaterialMapper;
import com.example.wms.mapper.doc.WarehouseMapper;
import com.example.wms.mapper.inv.InventoryMapper;
import com.example.wms.mapper.inv.InventoryTxnMapper;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class InboundService {

    private final InboundOrderMapper orderMapper;
    private final InboundItemMapper itemMapper;
    private final WarehouseMapper warehouseMapper;
    private final LocationMapper locationMapper;
    private final MaterialMapper materialMapper;
    private final InventoryMapper inventoryMapper;
    private final InventoryTxnMapper txnMapper;
    private final TransactionTemplate docTx;
    private final TransactionTemplate invTx;

    public InboundService(InboundOrderMapper orderMapper, InboundItemMapper itemMapper,
                          WarehouseMapper warehouseMapper, LocationMapper locationMapper,
                          MaterialMapper materialMapper, InventoryMapper inventoryMapper,
                          InventoryTxnMapper txnMapper,
                          @Qualifier("docTransactionTemplate") TransactionTemplate docTx,
                          @Qualifier("invTransactionTemplate") TransactionTemplate invTx) {
        this.orderMapper = orderMapper;
        this.itemMapper = itemMapper;
        this.warehouseMapper = warehouseMapper;
        this.locationMapper = locationMapper;
        this.materialMapper = materialMapper;
        this.inventoryMapper = inventoryMapper;
        this.txnMapper = txnMapper;
        this.docTx = docTx;
        this.invTx = invTx;
    }

    @Transactional(transactionManager = "docTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> create(InboundOrderCreateDTO dto, String operator) {
        validateBaseData(dto);
        InboundOrder order = new InboundOrder();
        order.setOrderNo(nextOrderNo("IN"));
        order.setWarehouseId(dto.getWarehouseId());
        order.setStatus(0);
        order.setRemark(dto.getRemark());
        order.setCreatedBy(normalize(operator));
        orderMapper.insert(order);

        for (OrderItemDTO itemDTO : dto.getItems()) {
            InboundItem item = new InboundItem();
            item.setOrderId(order.getId());
            item.setMaterialId(itemDTO.getMaterialId());
            item.setLocationId(itemDTO.getLocationId());
            item.setQuantity(itemDTO.getQuantity());
            item.setBatchNo(normalizeBatch(itemDTO.getBatchNo()));
            itemMapper.insert(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", order.getId());
        result.put("orderNo", order.getOrderNo());
        result.put("status", order.getStatus());
        return result;
    }

    public IPage<InboundOrder> page(long page, long size, Long warehouseId, Integer status, String keyword) {
        LambdaQueryWrapper<InboundOrder> wrapper = new LambdaQueryWrapper<InboundOrder>()
                .eq(warehouseId != null, InboundOrder::getWarehouseId, warehouseId)
                .eq(status != null, InboundOrder::getStatus, status)
                .like(keyword != null && !keyword.isBlank(), InboundOrder::getOrderNo, keyword)
                .orderByDesc(InboundOrder::getId);
        return orderMapper.selectPage(new Page<>(page, size), wrapper);
    }

    public Map<String, Object> detail(Long id) {
        InboundOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException(404, "入库单不存在");
        }
        List<InboundItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<InboundItem>().eq(InboundItem::getOrderId, id));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("order", order);
        result.put("items", items);
        return result;
    }

    /**
     * 审核入库：更新单据状态（wms_doc） + 增加库存/写流水（wms_inventory）。
     * 两个库的操作在同一个 Seata 全局事务里，库存操作失败会回滚单据状态。
     */
    @GlobalTransactional(name = "wms-inbound-audit", rollbackFor = Exception.class)
    @Idempotent(prefix = "wms:inbound:audit", key = "#id", ttlSeconds = 30)
    public Map<String, Object> audit(Long id, String operator) {
        InboundOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException(404, "入库单不存在");
        }
        if (!Integer.valueOf(0).equals(order.getStatus())) {
            throw new BusinessException(400, "只有草稿状态的入库单可以审核");
        }
        List<InboundItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<InboundItem>().eq(InboundItem::getOrderId, id));
        if (items.isEmpty()) {
            throw new BusinessException(400, "入库单没有明细");
        }
        String op = normalize(operator);

        docTx.executeWithoutResult(status -> {
            int rows = orderMapper.update(null, new LambdaUpdateWrapper<InboundOrder>()
                    .eq(InboundOrder::getId, id)
                    .eq(InboundOrder::getStatus, 0)
                    .set(InboundOrder::getStatus, 1)
                    .set(InboundOrder::getAuditedAt, LocalDateTime.now()));
            if (rows == 0) {
                throw new BusinessException(400, "入库单状态已变化，请刷新后重试");
            }
        });

        invTx.executeWithoutResult(status -> {
            for (InboundItem item : items) {
                String batchNo = normalizeBatch(item.getBatchNo());
                int updated = inventoryMapper.increase(order.getWarehouseId(), item.getLocationId(),
                        item.getMaterialId(), batchNo, item.getQuantity());
                if (updated == 0) {
                    Inventory inventory = new Inventory();
                    inventory.setWarehouseId(order.getWarehouseId());
                    inventory.setLocationId(item.getLocationId());
                    inventory.setMaterialId(item.getMaterialId());
                    inventory.setBatchNo(batchNo);
                    inventory.setQuantity(item.getQuantity());
                    inventory.setLockedQty(0);
                    inventoryMapper.insert(inventory);
                }
                Inventory inventory = inventoryMapper.selectOne(new LambdaQueryWrapper<Inventory>()
                        .eq(Inventory::getWarehouseId, order.getWarehouseId())
                        .eq(Inventory::getLocationId, item.getLocationId())
                        .eq(Inventory::getMaterialId, item.getMaterialId())
                        .eq(Inventory::getBatchNo, batchNo));
                int balance = inventory == null ? 0 : inventory.getQuantity();

                InventoryTxn txn = new InventoryTxn();
                txn.setBizType("INBOUND");
                txn.setBizNo(order.getOrderNo());
                txn.setWarehouseId(order.getWarehouseId());
                txn.setLocationId(item.getLocationId());
                txn.setMaterialId(item.getMaterialId());
                txn.setBatchNo(batchNo);
                txn.setChangeQty(item.getQuantity());
                txn.setBalanceQty(balance);
                txn.setOperator(op);
                txnMapper.insert(txn);
            }
        });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("orderNo", order.getOrderNo());
        result.put("status", 1);
        return result;
    }

    @Transactional(transactionManager = "docTransactionManager", rollbackFor = Exception.class)
    public void cancel(Long id) {
        InboundOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException(404, "入库单不存在");
        }
        if (!Integer.valueOf(0).equals(order.getStatus())) {
            throw new BusinessException(400, "只有草稿状态的入库单可以作废");
        }
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<InboundOrder>()
                .eq(InboundOrder::getId, id)
                .eq(InboundOrder::getStatus, 0)
                .set(InboundOrder::getStatus, 2));
        if (rows == 0) {
            throw new BusinessException(400, "入库单状态已变化，请刷新后重试");
        }
    }

    private void validateBaseData(InboundOrderCreateDTO dto) {
        if (warehouseMapper.selectById(dto.getWarehouseId()) == null) {
            throw new BusinessException(400, "仓库不存在");
        }
        for (OrderItemDTO item : dto.getItems()) {
            if (materialMapper.selectById(item.getMaterialId()) == null) {
                throw new BusinessException(400, "物料不存在: " + item.getMaterialId());
            }
            Location location = locationMapper.selectById(item.getLocationId());
            if (location == null) {
                throw new BusinessException(400, "库位不存在: " + item.getLocationId());
            }
            if (!dto.getWarehouseId().equals(location.getWarehouseId())) {
                throw new BusinessException(400, "库位不属于所选仓库: " + item.getLocationId());
            }
        }
    }

    private String nextOrderNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"))
                + ThreadLocalRandom.current().nextInt(100, 1000);
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? "system" : value;
    }

    private String normalizeBatch(String batchNo) {
        return batchNo == null || batchNo.isBlank() ? "DEFAULT" : batchNo;
    }
}
