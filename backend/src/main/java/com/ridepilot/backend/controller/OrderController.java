package com.ridepilot.backend.controller;

import com.ridepilot.backend.common.PageResult;
import com.ridepilot.backend.common.Result;
import com.ridepilot.backend.dto.order.OrderCancelDTO;
import com.ridepilot.backend.dto.order.OrderCreateDTO;
import com.ridepilot.backend.service.OrderService;
import com.ridepilot.backend.vo.order.OrderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "网约车订单模块", description = "乘客下单、查单、取消订单接口")
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @Operation(summary = "乘客创建打车订单")
    @PostMapping
    public Result<OrderVO> createOrder(@RequestBody @Valid OrderCreateDTO dto) {
        return Result.success(orderService.createOrder(dto));
    }

    @Operation(summary = "司机查看当前待抢订单池")
    @GetMapping("/pool")
    public Result<List<OrderVO>> listOrderPool() {
        return Result.success(orderService.listOrderPool());
    }

    @Operation(summary = "查询订单详情")
    @GetMapping("/{orderId}")
    public Result<OrderVO> getOrderDetail(@PathVariable @Schema(type = "string", description = "订单ID") Long orderId) {
        return Result.success(orderService.getOrderDetail(orderId));
    }

    @Operation(summary = "查询当前用户的订单列表")
    @GetMapping
    public Result<PageResult<OrderVO>> listMyOrders(
            @RequestParam(required = false) Integer orderStatus,
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize) {
        return Result.success(orderService.listMyOrders(orderStatus, pageNum, pageSize));
    }

    @Operation(summary = "乘客取消订单")
    @PostMapping("/{orderId}/cancel")
    public Result<OrderVO> cancelOrder(
            @PathVariable Long orderId,
            @RequestBody(required = false) @Valid OrderCancelDTO dto) {
        return Result.success(orderService.cancelOrder(orderId, dto));
    }

    @Operation(summary = "司机原子抢单(Lua)")
    @PostMapping("/{orderId}/grab")
    public Result<OrderVO> grabOrder(@PathVariable Long orderId) {
        return Result.success(orderService.grabOrder(orderId));
    }
}
