import { ref } from 'vue'
import { getCategoryTree, getProducts } from '@/api/public'
import type { Category } from '@/api/types'

/** 一级分类图标（与 Icon.vue 名称一致） */
const ICONS: Record<string, string> = {
  数码: 'smartphone',
  家用电器: 'laptop',
  服饰: 'shirt',
  美妆个护: 'sparkles',
  食品生鲜: 'apple',
  家居生活: 'sofa',
  运动户外: 'dumbbell',
  母婴玩具: 'baby',
  图书文具: 'book-open',
  汽车用品: 'car',
  宠物用品: 'paw-print',
  珠宝配饰: 'gem',
}

export function categoryIcon(name: string): string {
  return ICONS[name] || 'grid'
}

const tree = ref<Category[]>([])
const counts = ref<Record<number, number>>({})
const covers = ref<Record<number, string>>({})
const loading = ref(false)
let promise: Promise<void> | null = null

/** 拉取分类树 + 每个一级分类的在售数与封面图（各 1 次请求） */
export async function loadCategories(force = false): Promise<void> {
  if (!force && tree.value.length) return
  if (promise) return promise
  loading.value = true
  promise = (async () => {
    try {
      const data = await getCategoryTree()
      tree.value = (data || []).slice(0, 12)
      const pairs = await Promise.all(
        tree.value.map(async (cat) => {
          try {
            const res = await getProducts({ categoryId: cat.id, pageNum: 1, pageSize: 1 })
            return [cat.id, res.total || 0, res.list?.[0]?.mainImage || ''] as const
          } catch {
            return [cat.id, 0, ''] as const
          }
        }),
      )
      const nextCounts: Record<number, number> = {}
      const nextCovers: Record<number, string> = {}
      for (const [id, total, image] of pairs) {
        nextCounts[id] = total
        if (image) nextCovers[id] = image
      }
      counts.value = nextCounts
      covers.value = nextCovers
    } catch {
      tree.value = []
    } finally {
      loading.value = false
      promise = null
    }
  })()
  return promise
}

export function useCategories() {
  return { tree, counts, covers, loading, loadCategories, categoryIcon }
}
