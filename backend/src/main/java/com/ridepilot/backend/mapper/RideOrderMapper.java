package com.ridepilot.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ridepilot.backend.entity.RideOrder;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RideOrderMapper extends BaseMapper<RideOrder> {
}
