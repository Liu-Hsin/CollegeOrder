export const ROLE_LABELS = {
  STUDENT: '学生',
  TEACHER: '教师',
  MERCHANT: '商家',
  ADMIN: '管理员'
}

export const CUSTOMER_ROLES = ['STUDENT', 'TEACHER']

/** 教师认证状态文案 */
export const TEACHER_STATUS_LABELS = {
  NONE: '未申请',
  PENDING: '审核中',
  APPROVED: '已通过',
  REJECTED: '已驳回'
}

/** 教师认证状态标签色 */
export const TEACHER_STATUS_COLORS = {
  NONE: '#8a8f99',
  PENDING: '#d97706',
  APPROVED: '#0f6e56',
  REJECTED: '#d9480f'
}

/** 小程序端只有学生端，首页固定为点餐页 */
export function homeForRole(role) {
  return '/pages/home/index'
}
