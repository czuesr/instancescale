package com.instancescale.template.service.api.api;

import com.instancescale.template.dto.req.user.UserApiLoginDTO;
import com.instancescale.template.dto.req.user.UserApiPasswordDTO;
import com.instancescale.template.dto.req.user.UserApiRegisterDTO;
import com.instancescale.template.dto.req.user.UserApiReqDTO;
import com.instancescale.template.dto.res.user.UserActionLogResDTO;
import com.instancescale.template.dto.res.user.UserApiResDTO;

import java.util.List;

/**
 * 用户用例服务契约。
 * <p>定义注册、查询、修改、删除与列表，不暴露 HTTP 与持久化细节。</p>
 */
public interface UserApiService {
    UserApiResDTO register(UserApiRegisterDTO req);
    UserApiResDTO login(UserApiLoginDTO req);
    UserApiResDTO me();
    UserApiResDTO get(Long id);
    void update(UserApiReqDTO req);
    void changePassword(UserApiPasswordDTO req);
    void delete(Long id);
    List<UserApiResDTO> list();

    /**
     * 查询当前用户最近的操作日志。
     *
     * @return 操作日志，最多 50 条
     */
    List<UserActionLogResDTO> logs();
}
