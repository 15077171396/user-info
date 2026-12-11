<script setup lang="ts">
import type { FormInstance, FormRules, UploadRequestOptions } from 'element-plus'
import { Camera } from '@element-plus/icons-vue'
import type { ChangeEmailRequest, ChangePasswordRequest, Gender, UpdateProfileInfoRequest } from '../api/profile'
import {
  changeEmail,
  changePassword,
  sendChangeEmailCode,
  updateNickname,
  updateProfileInfo,
  uploadAvatar,
} from '../api/profile'
import { useUserStore } from '../stores/user'

interface BasicForm {
  nickname: string
  gender: Gender
  birthday: string | null
  bio: string
  tags: string[]
}

const userStore = useUserStore()
const router = useRouter()

const activeTab = ref('profile')

const avatarUrl = computed(() => userStore.user?.avatar || undefined)
const nicknameInitial = computed(() => userStore.nickname.slice(0, 1))
const userId = computed(() => userStore.user?.userId ?? '—')
const email = computed(() => userStore.user?.email ?? '—')
const birthdayLabel = computed(() => userStore.user?.birthday || '未设置')
const genderLabel = computed(() => {
  const gender = userStore.user?.gender
  if (gender === 1) return '男'
  if (gender === 2) return '女'
  return '未设置'
})

const uploading = ref(false)

async function handleAvatarUpload(options: UploadRequestOptions) {
  const file = options.file
  const allowedTypes = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']

  if (!allowedTypes.includes(file.type)) {
    ElMessage.error('仅支持 jpg、jpeg、png、gif、webp 格式')
    return
  }
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.error('头像大小不能超过 2MB')
    return
  }

  uploading.value = true
  try {
    await uploadAvatar(file)
    await userStore.fetchCurrentUser()
    ElMessage.success('头像更新成功')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '头像上传失败')
  } finally {
    uploading.value = false
  }
}

const basicFormRef = ref<FormInstance>()
const basicForm = reactive<BasicForm>({
  nickname: '',
  gender: 0,
  birthday: null,
  bio: '',
  tags: [],
})
const savingProfile = ref(false)

function normalizeGender(value?: number): Gender {
  if (value === 1) return 1
  if (value === 2) return 2
  return 0
}

const basicRules: FormRules<BasicForm> = {
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    { max: 64, message: '昵称长度不能超过 64 个字符', trigger: 'blur' },
  ],
  gender: [{ required: true, message: '请选择性别', trigger: 'change' }],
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
}

watch(
  () => userStore.user,
  (value) => {
    if (!value) return
    basicForm.nickname = value.nickname ?? ''
    basicForm.gender = normalizeGender(value.gender)
    basicForm.birthday = value.birthday ?? null
    basicForm.bio = value.bio ?? ''
    basicForm.tags = [...(value.tags ?? [])]
  },
  { immediate: true, deep: true },
)

function disableFutureDate(date: Date) {
  return date.getTime() > Date.now()
}

async function handleSaveProfile() {
  if (!basicFormRef.value) return
  const valid = await basicFormRef.value.validate().catch(() => false)
  if (!valid) return

  const tags = basicForm.tags.map(tag => tag.trim()).filter(Boolean)
  if (tags.length > 10) {
    ElMessage.error('标签最多 10 个')
    return
  }
  if (tags.some(tag => tag.length > 20)) {
    ElMessage.error('单个标签不超过 20 字')
    return
  }

  const payload: UpdateProfileInfoRequest = {
    bio: basicForm.bio.trim() || undefined,
    gender: basicForm.gender,
    birthday: basicForm.birthday || undefined,
    tags,
  }

  savingProfile.value = true
  try {
    await updateNickname(basicForm.nickname.trim())
    await updateProfileInfo(payload)
    await userStore.fetchCurrentUser()
    ElMessage.success('资料已更新')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '资料更新失败')
  } finally {
    savingProfile.value = false
  }
}

const passwordFormRef = ref<FormInstance>()
const passwordForm = reactive<ChangePasswordRequest>({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})
const savingPassword = ref(false)

const passwordRules: FormRules<ChangePasswordRequest> = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    {
      pattern: /^(?=.*[A-Za-z])(?=.*\d)\S{8,16}$/,
      message: '密码需 8-16 位且同时包含字母和数字',
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule: unknown, value: string, callback: (error?: string | Error) => void) => {
        if (value !== passwordForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

async function handleChangePassword() {
  if (!passwordFormRef.value) return
  const valid = await passwordFormRef.value.validate().catch(() => false)
  if (!valid) return

  savingPassword.value = true
  try {
    await changePassword(passwordForm)
    userStore.clear()
    ElMessage.success('密码修改成功，请重新登录')
    await router.replace('/login')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '密码修改失败')
  } finally {
    savingPassword.value = false
  }
}

const emailFormRef = ref<FormInstance>()
const emailForm = reactive<ChangeEmailRequest>({ email: '', code: '' })
const savingEmail = ref(false)
const sending = ref(false)
const countdown = ref(0)
let timer: ReturnType<typeof setInterval> | undefined

const emailRules: FormRules<ChangeEmailRequest> = {
  email: [
    { required: true, message: '请输入新邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' },
    { max: 128, message: '邮箱长度不能超过 128 个字符', trigger: 'blur' },
  ],
  code: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码为 6 位数字', trigger: 'blur' },
  ],
}

