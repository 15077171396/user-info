<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { Delete, Edit, Plus, Refresh, Search, View } from '@element-plus/icons-vue'
import type {
  Gender,
  UserCreateRequest,
  UserRole,
  UserStatus,
  UserVO,
} from '../../api/user'
import {
  createUser,
  deleteUsers,
  fetchUserDetail,
  fetchUserPage,
  updateUser,
} from '../../api/user'
import type { RoleOptionVO } from '../../api/role'
import { fetchRoleOptions } from '../../api/role'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const users = ref<UserVO[]>([])
const total = ref(0)
const loading = ref(false)
const page = ref(1)
const pageSize = ref(10)
const query = reactive<{
  nickname: string
  userId: string
  status: '' | UserStatus
  dateRange: string[] | null
}>({
  nickname: '',
  userId: '',
  status: '',
  dateRange: null,
})

const statusMap: Record<
  UserStatus,
  { label: string; type: 'success' | 'danger' | 'warning' }
> = {
  1: { label: '正常', type: 'success' },
  2: { label: '禁用', type: 'danger' },
  3: { label: '锁定', type: 'warning' },
}

function getStatusMeta(status: UserStatus) {
  return statusMap[status]
}

const roleMap: Record<UserRole, { label: string; type: 'warning' | 'info' }> = {
  admin: { label: '管理员', type: 'warning' },
  user: { label: '普通用户', type: 'info' },
}

function getRoleMeta(role: UserRole) {
  return roleMap[role] ?? roleMap.user
}

const roleOptions = ref<RoleOptionVO[]>([])
const roleOptionsLoading = ref(false)

async function loadRoleOptions() {
  roleOptionsLoading.value = true
  try {
    roleOptions.value = await fetchRoleOptions()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '获取角色选项失败')
  } finally {
    roleOptionsLoading.value = false
  }
}

function formatDateTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

function disableFutureDate(date: Date) {
  return date.getTime() > Date.now()
}

function formatGender(gender: Gender) {
  if (gender === 1) return '男'
  if (gender === 2) return '女'
  return '未设置'
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<UserVO | null>(null)

async function openDetail(row: UserVO) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await fetchUserDetail(row.userId)
  } catch (error) {
    detailVisible.value = false
    ElMessage.error(error instanceof Error ? error.message : '获取用户详情失败')
  } finally {
    detailLoading.value = false
  }
}

async function fetchUsers() {
  loading.value = true
  try {
    const [startDate, endDate] = query.dateRange ?? []
    const result = await fetchUserPage({
      pageNum: page.value,
      pageSize: pageSize.value,
      nickname: query.nickname.trim() || undefined,
      userId: query.userId.trim() || undefined,
      status: query.status === '' ? undefined : query.status,
      startTime: startDate ? `${startDate} 00:00:00` : undefined,
      endTime: endDate ? `${endDate} 23:59:59` : undefined,
    })
    users.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '获取用户列表失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void fetchUsers()
  if (userStore.isAdmin) {
    void loadRoleOptions()
  }
})

function handleSearch() {
  if (query.userId.trim() && !/^\d+$/.test(query.userId.trim())) {
    ElMessage.warning('用户 ID 只能为数字')
    return
  }
  page.value = 1
  void fetchUsers()
}

function handleReset() {
  query.nickname = ''
  query.userId = ''
  query.status = ''
  query.dateRange = null
  page.value = 1
  void fetchUsers()
}

function handlePageChange(value: number) {
  page.value = value
  void fetchUsers()
}

function handleSizeChange(value: number) {
  pageSize.value = value
  page.value = 1
  void fetchUsers()
}

const addVisible = ref(false)
const addFormRef = ref<FormInstance>()
const submitting = ref(false)
const addForm = reactive<UserCreateRequest>({
  nickname: '',
  email: '',
  status: 1,
  roleIds: [],
})

const addRules: FormRules<UserCreateRequest> = {
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    { max: 64, message: '昵称长度不能超过 64 个字符', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' },
    { max: 128, message: '邮箱长度不能超过 128 个字符', trigger: 'blur' },
  ],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }],
}

function openAdd() {
  addVisible.value = true
}

function resetAddForm() {
  addFormRef.value?.resetFields()
  addForm.status = 1
  addForm.roleIds = []
}

