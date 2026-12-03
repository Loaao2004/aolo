package com.aolo.product.category.vo;

import com.aolo.product.category.entity.Category;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 分类树节点。
 */
@Data
public class CategoryVO {

    private Long id;
    private Long parentId;
    private String name;
    private Integer level;
    private String path;
    private String icon;
    private Integer sort;
    private String status;
    private List<CategoryVO> children = new ArrayList<>();

    public static CategoryVO from(Category category) {
        if (category == null) {
            return null;
        }
        CategoryVO vo = new CategoryVO();
        vo.setId(category.getId());
        vo.setParentId(category.getParentId());
        vo.setName(category.getName());
        vo.setLevel(category.getLevel());
        vo.setPath(category.getPath());
        vo.setIcon(category.getIcon());
        vo.setSort(category.getSort());
        vo.setStatus(category.getStatus());
        return vo;
    }
}