function startCountdown() {
  countdown.value = 60
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0 && timer) {
      clearInterval(timer)
      timer = undefined
    }
  }, 1000)
}

function stopCountdown() {
  if (timer) {
    clearInterval(timer)
    timer = undefined
  }
  countdown.value = 0
}

onUnmounted(stopCountdown)

async function handleSendCode() {
  if (!emailFormRef.value || sending.value || countdown.value > 0) return

  const valid = await emailFormRef.value
    .validateField('email')
    .then(() => true)
    .catch(() => false)
  if (!valid) return

  sending.value = true
  try {
    await sendChangeEmailCode(emailForm.email.trim())
    ElMessage.success('验证码已发送至新邮箱')
    startCountdown()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '验证码发送失败')
  } finally {
    sending.value = false
  }
}

async function handleChangeEmail() {
  if (!emailFormRef.value) return
  const valid = await emailFormRef.value.validate().catch(() => false)
  if (!valid) return

  savingEmail.value = true
  try {
    await changeEmail({
      email: emailForm.email.trim(),
      code: emailForm.code,
    })
    await userStore.fetchCurrentUser()
    emailFormRef.value.resetFields()
    stopCountdown()
    ElMessage.success('邮箱更换成功')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '邮箱更换失败')
  } finally {
    savingEmail.value = false
  }
}
</script>

