package com.aolo.account.member.vo;

import com.aolo.account.member.entity.Member;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 买家信息返回对象，不包含密码。
 */
@Data
public class MemberVO {

    private Long id;
    private String username;
    private String nickname;
    private String avatar;
    private String phone;
    private String status;
    private LocalDateTime createTime;

    public static MemberVO from(Member member) {
        if (member == null) {
            return null;
        }
        MemberVO vo = new MemberVO();
        vo.setId(member.getId());
        vo.setUsername(member.getUsername());
        vo.setNickname(member.getNickname());
        vo.setAvatar(member.getAvatar());
        vo.setPhone(member.getPhone());
        vo.setStatus(member.getStatus());
        vo.setCreateTime(member.getCreateTime());
        return vo;
    }
}
