package com.aolo.account.merchant.penalty.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商家处罚参数。
 */
@Data
public class PenaltyCreateDTO {

    @NotBlank(message = "处罚类型不能为空")
    @Pattern(regexp = "WARNING|SUSPEND|BAN", message = "处罚类型只能为 WARNING、SUSPEND 或 BAN")
    private String penaltyType;

    @NotBlank(message = "处罚原因不能为空")
    @Size(max = 500, message = "处罚原因不能超过 500 个字符")
    private String reason;

    private LocalDateTime endTime;
}
