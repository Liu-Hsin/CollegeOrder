<script setup>
import { reactive, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { userApi } from '../../api'
import { confirmAction } from '../../utils/dialog'
import { requireSession } from '../../utils/session'

const addresses = ref([])
const loading = ref(false)
const editingId = ref(null)
const saving = ref(false)
const showForm = ref(false)

/** 是否从结算页进入：只有这种来源才回传新建地址 id，避免影响「我的 → 地址管理」 */
const fromCheckout = ref(false)

const form = reactive({
  contactName: '',
  contactPhone: '',
  area: '',
  building: '',
  room: '',
  defaultAddress: false
})

function toast(title, icon = 'none') {
  uni.showToast({ title, icon, duration: 2200 })
}

async function load() {
  loading.value = true
  try {
    addresses.value = await userApi.addresses()
  } catch (error) {
    toast(error.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    contactName: '',
    contactPhone: '',
    area: '',
    building: '',
    room: '',
    defaultAddress: addresses.value.length === 0
  })
  showForm.value = true
}

function openEdit(address) {
  editingId.value = address.id
  Object.assign(form, {
    contactName: address.contactName,
    contactPhone: address.contactPhone,
    area: address.area,
    building: address.building,
    room: address.room,
    defaultAddress: address.defaultAddress
  })
  showForm.value = true
}

async function save() {
  if (!form.contactName.trim()) {
    toast('请输入收件人')
    return
  }
  if (!/^1[3-9]\d{9}$/.test(form.contactPhone)) {
    toast('手机号格式不正确')
    return
  }
  if (!form.area.trim() || !form.building.trim() || !form.room.trim()) {
    toast('请填全校区、宿舍楼与房间号')
    return
  }

  saving.value = true
  try {
    if (editingId.value) {
      await userApi.updateAddress(editingId.value, { ...form })
    } else {
      const created = await userApi.createAddress({ ...form })
      // 从结算页进来时回传新地址 id：用户返回后结算页会直接选中它。
      // 不自动跳回结算页——用户可能想一次加几条地址。
      if (fromCheckout.value && created?.id) {
        uni.setStorageSync('co_checkout_focus_address', created.id)
      }
    }
    toast('地址已保存', 'success')
    showForm.value = false
    await load()
  } catch (error) {
    toast(error.message)
  } finally {
    saving.value = false
  }
}

async function remove(address) {
  const ok = await confirmAction({
    title: '删除地址',
    content: `确定删除「${address.fullAddress}」吗？`,
    confirmText: '删除',
    cancelText: '取消'
  })
  if (!ok) return
  try {
    await userApi.deleteAddress(address.id)
    toast('已删除')
    await load()
  } catch (error) {
    toast(error.message)
  }
}

async function setDefault(address) {
  try {
    await userApi.setDefaultAddress(address.id)
    toast('已设为默认地址', 'success')
    await load()
  } catch (error) {
    toast(error.message)
  }
}

onLoad((options) => {
  fromCheckout.value = options?.from === 'checkout'
})

onShow(async () => {
  if (!(await requireSession())) return
  load()
})
</script>

<template>
  <view class="page">
    <view class="page-header">
      <text class="page-title">地址管理</text>
      <text class="page-subtitle">共 {{ addresses.length }} 个收货地址</text>
    </view>

    <view v-if="loading" class="empty-block">加载中…</view>

    <view v-else-if="addresses.length === 0" class="empty-block">
      还没有收货地址，添加一个吧
    </view>

    <view v-else class="addr-list">
      <view v-for="addr in addresses" :key="addr.id" class="addr-card">
        <view class="addr-main">
          <view class="addr-line">
            <text class="addr-name">{{ addr.contactName }}</text>
            <text class="muted">{{ addr.contactPhone }}</text>
            <text v-if="addr.defaultAddress" class="addr-default">默认</text>
          </view>
          <text class="addr-text">{{ addr.fullAddress }}</text>
        </view>

        <view class="addr-actions">
          <text class="mini-btn" @click="openEdit(addr)">编辑</text>
          <text v-if="!addr.defaultAddress" class="mini-btn" @click="setDefault(addr)">
            设为默认
          </text>
          <text class="mini-btn danger" @click="remove(addr)">删除</text>
        </view>
      </view>
    </view>

    <view class="footer-bar">
      <button class="btn-primary add-btn" @click="openCreate">+ 新增地址</button>
    </view>

    <!-- 编辑抽屉 -->
    <view v-if="showForm" class="mask" @click="showForm = false">
      <view class="sheet" @click.stop>
        <view class="sheet-head">
          <text class="sheet-title">{{ editingId ? '编辑地址' : '新增地址' }}</text>
          <text class="sheet-close" @click="showForm = false">×</text>
        </view>

        <scroll-view class="sheet-body" scroll-y>
          <view class="field">
            <text class="field-label">收件人</text>
            <input v-model="form.contactName" class="field-input" maxlength="50" placeholder="姓名" placeholder-class="field-ph" />
          </view>
          <view class="field">
            <text class="field-label">联系电话</text>
            <input v-model="form.contactPhone" class="field-input" type="number" maxlength="11" placeholder="手机号" placeholder-class="field-ph" />
          </view>
          <view class="field">
            <text class="field-label">校区 / 区域</text>
            <input v-model="form.area" class="field-input" maxlength="100" placeholder="例如：东校区" placeholder-class="field-ph" />
          </view>
          <view class="field">
            <text class="field-label">宿舍楼</text>
            <input v-model="form.building" class="field-input" maxlength="50" placeholder="例如：1 号楼" placeholder-class="field-ph" />
          </view>
          <view class="field">
            <text class="field-label">房间号</text>
            <input v-model="form.room" class="field-input" maxlength="20" placeholder="例如：412" placeholder-class="field-ph" />
          </view>
          <view class="switch-row">
            <text class="field-label">设为默认地址</text>
            <switch :checked="form.defaultAddress" color="#2f6fed" @change="form.defaultAddress = $event.detail.value" />
          </view>
        </scroll-view>

        <button class="btn-primary save-btn" :loading="saving" :disabled="saving" @click="save">
          {{ saving ? '保存中…' : '保存地址' }}
        </button>
      </view>
    </view>
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f6f8;
  padding-bottom: 160rpx;
}