async function handleCreate() {
  if (!addFormRef.value) return
  const valid = await addFormRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await createUser({
      nickname: addForm.nickname.trim(),
      email: addForm.email.trim(),
      status: addForm.status,
      roleIds: addForm.roleIds ?? [],
    })
    ElMessage.success('新增成功，默认密码为 abc123456')
    addVisible.value = false
    page.value = 1
    await fetchUsers()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '新增用户失败')
  } finally {
    submitting.value = false
  }
}

interface UserEditForm {
  nickname: string
  avatar: string
  bio: string
  gender: Gender
  birthday: string | null
  tags: string[]
  roleIds: string[] | null
  status: UserStatus
}

const editVisible = ref(false)
const editFormRef = ref<FormInstance>()
const editingId = ref('')
const editForm = reactive<UserEditForm>({
  nickname: '',
  avatar: '',
  bio: '',
  gender: 0,
  birthday: null,
  tags: [],
  roleIds: [],
  status: 1,
})

const editRules: FormRules<UserEditForm> = {
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    { max: 64, message: '昵称长度不能超过 64 个字符', trigger: 'blur' },
  ],
  avatar: [{ max: 255, message: '头像地址长度不能超过 255 个字符', trigger: 'blur' }],
  bio: [{ max: 255, message: '个人简介长度不能超过 255 个字符', trigger: 'blur' }],
  tags: [
    {
      validator: (_rule: unknown, value: string[], callback: (error?: string | Error) => void) => {
        if (value.length > 10) {
          callback(new Error('标签最多 10 个'))
          return
        }
        if (value.some(tag => tag.length > 20)) {
          callback(new Error('单个标签不超过 20 字'))
          return
        }
        callback()
      },
      trigger: 'change',
    },
  ],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }],
}

function openEdit(row: UserVO) {
  editingId.value = row.userId
  editForm.nickname = row.nickname
  editForm.avatar = row.avatar ?? ''
  editForm.bio = row.bio ?? ''
  editForm.gender = row.gender
  editForm.birthday = row.birthday
  editForm.tags = [...(row.tags ?? [])]
  editForm.roleIds = Array.isArray(row.roles) ? row.roles.map(role => role.roleId) : null
  editForm.status = row.status
  editVisible.value = true
}

