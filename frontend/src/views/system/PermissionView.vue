<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { Delete, Edit, Plus, Refresh } from '@element-plus/icons-vue'
import type {
  PermissionRequest,
  PermissionType,
  PermissionVO,
  StatusFlag,
  VisibleFlag,
} from '../../api/permission'
import {
  createPermission,
  deletePermission,
  fetchPermissionTree,
  updatePermission,
} from '../../api/permission'
import { resolveMenuIcon } from '../../utils/menu-icon'

const permissions = ref<PermissionVO[]>([])
const loading = ref(false)

const typeMeta: Record<
  PermissionType,
  { label: string; tag: 'primary' | 'success' | 'info' }
> = {
  1: { label: '目录', tag: 'primary' },
  2: { label: '菜单', tag: 'success' },
  3: { label: '按钮', tag: 'info' },
}

function getTypeMeta(type: PermissionType) {
  return typeMeta[type] ?? typeMeta[3]
}

async function fetchPermissions() {
  loading.value = true
  try {
    permissions.value = await fetchPermissionTree()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '获取权限树失败')
  } finally {
    loading.value = false
  }
}

onMounted(fetchPermissions)

function formatDateTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

interface PermissionForm {
  parentId: string
  permissionName: string
  type: PermissionType
  perms: string
  path: string
  component: string
  icon: string
  sort: number
  visible: VisibleFlag
  status: StatusFlag
}

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const formRef = ref<FormInstance>()
const submitting = ref(false)
const editingId = ref('')
const form = reactive<PermissionForm>({
  parentId: '0',
  permissionName: '',
  type: 1,
  perms: '',
  path: '',
  component: '',
  icon: '',
  sort: 0,
  visible: 1,
  status: 1,
})

const rules = computed<FormRules<PermissionForm>>(() => ({
  permissionName: [
    { required: true, message: '请输入权限名称', trigger: 'blur' },
    { max: 50, message: '权限名称长度不能超过 50 个字符', trigger: 'blur' },
  ],
  path:
    form.type === 3
      ? []
      : [{ required: true, message: '请输入路由地址', trigger: 'blur' }],
  component:
    form.type === 2
      ? [{ required: true, message: '请输入组件路径', trigger: 'blur' }]
      : [],
  perms:
    form.type === 3
      ? [{ required: true, message: '请输入权限标识', trigger: 'blur' }]
      : [],
}))

interface ParentOption {
  permissionId: string
  permissionName: string
  children?: ParentOption[]
}

/** 父节点只能是目录或菜单，编辑时排除自身及其子孙 */
function toParentOptions(nodes: PermissionVO[], excludeId?: string): ParentOption[] {
  const options: ParentOption[] = []
  for (const node of nodes) {
    if (node.type === 3 || node.permissionId === excludeId) continue
    const children = node.children?.length
      ? toParentOptions(node.children, excludeId)
      : []
    options.push({
      permissionId: node.permissionId,
      permissionName: node.permissionName,
      children: children.length ? children : undefined,
    })
  }
  return options
}

const parentOptions = computed<ParentOption[]>(() => [
  { permissionId: '0', permissionName: '根目录' },
  ...toParentOptions(
    permissions.value,
    dialogMode.value === 'edit' ? editingId.value : undefined,
  ),
])

function resetForm() {
  formRef.value?.resetFields()
  form.parentId = '0'
  form.permissionName = ''
  form.type = 1
  form.perms = ''
  form.path = ''
  form.component = ''
  form.icon = ''
  form.sort = 0
  form.visible = 1
  form.status = 1
}

function openCreate(parent?: PermissionVO) {
  dialogMode.value = 'create'
  editingId.value = ''
  resetForm()
  if (parent) {
    form.parentId = parent.permissionId
    form.type = parent.type === 1 ? 2 : 3
  }
  dialogVisible.value = true
}

function openEdit(row: PermissionVO) {
  dialogMode.value = 'edit'
  editingId.value = row.permissionId
  form.parentId = row.parentId || '0'
  form.permissionName = row.permissionName
  form.type = row.type
  form.perms = row.perms ?? ''
  form.path = row.path ?? ''
  form.component = row.component ?? ''
  form.icon = row.icon ?? ''
  form.sort = row.sort
  form.visible = row.visible
  form.status = row.status
  dialogVisible.value = true
}

/** 切换类型时回写并清理该类型不需要的字段 */
function handleTypeChange(type: PermissionType) {
  form.type = type
  if (type === 3) {
    form.path = ''
    form.component = ''
    form.icon = ''
  }
  if (type === 1) {
    form.component = ''
    form.perms = ''
  }
}

