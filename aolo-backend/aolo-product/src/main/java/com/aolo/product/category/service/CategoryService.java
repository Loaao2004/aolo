package com.aolo.product.category.service;

import com.aolo.common.cache.CacheKeys;
import com.aolo.common.cache.CatalogCacheService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.category.dto.CategoryCreateDTO;
import com.aolo.product.category.dto.CategoryUpdateDTO;
import com.aolo.product.category.entity.Category;
import com.aolo.product.category.mapper.CategoryMapper;
import com.aolo.product.category.vo.CategorySampleProductVO;
import com.aolo.product.category.vo.CategoryVO;
import com.aolo.product.port.MerchantAccessPort;
import com.aolo.product.port.StoreQueryPort;
import com.aolo.product.port.dto.MerchantInfo;
import com.aolo.product.port.dto.StoreInfo;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.mapper.ProductMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商品分类服务。
 */
@Service
public class CategoryService {

    private static final Set<String> STATUS_SET = Set.of("NORMAL", "DISABLED");

    private final CategoryMapper categoryMapper;
    private final ProductMapper productMapper;
    private final StoreQueryPort storeQueryPort;
    private final MerchantAccessPort merchantAccessPort;
    private final CatalogCacheService catalogCache;

    public CategoryService(CategoryMapper categoryMapper,
                           ProductMapper productMapper,
                           StoreQueryPort storeQueryPort,
                           MerchantAccessPort merchantAccessPort,
                           CatalogCacheService catalogCache) {
        this.categoryMapper = categoryMapper;
        this.productMapper = productMapper;
        this.storeQueryPort = storeQueryPort;
        this.merchantAccessPort = merchantAccessPort;
        this.catalogCache = catalogCache;
    }

    public List<CategoryVO> tree(boolean onlyEnabled) {
        if (onlyEnabled) {
            List<CategoryVO> cached = catalogCache.get(CacheKeys.CATEGORY_TREE);
            if (cached != null) {
                return cached;
            }
        }
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<Category>()
                .orderByAsc(Category::getLevel, Category::getSort, Category::getId);
        if (onlyEnabled) {
            wrapper.eq(Category::getStatus, "NORMAL");
        }

        List<Category> categories = categoryMapper.selectList(wrapper);
        Map<Long, CategoryVO> nodeMap = new LinkedHashMap<>();
        for (Category category : categories) {
            nodeMap.put(category.getId(), CategoryVO.from(category));
        }

        List<CategoryVO> roots = new ArrayList<>();
        for (Category category : categories) {
            CategoryVO node = nodeMap.get(category.getId());
            Long parentId = category.getParentId();
            if (parentId == null || parentId == 0L) {
                roots.add(node);
                continue;
            }
            CategoryVO parent = nodeMap.get(parentId);
            if (parent != null) {
                parent.getChildren().add(node);
            }
        }
        if (onlyEnabled) {
            catalogCache.put(CacheKeys.CATEGORY_TREE, roots, CatalogCacheService.CATEGORY_TREE_TTL);
        }
        return roots;
    }

