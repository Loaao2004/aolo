<script setup lang="ts">
import { formatPriceRange } from '@/utils/format'
import type { ProductCard } from '@/api/types'

defineProps<{ product: ProductCard }>()
</script>

<template>
  <router-link :to="`/products/${product.id}`" class="product-card">
    <div class="thumb">
      <img :src="product.mainImage || '/logo.svg'" :alt="product.name" loading="lazy" />
    </div>
    <div class="body">
      <div class="name">{{ product.name }}</div>
      <div class="sub">{{ product.subtitle || ' ' }}</div>
      <div class="bottom">
        <span class="price">{{ formatPriceRange(product.minPrice, product.maxPrice) }}</span>
        <span class="store">{{ product.storeName }}</span>
      </div>
    </div>
  </router-link>
</template>
