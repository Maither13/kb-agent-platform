<template>
  <div class="layout-shell">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-logo">KB</div>
        <div>
          <div class="brand-title">智库 Agent 平台</div>
          <div class="brand-sub">RAG · Tool · Multi-End</div>
        </div>
      </div>

      <el-menu
        :default-active="route.path"
        router
        background-color="#131c2e"
        text-color="#cbd5e1"
        active-text-color="#ffffff"
        class="side-menu"
      >
        <template v-for="item in visibleMenus" :key="item.id">
          <el-sub-menu v-if="item.children && item.children.length" :index="item.path || item.id">
            <template #title>
              <el-icon><component :is="resolveIcon(item.icon)" /></el-icon>
              <span>{{ item.menuName }}</span>
            </template>
            <el-menu-item
              v-for="sub in item.children.filter((c) => c.visible)"
              :key="sub.id"
              :index="sub.path"
            >
              <el-icon><component :is="resolveIcon(sub.icon)" /></el-icon>
              <span>{{ sub.menuName }}</span>
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="item.path">
            <el-icon><component :is="resolveIcon(item.icon)" /></el-icon>
            <span>{{ item.menuName }}</span>
          </el-menu-item>
        </template>
      </el-menu>
    </aside>

    <div class="main-area">
      <header class="topbar">
        <div class="topbar-left">
          <span class="crumb">{{ route.meta.title || '工作台' }}</span>
        </div>
        <div class="topbar-right">
          <el-tag size="small" type="info" effect="plain">
            {{ auth.user?.roleCodes?.join(' / ') || 'USER' }}
          </el-tag>
          <el-dropdown @command="onCommand">
            <span class="user-trigger">
              <el-avatar :size="28" style="background: #2563eb">
                {{ (auth.user?.nickname || 'U').slice(0, 1) }}
              </el-avatar>
              <span>{{ auth.user?.nickname || auth.user?.username }}</span>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const visibleMenus = computed(() => auth.menus.filter((m) => m.visible))

const iconMap: Record<string, string> = {
  DataAnalysis: 'DataAnalysis',
  ChatDotRound: 'ChatDotRound',
  FolderOpened: 'FolderOpened',
  Tickets: 'Tickets',
  Setting: 'Setting',
  User: 'User',
  Avatar: 'Avatar',
  Menu: 'Menu',
  Collection: 'Collection',
  Cpu: 'Cpu',
  Document: 'Document'
}

function resolveIcon(name: string) {
  return iconMap[name] || 'Menu'
}

function onCommand(cmd: string) {
  if (cmd === 'logout') {
    auth.logout()
    router.push('/login')
  }
}
</script>

<style scoped>
.layout-shell {
  display: flex;
  height: 100vh;
  overflow: hidden;
}
.sidebar {
  width: 232px;
  flex-shrink: 0;
  background: #131c2e;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #1e293b;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 18px 14px;
  border-bottom: 1px solid rgba(148, 163, 184, 0.14);
}
.brand-logo {
  width: 34px;
  height: 34px;
  border-radius: 8px;
  background: linear-gradient(135deg, #2563eb, #38bdf8);
  color: #fff;
  font-weight: 700;
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.brand-title {
  color: #f8fafc;
  font-size: 14px;
  font-weight: 600;
}
.brand-sub {
  color: #94a3b8;
  font-size: 11px;
  margin-top: 2px;
}
.side-menu {
  border-right: none;
  flex: 1;
  overflow-y: auto;
  padding: 8px 6px;
}
:deep(.el-menu-item.is-active) {
  background: #2563eb !important;
  border-radius: 6px;
}
:deep(.el-menu-item) {
  border-radius: 6px;
  margin: 2px 0;
}
.main-area {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
}
.topbar {
  height: 54px;
  background: #fff;
  border-bottom: 1px solid #e5eaf2;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 22px;
  flex-shrink: 0;
}
.crumb {
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
}
.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.user-trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: #334155;
  font-size: 13px;
}
.content {
  flex: 1;
  overflow-y: auto;
  padding: 18px 22px;
}
</style>
