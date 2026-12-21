export const API_BASE_URL =
  typeof window !== 'undefined' && (window as any).__KB_API_BASE__
    ? (window as any).__KB_API_BASE__
    : ''

export function resolveUrl(path: string): string {
  // #ifdef H5
  return `${API_BASE_URL}${path}`
  // #endif
  // #ifndef H5
  return `${API_BASE_URL || 'http://127.0.0.1:8080'}${path}`
  // #endif
}

export function getToken(): string {
  return uni.getStorageSync('kb_token') || ''
}

export function request<T = any>(options: {
  url: string
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  data?: any
}): Promise<T> {
  const token = getToken()
  return new Promise((resolve, reject) => {
    uni.request({
      url: resolveUrl(options.url),
      method: options.method || 'GET',
      data: options.data,
      header: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {})
      },
      success(res) {
        if (res.statusCode === 401) {
          uni.removeStorageSync('kb_token')
          uni.removeStorageSync('kb_user')
          uni.reLaunch({ url: '/pages/login/login' })
          reject(new Error('请先登录'))
          return
        }
        const body = res.data as any
        if (body && typeof body.code === 'number') {
          if (body.code === 200) {
            resolve(body.data as T)
          } else {
            uni.showToast({ title: body.message || '请求失败', icon: 'none' })
            reject(new Error(body.message || '请求失败'))
          }
        } else {
          resolve(body as T)
        }
      },
      fail(err) {
        uni.showToast({ title: '网络异常', icon: 'none' })
        reject(err)
      }
    })
  })
}
