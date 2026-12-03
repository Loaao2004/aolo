package com.aolo.auth.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 买家资料修改参数。
 */
@Data
public class MemberUpdateDTO {

    @Size(max = 64, message = "昵称不能超过 64 位")
    private String nickname;

    @Size(max = 500, message = "头像地址不能超过 500 位")
    private String avatar;
}
