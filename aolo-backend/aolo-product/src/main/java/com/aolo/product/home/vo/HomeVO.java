package com.aolo.product.home.vo;

import com.aolo.product.category.vo.CategoryVO;
import com.aolo.product.spu.vo.ProductCardVO;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 买家端首页聚合数据。
 */
@Data
public class HomeVO {

    private List<Object> banners = new ArrayList<>();
    private List<CategoryVO> categoryTree = new ArrayList<>();
    private List<ProductCardVO> latestProducts = new ArrayList<>();
}
