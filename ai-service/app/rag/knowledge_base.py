from dataclasses import dataclass


@dataclass(frozen=True)
class KnowledgeDoc:
    doc_id: str
    category: str
    title: str
    content: str


RIDE_PILOT_DOCS: list[KnowledgeDoc] = [
    KnowledgeDoc(
        doc_id="rule-price-01",
        category="计价规则",
        title="RidePilot 各车型基础计价标准",
        content=(
            "RidePilot 提供三种车型：1）快车：起步价10元（含3公里），超出部分2.4元/公里；"
            "2）优享：起步价15元（含3公里），超出部分3.2元/公里；"
            "3）专车：起步价22元（含3公里），超出部分4.5元/公里。"
            "若乘客勾选加急叫车，将额外收取5元加急调度费。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-price-02",
        category="计价规则",
        title="预估一口价与实际车费说明",
        content=(
            "下单时页面展示的为预估一口价（按起终点道路估算里程计算）。"
            "行程结束时系统将根据司机实际行驶里程结算最终车费（realPrice）。"
            "如对行程结束后费用有异议，可在订单详情页提交费用争议工单核查。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-cancel-01",
        category="取消规则",
        title="普通订单免费取消与限制条件",
        content=(
            "乘客在订单处于“已创建（待接单）”或“司机已接单（未到达上车点）”状态时，"
            "可随时免费取消订单，不收取任何违约金。"
            "一旦司机到达起点或乘客核销安全码进入“行程中”状态，不可直接自助取消，需联系客服或先结束行程。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-cancel-02",
        category="取消规则",
        title="超时未接单系统自动取消规则",
        content=(
            "普通实时单下单后若长时间无司机接单，系统延迟队列会在超时阈值到达后自动触发取消，"
            "取消方标记为“系统超时取消（cancelRole=3）”，不会对乘客信用产生任何不良影响。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-reservation-01",
        category="预约单规则",
        title="预约打车下单与发车说明",
        content=(
            "选择预约单（isReservation=1）时必须明确填写预约上车时间（scheduledTime）。"
            "建议至少提前30分钟预约，预约单在司机未到达约定上车点前同样支持免费取消。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-safety-01",
        category="安全须知",
        title="4位上车安全码核销制度",
        content=(
            "为防止上错车或司机提前误点开始计费，系统在下单时会生成4位随机数字安全码（safetyCode）。"
            "司机到达上车点后，乘客需口头向司机提供该4位安全码，司机核销通过后方可开始行程并计费。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-safety-02",
        category="安全须知",
        title="乘车安全与紧急联系规范",
        content=(
            "上车前请核对订单中的司机信息及车牌号；行程中若发现司机绕路、危险驾驶或身体不适，"
            "可随时要求在安全路段靠边停车，并通过平台安全中心或提交安全问题工单联系人工客服介入。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-support-01",
        category="售后服务",
        title="物品遗失与售后工单处理",
        content=(
            "若乘客在车上遗失物品，可通过订单详情关联发起“物品遗失”工单，客服将协助联系接单司机核实。"
            "常见售后工单类型包括：物品遗失、费用争议、服务投诉、安全问题及其他。"
        ),
    ),
    KnowledgeDoc(
        doc_id="rule-pay-01",
        category="支付规则",
        title="行程结束与订单支付说明",
        content=(
            "司机点击结束行程后，订单进入“已完成待支付（状态50）”状态，乘客可在订单页面完成支付。"
            "若存在未支付的历史订单，建议先完成支付后再发起新的出行订单。"
        ),
    ),
]
