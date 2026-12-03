package com.aolo.auth.vo;

import com.aolo.account.member.vo.MemberVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 买家登录结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MemberLoginVO {

    private String token;

    private MemberVO member;
}
