<template>
  <div
    class="page-container"
    @dragenter.prevent="handleDragEnter"
    @dragover.prevent="handleDragOver"
    @dragleave.prevent="handleDragLeave"
    @drop.prevent="handleDrop"
  >
    <div class="page-header">
      <h2 class="page-title">{{ t('files.title') }}</h2>
      <div class="header-actions">
        <el-button
          type="primary"
          plain
          :loading="downloading"
          :disabled="!selectedIds.length"
          @click="downloadSelected"
        >
          {{ t('files.batchDownload') }}{{ selectedIds.length ? ` (${selectedIds.length})` : '' }}
        </el-button>
        <el-button
          v-if="canEdit"
          type="danger"
          plain
          :disabled="!selectedIds.length"
          @click="removeSelected"
        >
          {{ t('files.batchDelete') }}{{ selectedIds.length ? ` (${selectedIds.length})` : '' }}
        </el-button>
        <el-upload
          v-if="canEdit"
          multiple
          :show-file-list="false"
          :http-request="handleUpload"
          :accept="acceptTypes"
        >
          <el-button type="primary" :loading="uploading">
            <el-icon><component :is="icons.Upload" /></el-icon>
            {{ uploading ? t('files.uploading', { count: uploadPending }) : t('files.upload') }}
          </el-button>
        </el-upload>
      </div>
    </div>

    <div v-if="uploading" class="upload-progress">
      <span class="upload-progress-text">
        {{ t('files.uploadingProgress', { done: uploadDone, total: uploadTotal }) }}
      </span>
      <el-progress :percentage="uploadPercent" :stroke-width="8" />
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <p class="stat-label">{{ t('files.stats.totalFiles') }}</p>
        <p class="stat-value">{{ stats.totalFiles }}</p>
      </div>
      <div class="stat-card">
        <p class="stat-label">{{ t('files.stats.totalSize') }}</p>
        <p class="stat-value">{{ formatSize(stats.totalSize) }}</p>
      </div>
      <div class="stat-card">
        <p class="stat-label">{{ t('files.stats.typeTop') }}</p>
        <ul v-if="stats.types.length" class="type-list">
          <li v-for="item in stats.types" :key="item.type">
            <span class="type-name">{{ typeLabel(item.type) }}</span>
            <span class="type-count">{{ t('files.stats.fileCount', { count: item.count }) }}</span>
          </li>
        </ul>
        <p v-else class="type-empty">{{ t('files.stats.noData') }}</p>
      </div>
    </div>

    <div class="card">
      <div class="search-bar">
        <el-input
          v-model="keyword"
          :placeholder="t('files.searchPlaceholder')"
          clearable
          class="keyword-input"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-model="typeFilter"
          :placeholder="t('files.allTypes')"
          clearable
          class="type-select"
          @change="handleSearch"
        >
          <el-option
            v-for="item in typeOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-button type="primary" @click="handleSearch">{{ t('common.search') }}</el-button>
        <el-button @click="resetSearch">{{ t('common.reset') }}</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="files"
        row-key="id"
        border
        stripe
        @selection-change="handleSelectionChange"
      >
        <el-table-column v-if="canEdit" type="selection" width="46" />
        <el-table-column prop="originalName" :label="t('files.columns.name')" min-width="260" show-overflow-tooltip />
        <el-table-column :label="t('files.columns.type')" width="90">
          <template #default="scope">
            <el-tag size="small">{{ fileExtension(scope.row.originalName) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('files.columns.size')" width="110">
          <template #default="scope">{{ formatSize(scope.row.size) }}</template>
        </el-table-column>
        <el-table-column :label="t('files.columns.uploader')" width="120">
          <template #default="scope">{{ scope.row.uploaderName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="createTime" :label="t('files.columns.createTime')" width="180" />
        <el-table-column :label="t('files.columns.operation')" width="220" fixed="right">
          <template #default="scope">
            <el-button v-if="canPreview(scope.row)" size="small" @click="previewFile(scope.row)">{{ t('files.preview') }}</el-button>
            <el-button size="small" @click="downloadFile(scope.row)">{{ t('files.download') }}</el-button>
            <el-button
              v-if="canEdit"
              size="small"
              type="danger"
              @click="removeFile(scope.row)"
            >
              {{ t('files.delete') }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrapper">
        <el-pagination
          :current-page="pagination.page"
          :page-size="pagination.size"
          :total="pagination.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="handleSizeChange"
          @current-change="handleCurrentChange"
        />
      </div>

      <p class="tip">{{ t('files.tip') }}</p>
    </div>

    <el-dialog
      v-model="previewVisible"
      :title="previewName"
      width="820px"
      @closed="closePreview"
    >
      <img
        v-if="previewKind === 'image'"
        :src="previewUrl"
        class="preview-image"
        :alt="t('files.previewAlt')"
      />
      <iframe
        v-else
        :src="previewUrl"
        class="preview-frame"
        :title="t('files.pdfPreview')"
      />
    </el-dialog>

    <div v-if="dragActive" class="drop-mask">
      <div class="drop-mask-inner">
        <el-icon class="drop-icon"><component :is="icons.Upload" /></el-icon>
        <p class="drop-title">{{ t('files.dropTitle') }}</p>
        <p class="drop-hint">{{ t('files.dropHint') }}</p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Upload } from '@element-plus/icons-vue'
import { getFilesApi, getFileStatsApi, uploadFileApi, deleteFileApi, deleteFilesApi, downloadFileApi, downloadFilesApi, previewFileApi } from '@/api/file'
import { useUserStore } from '@/stores/user'
import { useI18n } from 'vue-i18n'

const icons = { Upload }

const acceptTypes = '.png,.jpg,.jpeg,.gif,.webp,.bmp,.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.md,.csv,.zip,.rar,.7z'
const acceptExtensions = acceptTypes.split(',').map(item => item.trim().replace('.', '').toLowerCase())

const { t } = useI18n()
const userStore = useUserStore()
const canEdit = computed(() => userStore.permissions.includes('file:edit'))

const IMAGE_EXTENSIONS = ['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp']

const typeOptions = computed(() => [
  { label: t('files.typeImage'), value: 'image' },
  { label: t('files.typePdf'), value: 'pdf' },
  { label: t('files.typeOffice'), value: 'office' },
  { label: t('files.typeText'), value: 'text' },
  { label: t('files.typeArchive'), value: 'archive' }
])

const files = ref([])
const stats = ref({
  totalFiles: 0,
  totalSize: 0,
  types: []
})
const keyword = ref('')
const typeFilter = ref('')
const selectedIds = ref([])
const loading = ref(false)
const uploading = ref(false)
const downloading = ref(false)
const uploadTotal = ref(0)
const uploadSuccess = ref(0)
const uploadFailed = ref(0)
const dragActive = ref(false)
let uploadFinishTimer = null
let dragDepth = 0

const uploadDone = computed(() => uploadSuccess.value + uploadFailed.value)
const uploadPending = computed(() => uploadTotal.value - uploadDone.value)
const uploadPercent = computed(() =>
  uploadTotal.value ? Math.round((uploadDone.value / uploadTotal.value) * 100) : 0
)
const previewVisible = ref(false)
const previewUrl = ref('')
const previewName = ref('')
const previewKind = ref('image')
const pagination = reactive({
  page: 1,
  size: 10,
  total: 0
})

onMounted(() => {
  loadFiles()
  loadStats()
})

async function loadStats() {
  try {
    const res = await getFileStatsApi()
    stats.value = res.data
  } catch (error) {
    // 拦截器已提示
  }
}

function typeLabel(type) {
  const keyMap = {
    image: 'files.typeImage',
    pdf: 'files.typePdf',
    office: 'files.typeOffice',
    text: 'files.typeText',
    archive: 'files.typeArchive'
  }
  return t(keyMap[type] || 'files.stats.other')
}

async function loadFiles() {
  loading.value = true
  try {
    const res = await getFilesApi({
      page: pagination.page,
      size: pagination.size,
      keyword: keyword.value || undefined,
      type: typeFilter.value || undefined
    })
    files.value = res.data.list
    pagination.total = res.data.total
  } catch (error) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  loadFiles()
}

function resetSearch() {
  keyword.value = ''
  typeFilter.value = ''
  pagination.page = 1
  loadFiles()
}

function handleSelectionChange(rows) {
  selectedIds.value = rows.map(row => row.id)
}

function handleSizeChange(size) {
  pagination.size = size
  pagination.page = 1
  loadFiles()
}

function handleCurrentChange(page) {
  pagination.page = page
  loadFiles()
}

async function handleUpload({ file }) {
  await uploadSingleFile(file)
}

async function uploadSingleFile(file) {
  uploadTotal.value += 1
  uploading.value = true
  try {
    if (file.size > 20 * 1024 * 1024) {
      ElMessage.warning(t('files.sizeLimitName', { name: file.name }))
      uploadFailed.value += 1
      return
    }
    await uploadFileApi(file)
    uploadSuccess.value += 1
  } catch (error) {
    // 拦截器已提示
    uploadFailed.value += 1
  } finally {
    if (uploadPending.value === 0) {
      // el-upload 会在同一轮同步调用中依次发起多个请求，延迟到本轮结束后再汇总
      clearTimeout(uploadFinishTimer)
      uploadFinishTimer = setTimeout(finishUploadBatch, 0)
    }
  }
}

function finishUploadBatch() {
  if (uploadPending.value > 0 || !uploading.value) {
    return
  }
  uploading.value = false
  const success = uploadSuccess.value
  const failed = uploadFailed.value
  uploadTotal.value = 0
  uploadSuccess.value = 0
  uploadFailed.value = 0

  if (success) {
    pagination.page = 1
    loadFiles()
    loadStats()
  }
  if (failed) {
    ElMessage.warning(t('files.uploadBatchResult', { success, failed }))
  } else {
    ElMessage.success(t('files.uploadBatchResult', { success, failed: 0 }))
  }
}

function isFileDrag(event) {
  return Array.from(event.dataTransfer?.types || []).includes('Files')
}

function handleDragEnter(event) {
  if (!canEdit.value || !isFileDrag(event)) {
    return
  }
  if (dragDepth === 0) {
    dragActive.value = true
  }
  dragDepth += 1
}

function handleDragOver(event) {
  if (!canEdit.value || !isFileDrag(event)) {
    return
  }
  event.dataTransfer.dropEffect = 'copy'
}

function handleDragLeave() {
  dragDepth = Math.max(0, dragDepth - 1)
  if (dragDepth === 0) {
    dragActive.value = false
  }
}

async function handleDrop(event) {
  dragDepth = 0
  dragActive.value = false
  if (!canEdit.value) {
    return
  }

  const dropped = Array.from(event.dataTransfer?.files || [])
  const accepted = dropped.filter(file => acceptExtensions.includes(extensionOf(file.name)))
  if (dropped.length > accepted.length) {
    ElMessage.warning(t('files.dropUnsupported', { count: dropped.length - accepted.length }))
  }
  if (!accepted.length) {
    return
  }
  await Promise.all(accepted.map(file => uploadSingleFile(file)))
}

async function downloadFile(row) {
  try {
    const response = await downloadFileApi(row.id)
    saveBlob(response, row.originalName)
  } catch (error) {
    // 拦截器已提示
  }
}

async function downloadSelected() {
  const ids = selectedIds.value
  if (!ids.length) {
    return
  }
  downloading.value = true
  try {
    const response = await downloadFilesApi(ids)
    saveBlob(response, `files-${new Date().toISOString().slice(0, 10)}.zip`)
  } catch (error) {
    // 拦截器已提示
  } finally {
    downloading.value = false
  }
}

async function removeFile(row) {
  try {
    await ElMessageBox.confirm(t('files.deleteConfirm', { name: row.originalName }), t('common.confirmTitle'), { type: 'warning' })
  } catch (error) {
    return
  }

  try {
    await deleteFileApi(row.id)
    ElMessage.success(t('common.deleteSuccess'))
    selectedIds.value = []
    loadFiles()
    loadStats()
  } catch (error) {
    // 拦截器已提示
  }
}

async function removeSelected() {
  const ids = selectedIds.value
  if (!ids.length) {
    return
  }
  try {
    await ElMessageBox.confirm(t('files.batchDeleteConfirm', { count: ids.length }), t('common.confirmTitle'), { type: 'warning' })
  } catch (error) {
    return
  }

  try {
    await deleteFilesApi(ids)
    ElMessage.success(t('common.deleteSuccess'))
    selectedIds.value = []
    loadFiles()
    loadStats()
  } catch (error) {
    // 拦截器已提示
  }
}

function canPreview(row) {
  const ext = extensionOf(row.originalName)
  return IMAGE_EXTENSIONS.includes(ext) || ext === 'pdf'
}

async function previewFile(row) {
  try {
    const res = await previewFileApi(row.id)
    if (previewUrl.value) {
      URL.revokeObjectURL(previewUrl.value)
    }
    previewUrl.value = URL.createObjectURL(res.data)
    previewName.value = row.originalName
    previewKind.value = extensionOf(row.originalName) === 'pdf' ? 'pdf' : 'image'
    previewVisible.value = true
  } catch (error) {
    // 拦截器已提示
  }
}

function closePreview() {
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
    previewUrl.value = ''
  }
}

function extensionOf(name) {
  if (!name || !name.includes('.')) {
    return ''
  }
  return name.substring(name.lastIndexOf('.') + 1).toLowerCase()
}

function saveBlob(response, fallbackName) {
  const disposition = response.headers['content-disposition'] || ''
  // 中文文件名由后端以 RFC 5987 的 filename*=UTF-8'' 形式返回
  const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  const asciiMatch = disposition.match(/filename="?([^";]+)"?/i)
  let filename = fallbackName
  if (utf8Match) {
    filename = decodeURIComponent(utf8Match[1])
  } else if (asciiMatch) {
    filename = decodeURIComponent(asciiMatch[1])
  }

  const url = URL.createObjectURL(response.data)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}

