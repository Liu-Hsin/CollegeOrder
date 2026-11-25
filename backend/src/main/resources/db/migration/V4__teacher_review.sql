-- 教师认证审核：注册时选择教师的身份需要管理员审核
-- teacher_status: NONE=未申请 / PENDING=审核中 / APPROVED=已通过 / REJECTED=已驳回
-- 审核通过前账号按学生权限使用，role 仍为 STUDENT，拿不到教师折扣/预约取餐/教师专用餐厅。

ALTER TABLE account
    ADD COLUMN teacher_status VARCHAR(20) NOT NULL DEFAULT 'NONE' COMMENT '教师认证状态 NONE/PENDING/APPROVED/REJECTED' AFTER status,
    ADD COLUMN staff_no VARCHAR(50) NULL COMMENT '工号' AFTER teacher_status,
    ADD COLUMN department VARCHAR(100) NULL COMMENT '所属部门' AFTER staff_no,
    ADD COLUMN real_name VARCHAR(50) NULL COMMENT '真实姓名' AFTER department,
    ADD COLUMN teacher_reviewed_at DATETIME(6) NULL COMMENT '审核时间' AFTER real_name,
    ADD COLUMN teacher_review_note VARCHAR(255) NULL COMMENT '审核备注或驳回原因' AFTER teacher_reviewed_at;

-- 存量账号：本来就是教师的视为已通过认证，其余保持未申请
UPDATE account SET teacher_status = 'APPROVED' WHERE role = 'TEACHER';
