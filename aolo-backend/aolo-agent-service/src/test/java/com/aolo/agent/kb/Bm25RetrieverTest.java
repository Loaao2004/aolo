package com.aolo.agent.kb;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RAG 检索核心：领域词抽取 + BM25 打分 + 文档切块。
 */
class Bm25RetrieverTest {

    private static final List<Bm25Retriever.Doc> DOCS = List.of(
            new Bm25Retriever.Doc("售后与退款规则",
                    "买家可在订单详情或“退款售后”页面发起售后，售后类型分为仅退款与退货退款。买家提交售后申请后由对应商家处理，商家在规定时间内未处理的，系统会自动同意售后申请。退款审核通过后按原支付渠道退回，到账时间以支付渠道为准。"),
            new Bm25Retriever.Doc("优惠券规则",
                    "优惠券分为可领取优惠券和已领取优惠券，买家可在领券中心领取。每张优惠券包含面额、使用门槛、有效期与当前状态。使用优惠券需要同时满足券面门槛与有效期要求，过期或已使用的优惠券不能再次使用。"),
            new Bm25Retriever.Doc("秒杀活动规则",
                    "限时秒杀活动在活动页展示，包含活动开始与结束时间、秒杀价格、活动库存和限购数量。秒杀商品库存有限，达到限购数量或库存售罄后无法继续下单。"),
            new Bm25Retriever.Doc("发货与物流规则",
                    "订单支付成功后由商家安排发货，订单状态会从待发货变为已发货。买家可以在我的订单或订单详情页查看发货状态与物流信息。"),
            new Bm25Retriever.Doc("人工客服说明",
                    "如果智能客服无法解决您的问题，可以在对话中点击转人工按钮，或直接发送转人工、人工客服、人工服务等消息。发起转人工后系统会标记用户已要求人工服务。")
    );

    @Test
    void afterSaleQueryHitsAfterSalePolicy() {
        List<Bm25Retriever.Hit> hits = Bm25Retriever.rank("怎么申请退款或退货", DOCS, 3, 0.9);
        assertFalse(hits.isEmpty());
        assertEquals("售后与退款规则", DOCS.get(hits.get(0).index()).title());
    }

    @Test
    void couponQueryHitsCouponPolicy() {
        List<Bm25Retriever.Hit> hits = Bm25Retriever.rank("优惠券的有效期和门槛怎么算", DOCS, 3, 0.9);
        assertFalse(hits.isEmpty());
        assertEquals("优惠券规则", DOCS.get(hits.get(0).index()).title());
    }

    @Test
    void seckillQueryHitsSeckillPolicy() {
        List<Bm25Retriever.Hit> hits = Bm25Retriever.rank("最近有什么秒杀活动，限购吗", DOCS, 3, 0.9);
        assertFalse(hits.isEmpty());
        assertEquals("秒杀活动规则", DOCS.get(hits.get(0).index()).title());
    }

    @Test
    void productRecommendationQueryDoesNotHitRules() {
        List<Bm25Retriever.Hit> hits = Bm25Retriever.rank("推荐 500 元以内的耳机", DOCS, 3, 0.9);
        assertTrue(hits.isEmpty(), "商品推荐类问题不应误召回平台规则片段");
    }

    @Test
    void longestDomainTermWins() {
        List<String> terms = Bm25Retriever.extractQueryTerms("怎么联系人工客服");
        assertTrue(terms.contains("人工客服"));
        assertFalse(terms.contains("人工"));
    }

    @Test
    void splitChunksMergesShortParagraphsAndSplitsLongOnes() {
        String body = "第一段。\n\n第二段。\n\n" + "很长的句子。".repeat(80);
        List<String> chunks = KnowledgeBaseService.splitChunks(body);
        assertTrue(chunks.size() >= 2);
        for (String chunk : chunks) {
            assertTrue(chunk.length() <= 260, "分块长度应不超过上限: " + chunk.length());
        }
        assertTrue(chunks.get(0).contains("第一段") && chunks.get(0).contains("第二段"));
    }
}
