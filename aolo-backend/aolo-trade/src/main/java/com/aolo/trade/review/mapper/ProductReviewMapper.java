package com.aolo.trade.review.mapper;

import com.aolo.trade.review.entity.ProductReview;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;

@Mapper
public interface ProductReviewMapper extends BaseMapper<ProductReview> {

    @Select("SELECT COALESCE(AVG(rating), 0) FROM product_review "
            + "WHERE product_id = #{productId} AND status = 'PUBLISHED'")
    BigDecimal averageRating(@Param("productId") Long productId);
}