async function handleUpdate() {
  if (!editFormRef.value) return
  const valid = await editFormRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await updateUser(editingId.value, {
      nickname: editForm.nickname.trim(),
      avatar: editForm.avatar.trim() || undefined,
      bio: editForm.bio.trim() || undefined,
      gender: editForm.gender,
      birthday: editForm.birthday || undefined,
      tags: editForm.tags.map(tag => tag.trim()).filter(Boolean),
      roleIds: editForm.roleIds,
      status: editForm.status,
    })
    ElMessage.success('保存成功')
    editVisible.value = false
    await fetchUsers()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: UserVO) {
  if (row.userId === String(userStore.user?.userId)) {
    ElMessage.warning('不能删除当前登录用户')
    return
  }

  try {
    await ElMessageBox.confirm(`确定删除用户「${row.nickname}」吗？`, '提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
    await deleteUsers([row.userId])
    ElMessage.success('删除成功')
    if (users.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await fetchUsers()
  } catch (error) {
    if (error instanceof Error) {
      ElMessage.error(error.message)
    }
  }
}
</script>

<template>
  <div>
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 class="m-0 text-xl font-semibold text-[#1f2d3d]">用户管理</h2>
        <p class="mt-1 text-[13px] text-[#909399]">管理系统用户信息与账号状态</p>
      </div>
      <el-button v-permission="'system:user:add'" type="primary" :icon="Plus" @click="openAdd">
        新增用户
      </el-button>
    </div>

    <div class="mt-5 flex flex-wrap items-center gap-3 rounded-lg bg-[#f7f8fa] p-3">
      <div class="w-[220px]">
        <el-input
          v-model="query.nickname"
          placeholder="搜索昵称"
          clearable
          :prefix-icon="Search"
          @keyup.enter="handleSearch"
        />
      </div>
      <div class="w-[200px]">
        <el-input
          v-model="query.userId"
          placeholder="用户 ID"
          clearable
          @keyup.enter="handleSearch"
        />
      </div>
      <div class="w-[140px]">
        <el-select v-model="query.status" placeholder="全部状态">
          <el-option label="全部状态" value="" />
          <el-option label="正常" :value="1" />
          <el-option label="禁用" :value="2" />
          <el-option label="锁定" :value="3" />
        </el-select>
      </div>
      <div class="w-[260px]">
        <el-date-picker
          v-model="query.dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="创建开始日期"
          end-placeholder="创建结束日期"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </div>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="users"
      class="mt-4 w-full"
      style="--el-table-header-bg-color: #fafafa; --el-table-header-text-color: #606266"
    >
      <el-table-column label="用户" min-width="220">
        <template #default="{ row }">
          <div class="flex items-center gap-2">
            <el-avatar
              :size="28"
              :src="row.avatar || undefined"
              class="shrink-0 text-xs"
              style="--el-avatar-bg-color: #e8f8f1; --el-avatar-text-color: #00b96b"
            >
              {{ row.nickname?.slice(0, 1) }}
            </el-avatar>
            <div class="min-w-0">
              <p class="truncate text-[13px] font-medium text-[#303133]">
                {{ row.nickname }}
              </p>
              <p class="truncate text-xs text-[#909399]">ID: {{ row.userId }}</p>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="email" label="邮箱" min-width="180" />
      <el-table-column label="角色" min-width="150">
        <template #default="{ row }">
          <div v-if="row.roles?.length" class="flex flex-wrap gap-1">
            <el-tag
              v-for="role in row.roles"
              :key="role.roleId"
              :type="role.roleKey === 'admin' ? 'warning' : 'info'"
              effect="plain"
              round
              size="small"
            >
              {{ role.roleName }}
            </el-tag>
          </div>
          <el-tag
            v-else
            :type="getRoleMeta(row.role).type"
            effect="plain"
            round
            size="small"
          >
            {{ getRoleMeta(row.role).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag
            :type="getStatusMeta(row.status).type"
            effect="light"
            round
            size="small"
          >
            {{ getStatusMeta(row.status).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="最后登录" width="170">
        <template #default="{ row }">{{ formatDateTime(row.lastLoginAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ $index }">
          <el-button link type="primary" :icon="View" @click="openDetail(users[$index])">
            详情
          </el-button>
          <el-button
            v-permission="'system:user:edit'"
            link
            type="primary"
            :icon="Edit"
            @click="openEdit(users[$index])"
          >
            编辑
          </el-button>
          <el-button
            v-permission="'system:user:delete'"
            link
            type="danger"
            :icon="Delete"
            @click="handleDelete(users[$index])"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="mt-4 flex justify-end">
      <el-pagination
        :current-page="page"
        :page-size="pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
        layout="total, sizes, prev, pager, next"
        background
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>

    <el-dialog v-model="addVisible" title="新增用户" width="460px" @closed="resetAddForm">
      <el-form ref="addFormRef" :model="addForm" :rules="addRules" label-width="72px">
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="addForm.nickname" maxlength="64" placeholder="请输入昵称" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="addForm.email" maxlength="128" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="角色" prop="roleIds">
          <el-select
            v-model="addForm.roleIds"
            multiple
            collapse-tags
            collapse-tags-tooltip
            :loading="roleOptionsLoading"
            placeholder="不选则默认普通用户"
            class="w-full"
          >
            <el-option
              v-for="role in roleOptions"
              :key="role.roleId"
              :label="role.roleName"
              :value="role.roleId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="addForm.status" class="w-full">
            <el-option label="正常" :value="1" />
            <el-option label="禁用" :value="2" />
            <el-option label="锁定" :value="3" />
          </el-select>
        </el-form-item>
      </el-form>
      <p class="text-xs text-[#909399]">
        新用户默认角色为普通用户，默认密码为 abc123456，邮箱将直接标记为已验证。
      </p>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreate">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="编辑用户" width="640px">
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-position="top">
        <div class="grid grid-cols-1 gap-x-4 sm:grid-cols-2">
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="editForm.nickname" maxlength="64" placeholder="请输入昵称" />
          </el-form-item>
          <el-form-item label="角色" prop="roleIds">
            <el-select
              multiple
              collapse-tags
              collapse-tags-tooltip
              clearable
              :model-value="editForm.roleIds ?? []"
              :loading="roleOptionsLoading"
              placeholder="不选表示清空角色"
              class="w-full"
              @update:model-value="value => (editForm.roleIds = value as string[])"
            >
              <el-option
                v-for="role in roleOptions"
                :key="role.roleId"
                :label="role.roleName"
                :value="role.roleId"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="头像" prop="avatar" class="sm:col-span-2">
            <el-input
              v-model="editForm.avatar"
              maxlength="255"
              placeholder="头像 URL，可留空"
            />
          </el-form-item>
          <el-form-item label="性别" prop="gender">
            <el-select v-model="editForm.gender" class="w-full">
              <el-option label="未设置" :value="0" />
              <el-option label="男" :value="1" />
              <el-option label="女" :value="2" />
            </el-select>
          </el-form-item>
          <el-form-item label="生日" prop="birthday">
            <el-date-picker
              v-model="editForm.birthday"
              type="date"
              format="YYYY-MM-DD"
              value-format="YYYY-MM-DD"
              placeholder="请选择生日"
              :disabled-date="disableFutureDate"
              class="!w-full"
            />
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-select v-model="editForm.status" class="w-full">
              <el-option label="正常" :value="1" />
              <el-option label="禁用" :value="2" />
              <el-option label="锁定" :value="3" />
            </el-select>
          </el-form-item>
          <el-form-item label="个人标签" prop="tags" class="sm:col-span-2">
            <el-select
              v-model="editForm.tags"
              multiple
              filterable
              allow-create
              default-first-option
              :reserve-keyword="false"
              :multiple-limit="10"
              placeholder="输入标签后回车，最多 10 个"
              class="w-full"
            />
          </el-form-item>
        </div>
        <el-form-item label="个人简介" prop="bio">
          <el-input
            v-model="editForm.bio"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请输入个人简介"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleUpdate">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="用户详情" size="420px">
      <div v-loading="detailLoading" class="min-h-[240px]">
        <template v-if="detail">
          <div class="flex items-center gap-3 border-b border-[#eef1f5] pb-4">
            <el-avatar
              :size="56"
              :src="detail.avatar || undefined"
              class="shrink-0 text-lg"
              style="--el-avatar-bg-color: #e8f8f1; --el-avatar-text-color: #00b96b"
            >
              {{ detail.nickname.slice(0, 1) }}
            </el-avatar>
            <div class="min-w-0">
              <p class="truncate text-base font-semibold text-[#303133]">
                {{ detail.nickname }}
              </p>
              <div class="mt-1.5 flex flex-wrap items-center gap-1.5">
                <template v-if="detail.roles?.length">
                  <el-tag
                    v-for="role in detail.roles"
                    :key="role.roleId"
                    size="small"
                    effect="plain"
                    round
                    :type="role.roleKey === 'admin' ? 'warning' : 'info'"
                  >
                    {{ role.roleName }}
                  </el-tag>
                </template>
                <el-tag
                  v-else
                  size="small"
                  effect="plain"
                  round
                  :type="getRoleMeta(detail.role).type"
                >
                  {{ getRoleMeta(detail.role).label }}
                </el-tag>
                <el-tag
                  size="small"
                  effect="light"
                  round
                  :type="getStatusMeta(detail.status).type"
                >
                  {{ getStatusMeta(detail.status).label }}
                </el-tag>
              </div>
            </div>
          </div>

          <el-descriptions :column="1" class="mt-4" label-width="88px">
            <el-descriptions-item label="用户 ID">
              <span class="font-mono text-xs">{{ detail.userId }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="邮箱">{{ detail.email }}</el-descriptions-item>
            <el-descriptions-item label="性别">
              {{ formatGender(detail.gender) }}
            </el-descriptions-item>
            <el-descriptions-item label="生日">
              {{ detail.birthday || '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="个人简介">
              <span class="whitespace-pre-wrap">{{ detail.bio || '—' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="个人标签">
              <div v-if="detail.tags?.length" class="flex flex-wrap gap-1.5">
                <el-tag
                  v-for="tag in detail.tags"
                  :key="tag"
                  size="small"
                  effect="plain"
                  round
                >
                  {{ tag }}
                </el-tag>
              </div>
              <span v-else>—</span>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">
              {{ formatDateTime(detail.createdAt) }}
            </el-descriptions-item>
            <el-descriptions-item label="更新时间">
              {{ formatDateTime(detail.updatedAt) }}
            </el-descriptions-item>
            <el-descriptions-item label="最后登录">
              {{ formatDateTime(detail.lastLoginAt) }}
            </el-descriptions-item>
            <el-descriptions-item label="锁定截止">
              {{ formatDateTime(detail.lockedUntil) }}
            </el-descriptions-item>
          </el-descriptions>
        </template>
      </div>
    </el-drawer>
  </div>
</template>
