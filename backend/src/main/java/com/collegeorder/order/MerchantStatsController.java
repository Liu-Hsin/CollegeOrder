package com.collegeorder.order;

import com.collegeorder.common.ApiResponse;
import com.collegeorder.order.dto.MerchantStatsView;
import com.collegeorder.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家经营看板接口。
 */
@RestController
@RequestMapping("/api/merchant/stats")
@RequiredArgsConstructor
public class MerchantStatsController {

    private final MerchantStatsService merchantStatsService;

    /** @param days 统计区间：1（今天）、7、30，其他值按 7 处理 */
    @GetMapping
    public ApiResponse<MerchantStatsView> stats(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(merchantStatsService.stats(AuthContext.currentAccountId(), days));
    }
}
