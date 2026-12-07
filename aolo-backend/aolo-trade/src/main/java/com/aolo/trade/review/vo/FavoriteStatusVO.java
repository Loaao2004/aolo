package com.aolo.trade.review.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 收藏状态。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FavoriteStatusVO {

    private Boolean favorited;

    private Long favoriteCount;
}