.page-header {
  padding: 32rpx 32rpx 8rpx;
}

.page-title {
  display: block;
  font-size: 40rpx;
  font-weight: 500;
  color: #1f2329;
}

.page-subtitle {
  display: block;
  font-size: 24rpx;
  color: #8a8f99;
  margin-top: 8rpx;
}

.addr-list {
  padding: 16rpx 32rpx 0;
}

.addr-card {
  background: #ffffff;
  border-radius: 20rpx;
  padding: 28rpx;
  margin-bottom: 20rpx;
}

.addr-line {
  display: flex;
  align-items: center;
  margin-bottom: 10rpx;
}

.addr-name {
  font-size: 30rpx;
  font-weight: 500;
  color: #1f2329;
  margin-right: 16rpx;
}

.addr-default {
  margin-left: 12rpx;
  padding: 2rpx 12rpx;
  border-radius: 6rpx;
  background: #e8f6f0;
  color: #0f6e56;
  font-size: 20rpx;
}

.addr-text {
  display: block;
  font-size: 26rpx;
  color: #4e5969;
  line-height: 1.6;
}

.addr-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 20rpx;
  padding-top: 20rpx;
  border-top: 1rpx solid #f5f6f8;
}

.mini-btn {
  margin-left: 24rpx;
  font-size: 24rpx;
  color: #2f6fed;
}

.mini-btn.danger {
  color: #d9480f;
}

.footer-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  background: #ffffff;
  border-top: 1rpx solid #f0f1f3;
  padding: 20rpx 32rpx calc(20rpx + env(safe-area-inset-bottom));
}

.add-btn {
  width: 100%;
  line-height: 84rpx;
  font-size: 28rpx;
}

.mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.45);
  z-index: 30;
  display: flex;
  align-items: flex-end;
}

.sheet {
  width: 100%;
  max-height: 88vh;
  background: #ffffff;
  border-radius: 24rpx 24rpx 0 0;
  padding: 24rpx 32rpx calc(32rpx + env(safe-area-inset-bottom));
}

.sheet-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 20rpx;
  border-bottom: 1rpx solid #f0f1f3;
}

.sheet-title {
  font-size: 30rpx;
  font-weight: 500;
  color: #1f2329;
}

.sheet-close {
  font-size: 40rpx;
  color: #8a8f99;
  line-height: 1;
  padding: 0 8rpx;
}

.sheet-body {
  max-height: 60vh;
  padding-top: 8rpx;
}

.field {
  margin-bottom: 24rpx;
}

.field-label {
  display: block;
  font-size: 26rpx;
  color: #4e5969;
  margin-bottom: 10rpx;
}

.field-input {
  height: 84rpx;
  background: #f5f6f8;
  border-radius: 12rpx;
  padding: 0 24rpx;
  font-size: 28rpx;
  color: #1f2329;
}

.field-ph {
  color: #b5b8bf;
  font-size: 28rpx;
}

.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16rpx;
}

.save-btn {
  margin-top: 16rpx;
  line-height: 84rpx;
  font-size: 28rpx;
}

.empty-block {
  text-align: center;
  color: #8a8f99;
  font-size: 26rpx;
  padding: 100rpx 32rpx;
}
</style>
