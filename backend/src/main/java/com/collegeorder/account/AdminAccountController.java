package com.collegeorder.account;

import com.collegeorder.account.dto.AccountQuery;
import com.collegeorder.account.dto.AccountView;
import com.collegeorder.account.dto.CreateMerchantRequest;
import com.collegeorder.common.ApiResponse;
import com.collegeorder.common.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员端账号接口。
 */
@RestController
@RequestMapping("/api/admin/accounts")
@RequiredArgsConstructor
public class AdminAccountController {

    private final AdminAccountService adminAccountService;

    @GetMapping
    public ApiResponse<PageResult<AccountView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String teacherStatus,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {
        AccountQuery query = new AccountQuery(keyword, role, status, teacherStatus, sort, order);
        return ApiResponse.ok(adminAccountService.listAccounts(page, size, query));
    }

    @PostMapping("/merchant")
    public ApiResponse<AccountView> createMerchant(@Valid @RequestBody CreateMerchantRequest request) {
        return ApiResponse.ok(adminAccountService.createMerchant(request));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<AccountView> changeStatus(@PathVariable Long id,
                                                 @Valid @RequestBody StatusRequest request) {
        return ApiResponse.ok(adminAccountService.changeStatus(id, request.status()));
    }

    /**
     * 教师认证申请列表。默认只看待审核（PENDING）。
     */
    @GetMapping("/teacher-applications")
    public ApiResponse<PageResult<AccountView>> teacherApplications(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(adminAccountService.listTeacherApplications(status, page, size));
    }

    /**
     * 审核教师认证：通过则升级为教师角色，驳回需填原因。
     */
    @PostMapping("/{id}/teacher-review")
    public ApiResponse<AccountView> reviewTeacher(@PathVariable Long id,
                                                  @Valid @RequestBody TeacherReviewRequest request) {
        return ApiResponse.ok(adminAccountService.reviewTeacher(id, request.approved(), request.note()));
    }

    public record StatusRequest(@NotBlank(message = "状态不能为空") String status) {
    }

    public record TeacherReviewRequest(
            @NotNull(message = "审核结果不能为空") Boolean approved,
            @Size(max = 255, message = "审核备注不能超过 255 字") String note) {
    }
}
