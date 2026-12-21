import { defineStore } from 'pinia'
import request from '@/utils/request'

export interface MenuNode {
  id: string
  parentId: string
  menuName: string
  menuType: string
  path: string
  component: string
  perms: string
  icon: string
  sortOrder: number
  visible: boolean
  children?: MenuNode[]
}

export interface UserInfo {
  id: string
  username: string
  nickname: string
  email?: string
  roleIds: string[]
  roleCodes: string[]
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('kb_token') || '',
    user: (localStorage.getItem('kb_user') ? JSON.parse(localStorage.getItem('kb_user')!) : null) as UserInfo | null,
    menus: [] as MenuNode[],
    perms: [] as string[],
    routesLoaded: false
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    isAdmin: (state) => state.user?.roleCodes?.includes('ADMIN') ?? false
  },
  actions: {
    async login(username: string, password: string) {
      const data: any = await request.post('/api/system/auth/login', { username, password })
      this.token = data.token
      this.user = data.user
      this.routesLoaded = false
      localStorage.setItem('kb_token', data.token)
      localStorage.setItem('kb_user', JSON.stringify(data.user))
    },
    async loadMenus() {
      const data: any = await request.get('/api/system/auth/menus')
      this.menus = data.menus || []
      this.perms = data.perms || []
      this.routesLoaded = true
      return this.menus
    },
    hasPerm(perm: string) {
      if (this.isAdmin) return true
      return this.perms.includes(perm)
    },
    logout() {
      this.token = ''
      this.user = null
      this.menus = []
      this.perms = []
      this.routesLoaded = false
      localStorage.removeItem('kb_token')
      localStorage.removeItem('kb_user')
    }
  }
})
