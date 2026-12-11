<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { Delete, Edit, Key, Plus, Refresh, Search } from '@element-plus/icons-vue'
import type { PermissionVO } from '../../api/permission'
import { fetchPermissionTree } from '../../api/permission'
import type { RoleCreateRequest, RoleStatus, RoleVO } from '../../api/role'
import {
  assignRolePermissions,
  createRole,
  deleteRoles,
  fetchRolePage,
  fetchRolePermissionIds,
  updateRole,
} from '../../api/role'

const roles = ref<RoleVO[]>([])
const total = ref(0)
const loading = ref(false)
const page = ref(1)
const pageSize = ref(10)
const selection = ref<RoleVO[]>([])
const query = reactive<{
  roleName: string
  roleKey: string
  status: '' | RoleStatus
}>({
  roleName: '',
  roleKey: '',
  status: '',
})

const statusMap: Record<RoleStatus, { label: string; type: 'success' | 'danger' }> = {
  1: { label: '正常', type: 'success' },
  2: { label: '禁用', type: 'danger' },
}

function getStatusMeta(status: RoleStatus) {
  return statusMap[status] ?? statusMap[1]
}

function formatDateTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

async function fetchRoles() {
  loading.value = true
  try {
    const result = await fetchRolePage({
      pageNum: page.value,
      pageSize: pageSize.value,
      roleName: query.roleName.trim() || undefined,
      roleKey: query.roleKey.trim() || undefined,
      status: query.status === '' ? undefined : query.status,
    })
    roles.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '获取角色列表失败')
  } finally {
    loading.value = false
  }
}

onMounted(fetchRoles)

function handleSearch() {
  page.value = 1
  void fetchRoles()
}

function handleReset() {
  query.roleName = ''
  query.roleKey = ''
  query.status = ''
  page.value = 1
  void fetchRoles()
}

function handlePageChange(value: number) {
  page.value = value
  void fetchRoles()
}

function handleSizeChange(value: number) {
  pageSize.value = value
  page.value = 1
  void fetchRoles()
}

function handleSelectionChange(rows: RoleVO[]) {
  selection.value = rows
}

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const formRef = ref<FormInstance>()
const submitting = ref(false)
const editingId = ref('')
const isBuiltInAdmin = ref(false)
const form = reactive<RoleCreateRequest>({
  roleName: '',
  roleKey: '',
  sort: 0,
  status: 1,
  remark: '',
})

const rules: FormRules<RoleCreateRequest> = {
  roleName: [
    { required: true, message: '请输入角色名称', trigger: 'blur' },
    { max: 50, message: '角色名称长度不能超过 50 个字符', trigger: 'blur' },
  ],
  roleKey: [
    { required: true, message: '请输入角色标识', trigger: 'blur' },
    {
      pattern: /^[a-zA-Z][a-zA-Z0-9_]{0,49}$/,
      message: '需以字母开头，仅含字母、数字、下划线，最长 50 个字符',
      trigger: 'blur',
    },
  ],
  remark: [{ max: 255, message: '备注长度不能超过 255 个字符', trigger: 'blur' }],
}

function resetForm() {
  formRef.value?.resetFields()
  form.roleName = ''
  form.roleKey = ''
  form.sort = 0
  form.status = 1
  form.remark = ''
}

function openCreate() {
  dialogMode.value = 'create'
  editingId.value = ''
  isBuiltInAdmin.value = false
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: RoleVO) {
  dialogMode.value = 'edit'
  editingId.value = row.roleId
  isBuiltInAdmin.value = row.roleKey === 'admin'
  form.roleName = row.roleName
  form.roleKey = row.roleKey
  form.sort = row.sort
  form.status = row.status
  form.remark = row.remark ?? ''
  dialogVisible.value = true
}

