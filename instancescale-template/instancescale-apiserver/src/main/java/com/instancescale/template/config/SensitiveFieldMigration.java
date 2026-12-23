package com.instancescale.template.config;

import com.instancescale.template.crypto.SensitiveFieldCodec;
import com.instancescale.template.persistence.mapper.UserPoMapper;
import com.instancescale.template.persistence.po.UserPo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 把历史明文手机号和邮箱迁移成密文，并补齐查询哈希。覆盖已注销用户。
 */
@Slf4j
@Component
@Order(0)
@RequiredArgsConstructor
public class SensitiveFieldMigration implements CommandLineRunner {

    private static final int BATCH = 500;

    private final UserPoMapper userPoMapper;
    private final SensitiveFieldCodec codec;

    @Override
    public void run(String... args) {
        int offset = 0;
        int migrated = 0;
        while (true) {
            List<UserPo> users = userPoMapper.selectSensitiveBatch(offset, BATCH);
            if (users == null || users.isEmpty()) {
                break;
            }
            for (UserPo user : users) {
                if (migrate(user)) {
                    userPoMapper.updateSensitiveFields(user);
                    migrated++;
                }
            }
            if (users.size() < BATCH) {
                break;
            }
            offset += BATCH;
        }
        if (migrated > 0) {
            log.info("已迁移 {} 个用户的手机号/邮箱为密文", migrated);
        }
    }

    private boolean migrate(UserPo user) {
        boolean dirty = false;
        if (StringUtils.hasText(user.getPhone()) && codec.looksPlain(user.getPhone())) {
            String plain = user.getPhone();
            user.setPhoneHash(codec.hash(plain));
            user.setPhone(codec.encrypt(plain));
            dirty = true;
        } else if (StringUtils.hasText(user.getPhone())) {
            String plain = codec.decrypt(user.getPhone());
            String expected = codec.hash(plain);
            if (!expected.equals(user.getPhoneHash())) {
                user.setPhoneHash(expected);
                dirty = true;
            }
        }
        if (StringUtils.hasText(user.getEmail()) && codec.looksPlain(user.getEmail())) {
            String plain = user.getEmail();
            user.setEmailHash(codec.hash(plain));
            user.setEmail(codec.encrypt(plain));
            dirty = true;
        } else if (StringUtils.hasText(user.getEmail())) {
            String plain = codec.decrypt(user.getEmail());
            String expected = codec.hash(plain);
            if (!expected.equals(user.getEmailHash())) {
                user.setEmailHash(expected);
                dirty = true;
            }
        }
        return dirty;
    }
}
