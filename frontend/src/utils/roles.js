export const ROLE_LABELS = {
  STUDENT: '学生',
  TEACHER: '教师',
  MERCHANT: '商家',
  ADMIN: '管理员'
}

export const ROLE_TAG_TYPES = {
  STUDENT: 'success',
  TEACHER: 'success',
  MERCHANT: 'warning',
  ADMIN: 'danger'
}

export function homeForRole(role) {
  if (role === 'MERCHANT') return '/merchant'
  if (role === 'ADMIN') return '/admin/restaurants'
  return '/'
}

export const CUSTOMER_ROLES = ['STUDENT', 'TEACHER']

/** 教师认证状态文案 */
export const TEACHER_STATUS_LABELS = {
  NONE: '未申请',
  PENDING: '审核中',
  APPROVED: '已通过',
  REJECTED: '已驳回'
}

export const TEACHER_STATUS_TAG_TYPES = {
  NONE: 'info',
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger'
}
