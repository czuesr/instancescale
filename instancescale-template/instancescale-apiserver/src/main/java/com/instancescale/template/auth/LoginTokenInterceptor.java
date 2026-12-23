package com.instancescale.template.auth;

import com.instancescale.common.context.UserContext;
import com.instancescale.template.enums.UserStatusEnum;
import com.instancescale.template.persistence.po.UserPo;
import com.instancescale.template.service.domain.UserDomainService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 用 {@code Authorization: Bearer} 登录令牌填充 {@link UserContext}。
 * 冻结或注销用户的已有令牌立即失效。
 */
@Component
public class LoginTokenInterceptor implements HandlerInterceptor {

    private final LoginTokenService loginTokenService;
    private final UserDomainService userDomainService;

    public LoginTokenInterceptor(LoginTokenService loginTokenService, UserDomainService userDomainService) {
        this.loginTokenService = loginTokenService;
        this.userDomainService = userDomainService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String token = resolveToken(request);
        if (!StringUtils.hasText(token)) {
            return true;
        }
        String userNo = loginTokenService.resolve(token);
        if (!StringUtils.hasText(userNo)) {
            return true;
        }
        UserPo userPo = userDomainService.getByUserNo(userNo);
        if (userPo == null || userPo.getStatus() != UserStatusEnum.NORMAL) {
            loginTokenService.revoke(token);
            return true;
        }
        UserContext context = UserContext.get();
        if (context == null) {
            context = new UserContext();
        }
        context.setUserNo(userNo);
        context.setTokenId(token);
        UserContext.set(context);
        return true;
    }

    static String resolveToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (StringUtils.hasText(authorization) && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return authorization.substring(7).trim();
        }
        return null;
    }
}
