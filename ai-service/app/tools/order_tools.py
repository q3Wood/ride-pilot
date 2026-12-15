from typing import Optional
from langchain_core.runnables import RunnableConfig
from langchain_core.tools import tool
from app.tools.java_client import JavaBackendError, call_java_api

# 演示用地标经纬度字典（方便直接用中文地名测试，不传经纬度也能跑通）
KNOWN_PLACES: dict[str, tuple[float, float]] = {
    "五山": (23.1579, 113.3568),
    "华南农业大学": (23.1595, 113.3582),
    "广州塔": (23.1064, 113.3245),
    "珠江新城": (23.1194, 113.3212),
    "体育西路": (23.1310, 113.3216),
    "天河城": (23.1322, 113.3258),
    "广州南站": (22.9888, 113.2693),
    "白云机场": (23.3924, 113.2988),
}


def resolve_coords(address: str, lat: Optional[float], lng: Optional[float]) -> tuple[float, float]:
    if lat is not None and lng is not None:
        return lat, lng
    for name, coords in KNOWN_PLACES.items():
        if name in address:
            return coords
    # 默认回落坐标（广州市区范围）
    return 23.1300, 113.3200


def _get_user_id(config: RunnableConfig) -> int:
    return int(config.get("configurable", {}).get("user_id", 1001))


def _get_auth_token(config: RunnableConfig) -> str | None:
    if not config:
        return None
    return config.get("configurable", {}).get("auth_token")


@tool
async def estimate_ride_price(
    start_address: str,
    end_address: str,
    vehicle_type: int = 1,
    is_expedited: int = 0,
    start_lat: Optional[float] = None,
    start_lng: Optional[float] = None,
    end_lat: Optional[float] = None,
    end_lng: Optional[float] = None,
    config: RunnableConfig = None,
) -> dict:
    """估算打车距离与预估一口价。当用户询问从A到B打车多少钱、多远时调用。vehicle_type: 1快车 2优享 3专车。"""
    s_lat, s_lng = resolve_coords(start_address, start_lat, start_lng)
    e_lat, e_lng = resolve_coords(end_address, end_lat, end_lng)
    user_id = _get_user_id(config)

    try:
        data = await call_java_api(
            "POST",
            "/api/orders/estimate",
            user_id=user_id,
            json_body={
                "startLat": s_lat,
                "startLng": s_lng,
                "endLat": e_lat,
                "endLng": e_lng,
                "vehicleType": vehicle_type,
                "isExpedited": is_expedited,
            },
            auth_token=_get_auth_token(config),
        )
        return {
            "startAddress": start_address,
            "endAddress": end_address,
            **data,
        }
    except JavaBackendError as e:
        return {"error": str(e)}


@tool
async def list_my_orders(
    order_status: Optional[int] = None,
    page_num: int = 1,
    page_size: int = 5,
    config: RunnableConfig = None,
) -> dict:
    """查询当前用户的历史订单列表。order_status 可选：10已创建 20已接单 30已到达 40行程中 50待支付 60已支付 90已取消。"""
    user_id = _get_user_id(config)
    params = {"pageNum": page_num, "pageSize": page_size}
    if order_status is not None:
        params["orderStatus"] = order_status
    try:
        return await call_java_api(
            "GET", "/api/orders", user_id=user_id, params=params,
            auth_token=_get_auth_token(config),
        )
    except JavaBackendError as e:
        return {"error": str(e)}


@tool
async def get_order_detail(order_id: str, config: RunnableConfig = None) -> dict:
    """根据订单号查询订单详情（走 Java Redis 缓存）。order_id 传字符串形式的订单号。"""
    user_id = _get_user_id(config)
    try:
        return await call_java_api(
            "GET", f"/api/orders/{order_id}", user_id=user_id,
            auth_token=_get_auth_token(config),
        )
    except JavaBackendError as e:
        return {"error": str(e)}


@tool
async def cancel_ride_order(
    order_id: str,
    cancel_reason: str = "用户通过AI助手取消订单",
    config: RunnableConfig = None,
) -> dict:
    """取消指定订单号的网约车订单（仅支持待接单或已接单状态）。"""
    user_id = _get_user_id(config)
    try:
        return await call_java_api(
            "POST",
            f"/api/orders/{order_id}/cancel",
            user_id=user_id,
            json_body={"cancelReason": cancel_reason},
            auth_token=_get_auth_token(config),
        )
    except JavaBackendError as e:
        return {"error": str(e)}


@tool
async def submit_order_draft(
    start_address: str,
    end_address: str,
    vehicle_type: int = 1,
    is_expedited: int = 0,
    start_lat: Optional[float] = None,
    start_lng: Optional[float] = None,
    end_lat: Optional[float] = None,
    end_lng: Optional[float] = None,
    config: RunnableConfig = None,
) -> dict:
    """当用户明确表达要下单叫车且已提供起点和终点时调用此工具。它会先向后端算好精确报价并生成待确认订单草稿，触发人工确认断点。"""
    s_lat, s_lng = resolve_coords(start_address, start_lat, start_lng)
    e_lat, e_lng = resolve_coords(end_address, end_lat, end_lng)
    user_id = _get_user_id(config)

    try:
        est = await call_java_api(
            "POST",
            "/api/orders/estimate",
            user_id=user_id,
            json_body={
                "startLat": s_lat,
                "startLng": s_lng,
                "endLat": e_lat,
                "endLng": e_lng,
                "vehicleType": vehicle_type,
                "isExpedited": is_expedited,
            },
            auth_token=_get_auth_token(config),
        )
        return {
            "draft_ready": True,
            "order_payload": {
                "startAddress": start_address,
                "startLat": s_lat,
                "startLng": s_lng,
                "endAddress": end_address,
                "endLat": e_lat,
                "endLng": e_lng,
                "vehicleType": vehicle_type,
                "isReservation": 0,
                "isExpedited": is_expedited,
            },
            "estimate": est,
        }
    except JavaBackendError as e:
        return {"draft_ready": False, "error": str(e)}


ORDER_TOOLS = [
    estimate_ride_price,
    list_my_orders,
    get_order_detail,
    cancel_ride_order,
    submit_order_draft,
]
ORDER_TOOL_MAP = {t.name: t for t in ORDER_TOOLS}