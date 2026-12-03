package com.aolo.trade.cart.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.trade.cart.dto.CartAddDTO;
import com.aolo.trade.cart.dto.CartCheckedDTO;
import com.aolo.trade.cart.dto.CartItemCheckedDTO;
import com.aolo.trade.cart.dto.CartUpdateDTO;
import com.aolo.trade.cart.service.CartService;
import com.aolo.trade.cart.vo.CartAddResultVO;
import com.aolo.trade.cart.vo.CartCountVO;
import com.aolo.trade.cart.vo.CartVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 买家购物车接口。
 */
@Tag(name = "买家购物车")
@RestController
@RequestMapping("/api/member/cart")
public class MemberCartController {

    private final CartService cartService;
    private final StpLogic memberStpLogic;

    public MemberCartController(CartService cartService,
                                @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.cartService = cartService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "购物车列表")
    @GetMapping
    public R<CartVO> getCart() {
        return R.ok(cartService.getCart(memberStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "加入购物车")
    @PostMapping("/items")
    public R<CartAddResultVO> add(@Valid @RequestBody CartAddDTO dto) {
        Long itemId = cartService.add(memberStpLogic.getLoginIdAsLong(), dto);
        return R.ok(new CartAddResultVO(itemId));
    }

    @Operation(summary = "修改购物车项数量或勾选")
    @PutMapping("/items/{id}")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody CartUpdateDTO dto) {
        cartService.updateItem(memberStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }

    @Operation(summary = "删除购物车项")
    @DeleteMapping("/items/{id}")
    public R<Void> delete(@PathVariable Long id) {
        cartService.delete(memberStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }

    @Operation(summary = "勾选/取消勾选单个商品")
    @PutMapping("/items/{id}/checked")
    public R<Void> checkItem(@PathVariable Long id, @Valid @RequestBody CartItemCheckedDTO dto) {
        cartService.checkItem(memberStpLogic.getLoginIdAsLong(), id, dto.getChecked());
        return R.ok();
    }

    @Operation(summary = "全选/取消全选")
    @PutMapping("/checked")
    public R<Void> checkAll(@Valid @RequestBody CartCheckedDTO dto) {
        cartService.checkAll(memberStpLogic.getLoginIdAsLong(), dto.getChecked(), dto.getStoreId());
        return R.ok();
    }

    @Operation(summary = "删除失效商品")
    @DeleteMapping("/invalid")
    public R<Void> deleteInvalid() {
        cartService.deleteInvalid(memberStpLogic.getLoginIdAsLong());
        return R.ok();
    }

    @Operation(summary = "购物车数量统计")
    @GetMapping("/count")
    public R<CartCountVO> count() {
        return R.ok(cartService.count(memberStpLogic.getLoginIdAsLong()));
    }
}
