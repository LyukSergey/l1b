// Тонкий клієнт до ДВОХ мікросервісів (заняття 3/2). Vite-проксі (vite.config.js) розводить
// запити: /api/products/search → search-service (:8081), решта /api/* → catalog-service (:8080).
//
// UI лишився з заняття 3/1, але catalog-service gz32 простіший (немає /page, /categories,
// /discounted, а відгуки називаються «коментарі»). Тому ТУТ, у клієнті, ми підлаштовуємо виклики
// під реальні ендпоінти gz32 — сторінки й компоненти UI не змінюються (ті самі сигнатури функцій).

// -- базовий перелік товарів catalog-service: GET /api/products → [{id,name,description,category,price,imageUrl}]
async function fetchAllProducts() {
  const res = await fetch('/api/products')
  if (!res.ok) throw new Error('Не вдалося завантажити товари (catalog-service)')
  return res.json()
}

// Клієнтська фільтрація/сортування/«сторінка» поверх повного списку (бо catalog gz32 не має /page).
function paginate(items, page, size) {
  const from = page * size
  return {
    content: items.slice(from, from + size),
    page,
    size,
    totalElements: items.length,
    totalPages: Math.max(1, Math.ceil(items.length / size)),
  }
}

// Заняття 2/2 (сумісність): ПАГІНОВАНИЙ перелік. У gz32 робимо на боці клієнта поверх /api/products.
// filters = { category, minPrice, maxPrice, q }; page з 0; sort — напр. 'price,asc'.
export async function fetchProductsPage(filters = {}, page = 0, size = 8, sort = '') {
  let items = await fetchAllProducts()
  if (filters.category) {
    const c = filters.category.toLowerCase()
    items = items.filter((p) => (p.category || '').toLowerCase() === c)
  }
  if (filters.minPrice) items = items.filter((p) => Number(p.price) >= Number(filters.minPrice))
  if (filters.maxPrice) items = items.filter((p) => Number(p.price) <= Number(filters.maxPrice))
  if (filters.q) {
    const q = filters.q.toLowerCase()
    items = items.filter((p) => (p.name || '').toLowerCase().includes(q))
  }
  if (sort) {
    const [field, dir = 'asc'] = sort.split(',')
    items = [...items].sort((a, b) => {
      const av = a[field], bv = b[field]
      const cmp = typeof av === 'number' ? av - bv : String(av).localeCompare(String(bv), 'uk')
      return dir === 'desc' ? -cmp : cmp
    })
  }
  return paginate(items, page, size)
}

// Унікальні категорії — виводимо з повного списку товарів (catalog gz32 не має /categories).
export async function fetchCategories() {
  const items = await fetchAllProducts()
  return [...new Set(items.map((p) => p.category).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'uk'))
}

// Знижок у gz32 немає (catalog спрощений) — лишаємо функції для сумісності UI, повертаємо порожньо.
export async function fetchDiscounted() {
  return []
}

export async function fetchDiscountedPage(page = 0, size = 8) {
  return paginate([], page, size)
}

export async function fetchProduct(id) {
  const res = await fetch(`/api/products/${id}`)
  if (res.status === 404) throw new Error('Товар не знайдено')
  if (!res.ok) throw new Error('Не вдалося завантажити товар')
  return res.json()
}

// Пошук → search-service (:8081). UI може передавати mode, але gz32-пошук його ігнорує
// (єдиний режим — OpenSearch). Шлях /api/products/search проксі переписує на /api/search.
export async function searchProducts(q, mode = 'fts') {
  const params = new URLSearchParams({ q, mode })
  const res = await fetch('/api/products/search?' + params.toString())
  if (!res.ok) throw new Error('Не вдалося виконати пошук (search-service)')
  return res.json()
}

// «Відгуки» у gz32 — це КОМЕНТАРІ (/comments) без рейтингу. Мапимо назви полів, щоб компонент
// відгуків UI працював без змін: відгук {author, rating, text} ↔ коментар {author, text}.
export async function fetchReviews(productId) {
  const res = await fetch(`/api/products/${productId}/comments`)
  if (!res.ok) throw new Error('Не вдалося завантажити відгуки')
  const comments = await res.json()
  return comments.map((c) => ({ id: c.id, author: c.author, rating: 0, text: c.text, createdAt: c.createdAt }))
}

export async function addReview(productId, review) {
  const res = await fetch(`/api/products/${productId}/comments`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ author: review.author, text: review.text }),   // rating у gz32 немає
  })
  if (res.status === 404) throw new Error('Товар не знайдено')
  if (!res.ok) throw new Error('Не вдалося додати відгук')
  const c = await res.json()
  return { id: c.id, author: c.author, rating: 0, text: c.text, createdAt: c.createdAt }
}

// Створення / оновлення / видалення товару → catalog-service (кожна зміна пише запис outbox).

export async function createProduct(product) {
  const res = await fetch('/api/products', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(product),
  })
  if (!res.ok) throw new Error('Не вдалося створити товар')
  return res.json()
}

export async function updateProduct(id, product) {
  const res = await fetch(`/api/products/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(product),
  })
  if (res.status === 404) throw new Error('Товар не знайдено')
  if (!res.ok) throw new Error('Не вдалося оновити товар')
  return res.json()
}

export async function deleteProduct(id) {
  const res = await fetch(`/api/products/${id}`, { method: 'DELETE' })
  if (res.status === 404) throw new Error('Товар не знайдено')
  if (!res.ok) throw new Error('Не вдалося видалити товар')
}
