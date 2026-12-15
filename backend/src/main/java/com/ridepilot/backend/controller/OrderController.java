package com.ridepilot.backend.controller;

import com.ridepilot.backend.annotation.RequireRole;
import com.ridepilot.backend.common.PageResult;
import com.ridepilot.backend.common.Result;
import com.ridepilot.backend.dto.order.OrderCancelDTO;
import com.ridepilot.backend.dto.order.OrderCreateDTO;
import com.ridepilot.backend.dto.order.OrderFinishDTO;
import com.ridepilot.backend.dto.order.OrderStartDTO;
import com.ridepilot.backend.dto.order.PriceEstimateDTO;
import com.ridepilot.backend.service.OrderService;
import com.ridepilot.backend.vo.order.OrderVO;
import com.ridepilot.backend.vo.order.PriceEstimateVO;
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

    @RequireRole("USER")
    @Operation(summary = "乘客创建打车订单")
    @PostMapping
    public Result<OrderVO> createOrder(@RequestBody @Valid OrderCreateDTO dto) {
        return Result.success(orderService.createOrder(dto));
    }

    @RequireRole("DRIVER")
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

    @RequireRole("USER")
    @Operation(summary = "乘客取消订单")
    @PostMapping("/{orderId}/cancel")
    public Result<OrderVO> cancelOrder(
            @PathVariable Long orderId,
            @RequestBody(required = false) @Valid OrderCancelDTO dto) {
        return Result.success(orderService.cancelOrder(orderId, dto));
    }

    @RequireRole("DRIVER")
    @Operation(summary = "司机原子抢单(Lua)")
    @PostMapping("/{orderId}/grab")
    public Result<OrderVO> grabOrder(@PathVariable Long orderId) {
        return Result.success(orderService.grabOrder(orderId));
    }

    @Operation(summary = "预估打车里程与价格")
    @PostMapping("/estimate")
    public Result<PriceEstimateVO> estimatePrice(@RequestBody @Valid PriceEstimateDTO dto) {
        return Result.success(orderService.estimatePrice(dto));
    }

    @RequireRole("DRIVER")
    @Operation(summary = "司机查询当前进行中的订单")
    @GetMapping("/driver/current")
    public Result<OrderVO> getDriverCurrentOrder() {
        return Result.success(orderService.getDriverCurrentOrder());
    }

    @RequireRole("DRIVER")
    @Operation(summary = "司机到达上车点 (20->30)")
    @PostMapping("/{orderId}/arrive")
    public Result<OrderVO> arriveOrder(@PathVariable Long orderId) {
        return Result.success(orderService.arriveOrder(orderId));
    }

    @RequireRole("DRIVER")
    @Operation(summary = "司机核销安全码开始行程 (30->40)")
    @PostMapping("/{orderId}/start")
    public Result<OrderVO> startOrder(
            @PathVariable Long orderId,
            @RequestBody @Valid OrderStartDTO dto) {
        return Result.success(orderService.startOrder(orderId, dto));
    }

    @RequireRole("DRIVER")
    @Operation(summary = "司机结束行程待支付 (40->50)")
    @PostMapping("/{orderId}/finish")
    public Result<OrderVO> finishOrder(
            @PathVariable Long orderId,
            @RequestBody(required = false) @Valid OrderFinishDTO dto) {
        return Result.success(orderService.finishOrder(orderId, dto));
    }

    @RequireRole("USER")
    @Operation(summary = "乘客模拟支付订单 (50->60)")
    @PostMapping("/{orderId}/pay")
    public Result<OrderVO> payOrder(@PathVariable Long orderId) {
        return Result.success(orderService.payOrder(orderId));
    }
}
