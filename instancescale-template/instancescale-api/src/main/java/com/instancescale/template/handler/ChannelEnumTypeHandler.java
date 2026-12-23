package com.instancescale.template.handler;

import com.instancescale.model.handler.AbstractByteEnumTypeHandler;
import com.instancescale.template.enums.ChannelEnum;

/**
 * @author InstanceScale
 * @date 2026/5/26  1:39
 * @description
 */
public class ChannelEnumTypeHandler extends AbstractByteEnumTypeHandler<ChannelEnum> {
    public ChannelEnumTypeHandler() {
        super(ChannelEnum.class);
    }
}
