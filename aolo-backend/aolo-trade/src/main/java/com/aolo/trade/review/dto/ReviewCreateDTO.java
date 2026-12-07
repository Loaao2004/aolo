package com.aolo.trade.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 买家提交评价。
 */
@Data
public class ReviewCreateDTO {

    @NotNull(message = "订单项不能为空")
    private Long orderItemId;

    @NotNull(message = "评分不能为空")
    @Min(value = 1, message = "评分不能小于 1")
    @Max(value = 5, message = "评分不能大于 5")
    private Integer rating;

    @Size(max = 1000, message = "评价内容不能超过 1000 位")
    private String content;

    private List<String> images;

    private Boolean anonymous;
}