async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const payload: RoleCreateRequest = {
      roleName: form.roleName.trim(),
      roleKey: form.roleKey.trim(),
      sort: form.sort ?? 0,
      status: form.status ?? 1,
      remark: form.remark?.trim() || undefined,
    }
    if (dialogMode.value === 'create') {
      await createRole(payload)
      ElMessage.success('新增角色成功')
    } else {
      await updateRole(editingId.value, payload)
      ElMessage.success('保存成功')
    }
    dialogVisible.value = false
    await fetchRoles()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存角色失败')
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: RoleVO) {
  if (row.roleKey === 'admin') {
    ElMessage.warning('内置 admin 角色不可删除')
    return
  }

  try {
    await ElMessageBox.confirm(`确定删除角色「${row.roleName}」吗？`, '提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
    await deleteRoles([row.roleId])
    ElMessage.success('删除成功')
    if (roles.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await fetchRoles()
  } catch (error) {
    if (error instanceof Error) {
      ElMessage.error(error.message)
    }
  }
}

async function handleBatchDelete() {
  if (!selection.value.length) return
  if (selection.value.some(role => role.roleKey === 'admin')) {
    ElMessage.warning('内置 admin 角色不可删除，请取消选择后再操作')
    return
  }

  try {
    await ElMessageBox.confirm(
      `确定删除选中的 ${selection.value.length} 个角色吗？`,
      '提示',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
    await deleteRoles(selection.value.map(role => role.roleId))
    ElMessage.success('删除成功')
    if (roles.value.length === selection.value.length && page.value > 1) {
      page.value -= 1
    }
    await fetchRoles()
  } catch (error) {
    if (error instanceof Error) {
      ElMessage.error(error.message)
    }
  }
}

interface PermissionTreeInstance {
  setCheckedKeys: (keys: string[]) => void
  getCheckedKeys: (leafOnly?: boolean) => string[]
}

const permissionVisible = ref(false)
const permissionLoading = ref(false)
const permissionSaving = ref(false)
const permissionTree = ref<PermissionVO[]>([])
const assigningRole = ref<RoleVO | null>(null)
const treeRef = ref<PermissionTreeInstance>()

const typeMeta: Record<number, { label: string; type: 'primary' | 'success' | 'info' }> = {
  1: { label: '目录', type: 'primary' },
  2: { label: '菜单', type: 'success' },
  3: { label: '按钮', type: 'info' },
}

function getTypeMeta(type: number) {
  return typeMeta[type] ?? typeMeta[3]
}

/** 子节点 -> 父节点映射，保存时用于补齐上级节点 */
function buildParentMap(nodes: PermissionVO[], map = new Map<string, string>()) {
  for (const node of nodes) {
    for (const child of node.children ?? []) {
      map.set(child.permissionId, node.permissionId)
    }
    if (node.children?.length) {
      buildParentMap(node.children, map)
    }
  }
  return map
}

async function openPermissions(row: RoleVO) {
  assigningRole.value = row
  permissionVisible.value = true
  permissionLoading.value = true
  try {
    const [tree, permissionIds] = await Promise.all([
      fetchPermissionTree(),
      fetchRolePermissionIds(row.roleId),
    ])
    permissionTree.value = tree
    await nextTick()
    // 严格模式回显：只勾选实际分配的节点，避免父节点被自动全选
    treeRef.value?.setCheckedKeys(permissionIds)
  } catch (error) {
    permissionVisible.value = false
    ElMessage.error(error instanceof Error ? error.message : '获取权限数据失败')
  } finally {
    permissionLoading.value = false
  }
}

async function savePermissions() {
  if (!assigningRole.value || !treeRef.value) return

  const permissionIds = new Set(treeRef.value.getCheckedKeys().map(String))
  // 勾选按钮/菜单时自动补齐上级目录，保证角色保存后菜单树完整
  const parentMap = buildParentMap(permissionTree.value)
  for (const id of [...permissionIds]) {
    let parentId = parentMap.get(id)
    while (parentId && parentId !== '0' && !permissionIds.has(parentId)) {
      permissionIds.add(parentId)
      parentId = parentMap.get(parentId)
    }
  }

  permissionSaving.value = true
  try {
    await assignRolePermissions(assigningRole.value.roleId, [...permissionIds])
    ElMessage.success('权限分配成功')
    permissionVisible.value = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '权限分配失败')
  } finally {
    permissionSaving.value = false
  }
}
</script>

<template>
  <div>
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 class="m-0 text-xl font-semibold text-[#1f2d3d]">角色管理</h2>
        <p class="mt-1 text-[13px] text-[#909399]">维护角色信息并分配菜单与按钮权限</p>
      </div>
      <div class="flex gap-2">
        <el-button
          v-permission="'system:role:delete'"
          type="danger"
          plain
          :icon="Delete"
          :disabled="!selection.length"
          @click="handleBatchDelete"
        >
          批量删除
        </el-button>
        <el-button v-permission="'system:role:add'" type="primary" :icon="Plus" @click="openCreate">
          新增角色
        </el-button>
      </div>
    </div>

    <div class="mt-5 flex flex-wrap items-center gap-3 rounded-lg bg-[#f7f8fa] p-3">
      <div class="w-[200px]">
        <el-input
          v-model="query.roleName"
          placeholder="角色名称"
          clearable
          :prefix-icon="Search"
          @keyup.enter="handleSearch"
        />
      </div>
      <div class="w-[200px]">
        <el-input
          v-model="query.roleKey"
          placeholder="角色标识"
          clearable
          @keyup.enter="handleSearch"
        />
      </div>
      <div class="w-[140px]">
        <el-select v-model="query.status" placeholder="全部状态">
          <el-option label="全部状态" value="" />
          <el-option label="正常" :value="1" />
          <el-option label="禁用" :value="2" />
        </el-select>
      </div>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="roles"
      class="mt-4 w-full"
      style="--el-table-header-bg-color: #fafafa; --el-table-header-text-color: #606266"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="46" />
      <el-table-column prop="roleName" label="角色名称" min-width="140" />
      <el-table-column label="角色标识" min-width="150">
        <template #default="{ row }">
          <el-tag :type="row.roleKey === 'admin' ? 'warning' : 'info'" effect="plain" round size="small">
            {{ row.roleKey }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="80" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="getStatusMeta(row.status).type" effect="light" round size="small">
            {{ getStatusMeta(row.status).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="备注" min-width="160">
        <template #default="{ row }">{{ row.remark || '—' }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="240" fixed="right">
        <template #default="{ row }">
          <el-button
            v-permission="'system:role:assign'"
            link
            type="primary"
            :icon="Key"
            @click="openPermissions(row as RoleVO)"
          >
            分配权限
          </el-button>
          <el-button
            v-permission="'system:role:edit'"
            link
            type="primary"
            :icon="Edit"
            @click="openEdit(row as RoleVO)"
          >
            编辑
          </el-button>
          <el-button
            v-permission="'system:role:delete'"
            link
            type="danger"
            :icon="Delete"
            @click="handleDelete(row as RoleVO)"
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

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增角色' : '编辑角色'"
      width="480px"
      @closed="resetForm"
    >
      <el-alert
        v-if="isBuiltInAdmin"
        title="内置 admin 角色不可修改标识，且必须保持启用状态"
        type="warning"
        :closable="false"
        class="mb-4"
      />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="86px">
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="form.roleName" maxlength="50" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="角色标识" prop="roleKey">
          <el-input
            v-model="form.roleKey"
            maxlength="50"
            placeholder="如 operator"
            :disabled="isBuiltInAdmin"
          />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :max="9999" controls-position="right" class="!w-full" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="form.status" class="w-full" :disabled="isBuiltInAdmin">
            <el-option label="正常" :value="1" />
            <el-option label="禁用" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请输入备注"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="permissionVisible"
      :title="`分配权限${assigningRole ? ' - ' + assigningRole.roleName : ''}`"
      size="440px"
    >
      <div v-loading="permissionLoading" class="min-h-[240px]">
        <el-alert
          v-if="assigningRole?.roleKey === 'admin'"
          title="admin 为超级管理员，后端默认拥有全部权限，此处分配不影响其权限范围"
          type="info"
          :closable="false"
          class="mb-3"
        />
        <p class="mb-2 text-xs text-[#909399]">
          勾选父节点不会自动勾选子节点；保存时会自动补齐所选节点的上级目录。
        </p>
        <el-tree
          ref="treeRef"
          :data="permissionTree"
          node-key="permissionId"
          show-checkbox
          check-strictly
          default-expand-all
          :props="{ label: 'permissionName', children: 'children' }"
          :empty-text="permissionLoading ? '加载中…' : '暂无权限数据'"
        >
          <template #default="{ data }">
            <span class="flex items-center gap-1.5">
              <span>{{ data.permissionName }}</span>
              <el-tag :type="getTypeMeta(data.type).type" effect="plain" size="small">
                {{ getTypeMeta(data.type).label }}
              </el-tag>
              <span v-if="data.perms" class="text-xs text-[#909399]">{{ data.perms }}</span>
            </span>
          </template>
        </el-tree>
      </div>
      <template #footer>
        <el-button @click="permissionVisible = false">取消</el-button>
        <el-button type="primary" :loading="permissionSaving" @click="savePermissions">保存</el-button>
      </template>
    </el-drawer>
  </div>
</template>
