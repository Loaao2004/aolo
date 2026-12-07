package com.aolo.trade.banner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台创建/修改 Banner。
 */
@Data
public class BannerCreateDTO {

    @NotBlank(message = "标题不能为空")
    @Size(max = 100, message = "标题不能超过 100 位")
    private String title;

    @NotBlank(message = "图片地址不能为空")
    @Size(max = 500, message = "图片地址不能超过 500 位")
    private String imageUrl;

    @Size(max = 500, message = "跳转地址不能超过 500 位")
    private String linkUrl;

    /** 首期固定 HOME_TOP。 */
    private String position;

    private Integer sortOrder;

    private Boolean enabled;

    private LocalDateTime startTime;

    private LocalDateTime endTime;
}
