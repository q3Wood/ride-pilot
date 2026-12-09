package com.ridepilot.backend.service;

import com.ridepilot.backend.common.PageResult;
import com.ridepilot.backend.dto.order.OrderCancelDTO;
import com.ridepilot.backend.dto.order.OrderCreateDTO;
import com.ridepilot.backend.dto.order.OrderFinishDTO;
import com.ridepilot.backend.dto.order.OrderStartDTO;
import com.ridepilot.backend.dto.order.PriceEstimateDTO;
import com.ridepilot.backend.vo.order.OrderVO;
import com.ridepilot.backend.vo.order.PriceEstimateVO;

import java.util.List;

public interface OrderService {

    /**
     * 乘客创建订单
     */
    OrderVO createOrder(OrderCreateDTO dto);

    /**
     * 根据业务订单号查询详情
     */
    OrderVO getOrderDetail(Long orderId);

    /**
     * 查询当前用户的订单列表
     */
    PageResult<OrderVO> listMyOrders(Integer orderStatus, Integer pageNum, Integer pageSize);

    /**
     * 乘客取消订单
     */
    OrderVO cancelOrder(Long orderId, OrderCancelDTO dto);

    /**
     * 查询当前可抢订单池
     */
    List<OrderVO> listOrderPool();

    /**
     * 司机抢单（Redis Lua 原子抢单 + MySQL 落库）
     */
    OrderVO grabOrder(Long orderId);

    /**
     * 扫描并处理超时未接单的订单
     */
    void processExpiredOrders();

    /** 预估打车里程与价格 */
    PriceEstimateVO estimatePrice(PriceEstimateDTO dto);

    /** 司机查询当前进行中的订单 */
    OrderVO getDriverCurrentOrder();

    /** 司机到达起点 (20 -> 30) */
    OrderVO arriveOrder(Long orderId);

    /** 司机核销安全码开始行程 (30 -> 40) */
    OrderVO startOrder(Long orderId, OrderStartDTO dto);

    /** 司机结束行程待支付 (40 -> 50) */
    OrderVO finishOrder(Long orderId, OrderFinishDTO dto);

    /** 乘客模拟支付订单 (50 -> 60) */
    OrderVO payOrder(Long orderId);
}
