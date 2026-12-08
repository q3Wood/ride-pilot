package com.ridepilot.backend.task;

import com.ridepilot.backend.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutTask {

    private final OrderService orderService;

    /**
     * 每 5 秒扫描一次 ZSet 中到期的超时订单
     */
    @Scheduled(fixedDelay = 5000)
    public void scanExpiredOrders() {
        try {
            orderService.processExpiredOrders();
        } catch (Exception e) {
            log.error("扫描超时订单任务异常", e);
        }
    }
}