async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const payload: PermissionRequest = {
    parentId: form.parentId || '0',
    permissionName: form.permissionName.trim(),
    type: form.type,
    perms: form.perms.trim() || undefined,
    path: form.path.trim() || undefined,
    component: form.component.trim() || undefined,
    icon: form.icon.trim() || undefined,
    sort: form.sort ?? 0,
    visible: form.visible,
    status: form.status,
  }

  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      await createPermission(payload)
      ElMessage.success('新增权限成功')
    } else {
      await updatePermission(editingId.value, payload)
      ElMessage.success('保存成功')
    }
    dialogVisible.value = false
    await fetchPermissions()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存权限失败')
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: PermissionVO) {
  try {
    await ElMessageBox.confirm(
      `确定删除权限「${row.permissionName}」吗？存在子节点或已被角色引用时无法删除。`,
      '提示',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
    await deletePermission(row.permissionId)
    ElMessage.success('删除成功')
    await fetchPermissions()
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
        <h2 class="m-0 text-xl font-semibold text-[#1f2d3d]">权限管理</h2>
        <p class="mt-1 text-[13px] text-[#909399]">
          维护目录、菜单与按钮权限，菜单组件路径对应 views 下的页面
        </p>
      </div>
      <div class="flex gap-2">
        <el-button :icon="Refresh" @click="fetchPermissions">刷新</el-button>
        <el-button
          v-permission="'system:permission:add'"
          type="primary"
          :icon="Plus"
          @click="openCreate()"
        >
          新增权限
        </el-button>
      </div>
    </div>

    <el-table
      v-loading="loading"
      :data="permissions"
      row-key="permissionId"
      :tree-props="{ children: 'children' }"
      default-expand-all
      class="mt-4 w-full"
      style="--el-table-header-bg-color: #fafafa; --el-table-header-text-color: #606266"
    >
      <el-table-column label="权限名称" min-width="220">
        <template #default="{ row }">
          <span class="flex items-center gap-1.5">
            <el-icon v-if="row.icon" :size="15" class="text-[#606266]">
              <component :is="resolveMenuIcon(row.icon)" />
            </el-icon>
            <span>{{ row.permissionName }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="类型" width="90">
        <template #default="{ row }">
          <el-tag :type="getTypeMeta(row.type).tag" effect="plain" size="small">
            {{ getTypeMeta(row.type).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="权限标识" min-width="160">
        <template #default="{ row }">
          <span class="font-mono text-xs">{{ row.perms || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="路由地址" min-width="150">
        <template #default="{ row }">{{ row.path || '—' }}</template>
      </el-table-column>
      <el-table-column label="组件路径" min-width="160">
        <template #default="{ row }">{{ row.component || '—' }}</template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="70" />
      <el-table-column label="显示" width="80">
        <template #default="{ row }">
          <el-tag :type="row.visible === 1 ? 'success' : 'info'" effect="plain" size="small">
            {{ row.visible === 1 ? '显示' : '隐藏' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" effect="plain" size="small">
            {{ row.status === 1 ? '正常' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.type !== 3"
            v-permission="'system:permission:add'"
            link
            type="primary"
            :icon="Plus"
            @click="openCreate(row as PermissionVO)"
          >
            新增子项
          </el-button>
          <el-button
            v-permission="'system:permission:edit'"
            link
            type="primary"
            :icon="Edit"
            @click="openEdit(row as PermissionVO)"
          >
            编辑
          </el-button>
          <el-button
            v-permission="'system:permission:delete'"
            link
            type="danger"
            :icon="Delete"
            @click="handleDelete(row as PermissionVO)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增权限' : '编辑权限'"
      width="560px"
      @closed="resetForm"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-form-item label="上级节点" prop="parentId">
          <el-tree-select
            v-model="form.parentId"
            :data="parentOptions"
            node-key="permissionId"
            :props="{ label: 'permissionName', children: 'children' }"
            check-strictly
            default-expand-all
            placeholder="请选择上级节点"
            class="w-full"
          />
        </el-form-item>
        <el-form-item label="权限类型" prop="type">
          <el-radio-group
            :model-value="form.type"
            @change="(value: string | number | boolean | undefined) => handleTypeChange(value as PermissionType)"
          >
            <el-radio-button :value="1">目录</el-radio-button>
            <el-radio-button :value="2">菜单</el-radio-button>
            <el-radio-button :value="3">按钮</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="权限名称" prop="permissionName">
          <el-input v-model="form.permissionName" maxlength="50" placeholder="请输入权限名称" />
        </el-form-item>
        <el-form-item v-if="form.type === 3" label="权限标识" prop="perms">
          <el-input
            v-model="form.perms"
            maxlength="100"
            placeholder="如 system:user:add"
            class="font-mono"
          />
        </el-form-item>
        <el-form-item v-if="form.type !== 3" label="路由地址" prop="path">
          <el-input v-model="form.path" maxlength="200" placeholder="如 /system/user" />
        </el-form-item>
        <el-form-item v-if="form.type === 2" label="组件路径" prop="component">
          <el-input
            v-model="form.component"
            maxlength="255"
            placeholder="如 system/UserView，对应 views/system/UserView.vue"
          />
        </el-form-item>
        <el-form-item v-if="form.type !== 3" label="图标" prop="icon">
          <div class="flex w-full items-center gap-2">
            <el-input
              v-model="form.icon"
              maxlength="100"
              placeholder="Element Plus 图标名，如 User"
            />
            <el-icon :size="18" class="shrink-0 text-[#606266]">
              <component :is="resolveMenuIcon(form.icon)" />
            </el-icon>
          </div>
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number
            v-model="form.sort"
            :min="0"
            :max="9999"
            controls-position="right"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="显示" prop="visible">
          <el-radio-group v-model="form.visible">
            <el-radio :value="1">显示</el-radio>
            <el-radio :value="0">隐藏</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">正常</el-radio>
            <el-radio :value="2">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>
