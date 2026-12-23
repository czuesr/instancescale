package com.instancescale.template.converter.impl;

import com.instancescale.template.converter.UserResConverter;
import com.instancescale.template.crypto.SensitiveFieldCodec;
import com.instancescale.template.dto.res.user.UserApiResDTO;
import com.instancescale.template.dto.res.user.UserFeignResDTO;
import com.instancescale.template.persistence.po.UserPo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户对象转换器实现。
 * <p>
 * 手动实现转换逻辑，避免使用 MapStruct 等反射框架，性能更好。
 * </p>
 */
@Component
@RequiredArgsConstructor
public class UserResConverterImpl implements UserResConverter {

    private final SensitiveFieldCodec sensitiveFieldCodec;

    @Override
    public UserApiResDTO po2ApiDto(UserPo po) {
        if (po == null) {
            return null;
        }
        return UserApiResDTO.builder()
                .id(po.getId())
                .userNo(po.getUserNo())
                .phone(sensitiveFieldCodec.decrypt(po.getPhone()))
                .email(sensitiveFieldCodec.decrypt(po.getEmail()))
                .avatarFid(po.getAvatarFid())
                .nickname(po.getNickname())
                .bio(po.getBio())
                .status(po.getStatus() != null ? po.getStatus().getValue() : null)
                .registerChannel(po.getRegisterChannel() != null ? po.getRegisterChannel().getValue() : null)
                .userType(po.getUserType() != null ? po.getUserType().getValue() : null)
                .defaultLanguage(po.getDefaultLanguage())
                .emailNoticeEnabled(po.getEmailNoticeEnabled())
                .notificationEnabled(po.getNotificationEnabled())
                .createTime(po.getCreateTime())
                .modifyTime(po.getModifyTime())
                .build();
    }

    @Override
    public List<UserApiResDTO> poList2ApiDtoList(List<UserPo> poList) {
        if (poList == null) {
            return List.of();
        }
        List<UserApiResDTO> list = new ArrayList<>(poList.size());
        for (UserPo po : poList) {
            list.add(po2ApiDto(po));
        }
        return list;
    }

    @Override
    public UserFeignResDTO po2FeignDto(UserPo po) {
        if (po == null) {
            return null;
        }
        return UserFeignResDTO.builder()
                .id(po.getId())
                .userNo(po.getUserNo())
                .phone(sensitiveFieldCodec.decrypt(po.getPhone()))
                .email(sensitiveFieldCodec.decrypt(po.getEmail()))
                .nickname(po.getNickname())
                .status(po.getStatus() != null ? po.getStatus().getValue() : null)
                .userType(po.getUserType() != null ? po.getUserType().getValue() : null)
                .createTime(po.getCreateTime())
                .build();
    }

    @Override
    public List<UserFeignResDTO> poList2FeignDtoList(List<UserPo> poList) {
        if (poList == null) {
            return List.of();
        }
        List<UserFeignResDTO> list = new ArrayList<>(poList.size());
        for (UserPo po : poList) {
            list.add(po2FeignDto(po));
        }
        return list;
    }
}
