package com.aolo.auth.service;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.member.entity.Member;
import com.aolo.account.member.mapper.MemberMapper;
import com.aolo.account.member.vo.MemberVO;
import com.aolo.auth.dto.MemberLoginDTO;
import com.aolo.auth.dto.MemberPasswordDTO;
import com.aolo.auth.dto.MemberRegisterDTO;
import com.aolo.auth.dto.MemberUpdateDTO;
import com.aolo.auth.vo.MemberLoginVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 买家认证服务。
 */
@Service
public class MemberAuthService {

    private final MemberMapper memberMapper;
    private final PasswordEncoder passwordEncoder;
    private final StpLogic memberStpLogic;

    public MemberAuthService(MemberMapper memberMapper,
                             PasswordEncoder passwordEncoder,
                             @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.memberMapper = memberMapper;
        this.passwordEncoder = passwordEncoder;
        this.memberStpLogic = memberStpLogic;
    }

    @Transactional
    public Long register(MemberRegisterDTO dto) {
        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "两次输入的密码不一致");
        }
        Long count = memberMapper.selectCount(new LambdaQueryWrapper<Member>()
                .eq(Member::getUsername, dto.getUsername()));
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在");
        }

        Member member = new Member();
        member.setUsername(dto.getUsername());
        member.setPassword(passwordEncoder.encode(dto.getPassword()));
        member.setNickname(StringUtils.hasText(dto.getNickname()) ? dto.getNickname() : dto.getUsername());
        member.setAvatar("");
        member.setStatus("NORMAL");
        memberMapper.insert(member);
        return member.getId();
    }

    public MemberLoginVO login(MemberLoginDTO dto) {
        Member member = memberMapper.selectOne(new LambdaQueryWrapper<Member>()
                .eq(Member::getUsername, dto.getUsername()));
        if (member == null || !passwordEncoder.matches(dto.getPassword(), member.getPassword())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!"NORMAL".equals(member.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }

        memberStpLogic.login(member.getId());
        return new MemberLoginVO(memberStpLogic.getTokenValue(), MemberVO.from(member));
    }

    public void logout() {
        memberStpLogic.logout();
    }

    public MemberVO profile() {
        Long memberId = memberStpLogic.getLoginIdAsLong();
        Member member = memberMapper.selectById(memberId);
        if (member == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return MemberVO.from(member);
    }

    @Transactional
    public void updateProfile(MemberUpdateDTO dto) {
        Long memberId = memberStpLogic.getLoginIdAsLong();
        Member update = new Member();
        update.setId(memberId);
        update.setNickname(dto.getNickname());
        update.setAvatar(dto.getAvatar());
        memberMapper.updateById(update);
    }

    @Transactional
    public void changePassword(MemberPasswordDTO dto) {
        Long memberId = memberStpLogic.getLoginIdAsLong();
        Member member = memberMapper.selectById(memberId);
        if (member == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), member.getPassword())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "原密码错误");
        }

        Member update = new Member();
        update.setId(memberId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        memberMapper.updateById(update);
        // 改密后注销全部旧会话，避免泄露的旧 Token 继续可用
        memberStpLogic.logout(memberId);
    }
}