    /**
     * 买家端应隐藏的分类 ID：分类自身或任一祖先分类被禁用。
     * 分类恢复 NORMAL 后自动重新可见，不修改商品数据。
     */
    public Set<Long> hiddenCategoryIds() {
        List<Category> categories = categoryMapper.selectList(null);
        if (categories.isEmpty()) {
            return Set.of();
        }
        Map<Long, Category> byId = categories.stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));
        Set<Long> hidden = new HashSet<>();
        for (Category category : categories) {
            Category current = category;
            Set<Long> visited = new HashSet<>();
            while (current != null && visited.add(current.getId())) {
                if ("DISABLED".equals(current.getStatus())) {
                    hidden.add(category.getId());
                    break;
                }
                Long parentId = current.getParentId();
                current = parentId == null || parentId == 0L ? null : byId.get(parentId);
            }
        }
        return hidden;
    }

    /**
     * 返回分类下的第一件商品样例，包含该分类所有子分类。
     */
    public CategorySampleProductVO sampleProduct(Long id) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "分类不存在");
        }

        List<Long> categoryIds = new ArrayList<>();
        categoryIds.add(id);
        if (StringUtils.hasText(category.getPath())) {
            List<Category> descendants = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                    .likeRight(Category::getPath, category.getPath() + "/"));
            for (Category descendant : descendants) {
                categoryIds.add(descendant.getId());
            }
        }

        List<Product> products = productMapper.selectList(new LambdaQueryWrapper<Product>()
                .in(Product::getCategoryId, categoryIds)
                .orderByAsc(Product::getId)
                .last("LIMIT 1"));
        if (products.isEmpty()) {
            return null;
        }

        Product product = products.get(0);
        StoreInfo store = product.getStoreId() == null ? null : storeQueryPort.findStore(product.getStoreId());
        MerchantInfo merchant = product.getMerchantId() == null ? null : merchantAccessPort.findMerchant(product.getMerchantId());

        CategorySampleProductVO vo = new CategorySampleProductVO();
        vo.setProductId(product.getId());
        vo.setProductName(product.getName());
        vo.setMainImage(product.getMainImage());
        vo.setStoreId(product.getStoreId());
        vo.setStoreName(store == null ? null : store.getStoreName());
        vo.setMerchantId(product.getMerchantId());
        vo.setMerchantName(merchant == null ? null : merchant.getMerchantName());
        return vo;
    }

    @Transactional
    public Long create(CategoryCreateDTO dto) {
        long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        int level = 1;
        String parentPath = "";

        if (parentId > 0) {
            Category parent = categoryMapper.selectById(parentId);
            if (parent == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "父分类不存在");
            }
            if (!"NORMAL".equals(parent.getStatus())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "父分类已禁用");
            }
            if (parent.getLevel() >= 3) {
                throw new BizException(ErrorCode.BAD_REQUEST, "最多支持三级分类");
            }
            level = parent.getLevel() + 1;
            parentPath = parent.getPath();
        }

        Long sameNameCount = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                .eq(Category::getParentId, parentId)
                .eq(Category::getName, dto.getName()));
        if (sameNameCount != null && sameNameCount > 0) {
            throw new BizException(ErrorCode.CONFLICT, "同级分类名称已存在");
        }

        Category category = new Category();
        category.setParentId(parentId);
        category.setName(dto.getName());
        category.setLevel(level);
        category.setPath("");
        category.setIcon(dto.getIcon() == null ? "" : dto.getIcon());
        category.setSort(dto.getSort() == null ? 0 : dto.getSort());
        category.setStatus("NORMAL");
        categoryMapper.insert(category);

        String path = parentPath.isEmpty()
                ? String.valueOf(category.getId())
                : parentPath + "/" + category.getId();
        category.setPath(path);
        categoryMapper.updateById(category);
        catalogCache.evictCategoryChanged();
        return category.getId();
    }

    @Transactional
    public void update(Long id, CategoryUpdateDTO dto) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "分类不存在");
        }
        if (dto.getStatus() != null && !STATUS_SET.contains(dto.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类状态不合法");
        }
        if (StringUtils.hasText(dto.getName()) && !dto.getName().equals(category.getName())) {
            Long sameNameCount = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                    .eq(Category::getParentId, category.getParentId())
                    .eq(Category::getName, dto.getName())
                    .ne(Category::getId, id));
            if (sameNameCount != null && sameNameCount > 0) {
                throw new BizException(ErrorCode.CONFLICT, "同级分类名称已存在");
            }
        }

        Category update = new Category();
        update.setId(id);
        update.setName(dto.getName());
        update.setIcon(dto.getIcon());
        update.setSort(dto.getSort());
        update.setStatus(dto.getStatus());
        categoryMapper.updateById(update);
        catalogCache.evictCategoryChanged();
    }

    @Transactional
    public void delete(Long id) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "分类不存在");
        }

        Long children = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                .eq(Category::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException(ErrorCode.CONFLICT, "存在子分类，不能删除");
        }

        long products = categoryMapper.countProducts(id);
        if (products > 0) {
            throw new BizException(ErrorCode.CONFLICT, "分类下存在商品，不能删除");
        }

        categoryMapper.deleteById(id);
        catalogCache.evictCategoryChanged();
    }

    @Transactional
    public void updateStatus(Long id, String status) {
        if (!STATUS_SET.contains(status)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类状态不合法");
        }
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "分类不存在");
        }

        Category update = new Category();
        update.setId(id);
        update.setStatus(status);
        categoryMapper.updateById(update);
        catalogCache.evictCategoryChanged();
    }
}
