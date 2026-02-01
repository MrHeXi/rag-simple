import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    redirect: '/upload'
  },
  {
    path: '/upload',
    name: 'DocumentUpload',
    component: () => import('@/views/DocumentUpload.vue'),
    meta: {
      title: '文档上传'
    }
  },
  {
    path: '/chat',
    name: 'ChatInterface',
    component: () => import('@/views/ChatInterface.vue'),
    meta: {
      title: '智能问答'
    }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to, from, next) => {
  if (to.meta?.title) {
    document.title = `${to.meta.title} - RAG知识库系统`
  }
  next()
})

export default router