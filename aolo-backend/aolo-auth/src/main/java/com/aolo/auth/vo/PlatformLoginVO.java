package com.aolo.auth.vo;

import com.aolo.account.platform.vo.PlatformMenuVO;
import com.aolo.account.platform.vo.PlatformUserVO;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 平台登录结果。
 */
@Data
@NoArgsConstructor
public class PlatformLoginVO {

    private String token;

    private PlatformUserVO platformUser;

    private List<String> permissions;

    private List<PlatformMenuVO> menus;
}
