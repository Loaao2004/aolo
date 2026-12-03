package com.aolo.auth.vo;

import com.aolo.account.platform.vo.PlatformUserVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 平台登录结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlatformLoginVO {

    private String token;

    private PlatformUserVO platformUser;
}
