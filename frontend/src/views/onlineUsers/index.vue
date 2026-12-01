<template>
  <div class="page-container">
    <div class="page-header">
      <h2 class="page-title">{{ t('onlineUsers.title') }}</h2>
      <el-input
        v-model="keyword"
        :placeholder="t('onlineUsers.searchPlaceholder')"
        clearable
        class="keyword-input"
      />
      <div class="header-actions">
        <el-button
          v-if="canKick"
          type="danger"
          plain
          :disabled="!selectedIds.length"
          @click="kickSelected"
        >
          {{ t('onlineUsers.batchKickout') }}{{ selectedIds.length ? ` (${selectedIds.length})` : '' }}
        </el-button>
        <el-switch
          v-model="autoRefresh"
          :active-text="t('onlineUsers.autoRefresh')"
          @change="handleAutoRefreshChange"
        />
        <el-button :loading="loading" @click="loadOnlineUsers">
          <el-icon><component :is="icons.Refresh" /></el-icon>
          {{ t('onlineUsers.refresh') }}
        </el-button>
      </div>
    </div>

    <div class="card">
      <el-table
        v-loading="loading"
        :data="filteredUsers"
        row-key="userId"
        border
        stripe
        @selection-change="handleSelectionChange"
      >
        <el-table-column v-if="canKick" type="selection" width="46" :selectable="canSelect" />
        <el-table-column prop="username" :label="t('onlineUsers.columns.username')" width="150" />
        <el-table-column prop="realName" :label="t('onlineUsers.columns.realName')" width="150" />
        <el-table-column :label="t('onlineUsers.columns.role')" width="130">
          <template #default="scope">
            <el-tag size="small">{{ scope.row.role || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="ip" :label="t('onlineUsers.columns.ip')" width="170" />
        <el-table-column prop="loginTime" :label="t('onlineUsers.columns.loginTime')" width="180" />
        <el-table-column prop="sessionCount" :label="t('onlineUsers.columns.sessionCount')" width="100" />
        <el-table-column :label="t('onlineUsers.columns.operation')" width="140">
          <template #default="scope">
            <el-button
              v-if="canKick && scope.row.userId !== currentUserId"
              size="small"
              type="danger"
              @click="kickUser(scope.row)"
            >
              {{ t('onlineUsers.kickout') }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <p class="tip">{{ t('onlineUsers.tip') }}</p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { getOnlineUsersApi } from '@/api/online'
import { kickoutUserApi } from '@/api/user'
import { useUserStore } from '@/stores/user'
import { useI18n } from 'vue-i18n'

const icons = { Refresh }

const { t } = useI18n()
const userStore = useUserStore()
const canKick = computed(() => userStore.permissions.includes('users:edit'))
const currentUserId = computed(() => userStore.userInfo?.id)

const onlineUsers = ref([])
const loading = ref(false)
const keyword = ref('')
const selectedIds = ref([])
const autoRefresh = ref(false)
let refreshTimer = null

const AUTO_REFRESH_INTERVAL = 30 * 1000

const filteredUsers = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (!kw) {
    return onlineUsers.value
  }
  return onlineUsers.value.filter(user =>
    [user.username, user.realName, user.ip].some(value => (value || '').toLowerCase().includes(kw))
  )
})

onMounted(() => {
  loadOnlineUsers()
})

onUnmounted(stopAutoRefresh)

async function loadOnlineUsers() {
  loading.value = true
  try {
    const res = await getOnlineUsersApi()
    onlineUsers.value = res.data
  } catch (error) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

function handleSelectionChange(rows) {
  selectedIds.value = rows.map(row => row.userId)
}

// 当前登录用户不能勾选，避免把自己踢下线
function canSelect(row) {
  return row.userId !== currentUserId.value
}

function handleAutoRefreshChange(enable) {
  stopAutoRefresh()
  if (!enable) {
    return
  }
  refreshTimer = setInterval(loadOnlineUsers, AUTO_REFRESH_INTERVAL)
  ElMessage.success(t('onlineUsers.autoRefreshOn'))
}

function stopAutoRefresh() {
  if (refreshTimer) {
    clearInterval(refreshTimer)
    refreshTimer = null
  }
}

async function kickUser(row) {
  try {
    await ElMessageBox.confirm(
      t('onlineUsers.kickoutConfirm', { name: row.username }),
      t('common.confirmTitle'),
      { type: 'warning' }
    )
  } catch (error) {
    return
  }

  try {
    const res = await kickoutUserApi(row.userId)
    ElMessage.success(t('onlineUsers.kicked', { count: res.data }))
    loadOnlineUsers()
  } catch (error) {
    // 拦截器已提示
  }
}

async function kickSelected() {
  const ids = [...selectedIds.value]
  if (!ids.length) {
    return
  }
  try {
    await ElMessageBox.confirm(
      t('onlineUsers.batchConfirm', { count: ids.length }),
      t('common.confirmTitle'),
      { type: 'warning' }
    )
  } catch (error) {
    return
  }

  const results = await Promise.allSettled(ids.map(id => kickoutUserApi(id)))
  const succeeded = results.filter(item => item.status === 'fulfilled')
  const sessions = succeeded.reduce((sum, item) => sum + (item.value.data || 0), 0)
  const failed = ids.length - succeeded.length

  if (succeeded.length) {
    ElMessage.success(t('onlineUsers.batchKicked', { count: succeeded.length, sessions }))
  }
  if (failed) {
    ElMessage.warning(t('onlineUsers.batchKickFailed', { count: failed }))
  }
  selectedIds.value = []
  loadOnlineUsers()
}
</script>

<style scoped>
.page-header {
  gap: 12px;
}

.keyword-input {
  width: 240px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-left: auto;
}

.tip {
  margin-top: 12px;
  font-size: 13px;
  color: var(--app-text-secondary);
}
</style>
