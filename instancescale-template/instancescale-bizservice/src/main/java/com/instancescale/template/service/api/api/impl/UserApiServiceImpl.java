package com.instancescale.template.service.api.api.impl;

import com.instancescale.common.context.UserContext;
import com.instancescale.lock.annotation.DistributedLock;
import com.instancescale.model.errorcode.BaseErrorCode;
import com.instancescale.model.exception.InstanceScaleException;
import com.instancescale.rocketmq.config.RocketMQProperties;
import com.instancescale.rocketmq.template.localmessage.core.LocalMessageTemplate;
import com.instancescale.template.dto.req.user.UserApiLoginDTO;
import com.instancescale.template.dto.req.user.UserApiPasswordDTO;
import com.instancescale.template.dto.req.user.UserApiRegisterDTO;
import com.instancescale.template.dto.req.user.UserApiReqDTO;
import com.instancescale.template.dto.res.user.UserActionLogResDTO;
import com.instancescale.template.dto.res.user.UserApiResDTO;
import com.instancescale.template.enums.ChannelEnum;
import com.instancescale.template.enums.UserStatusEnum;
import com.instancescale.template.enums.UserTypeEnum;
import com.instancescale.template.converter.UserResConverter;
import com.instancescale.template.mq.body.UserRegisterMqBody;
import com.instancescale.template.mq.constants.MqConstants;
import com.instancescale.template.persistence.mapper.UserActionLogPoMapper;
import com.instancescale.template.persistence.po.UserActionLogPo;
import com.instancescale.template.persistence.po.UserPo;
import com.instancescale.template.service.api.api.UserApiService;
import com.instancescale.template.service.domain.UserDomainService;
import com.instancescale.userlog.annotation.UserLog;
import com.instancescale.userlog.enums.UserActionType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 用户用例编排实现。
 * <p>负责校验、防重、锁与事务，数据访问委托 {@link UserDomainService}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserApiServiceImpl implements UserApiService {

    private final UserDomainService userDomainService;
    private final UserResConverter userResConverter;
    private final LocalMessageTemplate localMessageTemplate;
    private final RocketMQProperties rocketMQProperties;
    private final BCryptPasswordEncoder passwordEncoder;
    private final UserActionLogPoMapper userActionLogPoMapper;
    private final com.instancescale.template.persistence.dao.OrderDao orderDao;
    private final com.instancescale.template.persistence.dao.ProductDao productDao;
    @Value("${instancescale.template.demo-login-enabled:true}")
    private boolean demoLoginEnabled;
    private final com.instancescale.template.crypto.SensitiveFieldCodec sensitiveFieldCodec;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserApiResDTO register(UserApiRegisterDTO req) {
        if (userDomainService.existsByPhone(req.getPhone())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "该手机号已注册");
        }
        String nickname = blankToNull(req.getNickname());
        String email = blankToNull(req.getEmail());
        if (nickname != null && userDomainService.existsByNickname(nickname)) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "该昵称已被占用");
        }
        if (email != null && userDomainService.existsByEmail(email)) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "该邮箱已注册");
        }
        String userNo = "U" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        UserPo userPo = UserPo.builder()
                .userNo(userNo)
                .phone(sensitiveFieldCodec.encrypt(req.getPhone()))
                .phoneHash(sensitiveFieldCodec.hash(req.getPhone()))
                .email(sensitiveFieldCodec.encrypt(email))
                .emailHash(sensitiveFieldCodec.hash(email))
                .password(passwordEncoder.encode(req.getPassword()))
                .nickname(nickname)
                .status(UserStatusEnum.NORMAL)
                .registerChannel(ChannelEnum.DEVICE)
                .userType(UserTypeEnum.NORMAL)
                .defaultLanguage("zh-CN")
                .emailNoticeEnabled(true)
                .notificationEnabled(true)
                .build();
        userDomainService.save(userPo);
        UserPo saved = userDomainService.getById(userPo.getId());
        if (saved != null) {
            userPo = saved;
        }

        String messageId = UUID.randomUUID().toString().replace("-", "");
        UserRegisterMqBody body = new UserRegisterMqBody();
        body.setMessageId(messageId);
        body.setUserNo(userNo);
        body.setNickname(nickname);
        body.setRegisterTime(OffsetDateTime.now(java.time.ZoneOffset.UTC));
        localMessageTemplate.sendInTransaction(
                messageId,
                userNo,
                rocketMQProperties.resolveTopic(MqConstants.REGISTER_TOPIC_NAME),
                MqConstants.UserRegisterTag.REGISTER,
                body,
                () -> log.info("用户注册消息已入表: userNo={}", userNo)
        );
        log.info("用户注册成功: userNo={}", userNo);
        return userResConverter.po2ApiDto(userPo);
    }

    @Override
    public UserApiResDTO login(UserApiLoginDTO req) {
        if (!demoLoginEnabled && "13800000001".equals(req.getPhone())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "手机号或密码错误");
        }
        UserPo userPo = userDomainService.getByPhone(req.getPhone());
        if (userPo == null || !StringUtils.hasText(userPo.getPassword())
                || !passwordEncoder.matches(req.getPassword(), userPo.getPassword())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "手机号或密码错误");
        }
        if (userPo.getStatus() != UserStatusEnum.NORMAL) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "账号不可用");
        }
        log.info("用户登录成功: userNo={}", userPo.getUserNo());
        return userResConverter.po2ApiDto(userPo);
    }

    @Override
    public UserApiResDTO me() {
        UserPo userPo = userDomainService.getByUserNo(currentUserNo());
        if (userPo == null) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "用户不存在");
        }
        if (userPo.getStatus() != UserStatusEnum.NORMAL) {
            throw new InstanceScaleException(BaseErrorCode.USER_NOT_LOGIN, "账号不可用");
        }
        return userResConverter.po2ApiDto(userPo);
    }

    @Override
    public UserApiResDTO get(Long id) {
        UserPo userPo = requireSelf(id);
        return userResConverter.po2ApiDto(userPo);
    }

    @Override
    @DistributedLock(key = "#req.id", waitTime = 5)
    @UserLog(type = UserActionType.UPDATE, module = "用户管理", desc = "修改用户信息")
    @Transactional(rollbackFor = Exception.class)
    public void update(UserApiReqDTO req) {
        UserPo userPo = requireSelf(req.getId());
        if (req.getPhone() != null) {
            if (!req.getPhone().matches("^1\\d{10}$")) {
                throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "手机号格式不正确");
            }
            UserPo occupied = userDomainService.getByPhone(req.getPhone());
            if (occupied != null && !occupied.getId().equals(userPo.getId())) {
                throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "该手机号已注册");
            }
            userPo.setPhone(sensitiveFieldCodec.encrypt(req.getPhone()));
            userPo.setPhoneHash(sensitiveFieldCodec.hash(req.getPhone()));
        }
        if (req.getEmail() != null) {
            String email = blankToNull(req.getEmail());
            if (email != null && !email.contains("@")) {
                throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "邮箱格式不正确");
            }
            if (email != null) {
                UserPo occupied = userDomainService.getByEmail(email);
                if (occupied != null && !occupied.getId().equals(userPo.getId())) {
                    throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "该邮箱已注册");
                }
            }
            userPo.setEmail(sensitiveFieldCodec.encrypt(email));
            userPo.setEmailHash(sensitiveFieldCodec.hash(email));
        }
        if (req.getNickname() != null) {
            String nickname = blankToNull(req.getNickname());
            if (nickname != null
                    && !nickname.equals(userPo.getNickname())
                    && userDomainService.existsByNickname(nickname)) {
                throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "该昵称已被占用");
            }
            userPo.setNickname(nickname);
        }
        if (req.getBio() != null) userPo.setBio(blankToNull(req.getBio()));
        if (req.getAvatarFid() != null) userPo.setAvatarFid(blankToNull(req.getAvatarFid()));
        if (req.getDefaultLanguage() != null) userPo.setDefaultLanguage(req.getDefaultLanguage());
        if (req.getEmailNoticeEnabled() != null) userPo.setEmailNoticeEnabled(req.getEmailNoticeEnabled());
        if (req.getNotificationEnabled() != null) userPo.setNotificationEnabled(req.getNotificationEnabled());
        userDomainService.update(new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<UserPo>()
                .eq(UserPo::getId, userPo.getId())
                .set(UserPo::getPhone, userPo.getPhone())
                .set(UserPo::getPhoneHash, userPo.getPhoneHash())
                .set(UserPo::getEmail, userPo.getEmail())
                .set(UserPo::getEmailHash, userPo.getEmailHash())
                .set(UserPo::getNickname, userPo.getNickname())
                .set(UserPo::getBio, userPo.getBio())
                .set(UserPo::getAvatarFid, userPo.getAvatarFid())
                .set(UserPo::getDefaultLanguage, userPo.getDefaultLanguage())
                .set(UserPo::getEmailNoticeEnabled, userPo.getEmailNoticeEnabled())
                .set(UserPo::getNotificationEnabled, userPo.getNotificationEnabled())
                .set(UserPo::getModifyTime, OffsetDateTime.now(java.time.ZoneOffset.UTC)));
    }

    @Override
    @UserLog(type = UserActionType.UPDATE, module = "用户管理", desc = "修改密码")
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(UserApiPasswordDTO req) {
        UserPo userPo = userDomainService.getByUserNo(currentUserNo());
        if (userPo == null) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "用户不存在");
        }
        if (!StringUtils.hasText(userPo.getPassword())
                || !passwordEncoder.matches(req.getOldPassword(), userPo.getPassword())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "原密码不正确");
        }
        if (req.getOldPassword().equals(req.getNewPassword())) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "新密码不能与原密码相同");
        }
        userPo.setPassword(passwordEncoder.encode(req.getNewPassword()));
        userDomainService.updateById(userPo);
    }

    @Override
    @UserLog(type = UserActionType.DELETE, module = "用户管理", desc = "删除用户")
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        UserPo userPo = requireSelf(id);
        cancelUnpaidOrders(userPo.getUserNo());
        userDomainService.update(new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<UserPo>()
                .eq(UserPo::getId, userPo.getId())
                .set(UserPo::getPhone, null)
                .set(UserPo::getPhoneHash, null)
                .set(UserPo::getEmail, null)
                .set(UserPo::getEmailHash, null)
                .set(UserPo::getPassword, null)
                .set(UserPo::getNickname, null)
                .set(UserPo::getBio, null)
                .set(UserPo::getAvatarFid, null));
        userDomainService.removeById(id);
    }

    private void cancelUnpaidOrders(String userNo) {
        java.util.List<com.instancescale.template.persistence.po.OrderPo> orders = orderDao.listByUserNo(userNo);
        for (com.instancescale.template.persistence.po.OrderPo order : orders) {
            if (order.getStatus() != null
                    && order.getStatus() == com.instancescale.template.enums.OrderStatusEnum.UNPAID.getCode()
                    && orderDao.casStatus(order.getId(), userNo,
                    com.instancescale.template.enums.OrderStatusEnum.UNPAID.getCode(),
                    com.instancescale.template.enums.OrderStatusEnum.CANCELLED.getCode())
                    && order.getProductId() != null && order.getQuantity() != null) {
                productDao.updateStock(order.getProductId(), order.getQuantity());
            }
        }
    }

    @Override
    public List<UserApiResDTO> list() {
        UserPo self = userDomainService.getByUserNo(currentUserNo());
        if (self == null) {
            return List.of();
        }
        return userResConverter.poList2ApiDtoList(List.of(self));
    }

    @Override
    public List<UserActionLogResDTO> logs() {
        List<UserActionLogPo> rows = userActionLogPoMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<UserActionLogPo>()
                        .eq(UserActionLogPo::getUserNo, currentUserNo())
                        .orderByDesc(UserActionLogPo::getCreateTime)
                        .last("LIMIT 50"));
        return rows.stream().map(this::toLogDto).toList();
    }

    private UserActionLogResDTO toLogDto(UserActionLogPo po) {
        UserActionLogResDTO dto = new UserActionLogResDTO();
        dto.setLogId(po.getLogId());
        dto.setActionType(po.getActionType());
        dto.setActionDesc(po.getActionDesc());
        dto.setModule(po.getModule());
        dto.setRequestUrl(po.getRequestUrl());
        dto.setRequestMethod(po.getRequestMethod());
        dto.setClientIp(po.getClientIp());
        dto.setTraceId(po.getTraceId());
        dto.setSuccess(po.getSuccess());
        dto.setDuration(po.getDuration());
        dto.setCreateTime(po.getCreateTime());
        return dto;
    }

    private UserPo requireSelf(Long id) {
        if (id == null || id < 1) {
            throw new InstanceScaleException(BaseErrorCode.INVALID_PARAMETER, "用户ID不合法");
        }
        UserPo userPo = userDomainService.getById(id);
        if (userPo == null) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "用户不存在");
        }
        if (!currentUserNo().equals(userPo.getUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.RESOURCE_NOT_FOUND, "用户不存在");
        }
        return userPo;
    }

    private static String blankToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private static String currentUserNo() {
        UserContext context = UserContext.get();
        if (context == null || !StringUtils.hasText(context.getUserNo())) {
            throw new InstanceScaleException(BaseErrorCode.USER_NOT_LOGIN);
        }
        return context.getUserNo();
    }
}
