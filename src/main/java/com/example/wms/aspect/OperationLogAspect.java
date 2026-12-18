package com.example.wms.aspect;

import com.example.wms.annotation.OperationLog;
import com.example.wms.entity.OperationLogEntity;
import com.example.wms.mapper.doc.OperationLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 操作日志切面：记录操作人、动作、方法、耗时到 wms_operation_log。
 * 写库失败不影响业务，只降级为应用日志。
 */
@Slf4j
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
@RequiredArgsConstructor
public class OperationLogAspect {

    private final OperationLogMapper operationLogMapper;

    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint pjp, OperationLog operationLog) throws Throwable {
        long start = System.currentTimeMillis();
        try {
            return pjp.proceed();
        } finally {
            long cost = System.currentTimeMillis() - start;
            String operator = currentOperator();
            log.info("[OP] user={} action={} cost={}ms", operator, operationLog.value(), cost);
            try {
                OperationLogEntity entity = new OperationLogEntity();
                entity.setOperator(operator);
                entity.setAction(operationLog.value());
                entity.setMethod(pjp.getSignature().toShortString());
                entity.setCostMs(cost);
                operationLogMapper.insert(entity);
            } catch (Exception e) {
                log.warn("写入操作日志失败", e);
            }
        }
    }

    private String currentOperator() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            String operator = sra.getRequest().getHeader("X-Operator");
            if (operator != null && !operator.isBlank()) {
                return operator;
            }
        }
        return "system";
    }
}