function fileExtension(name) {
  if (!name || !name.includes('.')) {
    return t('files.file')
  }
  return name.substring(name.lastIndexOf('.') + 1).toUpperCase()
}

function formatSize(size) {
  if (!size) {
    return '0 B'
  }
  const units = ['B', 'KB', 'MB', 'GB']
  let value = size
  let index = 0
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index += 1
  }
  return `${value.toFixed(index === 0 ? 0 : 1)} ${units[index]}`
}
</script>

<style scoped>
.page-container {
  position: relative;
}

.upload-progress {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.upload-progress-text {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.upload-progress :deep(.el-progress) {
  flex: 1;
}

.drop-mask {
  position: absolute;
  inset: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px dashed var(--el-color-primary);
  border-radius: 10px;
  background: var(--app-bg-container);
  opacity: 0.96;
  pointer-events: none;
}

.drop-mask-inner {
  text-align: center;
}

.drop-icon {
  font-size: 40px;
  color: var(--el-color-primary);
}

.drop-title {
  margin: 12px 0 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--app-text-primary);
}

.drop-hint {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.search-bar {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
}

.keyword-input {
  width: 260px;
}

.type-select {
  width: 140px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.preview-image {
  display: block;
  max-width: 100%;
  margin: 0 auto;
}

.preview-frame {
  width: 100%;
  height: 60vh;
  border: none;
}

.pagination-wrapper {
  display: flex;
  justify-content: flex-end;
  margin-top: 20px;
}

.tip {
  margin-top: 12px;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.stat-card {
  padding: 16px 18px;
  border-radius: 10px;
  background: var(--app-bg-container);
  border: 1px solid var(--app-border);
}

.stat-label {
  margin: 0;
  font-size: 13px;
  color: var(--app-text-secondary);
}

.stat-value {
  margin: 10px 0 0;
  font-size: 26px;
  font-weight: 600;
  color: var(--app-text-primary);
}

.type-list {
  margin: 8px 0 0;
  padding: 0;
  list-style: none;
}

.type-list li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 3px 0;
  font-size: 13px;
  color: var(--app-text-primary);
}

.type-count {
  color: var(--app-text-secondary);
}

.type-empty {
  margin: 12px 0 0;
  font-size: 13px;
  color: var(--app-text-secondary);
}
</style>
