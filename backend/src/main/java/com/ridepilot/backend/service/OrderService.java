package com.ridepilot.backend.service;

import com.ridepilot.backend.common.PageResult;
import com.ridepilot.backend.dto.order.OrderCancelDTO;
import com.ridepilot.backend.dto.order.OrderCreateDTO;
import com.ridepilot.backend.vo.order.OrderVO;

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
}