<template>
  <div class="space-y-4">
    <section
      class="relative overflow-hidden rounded-xl bg-gradient-to-r from-[#e8f8f1] via-[#f4fbf8] to-[#eef6ff] px-6 py-5"
    >
      <div
        class="pointer-events-none absolute -right-8 -top-10 h-32 w-32 rounded-full bg-[rgba(0,185,107,0.10)] blur-2xl"
      />
      <div class="relative z-10">
        <h1 class="m-0 text-xl font-bold text-[#1f2d3d]">个人中心</h1>
        <p class="mt-1 text-[13px] text-[#606266]">管理您的头像、资料、密码与登录邮箱</p>
      </div>
    </section>

    <div class="grid grid-cols-1 gap-4 xl:grid-cols-[300px_1fr]">
      <aside class="rounded-xl border border-[#eef1f5] bg-white p-5">
        <div class="flex flex-col items-center">
          <el-upload
            action="#"
            :show-file-list="false"
            :http-request="handleAvatarUpload"
            accept="image/jpeg,image/png,image/gif,image/webp"
          >
            <div v-loading="uploading" class="group relative cursor-pointer">
              <el-avatar
                :size="96"
                :src="avatarUrl"
                class="text-2xl"
                style="--el-avatar-bg-color: #e8f8f1; --el-avatar-text-color: #00b96b"
              >
                {{ nicknameInitial }}
              </el-avatar>
              <div
                class="absolute inset-0 flex items-center justify-center rounded-full bg-black/45 text-xs text-white opacity-0 transition-opacity group-hover:opacity-100"
              >
                更换头像
              </div>
            </div>
          </el-upload>

          <p class="mt-3 text-[15px] font-semibold text-[#303133]">{{ userStore.nickname }}</p>
          <el-tag
            class="mt-1.5"
            size="small"
            round
            effect="plain"
            :type="userStore.isAdmin ? 'success' : 'info'"
          >
            {{ userStore.roleLabel }}
          </el-tag>
          <p class="mt-1 text-xs text-[#909399]">{{ email }}</p>
          <p
            v-if="userStore.user?.bio"
            class="mt-2 line-clamp-2 text-center text-xs text-[#606266]"
          >
            {{ userStore.user?.bio }}
          </p>
          <div
            v-if="userStore.user?.tags?.length"
            class="mt-2 flex flex-wrap justify-center gap-1.5"
          >
            <el-tag
              v-for="tag in userStore.user?.tags ?? []"
              :key="tag"
              size="small"
              effect="plain"
              round
            >
              {{ tag }}
            </el-tag>
          </div>
        </div>

        <div class="mt-5 space-y-3 border-t border-[#eef1f5] pt-4 text-[13px]">
          <div class="flex items-center justify-between gap-3">
            <span class="shrink-0 text-[#909399]">用户 ID</span>
            <span class="truncate font-mono text-xs text-[#303133]">{{ userId }}</span>
          </div>
          <div class="flex items-center justify-between gap-3">
            <span class="shrink-0 text-[#909399]">登录邮箱</span>
            <span class="truncate text-[#303133]">{{ email }}</span>
          </div>
          <div class="flex items-center justify-between gap-3">
            <span class="shrink-0 text-[#909399]">性别</span>
            <span class="text-[#303133]">{{ genderLabel }}</span>
          </div>
          <div class="flex items-center justify-between gap-3">
            <span class="shrink-0 text-[#909399]">生日</span>
            <span class="text-[#303133]">{{ birthdayLabel }}</span>
          </div>
        </div>

        <p class="mt-4 flex items-center gap-1 text-xs text-[#909399]">
          <el-icon :size="13"><Camera /></el-icon>
          支持 jpg、png、gif、webp，最大 2MB
        </p>
      </aside>

      <section class="rounded-xl border border-[#eef1f5] bg-white p-5">
        <el-tabs v-model="activeTab">
          <el-tab-pane label="基本资料" name="profile">
            <el-form
              ref="basicFormRef"
              :model="basicForm"
              :rules="basicRules"
              label-position="top"
              class="mt-2 max-w-[640px]"
            >
              <div class="grid grid-cols-1 gap-x-4 sm:grid-cols-2">
                <el-form-item label="昵称" prop="nickname">
                  <el-input
                    v-model="basicForm.nickname"
                    maxlength="64"
                    show-word-limit
                    placeholder="请输入昵称"
                  />
                </el-form-item>
                <el-form-item label="性别" prop="gender">
                  <el-select v-model="basicForm.gender" class="w-full">
                    <el-option label="未设置" :value="0" />
                    <el-option label="男" :value="1" />
                    <el-option label="女" :value="2" />
                  </el-select>
                </el-form-item>
                <el-form-item label="生日" prop="birthday">
                  <el-date-picker
                    v-model="basicForm.birthday"
                    type="date"
                    format="YYYY-MM-DD"
                    value-format="YYYY-MM-DD"
                    placeholder="请选择生日"
                    :disabled-date="disableFutureDate"
                    class="!w-full"
                  />
                </el-form-item>
                <el-form-item label="角色">
                  <el-input :model-value="userStore.roleLabel" disabled />
                </el-form-item>
              </div>

              <el-form-item label="个人简介" prop="bio">
                <el-input
                  v-model="basicForm.bio"
                  type="textarea"
                  :rows="3"
                  maxlength="255"
                  show-word-limit
                  placeholder="介绍一下自己"
                />
              </el-form-item>

              <el-form-item label="个人标签" prop="tags">
                <el-select
                  v-model="basicForm.tags"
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

              <el-button type="primary" :loading="savingProfile" @click="handleSaveProfile">
                保存修改
              </el-button>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="修改密码" name="password">
            <el-form
              ref="passwordFormRef"
              :model="passwordForm"
              :rules="passwordRules"
              label-position="top"
              class="mt-2 max-w-[420px]"
            >
              <el-form-item label="原密码" prop="oldPassword">
                <el-input
                  v-model="passwordForm.oldPassword"
                  type="password"
                  show-password
                  autocomplete="current-password"
                  placeholder="请输入原密码"
                />
              </el-form-item>
              <el-form-item label="新密码" prop="newPassword">
                <el-input
                  v-model="passwordForm.newPassword"
                  type="password"
                  show-password
                  autocomplete="new-password"
                  placeholder="请输入新密码"
                />
              </el-form-item>
              <p class="-mt-2 mb-4 text-xs text-[#909399]">8-16 位，需同时包含字母和数字</p>
              <el-form-item label="确认新密码" prop="confirmPassword">
                <el-input
                  v-model="passwordForm.confirmPassword"
                  type="password"
                  show-password
                  autocomplete="new-password"
                  placeholder="请再次输入新密码"
                />
              </el-form-item>
              <el-button type="primary" :loading="savingPassword" @click="handleChangePassword">
                修改密码
              </el-button>
              <p class="mt-3 text-xs text-[#909399]">修改成功后所有端将下线，需要重新登录。</p>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="更换邮箱" name="email">
            <el-form
              ref="emailFormRef"
              :model="emailForm"
              :rules="emailRules"
              label-position="top"
              class="mt-2 max-w-[460px]"
            >
              <el-form-item label="新邮箱" prop="email">
                <el-input
                  v-model="emailForm.email"
                  maxlength="128"
                  placeholder="请输入新邮箱"
                />
              </el-form-item>
              <el-form-item label="验证码" prop="code">
                <div class="flex w-full gap-3">
                  <el-input
                    v-model="emailForm.code"
                    maxlength="6"
                    placeholder="请输入验证码"
                    class="min-w-0 flex-1"
                  />
                  <el-button
                    class="w-[128px] shrink-0"
                    :disabled="countdown > 0"
                    :loading="sending"
                    @click="handleSendCode"
                  >
                    {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
                  </el-button>
                </div>
              </el-form-item>
              <el-button type="primary" :loading="savingEmail" @click="handleChangeEmail">
                更换邮箱
              </el-button>
              <p class="mt-3 text-xs text-[#909399]">验证码将发送至新邮箱，5 分钟内有效。</p>
            </el-form>
          </el-tab-pane>
        </el-tabs>
      </section>
    </div>
  </div>
</template>
